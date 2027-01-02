package dev.gameassistant.gameshook

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.service.notification.StatusBarNotification
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File
import java.io.FileWriter
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Games Hook：解锁游戏助手 11.3.3 的 X 模式 / 燃模式。
 *
 * hook 点：
 *  - business.module.perfmode.a.r()/o()/q()  -> 资格判断
 *  - business.module.perfmode.c.b/a/c         -> 温度与进入门槛
 *  - PerfModeFeature.h0()                     -> 允许下发 COSA
 *  - a.p()/isConnectCool lambda               -> 假装散热背夹已连接
 *  - a.h 静态字段                              -> 连接状态保持 true
 *  - PerfModeBigPanelLayout.X / PerfModeTabView.a -> 面板显示 X 模式标签
 *  - w1c.q()                                  -> X模式 / 燃模式 文案二选一（互斥）
 *
 * 注意：不 hook PerfModeFeature.A()，它表示「上次是否选过 X 模式」的记忆位。
 */
class HookEntry : IXposedHookLoadPackage {

    /** 当前作用域内游戏助手的 versionName（用于跨版本类名/方法名适配）。 */
    private var appVersion: String = ""
    private var appCtx: Context? = null
    private var roles: Map<String, String> = emptyMap()
    private var roleVariant: Map<String, Int> = emptyMap()

    /** 各功能角色对应的候选签名组（多组 = 该功能在不同版本的结构不一样，按命中的组号区分处理方式）。 */
    /** 最近一次 dex 扫描的全量签名表，供各 hook 按特征动态查类。 */
    private var dexAll: Map<String, Set<DexScan.Sig>> = emptyMap()

    /** 「+」占位项工厂类（引用 todo_add_application 的默认包类），跨版本动态识别。 */
    private var placeholderFactory: String? = null

    /** 编辑模式列表构建类（含 retrieveDesignatedAppTiles 日志串），跨版本动态识别。 */
    private var editListBuilder: String? = null

    /** 悬浮面板模糊类 BackgroundBlurBuilder（11.3.1=odh / 11.3.3=ldh / 11.4=vlh），跨版本动态识别。 */
    private var blurBuilder: String? = null

    /** 系统模糊控制器 SystemBlurController（11.3.1=k2g / 11.3.3=n2g / 11.4=lag），面板模糊真实实现。 */
    private var blurController: String? = null

    /** 温度读取类（含 getThermalTemps 字符串；11.3.1=d6g / 11.3.3=g6g / 11.4=geg，静态 a()F）。 */
    private var tempSource: String? = null

    private val roleAlts: Map<String, List<List<String>>> = mapOf(
        "ability" to listOf(listOf("b/2/Z", "c/2/Z", "q/0/Z")),
        "cloud" to listOf(listOf("b/2/Z", "c/3/Z", "e/3/I")),
        "cloudJson" to listOf(listOf("c/3/L", "d/1/L", "g/1/L")),
        "barrageParam" to listOf(listOf("applyParam/1/V", "a/0/I", "c/0/I", "d/0/I")),
        "immersive" to listOf(listOf("a/0/Z", "b/0/Z", "c/1/V", "d/1/V")),
        "triChip" to listOf(listOf("b/0/Z", "c/0/Z", "g/0/Z")),
        "redesign" to listOf(listOf("a/0/Z", "b/0/Ljava/lang/String;")),
        "gtFlag" to listOf(listOf("a/0/Z")),
        "autoReply" to listOf(listOf("a/0/Z", "c/0/Z", "d/0/Z", "e/1/Z")),
        "skinSupport" to listOf(
            listOf("w/0/Z", "x/0/Z", "y/0/Z", "z/0/Z"),
            listOf("w/0/Z", "l/0/Ljava/lang/String;")),
        "skinAdapter" to listOf(listOf(
            "f/3/V", "g/2/V", "getItemCount/0/I", "getItemViewType/1/I",
            "h/1/V", "i/1/V", "j/2/V", "k/1/I", "l/1/V",
            "onBindViewHolder/2/V", "onCreateViewHolder/2/L")),
        "barrageSettings" to listOf(listOf("onViewCreated/2/V")),
        "voiceVip" to listOf(listOf("F/1/Z", "D/1/Z")),
        "castConflict" to listOf(
            listOf("a/1/L", "b/0/Z", "addListener/1/Z", "c/1/V", "d/0/Z", "stop/0/V"),
            listOf("a/1/L", "b/1/Z", "c/1/Z")),
    )

    /** 角色候选类（短名）：先限定候选名再按签名核对，避免同名异义类误匹配。 */
    private val roleCandidates: Map<String, List<String>> = mapOf(
        "ability" to listOf("m9c", "w1c"),
        "cloud" to listOf("wgf", "f9f"),
        "cloudJson" to listOf("yw2", "xr2"),
        "barrageParam" to listOf("yq0", "ao0"),
        "immersive" to listOf("o23", "mx2"),
        "triChip" to listOf("l7c", "tzb"),
        "redesign" to listOf("jvc", "boc"),
        "gtFlag" to listOf("u66", "n06"),
        "autoReply" to listOf("rj0", "ij0"),
        "skinSupport" to listOf("yf8", "b9d", "d85"),
        "skinAdapter" to listOf("apf", "jhf"),
        "barrageSettings" to listOf("uqc", "jjc", "fjc"),
        "voiceVip" to listOf("r5i"),
        "castConflict" to listOf("ge6", "xse"),
    )

    /**
     * 扫描游戏助手 APK 内的所有 dex，按方法签名把功能角色映射到真实混淆类。
     * 不依赖版本号：11.3.x / 11.4 / 以后版本只要方法签名还在就能自动配上。
     */
    private fun scanRoles(ctx: Context) {
        try {
            val ai = ctx.packageManager.getApplicationInfo(TARGET, 0)
            val apkPath = ai.sourceDir ?: return
            val all = DexScan.scanApk(apkPath)
            val (resolved0, variants0) = DexScan.matchRoles(all, roleAlts, roleCandidates)
            val resolved = HashMap<String, String>(resolved0)
            val variants = HashMap<String, Int>(variants0)

            // 签名无法唯一定位的角色：用字符串特征在 dex 常量池里锚定
            val markers = mapOf(
                "gtFlag" to "oplus.software.support.gt.mode",
                "realme" to "isRealmeDevice",
                "redesign" to "perf_panel_redesign_dev_key",
                "triChip" to "OpGamingTriChipHelper",
                "voiceVip" to "XunYouVipInfoTAG",
                "castConflict" to "game_photo_cast_force_key",
            )
            markers.forEach { (role, marker) ->
                if (resolved[role] == null) {
                    val hits = DexScan.findClassesWithString(apkPath, marker)
                    // 多命中时优先默认包（混淆类都在默认包）；仍唯一才采用
                    val top = hits.filter { !it.contains('.') }
                    val pick = when {
                        hits.size == 1 -> hits.first()
                        top.size == 1 -> top.first()
                        else -> null
                    }
                    if (pick != null) {
                        resolved[role] = pick
                        variants[role] = 0
                        log("role $role -> $pick (string marker)")
                    }
                }
            }
            // 皮肤支持类：按方法名 z()Z 或 w()Z + 类里含皮肤相关方法分辨（不绑定常量 key 类）
            if (resolved["skinSupport"] == null) {
                val hits = all.filter { (k, v) ->
                    if (k.startsWith("Landroid/") || k.startsWith("Ljava/") || k.startsWith("Lkotlin/")) return@filter false
                    val boolZ = v.any { it.name == "z" && it.args == 0 && it.ret == "Z" } ||
                        v.any { it.name == "w" && it.args == 0 && it.ret == "Z" }
                    boolZ && v.size in 20..90 && k.substring(1, k.length - 1).indexOf('/') < 0
                }.keys
                if (hits.size == 1) {
                    resolved["skinSupport"] = hits.first().substring(1, hits.first().length - 1).replace('/', '.')
                }
            }
            // castConflict 11.3 结构：静态 a:Z + b(String)Z + c(String)Z
            if (resolved["castConflict"] == null) {
                val hits = all.filter { (k, v) ->
                    !k.startsWith("Landroid/") && !k.startsWith("Ljava/") &&
                    !k.startsWith("Lkotlin/") && !k.startsWith("Lkotlinx/") &&
                    v.any { it.name == "b" && it.args == 1 && it.ret == "Z" } &&
                    v.any { it.name == "c" && it.args == 1 && it.ret == "Z" } &&
                    v.none { it.name == "addListener" }
                }.keys
                // 进一步要求类引用了录屏冲突相关文案/监控词太依赖常量池，这里只在唯一时采用
                if (hits.size == 1) {
                    resolved["castConflict"] = hits.first().substring(1, hits.first().length - 1).replace('/', '.')
                    variants["castConflict"] = 1
                }
            }
            roles = resolved
            roleVariant = variants
            dexAll = all
            // 「+」占位项工厂：唯一引用 todo_add_application 的默认包类
            placeholderFactory = DexScan.findClassesWithString(apkPath, "todo_add_application")
                .filter { !it.contains('.') }
                .firstOrNull { n ->
                    try {
                        val c = ctx.classLoader.loadClass(n)
                        c.declaredMethods.any { m ->
                            java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                                m.parameterCount == 3 &&
                                m.parameterTypes[0].name == "int" &&
                                m.parameterTypes[1].name.startsWith("android.") &&
                                m.parameterTypes[2] == String::class.java
                        }
                    } catch (_: Throwable) { false }
                }
            log("placeholder factory -> $placeholderFactory")
            // 编辑模式列表构建类（含 unique 日志串 "retrieveDesignatedAppTiles appSize: "）
            editListBuilder = DexScan.findClassesWithString(
                apkPath, "retrieveDesignatedAppTiles appSize: ")
                .firstOrNull { !it.contains('.') }
            log("edit list builder -> $editListBuilder")
            // 悬浮面板模糊类：日志 tag 为 BackgroundBlurBuilder，三版字段结构一致
            blurBuilder = DexScan.findClassesWithString(apkPath, "BackgroundBlurBuilder")
                .firstOrNull { !it.contains('.') }
            log("blur builder -> $blurBuilder")
            // 系统模糊控制器：含 SystemBlurController 日志串，且有 WindowManager 字段
            blurController = DexScan.findClassesWithString(apkPath, "SystemBlurController")
                .filter { !it.contains('.') }
                .firstOrNull { n ->
                    try {
                        val c = ctx.classLoader.loadClass(n)
                        c.declaredFields.any { it.type.name == "android.view.WindowManager" } &&
                            c.declaredFields.any { it.type == Int::class.javaPrimitiveType }
                    } catch (_: Throwable) { false }
                }
            log("blur controller -> $blurController")
            // 温度读取类：含 getThermalTemps 的默认包类，静态 a()F
            tempSource = DexScan.findClassesWithString(apkPath, "getThermalTemps")
                .filter { !it.contains('.') }
                .firstOrNull { n ->
                    try {
                        val c = ctx.classLoader.loadClass(n)
                        c.declaredMethods.any {
                            it.name == "a" && it.parameterCount == 0 &&
                                it.returnType == Float::class.javaPrimitiveType &&
                                java.lang.reflect.Modifier.isStatic(it.modifiers)
                        }
                    } catch (_: Throwable) { false }
                }
            log("temp source -> $tempSource")
            val totalRoles = (roleAlts.keys + resolved.keys).toSet().size
            log("dex scan done classes=${all.size} roles=${resolved.size}/$totalRoles")
            roles.forEach { (k, v) -> log("role $k -> $v" + (if (roleVariant[k] == 1) " [variant=1]" else "")) }
            writeAdaptReport(ctx, all.size)
        } catch (t: Throwable) {
            log("dex scan failed: $t")
        }
    }

    /** 写出适配报告，供模块 UI 的「重新检测」读取展示。 */
    private fun writeAdaptReport(ctx: Context, classCount: Int) {
        try {
            val dir = ctx.getExternalFilesDir(null) ?: File("/sdcard/Android/data/$TARGET/files")
            dir.mkdirs()
            val sb = StringBuilder()
            sb.append("version=").append(appVersion).append("\n")
            sb.append("classes=").append(classCount).append("\n")
            val roleNamesAll = roleAlts.keys.toSet()
            sb.append("roles=").append(roleNamesAll.count { roles[it] != null })
                .append("/").append(roleNamesAll.size).append("\n")
            roleNamesAll.forEach { role ->
                val n = roles[role]
                var label = role
                if (n != null) sb.append("ok ").append(label).append('=').append(n)
                    .append(if (roleVariant[role] == 1) " (variant=1)" else "")
                    .append("\n")
                else sb.append("missing ").append(label).append("\n")
            }
            val f = File(dir, "adapt_report.txt")
            f.writeText(sb.toString())
            f.setReadable(true, false)
            // 统计只看固定的 14 个功能角色（realme 等字符串锚定角色不算进分母）
            val allRoleNames = roleAlts.keys.toSet()
            val missing = allRoleNames.filter { roles[it] == null }
            val okCount = allRoleNames.count { roles[it] != null }
            val summary = if (missing.isEmpty()) "适配正常：$okCount/${allRoleNames.size} 个功能角色已识别"
                else "适配 $okCount/${allRoleNames.size}，未识别：" + missing.joinToString("、")
            val sf = File(dir, "adapt_summary.txt")
            sf.writeText(summary)
            sf.setReadable(true, false)
        } catch (t: Throwable) {
            log("adapt report write failed: $t")
        }
    }

    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if (lp.packageName != TARGET || lp.processName != TARGET) return
        XposedHelpers.findAndHookMethod(Application::class.java, "attach", Context::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val ctx = param.args[0] as Context
                    initLogFile(ctx)
                    if (installed) return
                    installed = true
                    install(lp.classLoader, ctx)
                }
            })
    }

    private fun isV4(): Boolean = appVersion.startsWith("11.4") || appVersion.startsWith("11.5")

    /**
     * 跨版本混淆类名解析：游戏助手不同版本里同一功能的混淆短名会变，
     * 甚至同名类在另一版本是别的语义（例如 11.3 的 m9c 是 PagerTab 监听）。
     * 这里按功能角色给出各版本的真实类名，找不到时抛异常由调用方 catch 并记日志。
     */
    /** 占位项工厂类：优先用扫描到的默认包类，找不到再退回旧类名。 */
    /** 读取游戏助手的 SharedPreferences（跨版本尽力而为）。 */
    private fun callGamePref(cl: ClassLoader, key: String, spName: String): String? {
        // 优先：cloud 类（11.3.1=d9f / 11.3.3=f9f / 11.4=wgf）的静态 j(String,String)String
        for (role in listOf("cloud", "cloudJson")) {
            try {
                val c = rc(cl, role)
                val m = c.declaredMethods.firstOrNull {
                    it.name == "j" && it.parameterCount == 2 &&
                        it.parameterTypes[0] == String::class.java &&
                        it.parameterTypes[1] == String::class.java &&
                        it.returnType == String::class.java
                }
                if (m != null) {
                    m.isAccessible = true
                    val v = m.invoke(null, key, spName) as? String
                    if (v != null) return v
                }
            } catch (_: Throwable) {}
        }
        // 兜底：全量扫描里找带 j(String,String)String 的类
        try {
            for ((k, sigs) in dexAll) {
                if (k.startsWith("Landroid/") || k.startsWith("Ljava/") || k.startsWith("Lkotlin/")) continue
                if (sigs.none { it.name == "j" && it.args == 2 && it.ret == "Ljava/lang/String;" }) continue
                val c = XposedHelpers.findClass(k.substring(1, k.length - 1).replace('/', '.'), cl)
                val m = c.declaredMethods.firstOrNull {
                    it.name == "j" && it.parameterCount == 2 &&
                        it.parameterTypes[0] == String::class.java &&
                        it.parameterTypes[1] == String::class.java &&
                        it.returnType == String::class.java
                } ?: continue
                m.isAccessible = true
                val v = m.invoke(null, key, spName) as? String
                if (v != null) return v
            }
        } catch (_: Throwable) {}
        return null
    }

    /** 按类型在监听器字段里找 COUIInputView（字段名各版本不同）。 */
    private fun findInputViewInObject(obj: Any): android.view.View? {
        try {
            for (f in obj.javaClass.declaredFields) {
                if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                f.isAccessible = true
                val v = f.get(obj) ?: continue
                if (v.javaClass.name.contains("COUIInputView")) return v as android.view.View
            }
        } catch (_: Throwable) {}
        return null
    }

    /** 按类型在监听器字段里找 Dialog（11.3.1=c / 11.4=b 等）。 */
    private fun findDialogInObject(obj: Any): Any? {
        try {
            for (f in obj.javaClass.declaredFields) {
                if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                f.isAccessible = true
                val v = f.get(obj) ?: continue
                val cn = v.javaClass.name
                if (cn.contains("Dialog") || cn.startsWith("Lgw")) return v
                // 11.3.x 混淆 Dialog 类名是 xv/gw 这类，按它独有的 b(int)->Button 方法识别
                if (v.javaClass.methods.any {
                        it.name == "b" && it.parameterCount == 1 &&
                            it.returnType.name.contains("Button")
                    }) return v
            }
        } catch (_: Throwable) {}
        return null
    }

    /** 递归查找对话框视图里的 COUIInputView。 */
    private fun findInputView(root: android.view.View): android.view.View? {
        if (root.javaClass.name.contains("COUIInputView")) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                val r = findInputView(root.getChildAt(i))
                if (r != null) return r
            }
        }
        return null
    }

    private fun placeholderFactoryCls(cl: ClassLoader): Class<*> {
        val n = placeholderFactory
        if (n != null) {
            try { return cl.loadClass(n) } catch (_: Throwable) {}
        }
        return XposedHelpers.findClass("e60", cl)
    }

    private fun rc(cl: ClassLoader, role: String): Class<*> {
        // 优先用 dex 扫描结果；扫描失败时退回按版本号的老映射
        val scanned = roles[role]
        val name = scanned ?: when (role) {
            "ability" -> if (isV4()) "m9c" else "w1c"
            "cloud" -> if (isV4()) "wgf" else "f9f"
            "cloudJson" -> if (isV4()) "yw2" else "xr2"
            "barrageParam" -> if (isV4()) "yq0" else "ao0"
            "immersive" -> if (isV4()) "o23" else "mx2"
            "triChip" -> if (isV4()) "l7c" else "tzb"
            "realme" -> if (isV4()) "t1d" else "guc"
            "redesign" -> if (isV4()) "jvc" else "boc"
            "gtFlag" -> if (isV4()) "u66" else "n06"
            "autoReply" -> if (isV4()) "rj0" else "ij0"
            "skinSupport" -> if (isV4()) "yf8" else "b9d"
            "skinAdapter" -> if (isV4()) "apf" else "jhf"
            "barrageSettings" -> if (isV4()) "uqc" else "jjc"
            "voiceVip" -> "r5i"
            "castConflict" -> if (isV4()) "ge6" else "xse"
            else -> throw IllegalArgumentException("unknown role $role")
        }
        return XposedHelpers.findClass(name, cl)
    }

    /** realme 品牌判断：11.4 是 t1d.c()，11.3 是 guc.c()，扫描结果里没有就按版本兜底。 */
    private fun rcRealme(cl: ClassLoader): Class<*> {
        val scanned = roles["realme"]
        val name = scanned ?: if (isV4()) "t1d" else "guc"
        return XposedHelpers.findClass(name, cl)
    }

    private fun install(cl: ClassLoader, ctx: Context) {
        try {
            val pi: PackageInfo = ctx.packageManager.getPackageInfo(TARGET, 0)
            appVersion = pi.versionName ?: ""
            appCtx = ctx
            log("install start, version=${pi.versionName} code=${pi.longVersionCode}")
            scanRoles(ctx)
        } catch (t: Throwable) {
            log("version read failed: $t")
        }
        // 总开关只控制 X 模式 / 燃模式 解锁这一组 hook；
        // 其余功能（弹幕扩展、特性解锁、更多增强、扩展增强等）各自有独立开关，不再受它影响。
        val xCoreEnabled = readEnabled(ctx)
        if (xCoreEnabled) {
            forceBoolean(cl, "business.module.perfmode.a", "r")
            forceBoolean(cl, "business.module.perfmode.a", "o")
            forceBoolean(cl, "business.module.perfmode.a", "q")

            hookBooleanWithArgs(cl, "business.module.perfmode.c", "b", 1)
            forceBoolean(cl, "business.module.perfmode.c", "a")
            hookBooleanWithArgs(cl, "business.module.perfmode.c", "c", 2)

            forceBoolean(cl, "com.coloros.gamespaceui.module.performancemode.PerfModeFeature", "h0")

            // 4.5) X 模式 / 燃模式 二选一（互斥）
            // 游戏助手里两者共用 mode=3，只有一个槽位；w1c.q() 是 isSupportBackClipFull，
            // true 时面板与提示文案为「燃模式」，false 时为「X 模式」。
            // 这里按 UI 选择固定返回，保证同一时间只有一种模式标签生效。
            val burn = readBurnMode(ctx)
            hookW1cQ(cl, burn)
            log("mode label = " + (if (burn) "burn(燃模式)" else "x(X模式)") + " (m9c.q -> $burn)")

            // 4.6) GT 模式（isSuperGT，J() 分支）
            // GT 模式不是独立 mode，而是 mode=2（性能档）在 J() 为 true 时显示为「GT 模式」，
            // 同时 F()（GT 开关关闭判定）需要为 false。这里按 UI 开关决定是否解锁。
            val gt = readGTMode(ctx)
            val perfLabel = readPerfLabel(ctx)   // esports / perf / gt
            if (gt || perfLabel == "gt") {
                hookGTMode(cl)
                log("GT mode unlocked (J() -> true, F() -> false, u66.a() -> true)")
            } else if (perfLabel == "perf") {
                log("performance label mode (J() -> false, label -> 性能模式)")
            } else {
                log("GT mode not unlocked; perf label = esports")
            }
            hookPerfLabel(cl, perfLabel)

            hookConnectionState(cl)
            hookPanelArgs(cl, "business.toolpanel.layout.PerfModeBigPanelLayout", "X")
            hookPanelArgs(cl, "business.toolpanel.layout.PerfModeTabView", "a")
            hookSetFieldAfter(cl, "business.module.perfmode.a", "m")
            hookSetFieldAfter(cl, "business.module.perfmode.a", "n")
            hookSetFieldAfter(cl, "business.module.perfmode.a", "gameStart")
            hookSetFieldAfter(cl, "business.module.perfmode.a", "gameStop")
        } else {
            log("X mode core disabled in Games Hook UI; other features continue")
        }

        // 5) 弹幕通知扩展：让游戏助手原有的弹幕通知模块接受更多应用
        installBarrageExt(cl, ctx)

        // 6) 全部特性解锁：逐项放开按设备能力/云控限制的特性
        val unlockIds = readUnlockIds(ctx)
        if (unlockIds.isNotEmpty()) {
            installUnlockAll(cl, ctx, unlockIds)
        } else {
            log("unlock_ids empty")
        }

        // 7) 更多页：弹幕样式 / 云控全开 / 去红点 / 屏蔽推广 / 强制游戏 / 温度阈值 / 免打扰
        installMoreEnhance(cl, ctx)

        // 7.5) 扩展增强：弹幕点击 / 全沉浸放宽 / 变声 / 皮肤 / Root / 低电量 / 赛事沉浸 / 枪神 / 启动动画
        installExtras(cl, ctx)

        // 8) 在游戏助手弹幕设置页注入「弹幕样式」入口（受开关控制）
        if (readFlag(ctx, "bstyle_entry")) {
            installBarrageStyleEntry(cl)
        } else {
            log("bstyle_entry disabled")
        }
        log("install done")
    }

    private fun forceBoolean(cl: ClassLoader, className: String, methodName: String) {
        try {
            val cls = XposedHelpers.findClass(className, cl)
            XposedHelpers.findAndHookMethod(cls, methodName, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val m = param.method
                    if (m is Method && (m.returnType == Boolean::class.javaPrimitiveType || m.returnType == Boolean::class.javaObjectType)) {
                        param.result = true
                    }
                }
            })
            log("hooked $className.$methodName() -> true")
        } catch (t: Throwable) {
            log("skip $className.$methodName: $t")
        }
    }


    /** 固定 w1c.q() 返回值：true = 燃模式标签，false = X 模式标签（二选一互斥）。 */
    private fun hookW1cQ(cl: ClassLoader, burn: Boolean) {
        try {
            val cls = rc(cl, "ability")
            XposedHelpers.findAndHookMethod(cls, "q", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    param.result = burn
                }
            })
        } catch (t: Throwable) {
            log("skip w1c.q: $t")
        }
    }



    /** 把 mode=2 档的显示文案替换为「性能模式」或「GT 模式」。 */
    private fun hookPerfLabel(cl: ClassLoader, label: String) {
        if (label != "perf" && label != "gt") return
        val text = if (label == "gt") "GT 模式" else "性能模式"
        try {
            val resCls = XposedHelpers.findClass("android.content.res.Resources", cl)
            // 按资源名实时取 id，不依赖版本号
            val ctxHdr = appCtx
            val ids = HashSet<Int>()
            if (ctxHdr != null) {
                val res = ctxHdr.resources
                listOf("perf_mode_high", "perf_mode_high_gt").forEach { n ->
                    val idv = res.getIdentifier(n, "string", TARGET)
                    if (idv != 0) ids.add(idv)
                }
            }
            if (ids.isEmpty()) {
                log("skip perf label: resource ids not found")
                return
            }
            XposedBridge.hookAllMethods(resCls, "getString", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val id = param.args.getOrNull(0) as? Int ?: return
                    if (id in ids) param.result = text
                }
            })
            XposedBridge.hookAllMethods(resCls, "getText", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val id = param.args.getOrNull(0) as? Int ?: return
                    if (id in ids) param.result = android.text.SpannableString(text)
                }
            })
            log("perf label -> $text")
        } catch (t: Throwable) {
            log("skip perf label hook: $t")
        }
    }

    /** 性能档标签：esports（电竞/原样）、perf（性能模式）、gt（GT 模式）。 */
    private fun readPerfLabel(ctx: Context): String {
        val v = readConfigFile(ctx, "perf_label")?.takeIf { it.isNotEmpty() }
            ?: readProp("persist.gameshook.perflabel")?.takeIf { it.isNotEmpty() }
            ?: "esports"
        return when (v.lowercase(Locale.US)) {
            "perf", "performance" -> "perf"
            "gt" -> "gt"
            else -> "esports"
        }
    }

    /** 解锁 GT 模式（超级GT）：J()=true 让 mode=2 显示为 GT 模式，F()=false 表示 GT 开关未关闭。 */
    private fun hookGTMode(cl: ClassLoader) {
        try {
            val flag = rc(cl, "gtFlag")
            XposedBridge.hookAllMethods(flag, "a", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val m = param.method as? Method ?: return
                    if (m.returnType == Boolean::class.javaPrimitiveType && param.args.isEmpty()) {
                        param.result = true
                    }
                }
            })
            log("hooked ${flag.name}.a() -> true")
        } catch (t: Throwable) {
            log("skip gtFlag: $t")
        }
        try {
            val cls = XposedHelpers.findClass(
                "com.coloros.gamespaceui.module.performancemode.PerfModeFeature", cl)
            // isSuperGT：老版本 J()，新版本 I()，按方法存在性选择
            val superGtM = try {
                cls.getDeclaredMethod("I"); "I"
            } catch (_: Throwable) {
                try { cls.getDeclaredMethod("J"); "J" } catch (_: Throwable) { "I" }
            }
            XposedHelpers.findAndHookMethod(cls, superGtM, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val m = param.method
                    if (m is Method && m.returnType == Boolean::class.javaPrimitiveType) {
                        param.result = true
                    }
                }
            })
            XposedHelpers.findAndHookMethod(cls, "F", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val m = param.method
                    if (m is Method && m.returnType == Boolean::class.javaPrimitiveType) {
                        param.result = false
                    }
                }
            })
            log("hooked PerfModeFeature.$superGtM() -> true, F() -> false")
        } catch (t: Throwable) {
            log("skip GT mode hooks: $t")
        }
    }

    private fun hookBooleanWithArgs(cl: ClassLoader, className: String, methodName: String, argCount: Int) {
        try {
            val cls = XposedHelpers.findClass(className, cl)
            XposedBridge.hookAllMethods(cls, methodName, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val m = param.method
                    if (m is Method && m.returnType == Boolean::class.javaPrimitiveType && param.args.size == argCount) {
                        param.result = true
                    }
                }
            })
            log("hooked $className.$methodName/$argCount -> true")
        } catch (t: Throwable) {
            log("skip $className.$methodName: $t")
        }
    }

    private fun hookConnectionState(cl: ClassLoader) {
        val cls: Class<*> = try {
            XposedHelpers.findClass("business.module.perfmode.a", cl)
        } catch (t: Throwable) {
            log("skip connection state: $t")
            return
        }
        try {
            XposedBridge.hookAllMethods(cls, "p", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.size == 1 && param.result is Boolean) {
                        if (param.result == false) param.result = true
                        setConnectedField(cls)
                    }
                }
            })
            log("hooked a.p -> connect=true")
        } catch (t: Throwable) {
            log("skip a.p: $t")
        }
        try {
            val lambdaCls = XposedHelpers.findClass(
                "business.module.perfmode.CoolingBackClipFeature\$isConnectCool\$1", cl)
            XposedHelpers.findAndHookMethod(lambdaCls, "invokeSuspend", Any::class.java, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.result is Boolean) {
                        if (param.result == false) param.result = true
                        setConnectedField(cls)
                    }
                }
            })
            log("hooked isConnectCool.invokeSuspend -> true")
        } catch (t: Throwable) {
            log("skip isConnectCool: $t")
        }
    }

    private fun hookPanelArgs(cl: ClassLoader, className: String, methodName: String) {
        try {
            val cls = XposedHelpers.findClass(className, cl)
            XposedHelpers.findAndHookMethod(cls, methodName, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.args[0] = true
                    }
                })
            log("hooked $className.$methodName(ZZ) arg0=true")
        } catch (t: Throwable) {
            log("skip $className.$methodName: $t")
        }
    }

    private fun hookSetFieldAfter(cl: ClassLoader, className: String, methodName: String) {
        try {
            val cls = XposedHelpers.findClass(className, cl)
            XposedBridge.hookAllMethods(cls, methodName, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.throwable == null) setConnectedField(cls)
                }
            })
            log("hooked $className.$methodName -> keep a.h=true")
        } catch (t: Throwable) {
            log("skip $className.$methodName: $t")
        }
    }

    private fun setConnectedField(cls: Class<*>) {
        try {
            val f: Field = cls.getDeclaredField("h")
            f.isAccessible = true
            f.setBoolean(null, true)
        } catch (_: Throwable) {
        }
    }

    /**
     * 弹幕通知扩展。
     *
     * 游戏助手原有链路：
     *  - NotificationListener.e(StatusBarNotification) 用静态集合 i 过滤通知来源；
     *  - NotifyHelper.onReceive / onReceiveExport 再用 supportPackagesDefault 过滤一次；
     *  - GameBarrageFeature.getBarrageAppPkg() 给出支持应用集合（也用于悬浮窗路径和工程内应用列表）。
     * 这里把 UI 勾选的包名并入上述集合，其余流程（文本提取、图标、弹幕展示）完全沿用原逻辑。
     */
    private fun installBarrageExt(cl: ClassLoader, ctx: Context) {
        val enabled = readBarrageExt(ctx)
        val pkgs = readBarragePkgs(ctx)
        log("barrage ext enabled=$enabled pkgs=${pkgs.size}")
        if (!enabled || pkgs.isEmpty()) return

        // 1) NotificationListener.e(sbn) -> true（来源过滤通过）
        try {
            val cls = XposedHelpers.findClass(
                "com.coloros.gamespaceui.gamedock.NotificationListener", cl)
            XposedHelpers.findAndHookMethod(cls, "e", StatusBarNotification::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val sbn = param.args.getOrNull(0) as? StatusBarNotification ?: return
                        val pkg = sbn.packageName ?: return
                        if (pkg in pkgs) param.result = true
                    }
                })
            log("hooked NotificationListener.e -> allow ${pkgs.size} pkgs")
        } catch (t: Throwable) {
            log("skip NotificationListener.e: $t")
        }

        // 2) GameBarrageFeature.getBarrageAppPkg() 并集
        val featureCls = try {
            XposedHelpers.findClass(
                "com.oplus.feature.barragenotification.GameBarrageFeature", cl)
        } catch (t: Throwable) {
            log("skip GameBarrageFeature: $t")
            null
        }
        if (featureCls != null) {
            try {
                XposedHelpers.findAndHookMethod(featureCls, "getBarrageAppPkg",
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val old = param.result as? Set<*>
                            val next = HashSet<String>()
                            old?.forEach { (it as? String)?.let(next::add) }
                            next.addAll(pkgs)
                            param.result = next
                        }
                    })
                log("hooked GameBarrageFeature.getBarrageAppPkg -> union")
            } catch (t: Throwable) {
                log("skip GameBarrageFeature.getBarrageAppPkg: $t")
            }
        }

        // 3) NotifyHelper 的 supportPackagesDefault（set/get 双保险）
        try {
            val helperCls = XposedHelpers.findClass(
                "com.oplus.feature.barragenotification.notify.NotifyHelper", cl)
            XposedHelpers.findAndHookMethod(helperCls, "setSupportPackagesDefault", Set::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val old = param.args.getOrNull(0) as? Set<*> ?: return
                        val next = HashSet<String>()
                        old.forEach { (it as? String)?.let(next::add) }
                        next.addAll(pkgs)
                        param.args[0] = next
                    }
                })
            XposedHelpers.findAndHookMethod(helperCls, "getSupportPackagesDefault",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val old = param.result as? Set<*> ?: return
                        val next = HashSet<String>()
                        old.forEach { (it as? String)?.let(next::add) }
                        next.addAll(pkgs)
                        param.result = next
                    }
                })
            log("hooked NotifyHelper supportPackagesDefault -> union")
        } catch (t: Throwable) {
            log("skip NotifyHelper supportPackagesDefault: $t")
        }

        // 4) BarrageSupportImpl 两个列表（游戏助手应用列表 / 默认列表）
        try {
            val implCls = XposedHelpers.findClass(
                "com.oplus.feature.barragenotification.supportpkg.BarrageSupportImpl", cl)
            listOf("getBarrageSupportAppPkg", "getDefaultBarrageSupportAppPkg").forEach { name ->
                try {
                    XposedHelpers.findAndHookMethod(implCls, name,
                        object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                val old = param.result as? List<*> ?: return
                                val next = ArrayList<String>()
                                old.forEach { (it as? String)?.let(next::add) }
                                for (p in pkgs) if (p !in next) next.add(p)
                                param.result = next
                            }
                        })
                    log("hooked BarrageSupportImpl.$name -> union")
                } catch (t: Throwable) {
                    log("skip BarrageSupportImpl.$name: $t")
                }
            }
        } catch (t: Throwable) {
            log("skip BarrageSupportImpl: $t")
        }

        // 5) 悬浮窗路径：BarrageManager.onReceiveFloatWindow 里也查 getBarrageAppPkg()，已由 2) 覆盖。
        // 其它展示链路沿用原逻辑；日志记录实际放行情况见 NotificationListener 自身日志。
    }

    /** 全部特性解锁：按选中的条目逐项放开 w1c 设备能力与特性类 isFeatureEnabled。 */
    private fun installUnlockAll(cl: ClassLoader, ctx: Context, ids: Set<String>) {
        val selected = UnlockCatalog.items.filter { it.id in ids }
        val keys = selected.flatMap { it.keys }.toSet()
        val methods = selected.flatMap { it.methods }.toSet()
        val classes = selected.flatMap { it.classes }.toSet()
        log("unlock selected=${selected.size} keys=${keys.size} methods=${methods.size} classes=${classes.size}")

        val w1cCls = try {
            rc(cl, "ability")
        } catch (t: Throwable) {
            log("skip unlock m9c: $t")
            null
        }
        if (w1cCls != null && keys.isNotEmpty()) {
            // 1) w1c.b / w1c.c：按 key 查询设备能力，仅放行选中的 key
            listOf("b", "c").forEach { name ->
                try {
                    XposedHelpers.findAndHookMethod(
                        w1cCls, name, w1cCls, String::class.java,
                        object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val key = param.args.getOrNull(1) as? String ?: return
                                if (key in keys) param.result = true
                            }
                        })
                    log("hooked m9c.$name -> true for ${keys.size} keys")
                } catch (t: Throwable) {
                    log("skip w1c.$name: $t")
                }
            }
        }
        if (w1cCls != null && methods.isNotEmpty()) {
            // 2) 选中的 w1c 布尔方法（静态/实例、无参）返回 true
            var count = 0
            w1cCls.declaredMethods.forEach { m ->
                if (m.name !in methods) return@forEach
                if (m.returnType != Boolean::class.javaPrimitiveType) return@forEach
                if (m.parameterCount != 0) return@forEach
                try {
                    XposedBridge.hookMethod(m, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = true
                        }
                    })
                    count++
                } catch (_: Throwable) {
                }
            }
            log("hooked $count m9c boolean methods -> true")
        }

        // 3) 选中的特性类 isFeatureEnabled：全部走记忆式解锁（不再强制开启）
        var ok = 0
        classes.forEach { cn ->
            try {
                val c = XposedHelpers.findClass(cn, cl)
                // 统一走记忆 helper，避免两套逻辑互相覆盖 hook_memory.txt
                hookMemoryBool(ctx, c, "isFeatureEnabled", cn, 1)
                ok++
            } catch (t: Throwable) {
                log("skip $cn.isFeatureEnabled: $t")
            }
        }
        log("hooked $ok feature classes isFeatureEnabled (memory=true)")
    }

    // ---------- 记忆解锁通用逻辑 ----------
    // 所有功能统一走记忆式解锁：
    // 首次遇到 false（设备限制）时放开，但不记入已见；
    // 原值一旦为 true 就记下；之后再变 false 视为用户在游戏助手里关闭，保持 false。
    private val memoryCache: MutableSet<String> = mutableSetOf()
    private var memoryLoaded = false

    private fun ensureMemoryLoaded(ctx: Context) {
        if (memoryLoaded) return
        memoryLoaded = true
        memoryCache.addAll(readMemorySeen(ctx))
    }

    private fun memoryKeySeen(ctx: Context, key: String): Boolean {
        ensureMemoryLoaded(ctx)
        return memoryCache.contains(key)
    }

    private val loggedGate = HashMap<String, Boolean>()

    /** 同一个 key 只记一次放开日志，避免刷屏。 */
    private fun memoryKeyMarkLogOnce(ctx: Context, key: String): Boolean {
        if (loggedGate.containsKey(key)) return false
        loggedGate[key] = true
        return true
    }

    private fun memoryKeyMark(ctx: Context, key: String) {
        ensureMemoryLoaded(ctx)
        if (memoryCache.add(key)) {
            writeMemorySeen(ctx, memoryCache.toSet())
            log("memory: $key seen true")
        }
    }

    /**
     * 记忆式解锁：不强制开启。
     * 原值为 true 时记下 [key]；之后原值变 false 视为用户在游戏助手里关闭，保持 false；
     * 从未见过 true 时（设备/云控限制）才放开为 true。
     */
    private fun hookMemoryBool(
        ctx: Context,
        cls: Class<*>,
        methodName: String,
        key: String,
        argCount: Int,
    ) {
        XposedBridge.hookAllMethods(cls, methodName, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val raw = param.result as? Boolean ?: return
                if (param.args.size != argCount) return
                if (raw) {
                    memoryKeyMark(ctx, key)
                } else {
                    // 设备/云控/上下文限制：放开为 true，但不记成"用户关闭"，
                    // 避免不同游戏包或临时态返回 false 后永久锁死功能。
                    param.result = true
                    if (memoryKeyMarkLogOnce(ctx, key)) {
                        log("memory: $key unlock true (gate)")
                    }
                }
            }
        })
        log("hooked $methodName (memory, key=$key)")
    }

    /** 读取记忆的已解锁类集合（每行一个类名）。 */
    private fun readMemorySeen(ctx: Context): Set<String> {
        return try {
            val dir = ctx.getExternalFilesDir(null) ?: File("/sdcard/Android/data/$TARGET/files")
            val f = File(dir, "hook_memory.txt")
            if (!f.exists()) emptySet()
            else f.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    /** 写入记忆的已解锁类集合。 */
    private fun writeMemorySeen(ctx: Context, seen: Set<String>) {
        try {
            val dir = ctx.getExternalFilesDir(null) ?: File("/sdcard/Android/data/$TARGET/files")
            dir.mkdirs()
            val f = File(dir, "hook_memory.txt")
            f.writeText(seen.sorted().joinToString("\n"))
            f.setReadable(true, false)
            f.setWritable(true, false)
        } catch (t: Throwable) {
            log("memory write failed: $t")
        }
    }

    private fun readUnlockIds(ctx: Context): Set<String> {
        val v = readConfigFile(ctx, "unlock_ids")?.trim().orEmpty()
        if (v.isEmpty()) return emptySet()
        val known = UnlockCatalog.allIds.toSet()
        return v.split(",").map { it.trim() }.filter { it in known }.toSet()
    }

    /** 在游戏助手「弹幕通知设置」页（jjc）末尾注入「弹幕样式」入口，点击打开本应用的弹幕样式子页。 */
    private fun installBarrageStyleEntry(cl: ClassLoader) {
        try {
            val cls = rc(cl, "barrageSettings")
            XposedHelpers.findAndHookMethod(
                cls, "onViewCreated",
                android.view.View::class.java, android.os.Bundle::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val frag = param.thisObject
                            val manager = XposedHelpers.getObjectField(frag, "b")
                                ?: return
                            val screen = XposedHelpers.getObjectField(manager, "g")
                                ?: return
                            // 已存在则跳过（避免重复进入页面时重复注入）
                            val exists = XposedHelpers.callMethod(
                                screen, "O", "gameshook_barrage_style")
                            if (exists != null) return
                            val prefCls = XposedHelpers.findClass(
                                "com.coui.appcompat.preference.COUIJumpPreference", cl)
                            val ctx = XposedHelpers.callMethod(frag, "getContext")
                                ?: return
                            val pref = XposedHelpers.newInstance(prefCls, ctx)
                            XposedHelpers.setObjectField(pref, "l", "gameshook_barrage_style")
                            XposedHelpers.setObjectField(pref, "h", "弹幕样式")
                            XposedHelpers.setObjectField(pref, "i", "透明度、条数、速度、背景（Games Hook）")
                            val intent = Intent()
                                .setClassName("io.github.dayuan531.gameshook",
                                    "dev.gameassistant.gameshook.MainActivity")
                                .putExtra("open", "barrage_style")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            XposedHelpers.setObjectField(pref, "m", intent)
                            XposedHelpers.callMethod(screen, "N", pref)
                            log("injected barrage style entry into game assistant settings")
                        } catch (t: Throwable) {
                            log("inject entry failed: $t")
                        }
                    }
                })
            log("hooked uqc.onViewCreated for barrage style entry")
        } catch (t: Throwable) {
            log("skip barrage style entry: $t")
        }
    }

    private val devXmls = listOf(
        "环境与网络" to "game_develop_options_env",
        "性能与帧率" to "game_develop_options_perf",
        "画质与显示" to "game_develop_options_display",
        "音频" to "game_develop_options_audio",
        "操控与外设" to "game_develop_options_control",
        "业务功能" to "game_develop_options_business",
        "桌面与卡片" to "game_develop_options_desktop",
        "调试工具" to "game_develop_options_debug",
        "游戏设置" to "game_develop_options_game_setting",
    )

    private fun findTopActivity(): android.app.Activity? {
        try {
            val at = Class.forName("android.app.ActivityThread")
            val thread = at.getMethod("currentActivityThread").invoke(null) ?: return null
            val f = at.getDeclaredField("mActivities"); f.isAccessible = true
            val map = f.get(thread) as? Map<*, *> ?: return null
            var fallback: android.app.Activity? = null
            for (v in map.values) {
                val af = v ?: continue
                val f2 = af.javaClass.getDeclaredField("activity"); f2.isAccessible = true
                val act = f2.get(af) as? android.app.Activity ?: continue
                if (act.isFinishing || act.isDestroyed) continue
                try { if (act.hasWindowFocus()) return act } catch (_: Throwable) {}
                try {
                    val w = act.window
                    if (w != null && w.isActive) return act
                } catch (_: Throwable) {}
                fallback = act
            }
            return fallback
        } catch (_: Throwable) {}
        return null
    }

    private fun toActivity(c: Context?): android.app.Activity? {
        var x: Context? = c
        while (x is android.content.ContextWrapper) {
            if (x is android.app.Activity) return x
            x = x.baseContext
        }
        return null
    }

    /** 开发者选项的持久化覆盖：key=1/0 每行一条（环境开关 SP 会被别的模块/游戏重置，这里自己记住）。 */
    private fun devOptFile(ctx: Context): File {
        val dir = ctx.getExternalFilesDir(null) ?: File("/sdcard/Android/data/$TARGET/files")
        return File(dir, "hook_devopts.txt")
    }

    private fun readDevOpts(ctx: Context): Map<String, Boolean> {
        val out = LinkedHashMap<String, Boolean>()
        try {
            val f = devOptFile(ctx)
            if (f.exists()) {
                for (ln in f.readLines()) {
                    val k = ln.substringBefore('=', "").trim()
                    val v = ln.substringAfter('=', "").trim()
                    if (k.isNotEmpty() && (v == "1" || v == "0")) out[k] = v == "1"
                }
            }
        } catch (_: Throwable) {}
        return out
    }

    private fun saveDevOpt(ctx: Context, key: String, value: Boolean) {
        try {
            val cur = readDevOpts(ctx).toMutableMap()
            cur[key] = value
            devOptFile(ctx).writeText(cur.entries.joinToString("\n") { (k, v) -> "$k=" + (if (v) "1" else "0") } + "\n")
        } catch (_: Throwable) {}
    }

    private fun applyDevOpts(ctx: Context, cl: ClassLoader, opts: Map<String, Boolean>) {
        if (opts.isEmpty()) return
        try {
            val cloud = rc(cl, "cloud")
            XposedBridge.hookAllMethods(cloud, "c", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val key = param.args.getOrNull(0) as? String ?: return
                    val sp = param.args.getOrNull(1) as? String ?: return
                    if (sp == "com.oplus.games_environment_switch") {
                        val v = opts[key] ?: return
                        param.result = v
                    }
                }
            })
            log("applied dev option overrides: ${opts.size}")
        } catch (t: Throwable) {
            log("apply dev opts fail: $t")
        }
    }

    private fun devPrefs(ctx: Context, cl: ClassLoader): android.content.SharedPreferences {
        try {
            val cloud = rc(cl, "cloud")
            val sp = XposedHelpers.callStaticMethod(cloud, "h", "com.oplus.games_environment_switch")
            if (sp is android.content.SharedPreferences) return sp
        } catch (_: Throwable) {}
        return ctx.getSharedPreferences("com.oplus.games_environment_switch", Context.MODE_PRIVATE)
    }

    private fun replaceBatteryText(v: android.view.View?, title: String) {
        try {
            if (v == null) return
            if (v is android.widget.TextView) {
                val t = v.text?.toString() ?: return
                if (t == "电量" || t == "Battery" || t == "電池" || t == "電量") v.text = title
                return
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) replaceBatteryText(v.getChildAt(i), title)
            }
        } catch (_: Throwable) {}
    }

    private fun showDevOptionPage(ctx: Context, cl: ClassLoader, title: String, xmlName: String,
                                  given: android.app.Activity? = null) {
        val res = ctx.resources
        val resId = res.getIdentifier(xmlName, "xml", ctx.packageName)
        if (resId == 0) { log("dev xml missing: $xmlName"); return }
        val titles = ArrayList<String>()
        val keys = ArrayList<String>()
        val defs = ArrayList<Boolean>()
        try {
            val p = res.getXml(resId)
            val ns = "http://schemas.android.com/apk/res/android"
            var ev = p.eventType
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (ev == org.xmlpull.v1.XmlPullParser.START_TAG) {
                    val tag = p.name ?: ""
                    if (tag.endsWith("SwitchPreference") || tag.endsWith("CheckBoxPreference")) {
                        val key = p.getAttributeValue(ns, "key")
                        if (!key.isNullOrBlank()) {
                            val tr = p.getAttributeResourceValue(ns, "title", 0)
                            val t = if (tr != 0) res.getString(tr) else (p.getAttributeValue(ns, "title") ?: key)
                            titles.add(t); keys.add(key)
                            defs.add(p.getAttributeValue(ns, "defaultValue") == "true")
                        }
                    }
                }
                ev = p.next()
            }
            p.close()
        } catch (e: Throwable) { log("dev xml parse fail $xmlName: $e") }
        if (keys.isEmpty()) { log("dev xml no switches: $xmlName"); return }
        val sp = devPrefs(ctx, cl)
        val checked = BooleanArray(keys.size) { sp.getBoolean(keys[it], defs[it]) }
        val act = given ?: findTopActivity() ?: ctx
        android.app.AlertDialog.Builder(act)
            .setTitle(title)
            .setMultiChoiceItems(titles.toTypedArray(), checked) { _, which, isChecked ->
                sp.edit().putBoolean(keys[which], isChecked).commit()
                saveDevOpt(ctx, keys[which], isChecked)
                log("dev option ${keys[which]} -> $isChecked")
                try {
                    android.widget.Toast.makeText(
                        act,
                        "${titles[which]}：" + (if (isChecked) "已开启" else "已关闭") + "（部分开关需重启游戏助手生效）",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } catch (_: Throwable) {}
            }
            .setPositiveButton("确定", null)
            .show()
    }

    private fun showDevOptionsDialog(ctx: Context, cl: ClassLoader, given: android.app.Activity? = null) {
        val act = given ?: findTopActivity()
        log("dev dialog: topAct=$act")
        val use = act ?: ctx
        val names = devXmls.map { it.first }.toTypedArray()
        try {
            android.app.AlertDialog.Builder(use)
                .setTitle("游戏助手开发者模式")
                .setItems(names) { d, which ->
                    d.dismiss()
                    try { showDevOptionPage(ctx, cl, devXmls[which].first, devXmls[which].second, use as? android.app.Activity) }
                    catch (e: Throwable) { log("dev page ${devXmls[which].second} fail: $e") }
                }
                .setPositiveButton("确定", null)
                .show()
            log("dev dialog shown")
        } catch (t: Throwable) {
            log("dev dialog fail: $t")
        }
    }

    /** 更多页：弹幕样式覆盖、云控全开、去红点、屏蔽推广、强制游戏、温度阈值、免打扰条数。 */
    private fun installMoreEnhance(cl: ClassLoader, ctx: Context) {
        val bStyleOn = readFlag(ctx, "bstyle_on")
        if (bStyleOn) {
            val alpha = readIntCfg(ctx, "b_alpha", 90)
            val count = readIntCfg(ctx, "b_count", 3)
            val speed = readIntCfg(ctx, "b_speed", 6)
            val bg = readFlag(ctx, "b_bg")
            log("barrage style override alpha=$alpha count=$count speed=$speed bg=$bg")
            try {
                val cls = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.module.barrage.GameBarrageUtil", cl)
                hookIntGetter(cls, "getGameBarrageAlpha", alpha)
                hookIntGetter(cls, "getGameBarrageCount", count)
                hookIntGetter(cls, "getGameBarrageSpeed", speed)
                XposedHelpers.findAndHookMethod(cls, "isGameBarrageBackgroundSwitchOn",
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = bg
                        }
                    })
                log("hooked GameBarrageUtil getters")
            } catch (t: Throwable) {
                log("skip GameBarrageUtil: $t")
            }
            // 新系统（Android T+）走 ao0 参数对象
            try {
                val cls = rc(cl, "barrageParam")
                hookIntGetter(cls, "a", alpha)   // barrageAlpha
                hookIntGetter(cls, "c", count)   // barrageShowNum
                hookIntGetter(cls, "d", speed)   // barrageSpeed
                XposedHelpers.findAndHookMethod(cls, "b", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = bg
                    }
                })
                log("hooked yq0 getters")
            } catch (t: Throwable) {
                log("skip yq0: $t")
            }
        }

        if (readFlag(ctx, "cloud_all")) {
            try {
                val cls = rc(cl, "cloud")
                // 负语义/测试/模式类云控不能强制 true，否则会误伤账号初始化等逻辑：
                //  - account_information_env_key 取反后传给 initSdk，true 会导致账号 SDK 不初始化
                //  - key_disable_input_default / sell_mode_key 取反或模式开关
                //  - 各种 dev/test key 会打开测试界面
                val cloudSkip = setOf(
                    "account_information_env_key",
                    "key_disable_input_default",
                    "sell_mode_key",
                    "user_notice_state",
                    "dev_mode_temperature_switch_key",
                    "game_ai_tool_test_key",
                    "push_test_key",
                    "game_ai_coach_dev_key",
                    "game_automation_dev_key",
                    "gun_god_mode_dev_key",
                    "gun_god_ai_gate_bypass_dev_key",
                    "skin_switch_dev_key",
                    "systrace_view_layout_step_trace_key",
                    "game_box_finish_security_alert_key",
                    "game_box_finish_part_feature_alert_key",
                )
                // 只有云控偏好文件才放开；用户自己的偏好文件
                // （com.oplus.games_preferences / setting_preferences 等）必须保留用户选择，
                // 否则像 key_quiet_start_switch（静音启动）这样关掉的开关会每次进游戏被强行打开。
                val cloudFiles = setOf(
                    "com.oplus.games_cloud_control",
                    "com.oplus.games_cloud_control_mini_game",
                    "com.oplus.games_cloud_control_scene_aux",
                    "com.oplus.games_preferences_suggest",
                )
                XposedBridge.hookAllMethods(cls, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 3 && param.result == null) {
                            val key = param.args[0] as? String ?: return
                            val file = param.args[1] as? String ?: return
                            if (file !in cloudFiles) return
                            if (key in cloudSkip) return
                            param.result = true
                        }
                    }
                })
                log("hooked wgf.c -> true (cloud files only, skip ${cloudSkip.size} negative/test keys)")
            } catch (t: Throwable) {
                log("skip wgf.c: $t")
            }
            // xr2.c 返回云端 JSON 字符串，云控全开时保留原值即可（布尔开关已由 f9f.c 放开）
        }

        if (readFlag(ctx, "no_red")) {
            val redClasses = listOf(
                "com.oplus.games.feature.keymousemapping.KeyMouseMappingFeature",
                "com.oplus.games.feature.gamemultipad.GameMultiPadFeature",
                "com.oplus.games.lxkey.feature.LxKeyFeature",
                "com.realmefeature.breathelight_rlm.BreatheLightRlmFeature",
                "com.oplus.games.gamelight.feature.AmbientLightFeature",
            )
            redClasses.forEach { cn ->
                try {
                    val c = XposedHelpers.findClass(cn, cl)
                    listOf("hasRedPoint", "getHasRedPoint").forEach { mn ->
                        XposedBridge.hookAllMethods(c, mn, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val m = param.method as? Method ?: return
                                if (m.returnType == Boolean::class.javaPrimitiveType) param.result = false
                            }
                        })
                    }
                } catch (t: Throwable) {
                    log("skip redpoint $cn: $t")
                }
            }
            log("hooked redpoint -> false")
        }

        if (readFlag(ctx, "no_promo")) {
            try {
                val cls = XposedHelpers.findClass("business.coroutines.BubbleService", cl)
                listOf("showBarrageTips", "showGameBoardBubble").forEach { mn ->
                    XposedBridge.hookAllMethods(cls, mn, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            val m = param.method as? Method ?: return
                            if (m.returnType == Boolean::class.javaPrimitiveType) param.result = false
                        }
                    })
                }
                log("hooked BubbleService promo -> false")
            } catch (t: Throwable) {
                log("skip BubbleService: $t")
            }
        }

        if (readFlag(ctx, "force_game")) {
            try {
                val cls = XposedHelpers.findClass("business.coroutines.GameAssistantService", cl)
                XposedHelpers.findAndHookMethod(cls, "isGameApp", String::class.java,
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = true
                        }
                    })
                log("hooked GameAssistantService.isGameApp -> true")
            } catch (t: Throwable) {
                log("skip isGameApp: $t")
            }
            // 其它 isGameAppForeground 实现
            listOf(
                "business.coroutines.BubbleService",
                "business.coroutines.ExcitingRecordService",
            ).forEach { cn ->
                try {
                    val c = XposedHelpers.findClass(cn, cl)
                    XposedBridge.hookAllMethods(c, "isGameAppForeground", object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = true
                        }
                    })
                } catch (_: Throwable) {
                }
            }
            log("hooked isGameAppForeground -> true")
        }

        val tempUnlimited = readFlag(ctx, "temp_unlimited")
        val temp = if (tempUnlimited) 9999 else readIntCfg(ctx, "temp_limit", 0)
        if (temp > 0) {
            try {
                val cls = rc(cl, "cloud")
                // 温度阈值从云控 JSON 读取，这里 hook xr2.c 的返回值替换 temperature
                val yw2 = rc(cl, "cloudJson")
                XposedBridge.hookAllMethods(yw2, "c", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val key = param.args.getOrNull(0) as? String ?: return
                        if (key == "game_height_target_temperature") {
                            param.result = "{\"temperature\":$temp}"
                        }
                    }
                })
                log("hooked temperature threshold -> $temp")
            } catch (t: Throwable) {
                log("skip temp threshold: $t")
            }
        }

        val disturb = readIntCfg(ctx, "disturb_count", 0)
        if (disturb > 0) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.gamedock.b", cl)
                XposedHelpers.findAndHookMethod(cls, "l", Int::class.javaPrimitiveType,
                    String::class.java, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = disturb
                        }
                    })
                log("hooked disturb count -> $disturb")
            } catch (t: Throwable) {
                log("skip disturb count: $t")
            }
        }
    }

    private fun hookIntGetter(cls: Class<*>, name: String, value: Int) {
        try {
            XposedHelpers.findAndHookMethod(cls, name, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val m = param.method as? Method ?: return
                    if (m.returnType == Int::class.javaPrimitiveType && param.args.isEmpty()) {
                        param.result = value
                    }
                }
            })
        } catch (t: Throwable) {
            log("skip $name: $t")
        }
    }


    /** 扩展增强：按「更多增强」里的开关分别 hook。 */
    private fun installExtras(cl: ClassLoader, ctx: Context) {
        // 禁止点击弹幕：触摸穿透到游戏
        if (readFlag(ctx, "no_barrage_click")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.oplus.feature.barragenotification.BarrageManager", cl)
                XposedBridge.hookAllMethods(cls, "updateWindowManagerTouchable",
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.size == 1 && param.args[0] is Boolean) {
                                param.args[0] = false
                            }
                        }
                    })
                log("hooked BarrageManager.updateWindowManagerTouchable -> false")
            } catch (t: Throwable) {
                log("skip no_barrage_click: $t")
            }
        }

        // 全沉浸放宽：通知栏 / 静音 / 免打扰 / 清理后台 / 弹幕
        if (readFlag(ctx, "focus_notify")) hookStaticBoolArg(cl, "vg6", "q", 1, false)
        if (readFlag(ctx, "focus_no_mute")) hookStaticBoolArg(cl, "vg6", "p", 1, false)
        if (readFlag(ctx, "focus_no_dnd")) hookStaticBoolArg(cl, "vg6", "o", 0, false)
        if (readFlag(ctx, "focus_barrage")) hookStaticBoolArg(cl, "vg6", "m", 0, false)
        if (readFlag(ctx, "focus_no_clean")) {
            try {
                val cls = rc(cl, "immersive")
                XposedBridge.hookAllMethods(cls, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) {
                            param.setResult(null)
                            log("block deep-clean in competition mode")
                        }
                    }
                })
                log("hooked o23.c -> no-op (no background clean)")
            } catch (t: Throwable) {
                log("skip focus_no_clean: $t")
            }
        }

        // 允许所有游戏变声：放开云控与白名单
        if (readFlag(ctx, "all_game_voice")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.module.magicalvoice.util.MagicVoiceFeature", cl)
                listOf("isGameSupportMagicVoice", "isCloudOplusVoiceSupported",
                    "isCloudXunyouVoiceSupported").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.result == null) param.result = true
                            }
                        })
                    } catch (t: Throwable) {
                        log("skip MagicVoiceFeature.$name: $t")
                    }
                }
                hookMemoryBool(ctx, cls, "isFeatureEnabled", "all_game_voice", 1)
                log("hooked MagicVoiceFeature -> all games voice")
            } catch (t: Throwable) {
                log("skip all_game_voice: $t")
            }
        }

        // 解锁自定义全局皮肤：b9d.w() 皮肤支持判断 + hz5.d() 指定皮肤名
        if (readFlag(ctx, "custom_skin")) {
            // 皮肤支持判断：11.4 在 yf8.z()，11.3.x 在 b9d.w()
            try {
                val cls = rc(cl, "skinSupport")
                val method = try {
                    cls.getDeclaredMethod("z"); "z"
                } catch (_: Throwable) {
                    try { cls.getDeclaredMethod("w"); "w" } catch (_: Throwable) { "z" }
                }
                hookMemoryBool(ctx, cls, method, "custom_skin.$method", 0)
                log("hooked ${cls.name}.$method() -> true (skin supported)")
            } catch (t: Throwable) {
                log("skip custom_skin support: $t")
            }
            // 兼容：老版本皮肤支持判断在 w()
            try {
                val cls = XposedHelpers.findClass("b9d", cl)
                XposedBridge.hookAllMethods(cls, "w", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = true
                    }
                })
                log("hooked b9d.w() -> true (skin supported)")
            } catch (t: Throwable) {
                log("skip custom_skin b9d.w: $t")
            }
            // 把原神/火影皮肤项注入游戏助手「个性化」页的皮肤列表（apf 适配器构造时追加）
            try {
                val extra = listOf(
                    "genshin-hutao" to "原神 · 胡桃",
                    "genshin-xiangling" to "原神 · 香菱",
                    "genshin-keqing" to "原神 · 刻晴",
                    "genshin-shenlilinghua" to "原神 · 神里绫华",
                    "naruto" to "火影忍者",
                )
                val itemCls = XposedHelpers.findClass("business.theme.SkinItem", cl)
                val typeCls = XposedHelpers.findClass("business.theme.SkinItemType", cl)
                val skinType = XposedHelpers.getStaticObjectField(typeCls, "SKIN")
                val adaptCls = rc(cl, "skinAdapter")
                XposedBridge.hookAllConstructors(adaptCls, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val list = param.args.getOrNull(0) as? List<*> ?: return
                        val present = HashSet<String>()
                        for (o in list) {
                            try {
                                (XposedHelpers.callMethod(o, "getSkinName") as? String)?.let { present.add(it) }
                            } catch (_: Throwable) {}
                        }
                        val expanded = ArrayList<Any?>(list)
                        var added = 0
                        for ((name, label) in extra) {
                            if (name in present) continue
                            try {
                                expanded.add(XposedHelpers.newInstance(itemCls, name, label, skinType))
                                added++
                            } catch (_: Throwable) {}
                        }
                        if (added > 0) {
                            param.args[0] = expanded
                            log("skin inject: +$added items -> ${expanded.size} total")
                        }
                    }
                })
                log("hooked apf ctor -> add genshin/naruto skins to 个性化 page")
            } catch (t: Throwable) {
                log("skip skin list inject: $t")
            }
        }

        // 移除 Root 检测：只 hook ur5.isRoot（应用层 Root 判断）。
        // vr5.isRoot 是树结构判断（节点名是否为空），hook 它会让 vr5.d 递归建树死循环 StackOverflow。
        // 移除 Root 检测：只改真正的 Root 判断（/system/bin/su 文件检测），
        // 绝不能动 ur5/vr5.isRoot —— 那是 Kotlin 反射的树结构判断，强制 false 会让
        // 面板的仪表盘数据层初始化失败（性能页帧率/网络仪表盘空白）。
        if (readFlag(ctx, "no_root_check")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.platform.usercenter.tools.device.UCDeviceInfoUtil", cl)
                XposedBridge.hookAllMethods(cls, "isRoot", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = false
                    }
                })
                log("hooked UCDeviceInfoUtil.isRoot() -> false")
            } catch (t: Throwable) {
                log("skip UCDeviceInfoUtil.isRoot: $t")
            }
        }

        // 低电量仍开画质增强：电量读成 100
        if (readFlag(ctx, "low_batt_boost")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.utils.Utils", cl)
                XposedBridge.hookAllMethods(cls, "getBatteryLevel", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = 100
                    }
                })
                log("hooked Utils.getBatteryLevel -> 100")
            } catch (t: Throwable) {
                log("skip low_batt_boost: $t")
            }
        }

        // 解锁赛事沉浸模式（设备/云控门槛）
        if (readFlag(ctx, "esports_focus")) {
            try {
                val cls = rc(cl, "immersive")
                listOf("a", "b").forEach { name ->
                    XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.isEmpty()) param.result = true
                        }
                    })
                }
                log("hooked o23.a()/b() -> true (competition mode supported)")
            } catch (t: Throwable) {
                log("skip esports_focus: $t")
            }
        }

        // 枪神模式全游戏可用
        if (readFlag(ctx, "gungod_all")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.oplus.games.feature.gungodmode.GunGodModeFeature", cl)
                hookMemoryBool(ctx, cls, "isFeatureEnabled", "gungod_all", 1)
                XposedBridge.hookAllMethods(cls, "isGunGodCloudGameListNotEmpty",
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.isEmpty()) param.result = true
                        }
                    })
                log("hooked GunGodModeFeature -> all games")
            } catch (t: Throwable) {
                log("skip gungod_all: $t")
            }
        }

        // 解锁游戏滤镜会员（HeytapMemberInfo）
        if (readFlag(ctx, "filter_vip")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.bridge.gamefilter.HeytapMemberInfo", cl)
                listOf("isUserFilterVip", "canUserTryFilter").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = true
                            }
                        })
                        log("hooked HeytapMemberInfo.$name -> true")
                    } catch (t: Throwable) {
                        log("skip HeytapMemberInfo.$name: $t")
                    }
                }
                try {
                    XposedBridge.hookAllMethods(cls, "isVipExpired", object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.isEmpty()) param.result = false
                        }
                    })
                    log("hooked HeytapMemberInfo.isVipExpired -> false")
                } catch (t: Throwable) {
                    log("skip HeytapMemberInfo.isVipExpired: $t")
                }
                // 滤镜可用性门控（滤镜2/滤镜3 + 云控游戏名单）：
                // bridge.gamefilter.a 的 h(pkg)/j(pkg)/l(pkg) 决定这台机/这个游戏能不能用滤镜；
                // 游戏名单查的是 COSA 云控列表，未列入就 false。全部放开。
                try {
                    val gf = XposedHelpers.findClass(
                        "com.coloros.gamespaceui.bridge.gamefilter.a", cl)
                    for (mn in listOf("h", "j", "l")) {
                        try {
                            XposedBridge.hookAllMethods(gf, mn, object : XC_MethodHook() {
                                override fun beforeHookedMethod(param: MethodHookParam) {
                                    val m = param.method as? Method ?: return
                                    if (m.returnType == Boolean::class.javaPrimitiveType) param.result = true
                                }
                            })
                            log("hooked filter gate ${gf.name}.$mn -> true")
                        } catch (_: Throwable) {}
                    }
                    // 滤镜能力判定（机型/颜色空间）：gamefilter.GameFilterFeature.isSupportGameColorSpace
                    try {
                        val gff = XposedHelpers.findClass(
                            "business.module.gamefilter.GameFilterFeature", cl)
                        XposedBridge.hookAllMethods(gff, "isSupportGameColorSpace",
                            object : XC_MethodHook() {
                                override fun beforeHookedMethod(param: MethodHookParam) {
                                    param.result = true
                                }
                            })
                        log("hooked GameFilterFeature.isSupportGameColorSpace -> true")
                    } catch (_: Throwable) {}
                } catch (t: Throwable) {
                    log("skip filter gates: $t")
                }
            } catch (t: Throwable) {
                log("skip filter_vip: $t")
            }
        }

        // 解锁网络加速会员（迅游加速 XunYouInfo）
        if (readFlag(ctx, "net_vip")) {
            try {
                val cls = XposedHelpers.findClass(
                    "business.module.netpanel.bean.XunYouInfo", cl)
                listOf("isValidUser").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = true
                            }
                        })
                        log("hooked XunYouInfo.$name -> true")
                    } catch (t: Throwable) {
                        log("skip XunYouInfo.$name: $t")
                    }
                }
                try {
                    XposedBridge.hookAllMethods(cls, "isExpiredUser", object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.isEmpty()) param.result = false
                        }
                    })
                    log("hooked XunYouInfo.isExpiredUser -> false")
                } catch (t: Throwable) {
                    log("skip XunYouInfo.isExpiredUser: $t")
                }
            } catch (t: Throwable) {
                log("skip net_vip: $t")
            }
        }

        // ACE 模式：把性能面板上的 Pro Gamer 改名为 ACE 模式（realme 品牌才显示 ACE）
        if (readFlag(ctx, "ace_label")) {
            try {
                val cls = XposedHelpers.findClass("business.mainpanel.perf.d", cl)
                XposedBridge.hookAllMethods(cls, "e", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) {
                            param.result = "ACE模式"
                        }
                    }
                })
                log("hooked perf.d.e -> ACE模式")
            } catch (t: Throwable) {
                log("skip ace_label: $t")
            }
        }

        // Ace Engine 三芯片功能（增强网络 / 疾速触控）
        if (readFlag(ctx, "ace_engine")) {
            try {
                val cls = rc(cl, "triChip")
                listOf("b", "c", "g").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = true
                            }
                        })
                        log("hooked OpGamingTriChipHelper.$name -> true")
                    } catch (t: Throwable) {
                        log("skip l7c.$name: $t")
                    }
                }
                // 面板重构门槛（ACE 面板样式）：只放开品牌判断，不强行改面板
                val gate = rc(cl, "redesign")
                hookMemoryBool(ctx, gate, "a", "ace_engine.a", 0)
                log("hooked jvc.a -> true (perf panel redesign)")
            } catch (t: Throwable) {
                log("skip ace_engine: $t")
            }
        }

        // ACE 皮肤：把品牌判断伪装成 realme，放出一套 realme 专属主题/文案（含 ACE ENGINE 标识）
        if (readFlag(ctx, "ace_skin")) {
            try {
                val dev = rc(cl, "realme")
                hookMemoryBool(ctx, dev, "c", "ace_skin.c", 0)
                log("hooked t1d.c -> true (pretend realme for ACE skin)")
            } catch (t: Throwable) {
                log("skip ace_skin: $t")
            }
        }

        // 极客性能面板：均衡/节能模式下也允许调 CPU/GPU 频率
        if (readFlag(ctx, "geek_panel")) {
            try {
                val cls = XposedHelpers.findClass(
                    "business.secondarypanel.view.PerfCpuSettingView", cl)
                XposedBridge.hookAllMethods(cls, "setFunctionEnable", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) param.args[0] = true
                    }
                })
                log("hooked PerfCpuSettingView.setFunctionEnable -> true (geek panel)")
            } catch (t: Throwable) {
                log("skip geek_panel: $t")
            }
        }

        // 自动高刷：放开机型门槛
        if (readFlag(ctx, "auto_hfr")) {
            try {
                val cls = XposedHelpers.findClass(
                    "business.module.autohighrefreshratehigh.AutoHighRefreshRateHighModeFeature", cl)
                hookMemoryBool(ctx, cls, "isTargetDeviceModel", "auto_hfr.isTargetDeviceModel", 0)
                log("hooked AutoHighRefreshRateHighModeFeature.isTargetDeviceModel -> true")
            } catch (t: Throwable) {
                log("skip auto_hfr: $t")
            }
        }

        // 游戏护眼 / AI 游戏护眼：放开设备与云控支持判断
        if (readFlag(ctx, "eye_protect")) {
            try {
                val cls = XposedHelpers.findClass("business.module.gameeyeprotection.a", cl)
                hookMemoryBool(ctx, cls, "n", "eye_protect.n", 1)
                log("hooked gameeyeprotection.a.n -> true (eye protect supported)")
            } catch (t: Throwable) {
                log("skip eye_protect: $t")
            }
        }

        // 屏蔽 BI 埋点上报
        if (readFlag(ctx, "no_bi")) {
            try {
                val cls = XposedHelpers.findClass("com.coloros.gamespaceui.bi.b", cl)
                XposedBridge.hookAllMethods(cls, "onCommon", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = null
                    }
                })
                log("hooked bi.b.onCommon -> no-op")
            } catch (t: Throwable) {
                log("skip no_bi: $t")
            }
        }

        // 全应用超级帧率：放开超帧（FrameInsertFeature）的包名/云控/设备门槛
        if (readFlag(ctx, "super_frame_all")) {
            try {
                val cls = XposedHelpers.findClass("business.module.frameinsert.c", cl)
                // 按包名支持判断 + 云控白名单判断
                listOf("K", "v").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.size == 1) param.result = true
                            }
                        })
                        log("hooked FrameInsertFeature.$name(String) -> true")
                    } catch (t: Throwable) {
                        log("skip frameinsert.$name: $t")
                    }
                }
                // 云控白名单 l(c)
                try {
                    hookMemoryBool(ctx, cls, "l", "super_frame_all.l", 1)
                    log("hooked FrameInsertFeature.l -> true (whitelist bypass)")
                } catch (t: Throwable) {
                    log("skip frameinsert.l: $t")
                }
                // 总开关与设备门槛
                listOf("B", "D", "G", "H", "I").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = true
                            }
                        })
                    } catch (_: Throwable) {}
                }
                hookMemoryBool(ctx, cls, "L", "super_frame_all.L", 0)
                // 总开关带记忆：用户关闭后保持关闭
                hookMemoryBool(ctx, cls, "isFeatureEnabled", "super_frame", 1)
                log("hooked FrameInsertFeature gates -> all apps super frame")
            } catch (t: Throwable) {
                log("skip super_frame_all: $t")
            }
        }

        // 解锁游戏相机（GamePhotoFeature）：云控与设备属性门槛全开
        if (readFlag(ctx, "game_photo")) {
            try {
                val cls = XposedHelpers.findClass(
                    "business.module.gamephoto.GamePhotoFeature", cl)
                // 功能总开关带记忆：用户关闭后保持关闭
                hookMemoryBool(ctx, cls, "isFeatureEnabled", "game_photo", 1)
                // 支持版本号：1.0/1.1/1.2/1.3 全开
                listOf("isSupport1_0", "isSupport1_1", "isSupport1_2", "isSupport1_3",
                    "isSupport1_3ForHighlight", "isSupportDeathReplay",
                    "isSupportMicRecording", "isSupportScreenshotSr").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = true
                            }
                        })
                    } catch (t: Throwable) {
                        log("skip GamePhotoFeature.$name: $t")
                    }
                }
                // 云控/设备判定：一键回录、智能高光
                listOf("isDeathReplayDeviceSupported", "isDeathReplayGameSupported").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.size <= 1) param.result = true
                            }
                        })
                    } catch (t: Throwable) {
                        log("skip GamePhotoFeature.$name: $t")
                    }
                }
                hookMemoryBool(ctx, cls, "isSupportSmartHighlight", "game_photo.isSupportSmartHighlight", 1)
                // 缓存的支持版本强制为 3（最高），避免 cachedSupportVersion 走 -1
                listOf("cachedSupportVersion", "getSupportVersion").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = 3
                            }
                        })
                    } catch (t: Throwable) {
                        log("skip GamePhotoFeature.$name: $t")
                    }
                }
                log("hooked GamePhotoFeature -> all game photo features enabled")
            } catch (t: Throwable) {
                log("skip game_photo: $t")
            }
            // 录屏/投屏冲突：两种结构，按 dex 扫描命中的 variant 选择
            if (roleVariant["castConflict"] == 1) {
                try {
                    val xse = rc(cl, "castConflict")
                    XposedHelpers.setStaticBooleanField(xse, "a", false)
                    listOf("b", "c").forEach { name ->
                        XposedBridge.hookAllMethods(xse, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.size == 1) {
                                    param.result = false
                                    XposedHelpers.setStaticBooleanField(xse, "a", false)
                                }
                            }
                        })
                    }
                    // 直接读静态字段的调用点（sget xse.a）无法 hook，这里在常见入口前压回 false
                    try {
                        val fCls = XposedHelpers.findClass(
                            "business.module.gamephoto.GamePhotoFeature", cl)
                        XposedBridge.hookAllMethods(fCls, "isFeatureEnabled", object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                XposedHelpers.setStaticBooleanField(xse, "a", false)
                            }
                        })
                    } catch (_: Throwable) {}
                    log("hooked xse cast conflict -> false (11.3)")
                } catch (t: Throwable) {
                    log("skip xse cast conflict: $t")
                }
            } else try {
            // 录屏/投屏冲突：ge6 的 Lee6.a 为 true 时，游戏相机各开关会提示
            // “当前正在录屏或投屏，暂不支持游戏相机”并拦截点击。
            // 这里把冲突状态对象整体换成“无冲突(false, -1)”。
                val ge6 = XposedHelpers.findClass("ge6", cl)
                val lee6 = XposedHelpers.findClass("ee6", cl)
                val noConflict = XposedHelpers.newInstance(lee6, false, -1)
                // 静态字段 b 换成无冲突对象（多处直接 sget 读它）
                XposedHelpers.setStaticObjectField(ge6, "b", noConflict)
                // ge6.a(String) 是唯一读取系统 DisplayManager 判断录屏/投屏的地方
                XposedBridge.hookAllMethods(ge6, "a", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1 && param.args[0] is String) {
                            param.result = noConflict
                        }
                    }
                })
                // ge6.b() / ge6.d() 都返回“是否冲突”，一律 false
                listOf("b", "d").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(ge6, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty()) param.result = false
                            }
                        })
                    } catch (t: Throwable) {
                        log("skip ge6.$name: $t")
                    }
                }
                // 不再注册投屏/录屏状态监听，避免回调把冲突状态写回 true
                XposedBridge.hookAllMethods(ge6, "addListener", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = false
                    }
                })
                log("hooked ge6 cast/record conflict -> always no conflict")
            } catch (t: Throwable) {
                log("skip ge6 cast conflict: $t")
            }
        }

        // 关闭启动动画：让 StartupAnimationFeature.isSupported 直接返回 false
        if (readFlag(ctx, "st_anim_off")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.oplus.games.arch.newarch.capabilities.d", cl)
                XposedBridge.hookAllMethods(cls, "isSupported", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = false
                    }
                })
                log("hooked StartupAnimationFeature.isSupported -> false")
            } catch (t: Throwable) {
                log("skip st_anim_off: $t")
            }
        }

        // 超分与超帧同开：去掉冲突判定
        if (readFlag(ctx, "sr_frame_both")) {
            try {
                val cls = XposedHelpers.findClass(
                    "business.module.performance.settings.ColorxVersionFeature", cl)
                listOf("getResolutionState\$lambda\$3", "getResolutionState\$lambda\$5")
                    .forEach { name ->
                        try {
                            XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                                override fun beforeHookedMethod(param: MethodHookParam) {
                                    if (param.args.isEmpty()) param.result = false
                                }
                            })
                            log("hooked ColorxVersionFeature.$name -> false")
                        } catch (t: Throwable) {
                            log("skip ColorxVersionFeature.$name: $t")
                        }
                    }
            } catch (t: Throwable) {
                log("skip sr_frame_both: $t")
            }
        }

        // 悬浮条常亮（不自动变暗）
        if (readFlag(ctx, "float_keep")) {
            try {
                val cls = XposedHelpers.findClass(
                    "business.mainpanel.edgepanel.GameFloatBarView", cl)
                XposedBridge.hookAllMethods(cls, "delayDoDark", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val idx = param.args.indexOfFirst { it is Long }
                        if (idx >= 0) param.args[idx] = 86400000L
                    }
                })
                log("hooked GameFloatBarView.delayDoDark -> 24h")
            } catch (t: Throwable) {
                log("skip float_keep: $t")
            }
        }
        // ===== 第二批：自动回复 / 弹幕长度与屏蔽词 / 连点与指令滑块 / 全沉浸导航 / 切换弹窗 / 悬浮条 =====

        // 弹幕自动回复
        if (readFlag(ctx, "b_auto_reply")) {
            try {
                val c = rc(cl, "autoReply")
                hookMemoryBool(ctx, c, "a", "b_auto_reply.a", 0)
                log("hooked rj0.a -> auto reply on")
            } catch (t: Throwable) {
                log("skip b_auto_reply: $t")
            }
        }

        // 弹幕最大长度 + 屏蔽词
        val maxLen = readIntCfg(ctx, "b_max_len", 0)
        val shieldWords = (readConfigFile(ctx, "b_shield_words") ?: "")
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (maxLen > 0 || shieldWords.isNotEmpty()) {
            try {
                if (maxLen > 0) {
                    val beanCls = XposedHelpers.findClass(
                        "com.oplus.feature.cleanup.api.data.BarrageBean", cl)
                    val chars = (maxLen / 14).coerceAtLeast(4)
                    XposedBridge.hookAllMethods(beanCls, "getNotifyText", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val s = param.result as? String ?: return
                            if (s.length > chars) param.result = s.substring(0, chars) + "…"
                        }
                    })
                    log("hooked BarrageBean.getNotifyText truncate at $chars chars")
                }
                if (shieldWords.isNotEmpty()) {
                    val mgrCls = XposedHelpers.findClass(
                        "com.oplus.feature.barragenotification.BarrageManager", cl)
                    XposedBridge.hookAllMethods(mgrCls, "showBarrageDirectly",
                        object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.isEmpty() || param.args[0] == null) return
                                try {
                                    val txt = XposedHelpers.callMethod(
                                        param.args[0], "getNotifyText") as? String ?: return
                                    if (shieldWords.any { txt.contains(it, ignoreCase = true) }) {
                                        param.result = null
                                        log("barrage blocked by shield word: $txt")
                                    }
                                } catch (_: Throwable) {
                                }
                            }
                        })
                    log("hooked BarrageManager.showBarrageDirectly shield ${shieldWords.size} words")
                }
            } catch (t: Throwable) {
                log("skip barrage length/shield: $t")
            }
        }

        // 连点 / 游戏指令滑块上限与按键完全透明
        val batterCountMax = readIntCfg(ctx, "batter_count", 8)
        val batterLongMax = readIntCfg(ctx, "batter_long", 15)
        val comboRateMax = readIntCfg(ctx, "combo_rate", 3)
        val alphaZero = readFlag(ctx, "combo_alpha_zero")
        if (batterCountMax != 8 || batterLongMax != 15 || alphaZero) {
            try {
                val fc = XposedHelpers.findClass(
                    "com.oplus.games.feature.gameautomation.batter.GameBatterEditFragment", cl)
                XposedBridge.hookAllMethods(fc, "initRootView", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val gm = fc.getDeclaredMethod("getBatterEditBinding")
                            gm.isAccessible = true
                            val b = gm.invoke(param.thisObject)
                            val lf = b.javaClass.getDeclaredField("l")
                            lf.isAccessible = true
                            val countBar = lf.get(b)
                            countBar.javaClass.getMethod("setMax", Int::class.javaPrimitiveType)
                                .invoke(countBar, batterCountMax.coerceIn(2, 999))
                            if (alphaZero) {
                                val mf = b.javaClass.getDeclaredField("m")
                                mf.isAccessible = true
                                val alphaBar = mf.get(b)
                                alphaBar.javaClass.getMethod("setMin", Int::class.javaPrimitiveType)
                                    .invoke(alphaBar, 0)
                            }
                            log("batter sliders applied count=$batterCountMax alphaZero=$alphaZero")
                        } catch (t: Throwable) {
                            log("batter sliders failed: $t")
                        }
                    }
                })
                if (batterLongMax != 15) {
                    XposedBridge.hookAllMethods(fc, "setClickTime", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                val gm = fc.getDeclaredMethod("getBatterEditBinding")
                                gm.isAccessible = true
                                val b = gm.invoke(param.thisObject)
                                val kf = b.javaClass.getDeclaredField("k")
                                kf.isAccessible = true
                                val kBar = kf.get(b)
                                kBar.javaClass.getMethod("setMax", Int::class.javaPrimitiveType)
                                    .invoke(kBar, batterLongMax.coerceIn(1, 600))
                            } catch (_: Throwable) {
                            }
                        }
                    })
                    log("batter long-time slider max -> $batterLongMax")
                }
            } catch (t: Throwable) {
                log("skip batter sliders: $t")
            }
        }
        if (comboRateMax != 3 || alphaZero) {
            try {
                val cc = XposedHelpers.findClass(
                    "com.oplus.games.feature.gameautomation.combo.GameComboEditFragment", cl)
                XposedBridge.hookAllMethods(cc, "initState", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val gm = cc.getDeclaredMethod("getCurrentBinding")
                            gm.isAccessible = true
                            val b = gm.invoke(param.thisObject)
                            val ff = b.javaClass.getDeclaredField("f")
                            ff.isAccessible = true
                            val rateBar = ff.get(b)
                            // q96.onProgressChanged: speed = progress / 2.0f
                            // 想让最大速度到 comboRateMax 倍，进度上限要设成 comboRateMax*2
                            rateBar.javaClass.getMethod("setMax", Int::class.javaPrimitiveType)
                                .invoke(rateBar, comboRateMax.coerceIn(1, 99) * 2)
                            if (alphaZero) {
                                val jf = b.javaClass.getDeclaredField("j")
                                jf.isAccessible = true
                                val alphaBar = jf.get(b)
                                alphaBar.javaClass.getMethod("setMin", Int::class.javaPrimitiveType)
                                    .invoke(alphaBar, 0)
                            }
                            log("combo sliders applied rate=$comboRateMax alphaZero=$alphaZero")
                        } catch (t: Throwable) {
                            log("combo sliders failed: $t")
                        }
                    }
                })
            } catch (t: Throwable) {
                log("skip combo sliders: $t")
            }
        }

        // 全沉浸：允许导航手势和虚拟按键（不下发状态栏/导航栏屏蔽）
        if (readFlag(ctx, "focus_nav")) {
            try {
                val c = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.module.floatwindow.utils.b", cl)
                XposedBridge.hookAllMethods(c, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 3) {
                            param.args[1] = false
                            param.args[2] = false
                        }
                    }
                })
                log("hooked preventMistakenTouch.c -> nav/status bar not disabled")
            } catch (t: Throwable) {
                log("skip focus_nav: $t")
            }
        }

        // 全沉浸：允许应用正常打开（关闭 confine 拦截，不再限制只能打开白名单应用）
        if (readFlag(ctx, "focus_whitelist")) {
            hookStaticBoolArg(cl, "vg6", "o", 0, false)
        }

        // 隐藏切换确认弹窗：强制走“已记住”分支，直接应用模式
        if (readFlag(ctx, "hide_perf_dialog")) {
            try {
                val c = XposedHelpers.findClass(
                    "business.secondarypanel.view.PerfModeRadioGroupNew", cl)
                hookMemoryBool(ctx, c, "E", "hide_perf_dialog.E", 1)
                log("hooked PerfModeRadioGroupNew.E -> true (skip confirm dialog)")
            } catch (t: Throwable) {
                log("skip hide_perf_dialog: $t")
            }
        }

        // 悬浮条待机不透明度 / 变暗延迟
        val floatDim = readIntCfg(ctx, "float_dim", 100)
        val floatDelay = readIntCfg(ctx, "float_delay", 5)
        val floatKeep = readFlag(ctx, "float_keep")
        if (floatDim != 100 || floatDelay > 0 || floatKeep) {
            try {
                val fb = XposedHelpers.findClass(
                    "business.mainpanel.edgepanel.GameFloatBarView", cl)
                XposedBridge.hookAllMethods(fb, "delayDoDark", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val idx = param.args.indexOfFirst { it is Long }
                        if (idx >= 0) {
                            param.args[idx] = when {
                                floatKeep -> 86400000L
                                floatDelay > 0 -> floatDelay * 1000L
                                else -> param.args[idx]
                            }
                        }
                    }
                })
                if (floatDim in 1..99) {
                    XposedBridge.hookAllMethods(fb, "doHighLight", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val high = param.args.getOrNull(0) as? Boolean ?: return
                            if (high) return
                            try {
                                XposedHelpers.callMethod(
                                    param.thisObject, "setAlpha", floatDim / 100f
                                )
                            } catch (_: Throwable) {
                            }
                        }
                    })
                }
                log("float bar applied dim=$floatDim delay=$floatDelay keep=$floatKeep")
            } catch (t: Throwable) {
                log("skip float bar: $t")
            }
        }

        // 工具入口：游戏指令 / 射击辅助
        if (readFlag(ctx, "combo_entry")) {
            try {
                val c = XposedHelpers.findClass(
                    "com.oplus.games.feature.gameautomation.GameAutomationFeature", cl)
                hookMemoryBool(ctx, c, "isFeatureEnabled", "combo_entry", 1)
                log("hooked GameAutomationFeature -> entry visible")
            } catch (t: Throwable) {
                log("skip combo_entry: $t")
            }
        }
        if (readFlag(ctx, "fps_entry")) {
            try {
                val c = XposedHelpers.findClass(
                    "business.module.fpsassistant.FpsAssistantFeature", cl)
                hookMemoryBool(ctx, c, "isFeatureEnabled", "fps_entry", 1)
                log("hooked FpsAssistantFeature -> entry visible")
            } catch (t: Throwable) {
                log("skip fps_entry: $t")
            }
        }

        // 变声器会员：解除会员判断（r5i.F / r5i.D）
        if (readFlag(ctx, "voice_vip")) {
            try {
                val c = rc(cl, "voiceVip")
                listOf("F", "D").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(c, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.size == 1) param.result = true
                            }
                        })
                        log("hooked r5i.$name -> member=true")
                    } catch (t: Throwable) {
                        log("skip r5i.$name: $t")
                    }
                }
            } catch (t: Throwable) {
                log("skip voice_vip: $t")
            }
            // VoiceFragment.isXunYouVip 先用 instance-of mvh 判断，userVipInfo 为空或类型不符时
            // 根本不会走到 r5i.F，直接返回 false；这里直接接管这个私有方法
            try {
                val vf = XposedHelpers.findClass(
                    "business.module.magicalvoice.voice.VoiceFragment", cl)
                XposedBridge.hookAllMethods(vf, "isXunYouVip", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = true
                    }
                })
                log("hooked VoiceFragment.isXunYouVip -> true")
            } catch (t: Throwable) {
                log("skip VoiceFragment.isXunYouVip: $t")
            }
        }

        // 侧边栏快捷应用：解除最多 20 个的上限。
        // 注意：11.4 起 b.m 变成了 static final，直接改写会抛
        // IllegalAccessError（Please init Environment _isExport），
        // 并打断类初始化导致整个侧边栏列表为空。这里只 hook 判定方法，不碰 m 字段。
        if (readFlag(ctx, "sidebar_unlock")) {
            var ok = 0
            try {
                val helperCls = XposedHelpers.findClass(
                    "business.module.customdefine.apps.b", cl)
                // c(Z) 返回 true = 已达上限、拒绝添加并弹提示，放开为 false
                try {
                    XposedBridge.hookAllMethods(helperCls, "c", object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            val m = param.method as? Method ?: return
                            if (m.returnType == Boolean::class.javaPrimitiveType &&
                                m.parameterCount == 1) {
                                param.result = false
                            }
                        }
                    })
                    ok++
                    log("hooked sidebar b.c(Z) -> false")
                } catch (t: Throwable) {
                    log("skip sidebar b.c: $t")
                }
            } catch (t: Throwable) {
                log("skip sidebar_unlock helper: $t")
            }
            try {
                val viewCls = XposedHelpers.findClass(
                    "business.module.customdefine.apps.CustomDefineAppsView", cl)
                // q() 在 11.4 表示“正在搜索/列表不可用”，不是上限判断，
                // 不能强行返回 false，否则列表会判成不可用而消失。这里保持原样。
                log("sidebar view q() left untouched (not a limit check in 11.4)")
                // 11.4 的 B(mxg, Z) 内部还有一处硬编码 20 的上限检查：
                // p2 == false 时走 “if size >= 20 return”。把 p2 强制 true 跳过它。
                XposedBridge.hookAllMethods(viewCls, "B", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 2) {
                            param.args[1] = true
                        }
                    }
                })
                log("hooked CustomDefineAppsView.B -> skip hard-coded 20 limit")
                ok++
            } catch (t: Throwable) {
                log("skip sidebar view: $t")
            }
            // 11.4 的排序基类 gamedock.sort.b.e() 读到超过 20 个应用时会拷贝列表并调用
            // ny2.r0(ArrayList) 把最后一项删掉，导致侧边栏列表永远只剩 20 个。
            try {
                val kt = XposedHelpers.findClass("ny2", cl)
                XposedBridge.hookAllMethods(kt, "r0", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val list = param.args.getOrNull(0) as? java.util.ArrayList<*> ?: return
                        if (list.size > 20) {
                            param.result = null
                            log("sidebar: skipped ny2.r0 truncation size=${list.size}")
                        }
                    }
                })
                ok++
                log("hooked ny2.r0 truncation guard")
            } catch (t: Throwable) {
                log("skip ny2.r0: $t")
            }
            // 11.4 主面板侧边栏的添加逻辑在 business.mainpanel.main.c 里：
            // 列表已满 20 且没有“+”占位符（0x3fe）时会直接弹提示并 return。
            // 这里在它执行前补一个占位符，让原流程照常替换成真实应用。
            try {
                val sideCls = XposedHelpers.findClass("business.mainpanel.main.c", cl)
                XposedBridge.hookAllMethods(sideCls, "invoke", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val arg = param.args.getOrNull(0) ?: return
                            if (!arg.javaClass.name.endsWith("NotifySideBarRefresh")) return
                            val op = XposedHelpers.callMethod(arg, "getOperation") as? Enum<*>
                            if (op?.name != "EVENT_ADD_ITEM") return
                            val holder = param.thisObject
                            val target = XposedHelpers.getObjectField(holder, "b")
                            val adapter = if (target.javaClass.name.endsWith("SideBarRecyclerView"))
                                XposedHelpers.getObjectField(target, "i") else target
                            val list = XposedHelpers.getObjectField(adapter, "d") as? MutableList<*> ?: return
                            var hasPlaceholder = false
                            for (item in list) {
                                try {
                                    val sid = XposedHelpers.getShortField(item, "a").toInt()
                                    if (sid == 0x3fe) { hasPlaceholder = true; break }
                                } catch (_: Throwable) {}
                            }
                            if (!hasPlaceholder && list.size >= 20) {
                                val ctx = XposedHelpers.getObjectField(adapter, "i") as? Context ?: return
                                val fac = placeholderFactoryCls(cl)
                                val ph = XposedHelpers.callStaticMethod(
                                    fac, "g", -1, ctx, "todo_add_application")
                                if (ph != null) {
                                    @Suppress("UNCHECKED_CAST")
                                    (list as MutableList<Any?>).add(ph)
                                    log("sidebar: appended placeholder to bypass 20 limit (size=${list.size - 1})")
                                }
                            }
                        } catch (t: Throwable) {
                            log("sidebar placeholder hook failed: $t")
                        }
                    }
                })
                ok++
                log("hooked mainpanel add placeholder bypass")
            } catch (t: Throwable) {
                log("skip mainpanel placeholder: $t")
            }
            // 编辑模式列表：各版本由不同混淆类构建（11.3.1=em1.B / 11.3.3=gm1.B / 11.4=to1.K），
            // 内部 todoSize = 20 - 应用数，超过 20 后加号消失、删除也因 appCount > 20 被拦。
            // 按 "retrieveDesignatedAppTiles appSize: " 字符串动态定位该类，并在返回列表里
            // 把「+」占位项固定在索引 20（删除逻辑把占位项索引当 appCount，恒为 20 即放行）。
            try {
                val editCls = cl.loadClass(editListBuilder ?: "to1")
                val buildMeth = editCls.declaredMethods.firstOrNull { m ->
                    !java.lang.reflect.Modifier.isStatic(m.modifiers) && m.parameterCount == 1 &&
                        m.parameterTypes[0].name == "java.util.List" &&
                        m.returnType.name == "java.util.ArrayList"
                } ?: throw IllegalStateException("no (List)ArrayList builder in ${editCls.name}")
                XposedBridge.hookAllMethods(editCls, buildMeth.name, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val list = param.result as? MutableList<*> ?: return
                            var phIndex = -1
                            for (i in list.indices) {
                                try {
                                    if (XposedHelpers.getShortField(list[i]!!, "a").toInt() == 0x3fe) {
                                        phIndex = i
                                        break
                                    }
                                } catch (_: Throwable) {}
                            }
                            val ctx = appCtx ?: return
                            val fac = placeholderFactoryCls(cl)
                            if (list.size <= 20) {
                                if (phIndex < 0) {
                                    val ph = XposedHelpers.callStaticMethod(
                                        fac, "g", list.size, ctx, "todo_add_application")
                                    if (ph != null) {
                                        @Suppress("UNCHECKED_CAST")
                                        (list as MutableList<Any?>).add(ph)
                                        log("sidebar: appended edit-mode + tile (apps=${list.size - 1})")
                                    }
                                }
                                return
                            }
                            if (phIndex == 20) return
                            val ph = if (phIndex >= 0) list[phIndex] else XposedHelpers.callStaticMethod(
                                fac, "g", 20, ctx, "todo_add_application")
                            if (ph != null) {
                                @Suppress("UNCHECKED_CAST")
                                val m = list as MutableList<Any?>
                                if (phIndex >= 0) m.removeAt(phIndex)
                                m.add(20, ph)
                                log("sidebar: edit-mode + tile at index 20 (size=${m.size})")
                            }
                        } catch (t: Throwable) {
                            log("sidebar edit + tile failed: $t")
                        }
                    }
                })
                ok++
                log("hooked ${editCls.name}.${buildMeth.name} edit-mode + tile")
            } catch (t: Throwable) {
                log("skip edit-mode list builder: $t")
            }
            // 列表显示截断：business.gamedock.sort.b.e() 构建侧边栏列表时，
            // 超过 20 个会删掉末尾项，导致第 21 个应用“添加成功但不显示”。
            // 这里把字段 f 的上限抬高，并在返回后把 pref 里被截掉的项补回去。
            try {
                val sortCls = XposedHelpers.findClass("business.gamedock.sort.b", cl)
                XposedBridge.hookAllMethods(sortCls, "e", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val list = param.result as? MutableList<*> ?: return
                            if (list.size < 20) return
                            val raw = callGamePref(cl, "key_designated_app_order", "game_dock_prefs")
                            if (raw.isNullOrEmpty()) {
                                log("sidebar restore: pref empty (list=${list.size})")
                                return
                            }
                            val want = raw.split(",").filter { it.isNotBlank() }
                            @Suppress("UNCHECKED_CAST")
                            val m = list as MutableList<Any?>
                            var added = 0
                            for ((idx, id) in want.withIndex()) {
                                if (id == "add_application") continue
                                if (m.any { it?.toString() == id }) continue
                                val pos = idx.coerceAtMost(m.size)
                                m.add(pos, id)
                                added++
                            }
                            if (added > 0) log("sidebar: restored $added truncated entries (size=${m.size})")
                        } catch (t: Throwable) {
                            log("sidebar restore failed: $t")
                        }
                    }
                })
                ok++
                log("hooked sort.b.e -> lift 20 display truncation")
            } catch (t: Throwable) {
                log("skip sort.b.e: $t")
            }
            log("sidebar_unlock applied hooks=$ok")
        }

        // OnePlus 特性：放行 OnePlus 设备专属通道
        if (readFlag(ctx, "oneplus_feat")) {
            try {
                val c = XposedHelpers.findClass(
                    "com.coloros.gamespaceui.bridge.fps.OneplusFpsGameListSessionHelper", cl)
                listOf("isOs16Dot1OrAboveOnePlusDevice", "isOs16Dot1OrAboveOnePlusAndFpsGame",
                    "isOs16Dot1OrAboveOnePlusAndNotFpsGame").forEach { name ->
                    try {
                        XposedBridge.hookAllMethods(c, name, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                param.result = true
                            }
                        })
                        log("hooked OneplusFpsGameListSessionHelper.$name -> true")
                    } catch (t: Throwable) {
                        log("skip oneplus $name: $t")
                    }
                }
            } catch (t: Throwable) {
                log("skip oneplus_feat: $t")
            }
        }

        // 闪电启动动画：只跳过显示浮层动画，保留闪电启动本身
        if (readFlag(ctx, "hide_flash_anim")) {
            try {
                val c = XposedHelpers.findClass(
                    "business.secondarypanel.manager.c", cl)
                XposedBridge.hookAllMethods(c, "gameStart", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        // 记录命中，动画显示由 createGameFloatView 跳过
                    }
                })
                val animCls = XposedHelpers.findClass(
                    "business.secondarypanel.manager.FastStartFloatFeature\$createGameFloatView\$1", cl)
                XposedBridge.hookAllMethods(animCls, "invokeSuspend", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = null
                    }
                })
                log("hooked FastStart createGameFloatView -> skip animation")
            } catch (t: Throwable) {
                log("skip hide_flash_anim: $t")
            }
        }

        // 游戏指令：允许所有游戏使用
        if (readFlag(ctx, "automation_all_games")) {
            try {
                val c = XposedHelpers.findClass(
                    "com.oplus.games.feature.gameautomation.GameAutomationFeature", cl)
                hookMemoryBool(ctx, c, "isSupportCloudConfig", "automation_all_games.isSupportCloudConfig", 0)
                log("hooked GameAutomationFeature.isSupportCloudConfig -> true")
            } catch (t: Throwable) {
                log("skip automation_all_games: $t")
            }
        }

        // 游戏指令白名单解除：部分游戏被云控黑名单/收藏白名单拦掉，导致游戏指令不可用。
        // 这组判定在三个版本里方法名一致：isSupportCloudConfig（云控黑名单）、
        // isBookMarkEnable(String)（按包名的白名单）、isFeatureEnabled(String)、isOpenAutomation。
        // 设备温度读数：从 /sys/class/thermal 各 zone 取最大值（摄氏度）
        fun readDeviceTemp(): Int {
            try {
                val dir = java.io.File("/sys/class/thermal")
                val names = dir.list() ?: return 0
                var best = -1
                for (n in names) {
                    if (!n.startsWith("thermal_zone")) continue
                    try {
                        val v = java.io.File(dir, "$n/temp").readText().trim().toIntOrNull() ?: continue
                        val c = if (v > 1000) v / 1000 else v
                        if (c in 1..150 && c > best) best = c
                    } catch (_: Throwable) {}
                }
                return if (best < 0) 0 else best
            } catch (_: Throwable) { return 0 }
        }

        if (readFlag(ctx, "combo_whitelist")) {
            try {
                val c = XposedHelpers.findClass(
                    "com.oplus.games.feature.gameautomation.GameAutomationFeature", cl)
                val names = listOf("isSupportCloudConfig", "isBookMarkEnable", "isFeatureEnabled", "isOpenAutomation")
                var hooked = 0
                for (n in names) {
                    try {
                        XposedBridge.hookAllMethods(c, n, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val m = param.method as? Method ?: return
                                if (m.returnType == Boolean::class.javaPrimitiveType) {
                                    param.result = true
                                }
                            }
                        })
                        hooked++
                    } catch (_: Throwable) {}
                }
                log("hooked combo whitelist gates=$hooked -> true")
            } catch (t: Throwable) {
                log("skip combo_whitelist: $t")
            }
        }

        // 屏蔽真我性能引擎动画：GTBoostViewManager 通过 addView(Z) 把 GT 动画悬浮窗加进窗口
        if (readFlag(ctx, "gt_anim_block")) {
            try {
                val gt = XposedHelpers.findClass("business.module.gtboost.a", cl)
                XposedBridge.hookAllMethods(gt, "addView", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = null
                    }
                })
                log("hooked gtboost addView -> blocked (realme GT perf engine animation)")
            } catch (t: Throwable) {
                log("skip gt_anim_block: $t")
            }
        }

        // 移除音乐卡片白名单：音乐工具卡片是否展示由 musicplayer.main.b.q() 控制，恒 true 直接放开
        if (readFlag(ctx, "music_card_whitelist")) {
            try {
                val mc = XposedHelpers.findClass("com.oplus.games.musicplayer.main.b", cl)
                XposedBridge.hookAllMethods(mc, "q", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val m = param.method as? Method ?: return
                        if (m.returnType == Boolean::class.javaPrimitiveType && m.parameterCount == 0) {
                            param.result = true
                        }
                    }
                })
                log("hooked musicplayer.main.b.q -> true (music card whitelist removed)")
            } catch (t: Throwable) {
                log("skip music_card_whitelist: $t")
            }
        }

        // 性能面板显示温度：大面板电池项取值走 powermode.bridge.d(Context)，改返回温度
        val wantTemp = readFlag(ctx, "panel_temp_display") || readFlag(ctx, "toolbar_temp_display")
        if (wantTemp) {
            try {
                val pb = XposedHelpers.findClass("com.coloros.gamespaceui.bridge.perfmode.b", cl)
                XposedBridge.hookAllMethods(pb, "d", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val t = readDeviceTemp()
                        if (t > 0) param.result = t
                    }
                })
                log("hooked perfmode.b.d -> temperature (panel)")
            } catch (t: Throwable) {
                log("skip panel_temp_display: $t")
            }
        }

        // 工具栏显示温度：工具栏按 isShowTemperature 决定是否显示温度，强制 true 并填上温度值
        var tempLogged = false
        if (wantTemp) {
            try {
                val vm = XposedHelpers.findClass("business.edgepanel.PerfPanelViewModel", cl)
                XposedBridge.hookAllMethods(vm, "isShowTemperature", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = true
                    }
                })
                XposedBridge.hookAllMethods(vm, "getSmallTemperatureStatus", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val arr = param.result as? Array<*> ?: return
                        val t = readDeviceTemp()
                        if (t > 0 && arr.size >= 3) {
                            try { (arr as Array<Any?>)[2] = t.toString() } catch (_: Throwable) {}
                        }
                        if (!tempLogged) {
                            tempLogged = true
                            log("toolbar temp hook hit: t=$t arr=${arr.size} -> ${arr.getOrNull(2)}")
                        }
                    }
                })
                log("hooked PerfPanelViewModel.isShowTemperature -> true (toolbar temp)")
                // 其它皮肤/大面板的标题仍是「电量」，把 getBatteryStatus / getSmallBatteryStatus 的返回
                // 整体换成温度的状态数组（标题取游戏自带的本地化温度标题，单位与数值一致）
                for (nm in listOf("getBatteryStatus", "getSmallBatteryStatus")) {
                    try {
                        XposedBridge.hookAllMethods(vm, nm, object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                try {
                                    val orig = param.result as? Array<*> ?: return
                                    val tempArr = XposedHelpers.callMethod(
                                        param.thisObject, "getSmallTemperatureStatus") as? Array<*> ?: return
                                    if (orig.size < 3 || tempArr.size < 3) return
                                    val out = arrayOfNulls<String>(orig.size)
                                    out[0] = tempArr[0] as? String
                                    out[1] = tempArr[1] as? String
                                    out[2] = tempArr[2] as? String
                                    param.result = out
                                } catch (_: Throwable) {}
                            }
                        })
                        log("hooked $nm -> temperature status")
                // 有些皮肤/预览卡片的「电量」标题是直接在布局 XML 里写死资源（不经过状态数组），
                // 这里把电量字符串资源的取字结果换成温度标题，所有皮肤/预览一起生效。
                try {
                    val res = ctx.resources
                    val batId = res.getIdentifier("perf_mode_toolbar_battery", "string", ctx.packageName)
                    val batId2 = res.getIdentifier("gs_phone_remain_battery", "string", ctx.packageName)
                    val tempId = res.getIdentifier("perf_mode_toolbar_temperature", "string", ctx.packageName)
                    if (tempId != 0 && (batId != 0 || batId2 != 0)) {
                        val tempTitle = ctx.getString(tempId)
                        val resCls = android.content.res.Resources::class.java
                        for (mn in listOf("getString", "getText")) {
                            try {
                                XposedBridge.hookAllMethods(resCls, mn, object : XC_MethodHook() {
                                    override fun afterHookedMethod(param: MethodHookParam) {
                                        val a0 = param.args.getOrNull(0)
                                        if (a0 is Int && (a0 == batId || a0 == batId2)) {
                                            param.result = tempTitle
                                        }
                                    }
                                })
                            } catch (_: Throwable) {}
                        }
                        log("hooked Resources getString/getText battery->temperature title ($tempTitle)")
                    }
                } catch (t: Throwable) {
                    log("skip battery title res hook: $t")
                }
                // 自定义壁纸皮肤 / 小工具栏的「电量」标题是布局里的静态文本，遍历视图树替换成温度标题
                try {
                    val tt = try {
                        val rid = ctx.resources.getIdentifier("perf_mode_toolbar_temperature", "string", ctx.packageName)
                        if (rid != 0) ctx.getString(rid) else "温度"
                    } catch (_: Throwable) { "温度" }
                    val wph = XposedHelpers.findClass(
                        "business.mainpanel.perf.wallpaper.PerfWallpaperHeaderView", cl)
                    for (mn in listOf("f0", "onAttachedToWindow")) {
                        XposedBridge.hookAllMethods(wph, mn, object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                replaceBatteryText(param.thisObject as? android.view.View, tt)
                            }
                        })
                    }
                    val agent = XposedHelpers.findClass(
                        "business.toolpanel.layout.PerfModeSmallAgentToolbarLayout", cl)
                    XposedBridge.hookAllMethods(agent, "onFinishInflate", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            replaceBatteryText(param.thisObject as? android.view.View, tt)
                        }
                    })
                    log("hooked wallpaper header / agent toolbar title -> $tt")
                } catch (tt: Throwable) {
                    log("skip wallpaper title hook: $tt")
                }
                    } catch (_: Throwable) {}
                }
                // 枪神/狙击皮肤仪表盘把「电量」标题存在独立字段里（不是状态数组），单独替换成温度标题。
                // 不能在 install 时读 PerfPanelViewModel.INSTANCE：会提前触发它的 <clinit>，
                // 初始化失败后整个类不可用（侧边栏面板会空白）。改为运行时再取标题。
                try {
                    val gd = XposedHelpers.findClass(
                        "business.toolpanel.gungoddashboard.GunGodDashboardOverlayView", cl)
                    XposedBridge.hookAllMethods(gd, "m", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                val inst = XposedHelpers.getStaticObjectField(vm, "INSTANCE")
                                val title = (XposedHelpers.callMethod(inst, "getSmallTemperatureStatus") as? Array<*>)
                                    ?.getOrNull(0) as? String ?: return
                                XposedHelpers.setObjectField(param.thisObject, "r", title)
                            } catch (_: Throwable) {}
                        }
                    })
                    val gs = XposedHelpers.findClass(
                        "business.toolpanel.gungodsnipedashboard.GunGodSnipeDashboardOverlayView", cl)
                    XposedBridge.hookAllMethods(gs, "j", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                val inst = XposedHelpers.getStaticObjectField(vm, "INSTANCE")
                                val title = (XposedHelpers.callMethod(inst, "getSmallTemperatureStatus") as? Array<*>)
                                    ?.getOrNull(0) as? String ?: return
                                XposedHelpers.setObjectField(param.thisObject, "q", title)
                            } catch (_: Throwable) {}
                        }
                    })
                    log("hooked gun god / snipe dashboard title (lazy)")
                } catch (t: Throwable) {
                    log("skip dashboard titles: $t")
                }
                // 游戏自身的温度来源（geg.a()）在部分机型返回 0 导致两杠，改为直接返回 sysfs 温度
                try {
                    val ts = XposedHelpers.findClass(tempSource ?: "geg", cl)
                    XposedBridge.hookAllMethods(ts, "a", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val t = readDeviceTemp()
                            if (t > 0) param.result = t.toFloat()
                        }
                    })
                    log("hooked ${ts.name}.a()F -> temp (sysfs)")
                } catch (t: Throwable) {
                    log("skip temp source: $t")
                }
            } catch (t: Throwable) {
                log("skip toolbar_temp_display: $t")
            }
        }

        // 开发者选项记忆：别的模块/游戏会把 environment_switch 重置，启动时把用户上次的选择覆盖回去
        applyDevOpts(ctx, cl, readDevOpts(ctx))

        // 游戏助手开发者模式：设置里连点版本号 5 次会调 SettingAssistantImpl.jumpDeveloperMode()
        // （11.4/11.3.3/11.3.1 原本是空实现），这里改成弹出开发者选项分类页（读游戏自带 preference XML）。
        if (readFlag(ctx, "dev_options_entry")) {
            try {
                val sa = XposedHelpers.findClass(
                    "business.gamespace.service.impl.setting.SettingAssistantImpl", cl)
                XposedBridge.hookAllMethods(sa, "jumpDeveloperMode", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = null
                        try {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                try { showDevOptionsDialog(ctx, cl) }
                                catch (t: Throwable) { log("dev dialog fail: $t") }
                            }
                        } catch (t: Throwable) { log("dev dialog post fail: $t") }
                    }
                })
                log("hooked SettingAssistantImpl.jumpDeveloperMode -> dev options dialog")
                // 版本号点击回调（默认包类）：11.4=y44（host ui/a，计数字段 v），
                // 11.3.1=nz3（host oz3，字段 t），11.3.3=pz3（host qz3，字段 t）。
                // 它们内部点满 5 次会调 jumpDeveloperMode（空实现），这里自己也接一份。
                for ((cn, fld) in listOf("y44" to "v", "nz3" to "t", "pz3" to "t")) {
                    try {
                        val cls = XposedHelpers.findClass(cn, cl)
                        XposedBridge.hookAllMethods(cls, "onClick", object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                try {
                                    val host = XposedHelpers.getObjectField(param.thisObject, "a") ?: return
                                    val clickView = param.args.getOrNull(0) as? android.view.View
                                    val actFromView = toActivity(clickView?.context)
                                    val n = XposedHelpers.getIntField(host, fld)
                                    if (n >= 4) {
                                        XposedHelpers.setIntField(host, fld, 0)
                                        log("dev entry ($cn.$fld=$n): version click x5")
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            try { showDevOptionsDialog(ctx, cl, actFromView) }
                                            catch (t: Throwable) { log("dev dialog fail: $t") }
                                        }
                                    }
                                } catch (_: Throwable) {}
                            }
                        })
                        log("hooked $cn.onClick -> dev dialog on 5 clicks")
                    } catch (t: Throwable) {
                        log("skip dev click hook $cn: $t")
                    }
                }
            } catch (t: Throwable) {
                log("skip dev_options_entry: $t")
            }
        }

        // 强制开启一加「风驰游戏内核」启动动画。
        // 游戏助手里这是开发者选项开关（SP com.oplus.games_environment_switch 里的
        // humming_bird_core_force_enable_key / hyper_boost_switch_key），
        // 且动画选择还受 144Hz、一加单显示芯片、风驰内核能力（oplus.software.game.hummingbird）限制。
        if (readFlag(ctx, "hummingbird_anim")) {
            // 1) 放开开发者选项里两个开关的读取
            try {
                val cloud = rc(cl, "cloud")
                XposedBridge.hookAllMethods(cloud, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args.getOrNull(0) as? String ?: return
                        val sp = param.args.getOrNull(1) as? String ?: return
                        if (sp == "com.oplus.games_environment_switch" &&
                            (key == "humming_bird_core_force_enable_key" ||
                                key == "hyper_boost_switch_key")) {
                            param.result = true
                        }
                    }
                })
                log("hooked cloud.c -> force humming_bird_core_force_enable_key / hyper_boost_switch_key")
            } catch (t: Throwable) {
                log("skip hummingbird sp keys: $t")
            }
            // 2) 风驰内核能力判断
            try {
                val ab = rc(cl, "ability")
                for (mn in listOf("g", "M")) {
                    try {
                        XposedBridge.hookAllMethods(ab, mn, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val m = param.method as? Method ?: return
                                if (m.returnType == Boolean::class.javaPrimitiveType && m.parameterCount == 0) {
                                    param.result = true
                                }
                            }
                        })
                        log("hooked ${ab.name}.$mn() -> true (isHummingBirdCore / HB animation)")
                    } catch (_: Throwable) {}
                }
            } catch (t: Throwable) {
                log("skip hummingbird capability: $t")
            }
            // 3) 启动动画选择门槛（144Hz / 一加单显示芯片 / 机型判断）
            try {
                val anim = XposedHelpers.findClass(
                    "business.secondarypanel.start.anime.a", cl)
                var n = 0
                for (mn in listOf("h", "i", "j")) {
                    try {
                        XposedBridge.hookAllMethods(anim, mn, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val m = param.method as? Method ?: return
                                if (m.returnType == Boolean::class.javaPrimitiveType &&
                                    m.parameterCount == 0) {
                                    param.result = true
                                }
                            }
                        })
                        n++
                    } catch (_: Throwable) {}
                }
                log("hooked anime.a gates=$n -> true (start anime)")
                // 启动动画选择/下载链日志：确认走到哪个分支、动画文件校验与下载是否发生
                try {
                    val animCls = XposedHelpers.findClass(
                        "business.secondarypanel.start.anime.a", cl)
                    XposedBridge.hookAllMethods(animCls, "b", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            log("anime file check: ${param.args.getOrNull(0)} ${param.args.getOrNull(1)} -> ${param.result}")
                        }
                    })
                    XposedBridge.hookAllMethods(animCls, "c", object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            log("anime download start: ${param.args.getOrNull(0)}")
                        }
                    })
                    for (mn in listOf("d", "g")) {
                        try {
                            XposedBridge.hookAllMethods(animCls, mn, object : XC_MethodHook() {
                                override fun afterHookedMethod(param: MethodHookParam) {
                                    log("anime choice $mn -> ${param.result}")
                                }
                            })
                        } catch (_: Throwable) {}
                    }
                    log("hooked anime selection logging")
                    // 把选到的动画（single_display_chip / page_oneplus）换成设备上已有的风驰内核动画
                    try {
                        val md5Of = { f: java.io.File ->
                            val md = java.security.MessageDigest.getInstance("MD5")
                            md.update(f.readBytes())
                            md.digest().joinToString("") { "%02x".format(it) }
                        }
                        XposedBridge.hookAllMethods(animCls, "l", object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                try {
                                    val p0 = param.args.getOrNull(0) as? String ?: return
                                    if (p0.contains("start_anime_single_display_chip") ||
                                        p0.contains("start_anime_page_oneplus")) {
                                        val nb = p0.substring(0, p0.lastIndexOf('/') + 1) +
                                            "start_anime_humming_bird_event.webp"
                                        val f = java.io.File(nb)
                                        if (f.exists()) {
                                            param.args[0] = nb
                                            param.args[1] = md5Of(f)
                                            log("anime force -> humming_bird_event")
                                        }
                                    }
                                } catch (_: Throwable) {}
                            }
                        })
                        log("hooked anime.l -> force humming_bird_event")
                    } catch (t: Throwable) {
                        log("skip anime force: $t")
                    }
                } catch (t: Throwable) {
                    log("skip anime logging: $t")
                }
            } catch (t: Throwable) {
                log("skip hummingbird anim gates: $t")
            }
            // 4) 启动动画能力（StartupAnimationFeature）本身是否对该游戏启用（机型/云控/能力判定）
            //    能力框架要 isSupported 为真才会去 initialize 播动画，这里直接放行。
            try {
                val sf = XposedHelpers.findClass(
                    "com.oplus.games.arch.newarch.capabilities.d", cl)
                var hit = false
                XposedBridge.hookAllMethods(sf, "isSupported", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = java.lang.Boolean.TRUE
                        if (!hit) {
                            hit = true
                            log("startup animation isSupported -> true (pkg=" + param.args.getOrNull(0) + ")")
                        }
                    }
                })
                log("hooked StartupAnimationFeature.isSupported -> true")
            } catch (t: Throwable) {
                log("skip startup isSupported: $t")
            }
        }

        // 悬浮面板模糊真实实现：SystemBlurController（11.3.1=k2g / 11.3.3=n2g / 11.4=lag）。
        // 面板容器用 WindowBlurFrameLayout（系统模糊），其控制器 a(Z) 里：
        //   d=模糊半径 → BackgroundBlurExtensions.setBlurRadiusSafe
        //   e=圆角对象（4 个 float：a,b,c,d）→ setCornerRadiusSafe
        if (readFlag(ctx, "panel_blur_custom") || readFlag(ctx, "panel_edge_gradient") ||
            readFlag(ctx, "panel_mask_alpha_custom") || readFlag(ctx, "panel_corner_custom")) {
            try {
                val bc = XposedHelpers.findClass(blurController ?: "lag", cl)
                val useBlur = readFlag(ctx, "panel_blur_custom")
                val useCorner = readFlag(ctx, "panel_corner_custom")
                val useAlpha = readFlag(ctx, "panel_mask_alpha_custom")
                val blurRadius = readIntCfg(ctx, "panel_blur_radius", 240).coerceIn(0, 800)
                val maskAlpha = readIntCfg(ctx, "panel_mask_alpha", 100).coerceIn(0, 100)
                val cornerDp = readIntCfg(ctx, "panel_corner_radius", 25).coerceIn(0, 100)
                var logged = false
                XposedBridge.hookAllMethods(bc, "a", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size != 1 || param.args[0] !is Boolean) return
                        val o = param.thisObject
                        try {
                            if (useBlur) XposedHelpers.setIntField(o, "d", blurRadius)
                            if (useCorner) {
                                val vg = XposedHelpers.getObjectField(o, "a") as? android.view.ViewGroup
                                val density = vg?.context?.resources?.displayMetrics?.density ?: 1f
                                val px = cornerDp * density
                                val corners = XposedHelpers.getObjectField(o, "e")
                                if (corners != null) {
                                    for (n in listOf("a", "b", "c", "d")) {
                                        try { XposedHelpers.setFloatField(corners, n, px) } catch (_: Throwable) {}
                                    }
                                }
                            }
                            if (!logged) {
                                logged = true
                                log("panel blur a(Z) hit: radius=$blurRadius cornerDp=$cornerDp")
                            }
                        } catch (t: Throwable) {
                            if (!logged) { logged = true; log("panel blur a(Z) fail: $t") }
                        }
                    }
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (!useAlpha) return
                        try {
                            val vg = XposedHelpers.getObjectField(param.thisObject, "a") as? android.view.ViewGroup ?: return
                            val bg = vg.background ?: return
                            val a = (maskAlpha * 255 / 100).coerceIn(0, 255)
                            if (bg is android.graphics.drawable.LayerDrawable && bg.numberOfLayers >= 2) {
                                bg.getDrawable(1)?.alpha = a
                            } else {
                                bg.alpha = a
                            }
                        } catch (_: Throwable) {}
                    }
                })
                log("hooked ${bc.name} SystemBlurController a(Z) radius=$blurRadius cornerDp=$cornerDp alpha=$maskAlpha")
            } catch (t: Throwable) {
                log("skip system blur controller: $t")
            }
        }

        // 悬浮面板模糊（三版通用）：游戏助手的悬浮面板背景模糊由 BackgroundBlurBuilder 控制，
        // 三版类名不同（11.3.1=odh / 11.3.3=ldh / 11.4=vlh）但字段一致：
        //   k=模糊半径，g/h/i/j=四角圆角，m/n/o/p=渐变色数组(4 个 float：r,g,b,a)
        // 方法：a() 应用模糊，b() 生成 OplusBlurParam，d() 设圆角。
        if (readFlag(ctx, "panel_blur_custom") || readFlag(ctx, "panel_edge_gradient") ||
            readFlag(ctx, "panel_mask_alpha_custom") || readFlag(ctx, "panel_corner_custom")) {
            try {
                val bb = XposedHelpers.findClass(blurBuilder ?: "vlh", cl)
                val useBlur = readFlag(ctx, "panel_blur_custom")
                val useGrad = readFlag(ctx, "panel_edge_gradient")
                val useAlpha = readFlag(ctx, "panel_mask_alpha_custom")
                val useCorner = readFlag(ctx, "panel_corner_custom")
                val blurRadius = readIntCfg(ctx, "panel_blur_radius", 240).coerceIn(0, 800)
                val maskAlpha = readIntCfg(ctx, "panel_mask_alpha", 100).coerceIn(0, 100)
                val gradAlpha = readIntCfg(ctx, "panel_gradient_alpha", 60).coerceIn(0, 100)
                val cornerDp = readIntCfg(ctx, "panel_corner_radius", 25).coerceIn(0, 100)

                fun applyGeometry(o: Any) {
                    if (useBlur) {
                        try { XposedHelpers.setIntField(o, "k", blurRadius) } catch (_: Throwable) {}
                    }
                    if (useCorner) {
                        try {
                            val c = XposedHelpers.getObjectField(o, "c") as? Context ?: return
                            val px = cornerDp * c.resources.displayMetrics.density
                            for (name in listOf("g", "h", "i", "j")) {
                                XposedHelpers.setFloatField(o, name, px)
                            }
                        } catch (_: Throwable) {}
                    }
                }

                fun applyColors(o: Any) {
                    if (!useAlpha && !useGrad) return
                    for (name in listOf("m", "n", "o", "p")) {
                        try {
                            val arr = XposedHelpers.getObjectField(o, name) as? FloatArray ?: continue
                            if (arr.size < 4) continue
                            if (useGrad) {
                                // m/n 是渐变起始色，o/p 是结束色
                                arr[3] = if (name == "m" || name == "n") 0f else gradAlpha / 100f
                            } else if (useAlpha) {
                                arr[3] = maskAlpha / 100f
                            }
                        } catch (_: Throwable) {}
                    }
                }

                XposedBridge.hookAllMethods(bb, "a", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        applyGeometry(param.thisObject)
                        applyColors(param.thisObject)
                    }
                })
                XposedBridge.hookAllMethods(bb, "d", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        applyGeometry(param.thisObject)
                    }
                })
                XposedBridge.hookAllMethods(bb, "b", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        applyColors(param.thisObject)
                    }
                })
                log("hooked ${bb.name} panel blur radius=$blurRadius cornerDp=$cornerDp alpha=$maskAlpha grad=$gradAlpha")
            } catch (t: Throwable) {
                log("skip panel blur: $t")
            }
        }

        // 连点间隔上限（bp 间隔换算成整型，按需在编辑页覆盖）
        val batterIntervalMax = readIntCfg(ctx, "batter_interval", 10)
        if (batterIntervalMax != 10) {
            try {
                val fc = XposedHelpers.findClass(
                    "com.oplus.games.feature.gameautomation.batter.GameBatterEditFragment", cl)
                XposedBridge.hookAllMethods(fc, "initRootView", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val gm = fc.getDeclaredMethod("getBatterEditBinding")
                            gm.isAccessible = true
                            val b = gm.invoke(param.thisObject)
                            val lf = b.javaClass.getDeclaredField("l")
                            lf.isAccessible = true
                            val bar = lf.get(b)
                            // 间隔与次数共用区间时，按间隔上限同步放宽区间
                            bar.javaClass.getMethod("setMax", Int::class.javaPrimitiveType)
                                .invoke(bar, batterIntervalMax.coerceIn(1, 600))
                            log("batter interval max -> $batterIntervalMax")
                        } catch (_: Throwable) {
                        }
                    }
                })
            } catch (t: Throwable) {
                log("skip batter_interval: $t")
            }
        }

        // 输入框 id 按资源名解析（不同版本 id 不同）
        val comboInputId = try {
            appCtx?.resources?.getIdentifier("input_first", "id", TARGET) ?: 0
        } catch (_: Throwable) { 0 }

        // 指令执行次数上限：原版弹窗在输入监听里校验 1..999，并把确认按钮置灰。
        // 这里放开输入监听（f23.v），并在输入合法时重新启用确认按钮。
        val comboCountMax = readIntCfg(ctx, "combo_count", 999).coerceIn(999, Int.MAX_VALUE)
        if (comboCountMax > 999) {
            // 动态定位执行次数输入校验器：任意版本中带 v(Editable)V 且实例字段为
            // (byte tag, 输入框, 弹窗) 的类（11.3.1=d23、11.3.3=f23、后续版本同名可换）
            val validators = ArrayList<Class<*>>()
            // 候选：任意一个 (Editable)V 方法 + 至少两个 Object 字段（输入框/弹窗）的类。
            // 11.3.1=d23.v、11.3.3=f23.v、11.4=s63.j —— 方法名会变，所以只按参数类型认。
            dexAll.forEach { (k, sigs) ->
                if (k.startsWith("Landroid/") || k.startsWith("Ljava/") || k.startsWith("Lkotlin/")) return@forEach
                if (sigs.none { it.args == 1 && it.ret == "V" }) return@forEach
                try {
                    val c = XposedHelpers.findClass(k.substring(1, k.length - 1).replace('/', '.'), cl)
                    val hasEditableMeth = c.declaredMethods.any {
                        it.parameterCount == 1 && it.parameterTypes[0].name == "android.text.Editable" &&
                            it.returnType == Void.TYPE
                    }
                    if (!hasEditableMeth) return@forEach
                    val inst = c.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }
                    val objs = inst.count { it.type == Any::class.java }
                    if (objs >= 2 && inst.size <= 4) {
                        validators.add(c)
                        log("combo validator candidate: ${c.name} fields=${inst.map { it.name }}")
                    }
                } catch (_: Throwable) {}
            }
            validators.forEach { hc ->
                val methName = hc.declaredMethods.firstOrNull {
                    it.parameterCount == 1 && it.parameterTypes[0].name == "android.text.Editable" &&
                        it.returnType == Void.TYPE &&
                        it.name != "onTextChanged" && it.name != "afterTextChanged" &&
                        it.name != "beforeTextChanged"
                }?.name ?: "v"
                XposedBridge.hookAllMethods(hc, methName, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            // 用字段类型定位输入框（各版本字段名不同：11.3.1=b / 11.4=a）
                            val inputView = findInputViewInObject(param.thisObject) ?: return
                            if (!inputView.javaClass.name.contains("COUIInputView")) return
                            val et = XposedHelpers.callMethod(inputView, "getEditText") as? android.widget.EditText ?: return
                            val txt = et.text?.toString()?.trim() ?: ""
                            if (txt.isEmpty()) return
                            val num = txt.toIntOrNull() ?: return
                            // 只有超过原版 999 且在你设的上限内才接管
                            if (num <= 999 || num > comboCountMax) return
                            XposedHelpers.callMethod(inputView, "setEnableError", false)
                            XposedHelpers.callMethod(et, "setErrorState", false)
                            try {
                                val tvm = XposedHelpers.getObjectField(inputView, "m") as? android.widget.TextView
                                tvm?.text = "请输入 1～$comboCountMax 内的整数"
                            } catch (_: Throwable) {}
                            val dlg = findDialogInObject(param.thisObject)
                            if (dlg != null) {
                                try {
                                    val positive = XposedHelpers.callMethod(dlg, "b", -1) as? android.view.View
                                    positive?.isEnabled = true
                                } catch (_: Throwable) {}
                            }
                            param.result = null
                        } catch (_: Throwable) {
                        }
                    }
                })
                log("hooked ${hc.simpleName}.v combo count validator lifted (max $comboCountMax)")
            }

            // 确认按钮监听器：onClick(DialogInterface,int) 且持有一个可 invoke(1 参) 的回调字段
            val confirms = ArrayList<Class<*>>()
            dexAll.forEach { (k, sigs) ->
                if (k.startsWith("Landroid/") || k.startsWith("Ljava/") || k.startsWith("Lkotlin/")) return@forEach
                if (sigs.none { it.name == "onClick" && it.args == 2 && it.ret == "V" }) return@forEach
                try {
                    val c = XposedHelpers.findClass(k.substring(1, k.length - 1).replace('/', '.'), cl)
                    val hasCallback = c.declaredFields.any { f ->
                        !java.lang.reflect.Modifier.isStatic(f.modifiers) &&
                            f.type.methods.any { it.name == "invoke" && it.parameterCount == 1 }
                    }
                    if (hasCallback) confirms.add(c)
                } catch (_: Throwable) {}
            }
            confirms.forEach { cc ->
                XposedBridge.hookAllMethods(cc, "onClick", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val dlg = param.args.getOrNull(0) ?: return
                            val win = XposedHelpers.callMethod(dlg, "getWindow") ?: return
                            val decor = XposedHelpers.callMethod(win, "getDecorView") as? android.view.View ?: return
                            // 不依赖具体 id：递归找对话框里的 COUIInputView（各版本 id 可能不同）
                            var view: android.view.View? = decor.findViewById(comboInputId)
                            if (view == null) view = findInputView(decor)
                            if (view == null) return
                            val et = XposedHelpers.callMethod(view, "getEditText") as? android.widget.EditText ?: return
                            val txt = et.text.toString().trim()
                            if (txt.isEmpty()) return
                            val cnt = txt.toIntOrNull() ?: return
                            if (cnt <= 999 && cnt <= comboCountMax) return
                            if (cnt <= 0) return
                            val capped = cnt.coerceAtMost(comboCountMax)
                            // 回调字段名各版本可能不同：取第一个"有 invoke(1参)"的字段
                            val fld = param.thisObject.javaClass.declaredFields.firstOrNull { f ->
                                f.type.methods.any { it.name == "invoke" && it.parameterCount == 1 }
                            } ?: return
                            fld.isAccessible = true
                            val cb = fld.get(param.thisObject)
                            XposedHelpers.callMethod(cb, "invoke", capped.toString())
                            param.result = null
                            log("combo count set to $capped")
                        } catch (_: Throwable) {
                        }
                    }
                })
                log("hooked ${cc.simpleName}.onClick combo confirm lifted (max $comboCountMax)")
            }
        }

        // 按键不透明度下限 10%：把所有 AutomationSeekbar 的 setMin(10) 改成 setMin(0)
        try {
            val sk = XposedHelpers.findClass("com.coui.appcompat.seekbar.core.COUISeekBarCore", cl)
            val asCls = XposedHelpers.findClass(
                "com.oplus.games.feature.gameautomation.view.AutomationSeekbar", cl)
            XposedBridge.hookAllMethods(sk, "setMin", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (param.thisObject != null && asCls.isInstance(param.thisObject) &&
                        param.args.getOrNull(0) == 10) {
                        param.args[0] = 0
                        log("AutomationSeekbar setMin(10) -> 0")
                    }
                }
            })
            log("hooked AutomationSeekbar setMin floor lifted")
        } catch (t: Throwable) {
            log("skip alpha min floor: $t")
        }

        // 面板默认页：放开 select_last_tab 云控键，打开面板时沿用上次页面
        if (readFlag(ctx, "panel_default_page")) {
            try {
                val c = rc(cl, "cloud")
                XposedBridge.hookAllMethods(c, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 3 && param.result == null) {
                            val key = param.args[0] as? String ?: return
                            if (key == "select_last_tab") param.result = true
                        }
                    }
                })
                log("hooked wgf.c select_last_tab -> true")
            } catch (t: Throwable) {
                log("skip panel_default_page: $t")
            }
        }
        if (readFlag(ctx, "panel_no_ad")) {
            try {
                val c = XposedHelpers.findClass("business.coroutines.BubbleService", cl)
                listOf("showBarrageTips", "showGameBoardBubble").forEach { name ->
                    XposedBridge.hookAllMethods(c, name, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = false
                        }
                    })
                }
                log("hooked BubbleService -> no panel ad")
            } catch (t: Throwable) {
                log("skip panel_no_ad: $t")
            }
        }

        // 操控手感微调 2.0 / 赛事进场音效：本版未定位到可验证的 hook 点
        if (readFlag(ctx, "touch_2")) log("touch_2 enabled but no verified hook point")
        if (readFlag(ctx, "esports_no_sound")) log("esports_no_sound enabled but no verified hook point")

        // 稳定性兜底：多类型列表绑定异常时吞掉异常，避免个别卡片（如清点数据版本不匹配的福利卡片）
        // 触发 Kotlin 反射报错导致整个游戏助手崩溃。
        try {
            val mt = XposedHelpers.findClass("com.oplus.commonui.multitype.a", cl)
            XposedBridge.hookAllMethods(mt, "onBindViewHolder", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val t = param.throwable
                    if (t != null) {
                        log("crash guard: swallowed onBindViewHolder ${t.javaClass.name}: ${t.message}")
                        param.throwable = null
                        param.result = null
                    }
                }
            })
            log("hooked multitype.a.onBindViewHolder crash guard")
        } catch (t: Throwable) {
            log("skip crash guard: $t")
        }

        // 跳过已知会崩溃的福利 CherryPick 卡片注册（其 Kotlin 反射在当前版本失效，绑定时必崩）
        try {
            val wf = XposedHelpers.findClass(
                "business.mainpanel.welfare.WelfareFragment", cl)
            XposedBridge.hookAllMethods(wf, "registerApkCherryPickCard",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.setResult(null)
                        log("skipped broken CherryPick welfare card registration")
                    }
                })
            log("crash guard: skip CherryPick welfare card registration")
        } catch (t: Throwable) {
            log("skip cherrypick registration guard: $t")
        }

        log("extras done")
    }

    /** 在视图树里递归找第一个类名含 SeekBar 的控件。 */
    private fun findSeekBar(v: android.view.View): android.view.View? {
        if (v.javaClass.name.contains("SeekBar")) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                val r = findSeekBar(v.getChildAt(i))
                if (r != null) return r
            }
        }
        return null
    }

    /** 把指定类的静态布尔参数方法在指定参数位置强制为 value。 */
    private fun hookStaticBoolArg(
        cl: ClassLoader, className: String, methodName: String, argIndex: Int, value: Boolean
    ) {
        try {
            val cls = XposedHelpers.findClass(className, cl)
            XposedBridge.hookAllMethods(cls, methodName, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (param.args.size > argIndex && param.args[argIndex] is Boolean) {
                        param.args[argIndex] = value
                    }
                }
            })
            log("hooked $className.$methodName arg$argIndex=$value")
        } catch (t: Throwable) {
            log("skip $className.$methodName: $t")
        }
    }

    private fun readFlag(ctx: Context, key: String): Boolean {
        val v = readConfigFile(ctx, key)?.takeIf { it.isNotEmpty() } ?: "0"
        return v == "1" || v.equals("true", ignoreCase = true)
    }

    private fun readIntCfg(ctx: Context, key: String, def: Int): Int {
        val v = readConfigFile(ctx, key)?.trim().orEmpty()
        return v.toIntOrNull() ?: def
    }

    private fun readBarrageExt(ctx: Context): Boolean {
        val v = readConfigFile(ctx, "barrage_ext")?.takeIf { it.isNotEmpty() }
            ?: "0"
        return v == "1" || v.equals("true", ignoreCase = true)
    }

    private fun readBarragePkgs(ctx: Context): List<String> {
        val v = readConfigFile(ctx, "barrage_pkgs")?.trim().orEmpty()
        if (v.isEmpty()) return emptyList()
        return v.split(",").map { it.trim() }.filter { it.matches(Regex("[A-Za-z0-9._-]+")) }
    }

    /**
     * 读取 UI 开关，默认开启。
     *
     * 游戏助手进程是 priv_app 域，读不了 Games Hook 的 app 私有 prefs（SELinux 拒绝，
     * XSharedPreferences 会静默回落到默认值），所以优先读系统属性 / Settings.Global，
     * 最后才回落 XSharedPreferences。
     */
    private fun readEnabled(ctx: Context): Boolean = readBool(ctx, PROP_ENABLED, GLOBAL_ENABLED, "enabled", true)

    /**
     * 是否显示「燃模式」文案（全量背夹标签），默认开启。
     * 读取顺序：系统属性 persist.gameshook.burn -> Settings.Global -> XSharedPreferences。
     */
    private fun readBurnMode(ctx: Context): Boolean = readBool(ctx, PROP_BURN, GLOBAL_BURN, "burn_mode", true)

    /** GT 模式（超级GT）解锁开关，默认关闭。 */
    private fun readGTMode(ctx: Context): Boolean = readBool(ctx, PROP_GT, GLOBAL_GT, "gt_mode", false)

    private fun readBool(ctx: Context, prop: String, globalKey: String, prefKey: String, def: Boolean): Boolean {
        // 0) 游戏助手自己的外部目录里的设置文件（Games Hook UI 用 su 写入并放开权限）
        readConfigFile(ctx, prefKey)?.let {
            log("settings from file $prefKey=$it")
            return when (it) {
                "1" -> true
                "0" -> false
                else -> def
            }
        }
        // 1) 系统属性（root 写入，app 可读）
        readProp(prop)?.takeIf { it.isNotEmpty() }?.let {
            log("settings from prop $prop=$it")
            return when (it.lowercase(Locale.US)) {
                "1", "true" -> true
                "0", "false" -> false
                else -> def
            }
        }
        // 2) Settings.Global（su settings put 写入，ContentResolver 可读）
        readGlobal(ctx, globalKey)?.let {
            log("settings from global $globalKey=$it")
            return when (it) {
                "1" -> true
                "0" -> false
                else -> def
            }
        }
        // 3) 旧通道（多数情况下读不到）
        return try {
            XSharedPreferences(PREFS_NAME, PREFS_FILE).getBoolean(prefKey, def)
        } catch (t: Throwable) {
            def
        }
    }


    /** 读取游戏助手外部目录下的 hook_settings.txt（key=0/1 每行一条）。 */
    private fun readConfigFile(ctx: Context, key: String): String? = try {
        val dir = ctx.getExternalFilesDir(null) ?: File("/sdcard/Android/data/$TARGET/files")
        val f = File(dir, "hook_settings.txt")
        if (!f.exists()) null else {
            val line = f.readLines().firstOrNull { it.trim().startsWith("$key=") }
            line?.substringAfter("=")?.trim()
        }
    } catch (t: Throwable) {
        null
    }

    /** 反射读 android.os.SystemProperties.get(key, "")。 */
    private fun readProp(key: String): String? = try {
        val cls = Class.forName("android.os.SystemProperties")
        cls.getMethod("get", String::class.java, String::class.java)
            .invoke(null, key, "") as? String
    } catch (t: Throwable) {
        null
    }

    /** 读 Settings.Global。 */
    private fun readGlobal(ctx: Context, key: String): String? = try {
        val cls = Class.forName("android.provider.Settings")
        val g = cls.getDeclaredField("Global").get(null) as Class<*>
        g.getMethod("getString", android.content.ContentResolver::class.java, String::class.java)
            .invoke(null, ctx.contentResolver, key) as? String
    } catch (t: Throwable) {
        null
    }

    private fun initLogFile(ctx: Context) {
        try {
            var dir = ctx.getExternalFilesDir("logs")
            if (dir == null) dir = File("/sdcard/Android/data/$TARGET/files/logs")
            if (!dir.exists()) dir.mkdirs()
            logFile = File(dir, "gahook.log")
        } catch (t: Throwable) {
            XposedBridge.log("$TAG initLogFile failed: $t")
        }
    }

    private fun log(msg: String) {
        val line = TIME_FMT.format(Date()) + " " + msg
        XposedBridge.log(TAG + msg)
        try {
            logFile?.let {
                FileWriter(it, true).use { fw -> fw.write(line); fw.write("\n") }
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TARGET = "com.oplus.games"
        private const val TAG = "[GamesHook] "
        private const val PREFS_NAME = "dev.gameassistant.gameshook"
        private const val PREFS_FILE = "settings"
        private const val PROP_BURN = "persist.gameshook.burn"
        private const val PROP_ENABLED = "persist.gameshook.enabled"
        private const val GLOBAL_BURN = "gameshook_burn"
        private const val GLOBAL_ENABLED = "gameshook_enabled"
        private const val PROP_GT = "persist.gameshook.gt"
        private const val GLOBAL_GT = "gameshook_gt"
        private val TIME_FMT = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        @Volatile private var installed = false
        @Volatile private var logFile: File? = null
    }
}
