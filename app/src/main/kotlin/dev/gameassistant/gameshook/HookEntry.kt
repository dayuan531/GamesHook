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

    private fun install(cl: ClassLoader, ctx: Context) {
        try {
            val pi: PackageInfo = ctx.packageManager.getPackageInfo(TARGET, 0)
            log("install start, version=${pi.versionName} code=${pi.longVersionCode}")
        } catch (t: Throwable) {
            log("version read failed: $t")
        }
        if (!readEnabled(ctx)) {
            log("disabled in Games Hook UI")
            return
        }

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
        log("mode label = " + (if (burn) "burn(燃模式)" else "x(X模式)") + " (w1c.q -> $burn)")

        // 4.6) GT 模式（isSuperGT，J() 分支）
        // GT 模式不是独立 mode，而是 mode=2（性能档）在 J() 为 true 时显示为「GT 模式」，
        // 同时 F()（GT 开关关闭判定）需要为 false。这里按 UI 开关决定是否解锁。
        val gt = readGTMode(ctx)
        val perfLabel = readPerfLabel(ctx)   // esports / perf / gt
        if (gt || perfLabel == "gt") {
            hookGTMode(cl)
            log("GT mode unlocked (J() -> true, F() -> false, n06.a() -> true)")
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
            val cls = XposedHelpers.findClass("w1c", cl)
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
            val ids = setOf(2131892575, 2131892576)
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
        forceBoolean(cl, "n06", "a")
        try {
            val cls = XposedHelpers.findClass(
                "com.coloros.gamespaceui.module.performancemode.PerfModeFeature", cl)
            XposedHelpers.findAndHookMethod(cls, "J", object : XC_MethodHook() {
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
            log("hooked PerfModeFeature.J() -> true, F() -> false")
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
            XposedHelpers.findClass("w1c", cl)
        } catch (t: Throwable) {
            log("skip unlock w1c: $t")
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
                    log("hooked w1c.$name -> true for ${keys.size} keys")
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
            log("hooked $count w1c boolean methods -> true")
        }

        // 3) 选中的特性类 isFeatureEnabled
        // 记忆开关关闭：保持原行为，强制 true。
        // 记忆开关开启：第一次遇到时若原值为 false（设备限制）则放开并记为已见 true；
        // 之后若原值变成 false，说明用户在游戏助手里主动关闭，尊重该状态并持久化记忆。
        val memory = readFlag(ctx, "unlock_memory")
        val seenTrue = if (memory) readMemorySeen(ctx) else emptySet()
        val seenMutable = seenTrue.toMutableSet()
        var ok = 0
        classes.forEach { cn ->
            try {
                val c = XposedHelpers.findClass(cn, cl)
                if (memory) {
                    XposedBridge.hookAllMethods(c, "isFeatureEnabled", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val raw = param.result as? Boolean ?: return
                            if (raw) {
                                // 原始值为 true：记下这个特性曾经可用，后续 false 视为用户关闭
                                if (seenMutable.add(cn)) {
                                    writeMemorySeen(ctx, seenMutable)
                                    log("memory: $cn seen true")
                                }
                            } else {
                                if (cn in seenMutable) {
                                    // 曾经可用、现在为 false：用户在游戏助手里关闭，保持 false
                                    log("memory: $cn user-off, keep false")
                                } else {
                                    // 从未见过 true：设备限制导致，放开（不记入 seen，避免下次误判为用户关闭）
                                    param.result = true
                                    log("memory: $cn device-limit unlock true")
                                }
                            }
                        }
                    })
                } else {
                    XposedBridge.hookAllMethods(c, "isFeatureEnabled", object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.size == 1) param.result = true
                        }
                    })
                }
                ok++
            } catch (t: Throwable) {
                log("skip $cn.isFeatureEnabled: $t")
            }
        }
        log("hooked $ok feature classes isFeatureEnabled (memory=$memory)")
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
            val cls = XposedHelpers.findClass("jjc", cl)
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
                                .setClassName("dev.gameassistant.gameshook",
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
            log("hooked jjc.onViewCreated for barrage style entry")
        } catch (t: Throwable) {
            log("skip barrage style entry: $t")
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
                val cls = XposedHelpers.findClass("ao0", cl)
                hookIntGetter(cls, "a", alpha)   // barrageAlpha
                hookIntGetter(cls, "c", count)   // barrageShowNum
                hookIntGetter(cls, "d", speed)   // barrageSpeed
                XposedHelpers.findAndHookMethod(cls, "b", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = bg
                    }
                })
                log("hooked ao0 getters")
            } catch (t: Throwable) {
                log("skip ao0: $t")
            }
        }

        if (readFlag(ctx, "cloud_all")) {
            try {
                val cls = XposedHelpers.findClass("f9f", cl)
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
                XposedBridge.hookAllMethods(cls, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 3 && param.result == null) {
                            val key = param.args[0] as? String ?: return
                            if (key in cloudSkip) return
                            param.result = true
                        }
                    }
                })
                log("hooked f9f.c -> true (skip ${cloudSkip.size} negative/test keys)")
            } catch (t: Throwable) {
                log("skip f9f.c: $t")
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
                val cls = XposedHelpers.findClass("f9f", cl)
                // 温度阈值从云控 JSON 读取，这里 hook xr2.c 的返回值替换 temperature
                val xr2 = XposedHelpers.findClass("xr2", cl)
                XposedBridge.hookAllMethods(xr2, "c", object : XC_MethodHook() {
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
                val cls = XposedHelpers.findClass("mx2", cl)
                XposedBridge.hookAllMethods(cls, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) {
                            param.setResult(null)
                            log("block deep-clean in competition mode")
                        }
                    }
                })
                log("hooked mx2.c -> no-op (no background clean)")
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
                XposedBridge.hookAllMethods(cls, "isFeatureEnabled", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) param.result = true
                    }
                })
                log("hooked MagicVoiceFeature -> all games voice")
            } catch (t: Throwable) {
                log("skip all_game_voice: $t")
            }
        }

        // 解锁自定义全局皮肤：b9d.w() 皮肤支持判断 + hz5.d() 指定皮肤名
        if (readFlag(ctx, "custom_skin")) {
            try {
                val cls = XposedHelpers.findClass("b9d", cl)
                XposedBridge.hookAllMethods(cls, "w", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = true
                    }
                })
                log("hooked b9d.w() -> true (skin supported)")
            } catch (t: Throwable) {
                log("skip custom_skin: $t")
            }
            val theme = (readConfigFile(ctx, "skin_theme") ?: "no-skin").trim()
            if (theme.isNotEmpty() && theme != "no-skin") {
                try {
                    val hz = XposedHelpers.findClass("hz5", cl)
                    XposedBridge.hookAllMethods(hz, "d", object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            if (param.args.isEmpty()) {
                                val cur = param.result as? String
                                if (cur.isNullOrEmpty() || cur == "no-skin") param.result = theme
                            }
                        }
                    })
                    log("hooked hz5.d() -> skin_theme=$theme")
                } catch (t: Throwable) {
                    log("skip hz5.d skin_theme: $t")
                }
            } else {
                log("skin_theme = default")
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
                val cls = XposedHelpers.findClass("mx2", cl)
                listOf("a", "b").forEach { name ->
                    XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (param.args.isEmpty()) param.result = true
                        }
                    })
                }
                log("hooked mx2.a()/b() -> true (competition mode supported)")
            } catch (t: Throwable) {
                log("skip esports_focus: $t")
            }
        }

        // 枪神模式全游戏可用
        if (readFlag(ctx, "gungod_all")) {
            try {
                val cls = XposedHelpers.findClass(
                    "com.oplus.games.feature.gungodmode.GunGodModeFeature", cl)
                XposedBridge.hookAllMethods(cls, "isFeatureEnabled", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) param.result = true
                    }
                })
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
                val c = XposedHelpers.findClass("ij0", cl)
                XposedBridge.hookAllMethods(c, "a", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.isEmpty()) param.result = true
                    }
                })
                log("hooked ij0.a -> auto reply on")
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
                            rateBar.javaClass.getMethod("setMax", Int::class.javaPrimitiveType)
                                .invoke(rateBar, comboRateMax.coerceIn(1, 99))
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
                XposedBridge.hookAllMethods(c, "E", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) param.result = true
                    }
                })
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
                XposedBridge.hookAllMethods(c, "isFeatureEnabled", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) param.result = true
                    }
                })
                log("hooked GameAutomationFeature -> entry visible")
            } catch (t: Throwable) {
                log("skip combo_entry: $t")
            }
        }
        if (readFlag(ctx, "fps_entry")) {
            try {
                val c = XposedHelpers.findClass(
                    "business.module.fpsassistant.FpsAssistantFeature", cl)
                XposedBridge.hookAllMethods(c, "isFeatureEnabled", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 1) param.result = true
                    }
                })
                log("hooked FpsAssistantFeature -> entry visible")
            } catch (t: Throwable) {
                log("skip fps_entry: $t")
            }
        }

        // 变声器会员：解除会员判断（r5i.F / r5i.D）
        if (readFlag(ctx, "voice_vip")) {
            try {
                val c = XposedHelpers.findClass("r5i", cl)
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
                XposedBridge.hookAllMethods(c, "isSupportCloudConfig", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.isEmpty()) param.result = true
                    }
                })
                log("hooked GameAutomationFeature.isSupportCloudConfig -> true")
            } catch (t: Throwable) {
                log("skip automation_all_games: $t")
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

        // 指令执行次数上限：接管次数输入对话框的确认逻辑（原版只允许 1..999，现在上限由配置项决定）
        val comboCountMax = readIntCfg(ctx, "combo_count", 999).coerceIn(999, 999999)
        try {
            val v46 = XposedHelpers.findClass("v46", cl)
            XposedBridge.hookAllMethods(v46, "onClick", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        val dlg = param.args.getOrNull(0) ?: return
                        val win = XposedHelpers.callMethod(dlg, "getWindow") ?: return
                        val decor = XposedHelpers.callMethod(win, "getDecorView") as? android.view.View ?: return
                        val view = decor.findViewById(0x7f0a0a4c) ?: return
                        val et = XposedHelpers.callMethod(view, "getEditText") as? android.widget.EditText ?: return
                        val txt = et.text.toString().trim()
                        if (txt.isEmpty()) return
                        val cnt = txt.toIntOrNull() ?: return
                        if (cnt <= 0) return
                        val capped = cnt.coerceAtMost(comboCountMax)
                        val n96 = XposedHelpers.getObjectField(param.thisObject, "a")
                        XposedHelpers.callMethod(n96, "invoke", capped.toString())
                        param.result = null
                        log("combo count set to $capped")
                    } catch (_: Throwable) {
                    }
                }
            })
            log("hooked v46.onClick combo count limit lifted (max $comboCountMax)")
        } catch (t: Throwable) {
            log("skip combo_count: $t")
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
                val c = XposedHelpers.findClass("f9f", cl)
                XposedBridge.hookAllMethods(c, "c", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args.size == 3 && param.result == null) {
                            val key = param.args[0] as? String ?: return
                            if (key == "select_last_tab") param.result = true
                        }
                    }
                })
                log("hooked f9f.c select_last_tab -> true")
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
