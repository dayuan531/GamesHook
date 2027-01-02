package dev.gameassistant.gameshook

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.LruCache
import android.util.Log
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import dev.gameassistant.gameshook.glass.FloatingBottomBar
import dev.gameassistant.gameshook.glass.FloatingBottomBarItem
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.GameConsole
import top.yukonga.miuix.kmp.icon.symbol.BeastMode
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.theme.ThemeColorSpec

/** Games Hook 主界面：开关解锁开关、显示状态与日志路径。 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appContext = applicationContext
        openRequest.value = intent?.getStringExtra("open")
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        syncSettingsToSystem(
            prefs.getBoolean("enabled", true),
            prefs.getBoolean("burn_mode", true),
            prefs.getString("perf_label", "esports") ?: "esports",
        )
        setContent { GamesHookRoot(prefs) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequest.value = intent.getStringExtra("open")
    }

    private companion object {
        const val PREFS = "settings"
        const val KEY_ENABLED = "enabled"
    }
}

/** 游戏助手设置页入口带来的打开请求（barrage_style -> 更多/弹幕样式）。 */
private val openRequest = mutableStateOf<String?>(null)

private lateinit var appContext: Context

/** 根：读取主题与导航设置并构建 Miuix 主题。 */
@Composable
private fun GamesHookRoot(prefs: SharedPreferences) {
    var modeIdx by remember { mutableStateOf(prefs.getInt("theme_mode", 0).coerceIn(0, 2)) }
    var monet by remember { mutableStateOf(prefs.getBoolean("theme_monet", false)) }
    var seedColor by remember { mutableStateOf(prefs.getInt("theme_seed", 0)) }
    var styleIdx by remember { mutableStateOf(prefs.getInt("theme_style", 0).coerceIn(0, 9)) }
    var specIdx by remember { mutableStateOf(prefs.getInt("theme_spec", 0).coerceIn(0, 1)) }
    var page by remember { mutableStateOf(if (openRequest.value == "barrage_style") 2 else 0) }
    var navStyle by remember { mutableStateOf(prefs.getInt("nav_style", 0).coerceIn(0, 3)) }
    var navDisplay by remember { mutableStateOf(prefs.getInt("nav_display", 0).coerceIn(0, 2)) }
    var subPage by remember { mutableStateOf(if (openRequest.value == "barrage_style") 3 else 0) }
    LaunchedEffect(openRequest.value) {
        if (openRequest.value == "barrage_style") {
            page = 2
            subPage = 3
            openRequest.value = null
        }
    }
    val gameScroll = rememberScrollState()
    val settingsScroll = rememberScrollState()
    val themeScroll = rememberScrollState()

    // 主题色：0 = 原始配色（Miuix 默认）；非 0 = 选中的主题色。
    // 动态取色开启：跟随系统壁纸（Monet）；关闭：原始配色或选中的主题色。
    val themeKey = listOf(modeIdx, monet, seedColor, styleIdx, specIdx)
    val useClassic = !monet && seedColor == 0
    val mode = when {
        useClassic && modeIdx == 1 -> ColorSchemeMode.Light
        useClassic && modeIdx == 2 -> ColorSchemeMode.Dark
        useClassic -> ColorSchemeMode.System
        modeIdx == 1 -> ColorSchemeMode.MonetLight
        modeIdx == 2 -> ColorSchemeMode.MonetDark
        else -> ColorSchemeMode.MonetSystem
    }
    val style = ThemePaletteStyle.entries.getOrNull(styleIdx) ?: ThemePaletteStyle.TonalSpot
    val spec = ThemeColorSpec.entries.getOrNull(specIdx) ?: ThemeColorSpec.Spec2021
    val controller = remember(themeKey) {
        ThemeController(
            colorSchemeMode = mode,
            keyColor = if (monet || useClassic) null else Color(seedColor),
            colorSpec = spec,
            paletteStyle = style,
        )
    }
    MiuixTheme(controller = controller) {
        Box(Modifier.fillMaxSize()) {
            GamesHookUi(
                prefs = prefs,
                page = page,
                onPage = { page = it },
                navStyle = navStyle,
                onNavStyle = { navStyle = it; prefs.edit().putInt("nav_style", it).commit() },
                navDisplay = navDisplay,
                onNavDisplay = { navDisplay = it; prefs.edit().putInt("nav_display", it).commit() },
                subPage = subPage,
                onSubPage = { subPage = it },
                gameScroll = gameScroll,
                settingsScroll = settingsScroll,
                themeScroll = themeScroll,
                themeMode = modeIdx,
                onThemeMode = { modeIdx = it; prefs.edit().putInt("theme_mode", it).commit() },
                monet = monet,
                onMonet = { monet = it; prefs.edit().putBoolean("theme_monet", it).commit() },
                themeSeed = seedColor,
                onThemeSeed = { seedColor = it; prefs.edit().putInt("theme_seed", it).commit() },
                themeStyle = styleIdx,
                onThemeStyle = { styleIdx = it; prefs.edit().putInt("theme_style", it).commit() },
                themeSpec = specIdx,
                onThemeSpec = { specIdx = it; prefs.edit().putInt("theme_spec", it).commit() },
                onResetTheme = {
                    modeIdx = 0; monet = false; seedColor = 0; styleIdx = 0; specIdx = 0
                    prefs.edit()
                        .putInt("theme_mode", 0).putBoolean("theme_monet", false)
                        .putInt("theme_seed", 0).putInt("theme_style", 0).putInt("theme_spec", 0)
                        .commit()
                },
            )
            // 颜色切换：新配色从左上角以圆形扩散溢满全屏
            ThemeRevealCover(themeKey)
        }
    }
}

/** 与 Android DecelerateInterpolator 一致的减速曲线：1 - (1-t)^2。 */
private val PageDecelerateEasing = Easing { t -> 1f - (1f - t) * (1f - t) }

/** 颜色扩散过渡覆盖层：主题变化时用上一套 surfac 色铺满，并从左上角画圆挖空露出新色。 */
@Composable
private fun ThemeRevealCover(themeKey: List<Any>) {
    val surface = MiuixTheme.colorScheme.surface
    var fromColor by remember { mutableStateOf(surface) }
    val anim = remember { Animatable(1f) }
    LaunchedEffect(themeKey) {
        if (fromColor != surface) {
            anim.snapTo(0f)
            anim.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            fromColor = surface
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val p = anim.value
                if (p < 1f) {
                    val maxR = hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
                    val r = maxR * p
                    val path = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(Rect(0f, 0f, size.width, size.height))
                        addOval(Rect(-r, -r, r, r))
                    }
                    drawPath(path, fromColor)
                }
            }
    )
}

@Composable
private fun GamesHookUi(
    prefs: SharedPreferences,
    page: Int,
    onPage: (Int) -> Unit,
    navStyle: Int,
    onNavStyle: (Int) -> Unit,
    navDisplay: Int,
    onNavDisplay: (Int) -> Unit,
    subPage: Int,
    onSubPage: (Int) -> Unit,
    gameScroll: ScrollState,
    settingsScroll: ScrollState,
    themeScroll: ScrollState,
    themeMode: Int,
    onThemeMode: (Int) -> Unit,
    monet: Boolean,
    onMonet: (Boolean) -> Unit,
    themeSeed: Int,
    onThemeSeed: (Int) -> Unit,
    themeStyle: Int,
    onThemeStyle: (Int) -> Unit,
    themeSpec: Int,
    onThemeSpec: (Int) -> Unit,
    onResetTheme: () -> Unit,
) {
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
    var modeLabel by remember { mutableStateOf(if (prefs.getBoolean("burn_mode", true)) "burn" else "x") }
    var perfLabel by remember { mutableStateOf(prefs.getString("perf_label", "esports") ?: "esports") }
    var testText by remember { mutableStateOf("") }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var barrageExt by remember { mutableStateOf(prefs.getBoolean("barrage_ext", false)) }
    var barragePkgs by remember {
        mutableStateOf(prefs.getStringSet("barrage_pkgs", emptySet()) ?: emptySet())
    }
    var unlockIds by remember {
        mutableStateOf(prefs.getStringSet("unlock_ids", emptySet()) ?: emptySet())
    }
    // 更多页：弹幕样式
    var bStyleOn by remember { mutableStateOf(prefs.getBoolean("bstyle_on", false)) }
    var bStyleEntry by remember { mutableStateOf(prefs.getBoolean("bstyle_entry", false)) }
    var bAlpha by remember { mutableIntStateOf(prefs.getInt("b_alpha", 90)) }
    var bCount by remember { mutableIntStateOf(prefs.getInt("b_count", 3)) }
    var bSpeed by remember { mutableIntStateOf(prefs.getInt("b_speed", 6)) }
    var bBg by remember { mutableStateOf(prefs.getBoolean("b_bg", false)) }
    // 更多页：增强开关
    var cloudAll by remember { mutableStateOf(prefs.getBoolean("cloud_all", false)) }
    var noRed by remember { mutableStateOf(prefs.getBoolean("no_red", false)) }
    var noPromo by remember { mutableStateOf(prefs.getBoolean("no_promo", false)) }
    var forceGame by remember { mutableStateOf(prefs.getBoolean("force_game", false)) }
    var tempLimit by remember { mutableIntStateOf(prefs.getInt("temp_limit", 43)) }
    var tempUnlimited by remember { mutableStateOf(prefs.getBoolean("temp_unlimited", false)) }
    var disturbCount by remember { mutableIntStateOf(prefs.getInt("disturb_count", 10)) }
    // 更多增强：扩展开关（弹幕补充 / 全沉浸放宽 / 变声 / 皮肤 / Root / 低电量）
    val extraKeys = remember {
        listOf(
            "no_barrage_click", "focus_notify", "focus_no_mute", "focus_no_dnd",
            "focus_no_clean", "focus_barrage", "all_game_voice", "custom_skin",
            "no_root_check", "low_batt_boost", "esports_focus", "gungod_all",
            "st_anim_off", "sr_frame_both", "float_keep", "float_click_panel",
            "panel_default_page", "hide_perf_dialog", "hide_flash_anim",
            "panel_no_ad", "oneplus_feat",
            "voice_vip", "combo_entry", "fps_entry", "focus_nav", "focus_whitelist",
            "combo_alpha_zero", "b_auto_reply", "sidebar_unlock", "game_photo", "filter_vip", "net_vip", "ace_label", "ace_engine", "ace_skin", "geek_panel", "auto_hfr", "eye_protect", "no_bi", "super_frame_all",
            "combo_whitelist", "hummingbird_anim",
            "panel_blur_custom", "panel_edge_gradient", "panel_mask_alpha_custom", "panel_corner_custom",
            "gt_anim_block", "music_card_whitelist", "panel_temp_display", "toolbar_temp_display",
            "dev_options_entry",
        )
    }
    var extraFlags by remember {
        mutableStateOf(extraKeys.associateWith { prefs.getBoolean(it, false) })
    }
    // 新一批数值配置：连点/指令/悬浮条/弹幕
    var bMaxLen by remember { mutableIntStateOf(prefs.getInt("b_max_len", 0)) }
    var bShieldWords by remember { mutableStateOf(prefs.getString("b_shield_words", "") ?: "") }
    var autoReply by remember { mutableStateOf(prefs.getBoolean("b_auto_reply", false)) }
    var batterCount by remember { mutableIntStateOf(prefs.getInt("batter_count", 8)) }
    var batterInterval by remember { mutableIntStateOf(prefs.getInt("batter_interval", 10)) }
    var batterLong by remember { mutableIntStateOf(prefs.getInt("batter_long", 15)) }
    var batterAlphaZero by remember { mutableStateOf(prefs.getBoolean("batter_alpha_zero", false)) }
    var comboCount by remember { mutableIntStateOf(prefs.getInt("combo_count", 999).coerceAtLeast(999)) }
    var comboRate by remember { mutableIntStateOf(prefs.getInt("combo_rate", 3)) }
    var autoWorkAll by remember { mutableStateOf(prefs.getBoolean("automation_all_games", false)) }
    var floatDim by remember { mutableIntStateOf(prefs.getInt("float_dim", 100)) }
    var floatDelay by remember { mutableIntStateOf(prefs.getInt("float_delay", 5)) }
    var panelBlurRadius by remember { mutableIntStateOf(prefs.getInt("panel_blur_radius", 240)) }
    var panelMaskAlpha by remember { mutableIntStateOf(prefs.getInt("panel_mask_alpha", 100)) }
    var panelGradientAlpha by remember { mutableIntStateOf(prefs.getInt("panel_gradient_alpha", 60)) }
    var panelCornerRadius by remember { mutableIntStateOf(prefs.getInt("panel_corner_radius", 25)) }
    val allScroll = rememberScrollState()
    val moreScroll = rememberScrollState()
    val barrageScroll = rememberScrollState()
    val backdrop = if (isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    } else null

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            SmallTopAppBar(
                title = when {
                    subPage == 1 -> "主题设置"
                    subPage == 2 -> "特性解锁"
                    subPage == 3 -> "弹幕样式"
                    subPage == 4 -> "更多增强"
                    subPage == 5 -> "关于"
                    subPage == 6 -> "面板调整(测试)"
                    page == 0 -> "Games Hook"; page == 1 -> "弹幕通知"; page == 2 -> "更多"; else -> "设置"
                },
                subtitle = if (page == 0 && subPage == 0) "游戏助手 · X 模式解锁" else "",
                navigationIcon = {
                    if (subPage in 1..6) {
                        IconButton(onClick = { onSubPage(0) }) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                                contentDescription = "返回",
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSearch = true; uiLog("search icon clicked") }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                            contentDescription = "搜索功能",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showRestartConfirm = true; uiLog("restart icon clicked") }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                            contentDescription = "重启作用域",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            // 返回键：主题子页 → 退回设置页；其它位置按系统默认行为退出
            BackHandler(enabled = subPage in 1..6) { onSubPage(0) }

            // 页面层（带 backdrop 记录），毛玻璃/液态玻璃底栏从这一层采样
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
            ) {
                // 切页：四页一起按连续视觉位置 pagePos 平移。
                // pagePos 可为小数，动画从当前值一路滑到目标页，中间第 2、3 页自然滑过屏幕。
                // 时序与曲线参考手写 View 版：150 + 跨页数*90ms、减速插值、快速连点从当前位置续接。
                val pagePos = remember { Animatable(page.coerceIn(0, 3).toFloat()) }
                LaunchedEffect(page) {
                    uiLog("page scroll -> $page")
                    val target = page.coerceIn(0, 3).toFloat()
                    val dist = kotlin.math.abs(target - pagePos.value)
                    if (dist < 0.001f) {
                        pagePos.snapTo(target)
                        return@LaunchedEffect
                    }
                    pagePos.animateTo(
                        targetValue = target,
                        animationSpec = tween(
                            durationMillis = maxOf(90, 150 + (dist * 90).roundToInt()),
                            easing = PageDecelerateEasing,
                        ),
                    )
                }
                val pageWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                // 四页常驻组合；pagePos 只在 graphicsLayer 里延迟读取，
                // 每帧只做平移绘制、不触发页面重组，滑动更稳、不抖动。
                for (idx in 0..3) {
                    key(idx) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = (idx - pagePos.value) * pageWidthPx
                                }
                        ) {
                            when (idx) {
                                0 -> GameAssistantPage(prefs, enabled, modeLabel, perfLabel, testText,
                                    bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                                    scrollState = gameScroll,
                                    onEnabled = { enabled = it; prefs.edit().putBoolean("enabled", it).commit(); syncSettingsToSystem(it, modeLabel == "burn", perfLabel) },
                                    onMode = { burn -> modeLabel = if (burn) "burn" else "x"; prefs.edit().putBoolean("burn_mode", burn).commit(); syncSettingsToSystem(enabled, burn, perfLabel) },
                                    onPerf = { label -> perfLabel = label; prefs.edit().putString("perf_label", label).commit(); syncSettingsToSystem(enabled, modeLabel == "burn", label) },
                                    onTestText = { testText = it },
                                )
                                1 -> FeatureOnePage(
                                    bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                                    scrollState = barrageScroll,
                                    extEnabled = barrageExt,
                                    onExtEnabled = { v ->
                                        barrageExt = v
                                        prefs.edit().putBoolean("barrage_ext", v).commit()
                                        uiLog("barrage_ext -> $v")
                                        scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                                    },
                                    selectedPkgs = barragePkgs,
                                    onSelectedPkgs = { set ->
                                        barragePkgs = set
                                        prefs.edit().putStringSet("barrage_pkgs", set).commit()
                                        uiLog("barrage_pkgs -> ${set.size}")
                                        scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                                    },
                                )
                                2 -> MoreEntryPage(
                                    bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                                    scrollState = allScroll,
                                    selectedCount = unlockIds.size,
                                    bStyleOn = bStyleOn,
                                    onOpenUnlock = { onSubPage(2) },
                                    onOpenBarrage = { onSubPage(3) },
                                    onOpenEnhance = { onSubPage(4) },
                                    onOpenPanel = { onSubPage(6) },
                                )
                                else -> SettingsPage(
                                    prefs = prefs,
                                    enabled = enabled,
                                    modeLabel = modeLabel,
                                    perfLabel = perfLabel,
                                    navStyle = navStyle,
                                    bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                                    scrollState = settingsScroll,
                                    onNavStyle = onNavStyle,
                                    navDisplay = navDisplay,
                                    onNavDisplay = onNavDisplay,
                                    onOpenTheme = { onSubPage(1) },
                                    onOpenAbout = { onSubPage(5) },
                                )
                            }
                        }
                    }
                }

                // 主题设置子页：点击后直接展开（缩放+淡入），盖在页面上方
                AnimatedVisibility(
                    visible = subPage == 1,
                    enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        ThemeSettingsPage(
                            bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                            scrollState = themeScroll,
                            themeMode = themeMode,
                            onThemeMode = onThemeMode,
                            monet = monet,
                            onMonet = onMonet,
                            themeSeed = themeSeed,
                            onThemeSeed = onThemeSeed,
                            themeStyle = themeStyle,
                            onThemeStyle = onThemeStyle,
                            themeSpec = themeSpec,
                            onThemeSpec = onThemeSpec,
                            onResetTheme = onResetTheme,
                        )
                    }
                }

                // 全部特性子页：与主题设置一致，缩放+淡入展开
                AnimatedVisibility(
                    visible = subPage == 2,
                    enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        FeatureAllPage(
                            bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                            selectedIds = unlockIds,
                            onSelectedIds = { set ->
                                unlockIds = set
                                prefs.edit().putStringSet("unlock_ids", set).commit()
                                uiLog("unlock_ids -> ${set.size}")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            onRestart = { restartScope() },
                        )
                    }
                }

                // 弹幕样式子页
                AnimatedVisibility(
                    visible = subPage == 3,
                    enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        BarrageStylePage(
                            bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                            scrollState = moreScroll,
                            enabled = bStyleOn,
                            alpha = bAlpha,
                            count = bCount,
                            speed = bSpeed,
                            background = bBg,
                            entryEnabled = bStyleEntry,
                            onEntryEnabled = { v ->
                                bStyleEntry = v
                                prefs.edit().putBoolean("bstyle_entry", v).commit()
                                uiLog("bstyle_entry -> $v")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            onEnabled = { v ->
                                bStyleOn = v
                                prefs.edit().putBoolean("bstyle_on", v).commit()
                                uiLog("bstyle_on -> $v")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            onAlpha = { v ->
                                bAlpha = v
                                prefs.edit().putInt("b_alpha", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            onCount = { v ->
                                bCount = v
                                prefs.edit().putInt("b_count", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            onSpeed = { v ->
                                bSpeed = v
                                prefs.edit().putInt("b_speed", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            onBackground = { v ->
                                bBg = v
                                prefs.edit().putBoolean("b_bg", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                        )
                    }
                }

                // 更多增强子页
                AnimatedVisibility(
                    visible = subPage == 4,
                    enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        MoreEnhancePage(
                            bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                            scrollState = moreScroll,
                            cloudAll = cloudAll,
                            onCloudAll = { v ->
                                cloudAll = v
                                prefs.edit().putBoolean("cloud_all", v).commit()
                                uiLog("cloud_all -> $v")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            noRed = noRed,
                            onNoRed = { v ->
                                noRed = v
                                prefs.edit().putBoolean("no_red", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            noPromo = noPromo,
                            onNoPromo = { v ->
                                noPromo = v
                                prefs.edit().putBoolean("no_promo", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            forceGame = forceGame,
                            onForceGame = { v ->
                                forceGame = v
                                prefs.edit().putBoolean("force_game", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            tempLimit = tempLimit,
                            onTempLimit = { v ->
                                tempLimit = v
                                prefs.edit().putInt("temp_limit", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            tempUnlimited = tempUnlimited,
                            onTempUnlimited = { v ->
                                tempUnlimited = v
                                prefs.edit().putBoolean("temp_unlimited", v).commit()
                                uiLog("temp_unlimited -> $v")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            disturbCount = disturbCount,
                            onDisturbCount = { v ->
                                disturbCount = v
                                prefs.edit().putInt("disturb_count", v).commit()
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            extra = extraFlags,
                            onExtra = { k, v ->
                                extraFlags = extraFlags + (k to v)
                                prefs.edit().putBoolean(k, v).commit()
                                uiLog("$k -> $v")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            maxLen = bMaxLen,
                            onMaxLen = { v -> bMaxLen = v; prefs.edit().putInt("b_max_len", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            shieldWords = bShieldWords,
                            onShieldWords = { v -> bShieldWords = v; prefs.edit().putString("b_shield_words", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            batterCount = batterCount,
                            onBatterCount = { v -> batterCount = v; prefs.edit().putInt("batter_count", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            batterInterval = batterInterval,
                            onBatterInterval = { v -> batterInterval = v; prefs.edit().putInt("batter_interval", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            batterLong = batterLong,
                            onBatterLong = { v -> batterLong = v; prefs.edit().putInt("batter_long", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            comboCount = comboCount,
                            onComboCount = { v -> comboCount = v; prefs.edit().putInt("combo_count", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            comboRate = comboRate,
                            onComboRate = { v -> comboRate = v; prefs.edit().putInt("combo_rate", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            floatDim = floatDim,
                            onFloatDim = { v -> floatDim = v; prefs.edit().putInt("float_dim", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            floatDelay = floatDelay,
                            onFloatDelay = { v -> floatDelay = v; prefs.edit().putInt("float_delay", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelBlurRadius = panelBlurRadius,
                            onPanelBlurRadius = { v -> panelBlurRadius = v; prefs.edit().putInt("panel_blur_radius", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelMaskAlpha = panelMaskAlpha,
                            onPanelMaskAlpha = { v -> panelMaskAlpha = v; prefs.edit().putInt("panel_mask_alpha", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelGradientAlpha = panelGradientAlpha,
                            onPanelGradientAlpha = { v -> panelGradientAlpha = v; prefs.edit().putInt("panel_gradient_alpha", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelCornerRadius = panelCornerRadius,
                            onPanelCornerRadius = { v -> panelCornerRadius = v; prefs.edit().putInt("panel_corner_radius", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                        )
                    }
                }

                // 关于子页
                AnimatedVisibility(
                    visible = subPage == 5,
                    enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        AboutPage(
                            bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                            scrollState = rememberScrollState(),
                        )
                    }
                }

                // 面板调整(测试)子页
                AnimatedVisibility(
                    visible = subPage == 6,
                    enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.88f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 0.35f)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        PanelAdjustPage(
                            bottomPad = if (navStyle == 0) 88.dp else 84.dp,
                            scrollState = rememberScrollState(),
                            extra = extraFlags,
                            onExtra = { k, v ->
                                extraFlags = extraFlags + (k to v)
                                prefs.edit().putBoolean(k, v).commit()
                                uiLog("$k -> $v")
                                scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                            },
                            panelBlurRadius = panelBlurRadius,
                            onPanelBlurRadius = { v -> panelBlurRadius = v; prefs.edit().putInt("panel_blur_radius", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelMaskAlpha = panelMaskAlpha,
                            onPanelMaskAlpha = { v -> panelMaskAlpha = v; prefs.edit().putInt("panel_mask_alpha", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelGradientAlpha = panelGradientAlpha,
                            onPanelGradientAlpha = { v -> panelGradientAlpha = v; prefs.edit().putInt("panel_gradient_alpha", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                            panelCornerRadius = panelCornerRadius,
                            onPanelCornerRadius = { v -> panelCornerRadius = v; prefs.edit().putInt("panel_corner_radius", v).commit(); scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel) },
                        )
                    }
                }

            }

            // 底部导航：悬浮在页面之上，不占用页面高度；手势条区域透明、不垫底
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                BottomNavOverlay(
                    page = page,
                    onPage = { onSubPage(0); onPage(it) },
                    navStyle = navStyle,
                    navDisplay = navDisplay,
                    backdrop = backdrop,
                )
            }

            if (showSearch) {
                FeatureSearchDialog(
                    extra = extraFlags,
                    onExtra = { k, v ->
                        extraFlags = extraFlags + (k to v)
                        prefs.edit().putBoolean(k, v).commit()
                        uiLog("$k -> $v")
                        scheduleSettingsSync(enabled, modeLabel == "burn", perfLabel)
                    },
                    onDismiss = { showSearch = false },
                )
            }

            OverlayDialog(
                show = showRestartConfirm,
                title = "重启作用域",
                summary = "将强制停止游戏助手，让模块重新加载设置。确定继续？",
                onDismissRequest = { showRestartConfirm = false },
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        text = "确定重启",
                        onClick = {
                            showRestartConfirm = false
                            restartScope()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        text = "取消",
                        onClick = { showRestartConfirm = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** 游戏助手页：X/燃模式与性能档标签的开关。 */
@Composable
private fun GameAssistantPage(
    prefs: SharedPreferences,
    enabled: Boolean,
    modeLabel: String,
    perfLabel: String,
    testText: String,
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    onEnabled: (Boolean) -> Unit,
    onMode: (Boolean) -> Unit,
    onPerf: (String) -> Unit,
    onTestText: (String) -> Unit,
) {
    val context = LocalContext.current
    val verName = remember {
        try {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
                .versionName ?: "?"
        } catch (_: Throwable) {
            "?"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
                SmallTitle(text = "功能开关")

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("解锁 X 模式 / 燃模式", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "绕过云控、散热背夹连接与温度门槛，性能面板显示并允许选择 X 模式；仅控制本组 X 模式/GT 解锁，不影响其他功能开关",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        SafeSwitch(
                            checked = enabled,
                            onCheckedChange = { onEnabled(it) },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("模式标签（二选一，互斥）", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "游戏助手里 X 模式与燃模式共用 mode=3，只能选一个；选中一个另一个会自动关闭",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    ModeSegmentedControl(
                        labels = listOf("X 模式", "燃模式"),
                        selected = if (modeLabel == "burn") 1 else 0,
                        onSelected = { idx -> onMode(idx == 1) },
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("性能档标签（mode=2 档的显示名）", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "最强：GT 模式（解锁 GT 判定，散热够时调度最激进）\n电竞=系统原样；性能模式=只改显示文案，性能同电竞",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    ModeSegmentedControl(
                        labels = listOf("电竞", "性能", "GT ★最强"),
                        selected = when (perfLabel) { "perf" -> 1; "gt" -> 2; else -> 0 },
                        onSelected = { idx ->
                            onPerf(when (idx) { 1 -> "perf"; 2 -> "gt"; else -> "esports" })
                        },
                    )
                }

                SmallTitle(text = "使用说明")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. 在 LSPosed 中启用 Games Hook，作用域勾选「游戏助手」。", fontSize = 14.sp)
                        Text("2. 点右上角重启图标确认重启作用域，再重新打开游戏助手进游戏。", fontSize = 14.sp)
                        Text("3. 打开侧边性能面板，选择已启用的模式标签。", fontSize = 14.sp)
                        Text(
                            "助手会记住上次选择的模式，下次进游戏自动恢复，不会默认锁定 X 模式。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                SmallTitle(text = "诊断")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusRow("版本", "$verName · 适配游戏助手 11.4.0 / 11.3.3 / 11.3.1")
                        StatusRow("当前开关", if (enabled) "已启用" else "已停用")
                        StatusRow("模式标签", if (modeLabel == "burn") "燃模式（X 模式已关闭）" else "X 模式（燃模式已关闭）")
                        StatusRow("性能档标签", when (perfLabel) { "perf" -> "性能模式（性能同电竞）"; "gt" -> "GT 模式 ★最强"; else -> "电竞（原样）" })
                        StatusRow("日志文件", "/sdcard/Android/data/com.oplus.games/files/logs/gahook.log")
                        TextButton(
                            text = "重新检测",
                            onClick = {
                                Thread {
                                    val report = try {
                                        Runtime.getRuntime().exec(arrayOf(
                                            "su", "-c", "cat /sdcard/Android/data/com.oplus.games/files/adapt_summary.txt"))
                                            .inputStream.bufferedReader().use { it.readText().trim() }
                                    } catch (_: Throwable) { "" }
                                    val text = if (report.isNotEmpty()) report
                                        else if (enabled) "解锁已启用，请到游戏内测试"
                                        else "当前已停用，打开开关后再测试"
                                    android.os.Handler(android.os.Looper.getMainLooper())
                                        .post { onTestText(text) }
                                }.start()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            testText,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
    }
}

/** 空白页（功能二先留空）。 */
@Composable
private fun BlankPage(title: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text("$title（待添加）", fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

/** 应用信息：名称、包名、所在用户、是否系统应用。 */
private data class AppEntry(
    val label: String,
    val pkg: String,
    val users: List<String>,
    val isSystem: Boolean,
)

/** 枚举所有用户（0/999/998 等）的已安装应用，返回 (应用列表, 用户信息文本)。 */
private fun loadAppsAllUsers(context: Context): Pair<List<AppEntry>, String> {
    val pm = context.applicationContext.packageManager
    val users = LinkedHashSet<String>()
    users.add("0")
    execSuCmd("pm list users").let { out ->
        Regex("UserInfo\\{(\\d+):").findAll(out).forEach { users.add(it.groupValues[1]) }
    }

    val pkgUsers = LinkedHashMap<String, LinkedHashSet<String>>()
    val systemPkgs = HashSet<String>()
    try {
        pm.getInstalledApplications(0).forEach { ai ->
            pkgUsers.getOrPut(ai.packageName) { linkedSetOf() }.add("0")
            if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) systemPkgs.add(ai.packageName)
        }
    } catch (_: Throwable) {
    }

    users.forEach { uid ->
        execSuCmd("pm list packages --user $uid").lineSequence().forEach { line ->
            val pkg = line.trim().removePrefix("package:").trim()
            if (pkg.isNotEmpty()) pkgUsers.getOrPut(pkg) { linkedSetOf() }.add(uid)
        }
        execSuCmd("pm list packages -s --user $uid").lineSequence().forEach { line ->
            val pkg = line.trim().removePrefix("package:").trim()
            if (pkg.isNotEmpty()) systemPkgs.add(pkg)
        }
    }

    val excluded = setOf(context.packageName, "com.oplus.games")
    val list = pkgUsers.entries
        .filter { it.key !in excluded }
        .map { (pkg, us) ->
            var label = pkg
            var isSystem = pkg in systemPkgs
            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                label = ai.loadLabel(pm).toString()
                if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) isSystem = true
            } catch (_: Throwable) {
            }
            AppEntry(
                label = label,
                pkg = pkg,
                users = us.sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE },
                isSystem = isSystem,
            )
        }
        .sortedBy { it.label.lowercase() }
    val info = "users=${users.joinToString("/")} total=${list.size} system=${list.count { it.isSystem }}"
    return list to info
}

/** 执行 root 命令并返回标准输出（失败返回空串）。 */
private fun execSuCmd(cmd: String): String = try {
    val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
    val out = p.inputStream.bufferedReader().readText()
    p.waitFor()
    out
} catch (_: Throwable) {
    ""
}

/** 应用图标内存缓存，避免列表滚动/勾选时反复解码。 */
private val appIconCache = object : LruCache<String, ImageBitmap>(512) {}

/** 读取应用图标并转成 Compose 可用的 ImageBitmap（失败返回 null）。 */
private fun loadAppIcon(context: Context, pkg: String): ImageBitmap? {
    appIconCache.get(pkg)?.let { return it }
    val pm = context.applicationContext.packageManager
    val drawable = try {
        pm.getApplicationIcon(pkg)
    } catch (_: Throwable) {
        null
    } ?: try {
        pm.getDefaultActivityIcon()
    } catch (_: Throwable) {
        null
    } ?: return null
    val size = (context.resources.displayMetrics.density * 34).toInt().coerceAtLeast(24)
    return try {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        bmp.asImageBitmap().also { appIconCache.put(pkg, it) }
    } catch (_: Throwable) {
        null
    }
}

/** 应用图标：后台解码，未加载/失败时显示占位色块。 */
@Composable
private fun AppIcon(pkg: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, pkg) {
        value = withContext(Dispatchers.IO) { loadAppIcon(context, pkg) }
    }
    Box(
        modifier = Modifier.size(34.dp),
        contentAlignment = Alignment.Center,
    ) {
        val img = icon
        if (img != null) {
            Icon(
                bitmap = img,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = Color.Unspecified,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHighest)
            )
        }
    }
}

/** 更多入口页：特性解锁 / 弹幕样式 / 更多增强。 */
@Composable
private fun MoreEntryPage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    selectedCount: Int,
    bStyleOn: Boolean,
    onOpenUnlock: () -> Unit,
    onOpenBarrage: () -> Unit,
    onOpenEnhance: () -> Unit,
    onOpenPanel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "更多")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MoreEntryRow(
                    title = "特性解锁",
                    summary = "已选 $selectedCount/${UnlockCatalog.items.size} 项，逐项开启设备能力与功能",
                    onClick = onOpenUnlock,
                )
                MoreEntryRow(
                    title = "弹幕样式",
                    summary = if (bStyleOn) "已开启 · 透明度、条数、速度、背景" else "透明度、条数、速度、背景开关",
                    onClick = onOpenBarrage,
                )
                MoreEntryRow(
                    title = "更多增强",
                    summary = "云控、去红点、屏蔽推广、强制游戏、温度阈值、全沉浸放宽、变声/皮肤/Root",
                    onClick = onOpenEnhance,
                )
                MoreEntryRow(
                    title = "面板调整(测试)",
                    summary = "悬浮面板模糊、侧边渐变、遮罩透明度、圆角",
                    onClick = onOpenPanel,
                )
            }
        }
    }
}

@Composable
private fun MoreEntryRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text(
                summary,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
            contentDescription = title,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** 弹幕样式子页：直接改游戏助手的弹幕参数。 */
@Composable
private fun BarrageStylePage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    enabled: Boolean,
    alpha: Int,
    count: Int,
    speed: Int,
    background: Boolean,
    entryEnabled: Boolean,
    onEntryEnabled: (Boolean) -> Unit,
    onEnabled: (Boolean) -> Unit,
    onAlpha: (Int) -> Unit,
    onCount: (Int) -> Unit,
    onSpeed: (Int) -> Unit,
    onBackground: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "弹幕样式")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("启用弹幕样式覆盖", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "开启后以下参数会覆盖游戏助手里的弹幕设置，不改游戏助手原有配置。",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    SafeSwitch(checked = enabled, onCheckedChange = onEnabled)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("在游戏助手中显示入口", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "开启后，游戏助手的弹幕通知设置页底部会多出一个「弹幕样式」入口，点击直接跳到本页。",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    SafeSwitch(checked = entryEnabled, onCheckedChange = onEntryEnabled)
                }
                if (enabled) {
                    StyleSlider("透明度", "$alpha%", alpha.toFloat(), 10f..100f, 9) { onAlpha(it.toInt()) }
                    StyleSlider("同屏条数", "$count 条", count.toFloat(), 1f..7f, 5) { onCount(it.toInt()) }
                    StyleSlider("速度", "$speed", speed.toFloat(), 4f..12f, 7) { onSpeed(it.toInt()) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("弹幕背景", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        SafeSwitch(checked = background, onCheckedChange = onBackground)
                    }
                }
                Text(
                    "改动后需重启游戏助手作用域生效。",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun ExtraSwitchRow(
    key: String,
    title: String,
    summary: String,
    extra: Map<String, Boolean>,
    onExtra: (String, Boolean) -> Unit,
) {
    EnhanceSwitchRow(
        title = title,
        summary = summary,
        checked = extra[key] ?: false,
        onCheckedChange = { onExtra(key, it) },
    )
}

@Composable
private fun StyleSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
            Text(valueText, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 更多增强子页：云控、红点、推广、游戏列表、温度阈值、免打扰。 */
@Composable
private fun MoreEnhancePage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    cloudAll: Boolean,
    onCloudAll: (Boolean) -> Unit,
    noRed: Boolean,
    onNoRed: (Boolean) -> Unit,
    noPromo: Boolean,
    onNoPromo: (Boolean) -> Unit,
    forceGame: Boolean,
    onForceGame: (Boolean) -> Unit,
    tempLimit: Int,
    onTempLimit: (Int) -> Unit,
    tempUnlimited: Boolean,
    onTempUnlimited: (Boolean) -> Unit,
    disturbCount: Int,
    onDisturbCount: (Int) -> Unit,
    extra: Map<String, Boolean>,
    onExtra: (String, Boolean) -> Unit,
    maxLen: Int,
    onMaxLen: (Int) -> Unit,
    shieldWords: String,
    onShieldWords: (String) -> Unit,
    batterCount: Int,
    onBatterCount: (Int) -> Unit,
    batterInterval: Int,
    onBatterInterval: (Int) -> Unit,
    batterLong: Int,
    onBatterLong: (Int) -> Unit,
    comboCount: Int,
    onComboCount: (Int) -> Unit,
    comboRate: Int,
    onComboRate: (Int) -> Unit,
    floatDim: Int,
    onFloatDim: (Int) -> Unit,
    floatDelay: Int,
    onFloatDelay: (Int) -> Unit,
    panelBlurRadius: Int,
    onPanelBlurRadius: (Int) -> Unit,
    panelMaskAlpha: Int,
    onPanelMaskAlpha: (Int) -> Unit,
    panelGradientAlpha: Int,
    onPanelGradientAlpha: (Int) -> Unit,
    panelCornerRadius: Int,
    onPanelCornerRadius: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "更多增强")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EnhanceSwitchRow("云控全开", "游戏助手云端开关默认全部开启（影响面大，慎用）", cloudAll, onCloudAll)
                EnhanceSwitchRow("去除红点", "隐藏游戏助手里功能入口的红点提示", noRed, onNoRed)
                EnhanceSwitchRow("屏蔽推广", "拦截游戏助手的推广气泡与推荐弹窗", noPromo, onNoPromo)
                EnhanceSwitchRow("强制游戏列表", "让任意应用被游戏助手当成游戏处理", forceGame, onForceGame)
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(
                modifier = Modifier.animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                EnhanceSwitchRow(
                    "温度阈值无上限",
                    "不再触发游戏助手的温控提醒（温度阈值设为极大值）",
                    tempUnlimited,
                    onTempUnlimited,
                )
                AnimatedVisibility(
                    visible = !tempUnlimited,
                    enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) +
                        fadeIn(tween(220)),
                    exit = shrinkVertically(tween(240, easing = FastOutSlowInEasing)) +
                        fadeOut(tween(160)),
                ) {
                    StyleSlider("温度阈值", "$tempLimit°C", tempLimit.toFloat(), 35f..120f, 84) { onTempLimit(it.toInt()) }
                }
                StyleSlider("免打扰条数", "$disturbCount 条", disturbCount.toFloat(), 1f..20f, 18) { onDisturbCount(it.toInt()) }
                Text(
                    "温度阈值对应游戏助手的温控触发温度，开启「无上限」后不再提醒；免打扰条数是游戏模式屏蔽通知的条数上限。",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    "改动后需重启游戏助手作用域生效。",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ExtraSwitchRow("no_barrage_click", "禁止点击弹幕", "点弹幕直接穿透到游戏，回复和屏蔽按钮也不可用", extra, onExtra)
                ExtraSwitchRow("focus_notify", "全沉浸：允许下拉通知栏", "全沉浸模式下仍可下拉通知栏", extra, onExtra)
                ExtraSwitchRow("focus_no_mute", "全沉浸：禁止切换静音", "进入全沉浸时不切换为静音", extra, onExtra)
                ExtraSwitchRow("focus_no_dnd", "全沉浸：禁止强制免打扰", "沿用游戏免打扰设置，不屏蔽全部通知", extra, onExtra)
                ExtraSwitchRow("focus_no_clean", "全沉浸：禁止清理后台", "进入赛事沉浸时不结束后台应用", extra, onExtra)
                ExtraSwitchRow("focus_barrage", "全沉浸：保留弹幕通知", "进入全沉浸时不关闭弹幕", extra, onExtra)
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ExtraSwitchRow("all_game_voice", "允许所有游戏变声", "解除游戏变声的白名单与云控限制", extra, onExtra)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "换皮肤入口在这里",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Text(
                        "划开侧边栏 → 我的 → 右上角「个性化」",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
                ExtraSwitchRow("custom_skin", "解锁自定义全局皮肤", "打开游戏助手内置皮肤页（原为定制机型专用）", extra, onExtra)
                ExtraSwitchRow("no_root_check", "移除 Root 检测", "让游戏滤镜等安全检测不再因 Root 拦截", extra, onExtra)
                ExtraSwitchRow("low_batt_boost", "低电量仍开画质增强", "电量 ≤20% 时也放开超分 / 超帧 / 超高清", extra, onExtra)
                ExtraSwitchRow("sr_frame_both", "超分与超帧同开", "解除超级分辨率与超级帧率的互斥限制", extra, onExtra)
                ExtraSwitchRow("esports_focus", "解锁赛事沉浸模式", "解除设备与云控门槛", extra, onExtra)
                ExtraSwitchRow("gungod_all", "枪神模式全游戏可用", "解除枪神模式的游戏白名单限制", extra, onExtra)
                ExtraSwitchRow("st_anim_off", "关闭启动动画", "跳过启动动画特性初始化", extra, onExtra)
                ExtraSwitchRow("float_keep", "悬浮条不自动变暗", "延长悬浮条变暗延迟（待机长时间保持）", extra, onExtra)
                ExtraSwitchRow("float_click_panel", "单击悬浮条打开面板", "单击悬浮条直接打开游戏面板，这次点击不再传给下方的游戏", extra, onExtra)
                ExtraSwitchRow("panel_default_page", "记住面板默认页", "打开面板时沿用上次的页面", extra, onExtra)
                ExtraSwitchRow("hide_perf_dialog", "隐藏切换确认弹窗", "点选性能模式后直接切换，不弹确认窗", extra, onExtra)
                ExtraSwitchRow("hide_flash_anim", "隐藏闪电启动动画", "游戏闪电启动时不再显示动画", extra, onExtra)
                ExtraSwitchRow("panel_no_ad", "隐藏面板广告", "隐藏游戏助手中的面板广告位", extra, onExtra)
                ExtraSwitchRow("oneplus_feat", "解锁 OnePlus 特性", "放开 OnePlus 设备专属特性", extra, onExtra)
                ExtraSwitchRow("voice_vip", "解锁变声器会员", "解除变声器会员校验", extra, onExtra)
                ExtraSwitchRow("combo_entry", "显示「游戏指令」入口", "在工具列表加入游戏指令入口", extra, onExtra)
                ExtraSwitchRow("combo_whitelist", "解除游戏指令白名单限制", "解除云控黑名单与按游戏包名的白名单限制，所有游戏都能用游戏指令", extra, onExtra)
                ExtraSwitchRow("hummingbird_anim", "强制开启一加风驰游戏内核动画", "强制开启风驰游戏内核与 hyper boost 启动动画，解除机型/高刷/能力门槛", extra, onExtra)
                ExtraSwitchRow("gt_anim_block", "屏蔽真我性能引擎动画", "屏蔽真我机型进入游戏时播放的 GT 性能引擎全屏动画", extra, onExtra)
                ExtraSwitchRow("music_card_whitelist", "移除音乐卡片白名单", "移除游戏侧边栏控制音乐卡片的白名单限制", extra, onExtra)
                ExtraSwitchRow("panel_temp_display", "性能面板显示温度", "将性能面板顶部的电量替换为原厂温度读数", extra, onExtra)
                ExtraSwitchRow("toolbar_temp_display", "工具栏显示温度", "将工具栏顶部的电量替换为原厂温度读数", extra, onExtra)
                ExtraSwitchRow("dev_options_entry", "游戏助手开发者模式", "在游戏助手设置里连点版本号 5 次，打开内部调试选项", extra, onExtra)
                ExtraSwitchRow("fps_entry", "显示「射击辅助」入口", "在工具列表加入辅助准星入口", extra, onExtra)
                ExtraSwitchRow("focus_nav", "全沉浸：允许导航手势", "进入全沉浸时不再屏蔽导航手势和虚拟按键", extra, onExtra)
                ExtraSwitchRow("focus_whitelist", "全沉浸：允许运行应用", "全沉浸下允许白名单应用正常打开", extra, onExtra)
                ExtraSwitchRow("combo_alpha_zero", "允许按键完全透明", "指令和连点的按键不透明度可以调到 0", extra, onExtra)
                ExtraSwitchRow("b_auto_reply", "弹幕自动回复", "开启游戏助手的弹幕自动回复", extra, onExtra)
                ExtraSwitchRow("sidebar_unlock", "侧边栏应用不设上限", "解除侧边栏快捷应用最多 20 个的限制", extra, onExtra)
                ExtraSwitchRow("game_photo", "解锁游戏相机", "解除设备与云控门槛，开放游戏相机全部功能", extra, onExtra)
                ExtraSwitchRow("filter_vip", "解锁游戏滤镜会员", "游戏滤镜按会员处理，可自由使用", extra, onExtra)
                ExtraSwitchRow("net_vip", "解锁网络加速会员", "迅游网络加速按有效会员处理", extra, onExtra)
                ExtraSwitchRow("ace_label", "模式名显示为 ACE 模式", "把性能面板上的 Pro Gamer 改名为 ACE 模式", extra, onExtra)
                ExtraSwitchRow("ace_engine", "解锁 Ace Engine 三芯片功能", "开放增强网络、疾速触控与新版性能面板门槛", extra, onExtra)
                ExtraSwitchRow("ace_skin", "ACE 皮肤（伪装 realme 机型）", "放出 realme 专属 ACE 主题与 ACE ENGINE 标识，可能影响其它 realme 专属逻辑", extra, onExtra)
                ExtraSwitchRow("geek_panel", "极客性能面板", "均衡/节能模式下也能调 CPU/GPU 频率", extra, onExtra)
                ExtraSwitchRow("auto_hfr", "自动高刷模式", "解除机型门槛，任何机型都能开启", extra, onExtra)
                ExtraSwitchRow("eye_protect", "游戏护眼 / AI 护眼", "解除设备与云控门槛，护眼可在所有游戏使用", extra, onExtra)
                ExtraSwitchRow("no_bi", "屏蔽埋点上报", "拦截游戏助手的 BI 事件上报", extra, onExtra)
                ExtraSwitchRow("super_frame_all", "全应用超级帧率", "解除超帧的包名白名单与云控/设备门槛", extra, onExtra)
                Text(
                    "这些开关改动后需重启游戏助手作用域生效。",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StyleSlider("连点次数上限", "$batterCount 次", batterCount.toFloat(), 2f..100f, 97) { onBatterCount(it.toInt()) }
                StyleSlider("连点间隔上限", "${batterInterval}00ms", batterInterval.toFloat(), 1f..100f, 98) { onBatterInterval(it.toInt()) }
                StyleSlider("长按时长上限", "${batterLong}s", batterLong.toFloat(), 1f..60f, 58) { onBatterLong(it.toInt()) }
                // 滑块受 float 精度与范围限制，最大可输入到 2147483647
                var comboInput by remember { mutableStateOf(comboCount.toString()) }
                StyleSlider("指令次数上限", "$comboCount 次", comboCount.toFloat(), 999f..99999f, 89) { v ->
                    val n = v.toInt().coerceIn(999, 99999)
                    comboInput = n.toString()
                    onComboCount(n)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextField(
                        value = comboInput,
                        onValueChange = { t -> comboInput = t.filter { it.isDigit() }.take(10) },
                        modifier = Modifier.weight(1f),
                        label = "自定义次数（最大 2147483647）",
                        singleLine = true,
                    )
                    TextButton(
                        text = "应用",
                        onClick = {
                            val n = comboInput.toLongOrNull()?.coerceIn(1L, Int.MAX_VALUE.toLong())?.toInt()
                            if (n != null) {
                                comboInput = n.toString()
                                onComboCount(n.coerceAtLeast(999))
                            }
                        },
                    )
                }
                StyleSlider("指令执行速率上限", "${comboRate}x", comboRate.toFloat(), 1f..10f, 8) { onComboRate(it.toInt()) }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StyleSlider("悬浮条待机不透明度", "$floatDim%", floatDim.toFloat(), 10f..100f, 89) { onFloatDim(it.toInt()) }
                StyleSlider("悬浮条变暗延迟", "${floatDelay}秒", floatDelay.toFloat(), 0f..60f, 59) { onFloatDelay(it.toInt()) }
                StyleSlider("弹幕最大长度", if (maxLen == 0) "不限制" else "${maxLen}dp", maxLen.toFloat(), 0f..400f, 39) { v -> onMaxLen(if (v < 10f) 0 else v.toInt()) }
                TextField(
                    value = shieldWords,
                    onValueChange = onShieldWords,
                    modifier = Modifier.fillMaxWidth(),
                    label = "弹幕屏蔽词（逗号分隔）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
            }
        }
    }
}

/** 面板调整(测试) 子页：自定义悬浮面板的模糊、侧边渐变、遮罩透明度与圆角。 */
@Composable
private fun PanelAdjustPage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    extra: Map<String, Boolean>,
    onExtra: (String, Boolean) -> Unit,
    panelBlurRadius: Int,
    onPanelBlurRadius: (Int) -> Unit,
    panelMaskAlpha: Int,
    onPanelMaskAlpha: (Int) -> Unit,
    panelGradientAlpha: Int,
    onPanelGradientAlpha: (Int) -> Unit,
    panelCornerRadius: Int,
    onPanelCornerRadius: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "面板调整(测试)")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ExtraSwitchRow("panel_blur_custom", "自定义模糊效果", "自定义悬浮面板背景模糊强度", extra, onExtra)
                StyleSlider("面板模糊半径", "$panelBlurRadius", panelBlurRadius.toFloat(), 0f..600f, 599) { onPanelBlurRadius(it.toInt()) }
                ExtraSwitchRow("panel_edge_gradient", "自定义侧边渐变", "自定义悬浮面板侧边渐变透明度", extra, onExtra)
                StyleSlider("侧边渐变透明度", "$panelGradientAlpha%", panelGradientAlpha.toFloat(), 0f..100f, 99) { onPanelGradientAlpha(it.toInt()) }
                ExtraSwitchRow("panel_mask_alpha_custom", "自定义遮罩透明度", "自定义悬浮面板遮罩透明度", extra, onExtra)
                StyleSlider("遮罩透明度", "$panelMaskAlpha%", panelMaskAlpha.toFloat(), 0f..100f, 99) { onPanelMaskAlpha(it.toInt()) }
                ExtraSwitchRow("panel_corner_custom", "自定义圆角", "自定义悬浮面板圆角大小", extra, onExtra)
                StyleSlider("面板圆角", "${panelCornerRadius}dp", panelCornerRadius.toFloat(), 0f..80f, 78) { onPanelCornerRadius(it.toInt()) }
            }
        }
    }
}

@Composable
private fun EnhanceSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp)
            Text(summary, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        SafeSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 全部特性子页：逐项解锁游戏助手按设备能力/云控限制的功能。 *//** 全部特性子页：逐项解锁游戏助手按设备能力/云控限制的功能。 */
@Composable
private fun FeatureAllPage(
    bottomPad: androidx.compose.ui.unit.Dp,
    selectedIds: Set<String>,
    onSelectedIds: (Set<String>) -> Unit,
    onRestart: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "所有功能均为记忆式：首次因设备/云控限制会自动放开，你在游戏助手里关掉后会一直保持关闭。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        "已选 ${selectedIds.size}/${UnlockCatalog.items.size} 项，打开对应项即解锁该项特性。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            text = "全选",
                            onClick = { onSelectedIds(UnlockCatalog.allIds.toSet()) },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "清空",
                            onClick = { onSelectedIds(emptySet()) },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "重启",
                            onClick = onRestart,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        "改动后需重启游戏助手作用域生效；部分特性依赖本机没有的硬件，可能不显示或无效。",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        items(UnlockCatalog.items, key = { it.id }) { item ->
            val checked = item.id in selectedIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(item.label, fontSize = 14.sp)
                    Text(
                        item.desc,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                SafeSwitch(
                    checked = checked,
                    onCheckedChange = { on ->
                        val next = selectedIds.toMutableSet()
                        if (on) next.add(item.id) else next.remove(item.id)
                        onSelectedIds(next)
                    },
                )
            }
        }
    }
}

/** 弹幕通知：游戏助手弹幕通知扩展。 */
@Composable
private fun FeatureOnePage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    extEnabled: Boolean,
    onExtEnabled: (Boolean) -> Unit,
    selectedPkgs: Set<String>,
    onSelectedPkgs: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var userInfo by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { loadAppsAllUsers(context) }
        apps = result.first
        userInfo = result.second
        loaded = true
        uiLog("barrage apps loaded: ${apps.size} $userInfo")
    }
    // 先按“系统应用开关 + 搜索词”过滤出匹配集
    val matched = remember(query, apps, showSystem) {
        val q = query.trim().lowercase()
        apps.filter { app ->
            (showSystem || !app.isSystem) &&
                (q.isEmpty() || app.label.lowercase().contains(q) || app.pkg.lowercase().contains(q))
        }
    }
    // 勾选的优先显示；全部匹配项交给 LazyColumn 懒加载，只渲染可见行
    val shown = remember(matched, selectedPkgs) {
        matched.sortedWith(
            compareByDescending<AppEntry> { it.pkg in selectedPkgs }
                .thenBy { it.label.lowercase() }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SmallTitle(text = "弹幕通知扩展") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("启用弹幕通知扩展", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "游戏助手原本只支持微信、QQ、短信；开启后下方勾选的应用的通知也会进入弹幕。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        SafeSwitch(checked = extEnabled, onCheckedChange = { onExtEnabled(it) })
                    }
                    Text(
                        "注意：游戏助手自身的「弹幕通知」总开关仍需打开；改动后请在设置页右上角重启作用域。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        item { SmallTitle(text = "选择应用") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "搜索应用名或包名",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    // 系统应用过滤开关（默认不显示系统应用）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSystem = !showSystem }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            state = if (showSystem) ToggleableState.On else ToggleableState.Off,
                            onClick = null,
                        )
                        Column(Modifier.weight(1f)) {
                            Text("显示系统应用", fontSize = 14.sp)
                            Text(
                                "不勾选时只显示普通应用，不检测系统应用",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    // 全选勾选框：作用于当前筛选结果；全部已选时显示为勾选态，再点取消
                    val allSelected = matched.isNotEmpty() && matched.all { it.pkg in selectedPkgs }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = selectedPkgs.toMutableSet()
                                if (allSelected) {
                                    matched.forEach { next.remove(it.pkg) }
                                } else {
                                    matched.forEach { next.add(it.pkg) }
                                }
                                onSelectedPkgs(next)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            state = if (allSelected) ToggleableState.On else ToggleableState.Off,
                            onClick = null,
                        )
                        Text("全选", fontSize = 14.sp)
                    }
                    Text(
                        when {
                            !loaded -> "正在读取已安装应用（含多用户）…"
                            query.isBlank() -> "共 ${matched.size} 个应用，已选 ${selectedPkgs.size} 个"
                            else -> "匹配 ${matched.size} 个应用"
                        },
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            item {
                Text(
                    if (!loaded) "正在读取已安装应用…"
                    else if (query.isBlank()) "未检测到应用"
                    else "没有匹配的应用",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            items(shown, key = { it.pkg }) { app ->
                FeatureOneAppRow(
                    app = app,
                    checked = app.pkg in selectedPkgs,
                    rowModifier = Modifier.animateItem(),
                    onToggle = { pkg ->
                        val next = selectedPkgs.toMutableSet()
                        if (pkg in next) next.remove(pkg) else next.add(pkg)
                        onSelectedPkgs(next)
                    },
                )
            }
        }
    }
}

/** 功能一里的应用行：选中时模拟被“抬起”，随列表位移动画上移，再落回。 */
@Composable
private fun FeatureOneAppRow(
    app: AppEntry,
    checked: Boolean,
    rowModifier: Modifier,
    onToggle: (String) -> Unit,
) {
    val lift = remember { Animatable(0f) }
    val density = LocalDensity.current
    var first by remember { mutableStateOf(true) }
    // 勾选状态变化时播放：抬起 → 跟着重排滑上去 → 落下
    LaunchedEffect(checked) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        lift.snapTo(0f)
        lift.animateTo(1f, tween(150, easing = FastOutSlowInEasing))
        delay(220)
        lift.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        )
    }
    val primary = MiuixTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(rowModifier)
            .graphicsLayer {
                val p = lift.value
                cameraDistance = 16f * density.density
                rotationX = -16f * p
                scaleX = 1f + 0.07f * p
                scaleY = 1f + 0.07f * p
                translationY = -10.dp.toPx() * p
                shadowElevation = 12.dp.toPx() * p
                shape = RoundedCornerShape(16.dp)
                clip = false
            }
            .drawBehind {
                val p = lift.value
                if (p > 0.01f) {
                    drawRoundRect(
                        color = primary.copy(alpha = 0.14f * p),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                    )
                }
            }
            .clickable { onToggle(app.pkg) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Checkbox(
            state = if (checked) ToggleableState.On else ToggleableState.Off,
            onClick = null,
        )
        AppIcon(app.pkg)
        Column(Modifier.weight(1f)) {
            Text(app.label, fontSize = 14.sp)
            Text(
                "${app.pkg} · 用户 ${app.users.joinToString("、")}" +
                    if (app.isSystem) " · 系统" else "",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 设置页：导航设置 + 预览 + 模块信息（主题设置移到独立子页）。 */
@Composable
private fun SettingsPage(
    prefs: SharedPreferences,
    enabled: Boolean,
    modeLabel: String,
    perfLabel: String,
    navStyle: Int,
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    onNavStyle: (Int) -> Unit,
    navDisplay: Int,
    onNavDisplay: (Int) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val verName = remember {
        try {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
                .versionName ?: "?"
        } catch (_: Throwable) {
            "?"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "外观")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenTheme() }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("主题设置", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "颜色模式、动态取色、主题色、调色板",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = "进入主题设置",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        SmallTitle(text = "导航")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("导航样式", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                ModeSegmentedControl(
                    labels = listOf("经典底栏", "悬浮胶囊", "毛玻璃", "液态玻璃"),
                    selected = navStyle.coerceIn(0, 3),
                    onSelected = { onNavStyle(it) },
                )
                Spacer(Modifier.height(4.dp))
                Text("图标显示方式（所有导航样式）", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                ModeSegmentedControl(
                    labels = listOf("图标+文字", "仅图标", "选中显字"),
                    selected = navDisplay.coerceIn(0, 2),
                    onSelected = { onNavDisplay(it) },
                )
            }
        }

        SmallTitle(text = "模块")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusRow("版本", "$verName · 适配游戏助手 11.4.0 / 11.3.3 / 11.3.1")
                StatusRow("作用域", "com.oplus.games")
                StatusRow("当前开关", if (enabled) "已启用" else "已停用")
                StatusRow("模式标签", if (modeLabel == "burn") "燃模式" else "X 模式")
                StatusRow("性能档", when (perfLabel) { "perf" -> "性能模式"; "gt" -> "GT 模式 ★最强"; else -> "电竞" })
            }
        }

        SmallTitle(text = "其它")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            MoreEntryRow(
                title = "关于",
                summary = "版本信息、作者酷安主页",
                onClick = onOpenAbout,
            )
        }
    }
}

/** 关于子页：版本信息与作者酷安主页。 */
@Composable
private fun AboutPage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
) {
    val context = LocalContext.current
    val verName = remember {
        try {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
                .versionName ?: "?"
        } catch (_: Throwable) {
            "?"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "关于")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusRow("版本", "$verName · 适配游戏助手 11.4.0 / 11.3.3 / 11.3.1")
                StatusRow("作用域", "com.oplus.games")
                StatusRow("开发方式", "本应用由 AI 辅助开发")
                Text(
                    "仅完整适配 11.4.0、11.3.3、11.3.1，其他版本部分功能可能不生效。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            MoreEntryRow(
                title = "作者酷安主页",
                summary = "点击跳转到酷安主页",
                onClick = {
                    try {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.coolapk.com/u/39409452"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                        uiLog("open author link: coolapk/39409452")
                    } catch (t: Throwable) {
                        Toast.makeText(context, "没有可打开链接的应用", Toast.LENGTH_SHORT).show()
                        uiLog("open author link failed: $t")
                    }
                },
            )
        }
    }
}

/** 主题设置子页：颜色模式、动态取色、主题色、调色板、预览、恢复默认。 */
@Composable
private fun ThemeSettingsPage(
    bottomPad: androidx.compose.ui.unit.Dp,
    scrollState: ScrollState,
    themeMode: Int,
    onThemeMode: (Int) -> Unit,
    monet: Boolean,
    onMonet: (Boolean) -> Unit,
    themeSeed: Int,
    onThemeSeed: (Int) -> Unit,
    themeStyle: Int,
    onThemeStyle: (Int) -> Unit,
    themeSpec: Int,
    onThemeSpec: (Int) -> Unit,
    onResetTheme: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "外观")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("颜色模式", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                ModeSegmentedControl(
                    labels = listOf("跟随系统", "浅色", "深色"),
                    selected = themeMode.coerceIn(0, 2),
                    onSelected = { onThemeMode(it) },
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("动态取色（Material You）", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "开启后跟随系统壁纸取色；关闭时使用下方所选主题色或原始配色",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    SafeSwitch(checked = monet, onCheckedChange = { onMonet(it) })
                }
            }
        }

        SmallTitle(text = "主题色")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // 原始配色（并非一个色值，只是表示回到 Miuix 默认配色）
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MiuixTheme.colorScheme.surfaceContainerHighest)
                                .border(
                                    if (themeSeed == 0) 3.dp else 1.dp,
                                    if (themeSeed == 0) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.outline,
                                    RoundedCornerShape(50),
                                )
                                .clickable { onThemeSeed(0) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("初始", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                    ThemeSeedSwatch(
                        selected = themeSeed == 0xFF6750A4.toInt(),
                        color = Color(0xFF6750A4),
                        onClick = { onThemeSeed(0xFF6750A4.toInt()) },
                    )
                    ThemeSeedSwatch(
                        selected = themeSeed == 0xFF2196F3.toInt(),
                        color = Color(0xFF2196F3),
                        onClick = { onThemeSeed(0xFF2196F3.toInt()) },
                    )
                    ThemeSeedSwatch(
                        selected = themeSeed == 0xFF4CAF50.toInt(),
                        color = Color(0xFF4CAF50),
                        onClick = { onThemeSeed(0xFF4CAF50.toInt()) },
                    )
                    ThemeSeedSwatch(
                        selected = themeSeed == 0xFFFF9800.toInt(),
                        color = Color(0xFFFF9800),
                        onClick = { onThemeSeed(0xFFFF9800.toInt()) },
                    )
                    ThemeSeedSwatch(
                        selected = themeSeed == 0xFFF44336.toInt(),
                        color = Color(0xFFF44336),
                        onClick = { onThemeSeed(0xFFF44336.toInt()) },
                    )
                }
                Text(
                    "初始 = 回到 Miuix 默认配色；选色块 = 用该色生成配色",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        SmallTitle(text = "调色板")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("调色板风格（作用于主题色）", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                PaletteStyleGrid(styleIdx = themeStyle, onStyle = onThemeStyle)
                Spacer(Modifier.height(4.dp))
                Text("色彩规范（作用于主题色）", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                ModeSegmentedControl(
                    labels = listOf("2021", "2025"),
                    selected = themeSpec.coerceIn(0, 1),
                    onSelected = { onThemeSpec(it) },
                )
            }
        }

        SmallTitle(text = "预览")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            var previewSwitch by remember { mutableStateOf(true) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("示例开关", modifier = Modifier.weight(1f), fontSize = 15.sp)
                SafeSwitch(checked = previewSwitch, onCheckedChange = { previewSwitch = it })
            }
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = "示例按钮",
                onClick = { },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        TextButton(
            text = "恢复原始配色",
            onClick = { onResetTheme() },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 主题色圆形色块。 */
@Composable
private fun ThemeSeedSwatch(
    selected: Boolean,
    color: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(50))
            .background(color)
            .then(
                if (selected) {
                    Modifier.border(3.dp, MiuixTheme.colorScheme.primary, RoundedCornerShape(50))
                } else {
                    Modifier
                }
            )
            .clickable { onClick() },
    )
}

/** 主题色圆形色块。 */
@Composable
private fun ThemeSeedSwatch(
    index: Int,
    selected: Boolean,
    color: Color,
    caption: String? = null,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
                .then(
                    if (selected) {
                        Modifier.border(3.dp, MiuixTheme.colorScheme.primary, RoundedCornerShape(50))
                    } else {
                        Modifier
                    }
                )
                .clickable { onClick() },
        )
        if (caption != null) {
            Spacer(Modifier.height(2.dp))
            Text(caption, fontSize = 9.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

/** 10 种调色板风格的网格选择。 */
@Composable
private fun PaletteStyleGrid(styleIdx: Int, onStyle: (Int) -> Unit) {
    val names = listOf("色调", "中性", "鲜艳", "表现力", "彩虹", "果缤纷", "黑白", "保真", "内容", "质感")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.chunked(4).forEachIndexed { rowIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEachIndexed { colIdx, name ->
                    val idx = rowIdx * 4 + colIdx
                    val selected = styleIdx == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.surfaceContainerHighest
                            )
                            .clickable { onStyle(idx) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = name,
                            fontSize = 13.sp,
                            color = if (selected) MiuixTheme.colorScheme.onPrimary
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                // 最后一行不足 4 个时补空位保持对齐
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 悬浮胶囊里的导航项：按图标显示方式决定是否显示文字。 */
@Composable
private fun NavItemWithLabel(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
) {
    val tint = if (selected) MiuixTheme.colorScheme.primary
    else MiuixTheme.colorScheme.onSurfaceContainer
    Column(
        modifier = Modifier
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                indication = null,
                interactionSource = null,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        if (showLabel) {
            Spacer(Modifier.height(1.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
                color = tint,
            )
        }
    }
}

/** 底部悬浮导航层：页面内容从它后面穿过，手势条区域不垫底。 */
@Composable
private fun BottomNavOverlay(
    page: Int,
    onPage: (Int) -> Unit,
    navStyle: Int,
    navDisplay: Int,
    backdrop: Backdrop?,
) {
    val pages = listOf(
        Triple("游戏助手", MiuixIcons.Symbol.GameConsole.toImageVector(), 0),
        Triple("弹幕通知", MiuixIcons.Symbol.Notifications.toImageVector(), 1),
        Triple("更多", MiuixIcons.Symbol.More.toImageVector(), 2),
        Triple("设置", MiuixIcons.Symbol.Settings.toImageVector(), 3),
    )
    val density = LocalDensity.current
    val bottomInsetDp = with(density) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val blurActive = backdrop != null && isRuntimeShaderSupported()
    val floatingShape = RoundedCornerShape(50.dp)
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val context = LocalContext.current
    // 点击导航换页时给一次震动反馈
    val navClick: (Int) -> Unit = { idx ->
        vibrateOnce(context)
        onPage(idx)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Crossfade(targetState = navStyle * 10 + navDisplay, animationSpec = tween(220), label = "navStyleFade") { key ->
            val style = key / 10
            when (style) {
                1 -> {
                    FloatingNavigationBar(
                        defaultWindowInsetsPadding = false,
                        color = MiuixTheme.colorScheme.surfaceContainer,
                    ) {
                        pages.forEach { (label, icon, idx) ->
                            val selected = page == idx
                            val showLabel = when (navDisplay) {
                                1 -> false
                                2 -> selected
                                else -> true
                            }
                            if (navDisplay == 1) {
                                FloatingNavigationBarItem(
                                    selected = selected,
                                    onClick = { navClick(idx) },
                                    icon = icon,
                                    label = label,
                                )
                            } else {
                                NavItemWithLabel(
                                    selected = selected,
                                    onClick = { navClick(idx) },
                                    icon = icon,
                                    label = label,
                                    showLabel = showLabel,
                                )
                            }
                        }
                    }
                }
                2 -> {
                    // 毛玻璃：原版 Miuix GlassNavigationBar（玻璃面板 + 流体指示器）
                    val items = remember(pages, navDisplay, page) {
                        pages.mapIndexed { idx, (label, icon, _) ->
                            val showLabel = when (navDisplay) {
                                1 -> false
                                2 -> idx == page
                                else -> true
                            }
                            GlassNavigationItem(
                                icon = icon,
                                label = if (showLabel) label else null,
                                contentDescription = label,
                            )
                        }
                    }
                    GlassNavigationBar(
                        items = items,
                        selectedIndex = page,
                        onSelect = { navClick(it) },
                        backdrop = if (blurActive) backdrop else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        defaultWindowInsetsPadding = false,
                    )
                }
                3 -> {
                    // 液态玻璃：KernelSU / Miuix 模板 FloatingBottomBar（背景模糊 + 折射 + 按压回弹 + 拖动吸附）
                    if (backdrop != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            FloatingBottomBar(
                                selectedIndex = page,
                                onSelected = { navClick(it) },
                                backdrop = backdrop,
                                tabsCount = pages.size,
                                isBlurEnabled = blurActive,
                                modifier = Modifier.padding(start = 28.dp, end = 28.dp),
                            ) { activateTab ->
                                pages.forEachIndexed { idx, (label, icon, _) ->
                                    FloatingBottomBarItem(
                                        selected = page == idx,
                                        onClick = { activateTab(idx) },
                                        modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                                    ) {
                                        val showLabel = when (navDisplay) {
                                            1 -> false
                                            2 -> page == idx
                                            else -> true
                                        }
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                        )
                                        if (showLabel) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Visible,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // 设备不支持 runtime shader 时退回普通悬浮胶囊
                        FloatingNavigationBar(
                            defaultWindowInsetsPadding = false,
                            color = MiuixTheme.colorScheme.surfaceContainer,
                        ) {
                            pages.forEach { (label, icon, idx) ->
                                val selected = page == idx
                                val showLabel = when (navDisplay) {
                                    1 -> false
                                    2 -> selected
                                    else -> true
                                }
                                if (navDisplay == 1) {
                                    FloatingNavigationBarItem(
                                        selected = selected,
                                        onClick = { navClick(idx) },
                                        icon = icon,
                                        label = label,
                                    )
                                } else {
                                    NavItemWithLabel(
                                        selected = selected,
                                        onClick = { navClick(idx) },
                                        icon = icon,
                                        label = label,
                                        showLabel = showLabel,
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    // 经典底栏：只按钮那一行有底色，外层透明
                    NavigationBar(
                        color = MiuixTheme.colorScheme.surface,
                        showDivider = true,
                        defaultWindowInsetsPadding = false,
                        mode = when (navDisplay) {
                            1 -> NavigationBarDisplayMode.IconOnly
                            2 -> NavigationBarDisplayMode.IconWithSelectedLabel
                            else -> NavigationBarDisplayMode.IconAndText
                        },
                    ) {
                        pages.forEach { (label, icon, idx) ->
                            NavigationBarItem(
                                selected = page == idx,
                                onClick = { navClick(idx) },
                                icon = icon,
                                label = label,
                            )
                        }
                    }
                }
            }
        }
        // 手势条那一条：用 max(24dp, 手势条高度) 对齐 Miuix 默认底栏高度。
        // 经典底栏铺不透明底；悬浮/玻璃样式保持透明让内容透出。
        val spacerH = maxOf(bottomInsetDp, 24.dp)
        if (navStyle == 0) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(spacerH)
                    .background(MiuixTheme.colorScheme.surface)
            )
        } else {
            Spacer(Modifier.height(spacerH))
        }
    }
}

/**
 * 防误触开关：只有原地轻点才切换，滑动页面不会误触；
 * 手指按在开关上时事件被消费，不会带动页面滚动。
 */
@Composable
private fun SafeSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                var moved = false
                var released = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ch.consume()
                    if (!ch.pressed) {
                        released = true
                        break
                    }
                    val dx = kotlin.math.abs(ch.position.x - down.position.x)
                    val dy = kotlin.math.abs(ch.position.y - down.position.y)
                    if (dx > viewConfiguration.touchSlop || dy > viewConfiguration.touchSlop) {
                        moved = true
                    }
                }
                if (released && !moved) {
                    val next = !currentChecked
                    haptic.performHapticFeedback(
                        if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                    )
                    uiLog("switch -> $next")
                    currentOnCheckedChange(next)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        // onCheckedChange = null 时 Miuix Switch 只做渲染，不带 draggable/toggleable 手势
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.weight(0.32f),
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            value,
            modifier = Modifier.weight(0.68f),
            fontSize = 13.sp,
        )
    }
}


/**
 * 把 UI 里的设置同步到系统属性，供游戏助手进程读取。
 *
 * 游戏助手是 priv_app 域，读不到本应用的私有 prefs，因此 hook 端读取
 * persist.gameshook.enabled / persist.gameshook.burn 这两个系统属性。
 */
/** 延迟合并同步：勾选/全选时不要每次立即起 su 进程，250ms 内的连续改动只同步一次。 */
private val syncHandler = android.os.Handler(android.os.Looper.getMainLooper())
@Volatile private var pendingEnabled = true
@Volatile private var pendingBurn = true
@Volatile private var pendingPerf = "esports"
@Volatile private var syncPending = false
private val syncRunnable = Runnable {
    syncPending = false
    syncSettingsToSystem(pendingEnabled, pendingBurn, pendingPerf)
}

private fun scheduleSettingsSync(enabled: Boolean, burn: Boolean, perfLabel: String) {
    pendingEnabled = enabled
    pendingBurn = burn
    pendingPerf = perfLabel
    if (!syncPending) {
        syncPending = true
    }
    syncHandler.removeCallbacks(syncRunnable)
    syncHandler.postDelayed(syncRunnable, 250)
}

private fun syncSettingsToSystem(enabled: Boolean, burn: Boolean, perfLabel: String) {
    Thread {
        try {
            val prefs = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val unlockIds = (prefs.getStringSet("unlock_ids", emptySet()) ?: emptySet())
                .filter { it.matches(Regex("[A-Za-z0-9_]+")) }
                .sorted()
                .joinToString(",")
            val unlockAny = unlockIds.isNotEmpty()
            val bStyleOn = prefs.getBoolean("bstyle_on", false)
            val bStyleEntry = prefs.getBoolean("bstyle_entry", false)
            val bAlpha = prefs.getInt("b_alpha", 90)
            val bCount = prefs.getInt("b_count", 3)
            val bSpeed = prefs.getInt("b_speed", 6)
            val bBg = prefs.getBoolean("b_bg", false)
            val cloudAll = prefs.getBoolean("cloud_all", false)
            val noRed = prefs.getBoolean("no_red", false)
            val noPromo = prefs.getBoolean("no_promo", false)
            val forceGame = prefs.getBoolean("force_game", false)
            val tempLimit = prefs.getInt("temp_limit", 43)
            val tempUnlimited = prefs.getBoolean("temp_unlimited", false)
            val disturbCount = prefs.getInt("disturb_count", 10)
            val extraKeys = listOf(
                "no_barrage_click", "focus_notify", "focus_no_mute", "focus_no_dnd",
                "focus_no_clean", "focus_barrage", "all_game_voice", "custom_skin",
                "no_root_check", "low_batt_boost", "esports_focus", "gungod_all",
                "st_anim_off", "sr_frame_both", "float_keep", "float_click_panel",
                "panel_default_page", "hide_perf_dialog", "hide_flash_anim",
                "panel_no_ad", "oneplus_feat",
                "voice_vip", "combo_entry", "fps_entry", "focus_nav", "focus_whitelist",
                "combo_alpha_zero", "b_auto_reply", "sidebar_unlock", "game_photo", "filter_vip", "net_vip", "ace_label", "ace_engine", "ace_skin", "geek_panel", "auto_hfr", "eye_protect", "no_bi", "super_frame_all",
                "combo_whitelist", "hummingbird_anim",
                "panel_blur_custom", "panel_edge_gradient", "panel_mask_alpha_custom", "panel_corner_custom",
                "gt_anim_block", "music_card_whitelist", "panel_temp_display", "toolbar_temp_display",
                "dev_options_entry",
            )
            val extraStr = extraKeys.joinToString("") {
                "\\n$it=" + (if (prefs.getBoolean(it, false)) "1" else "0")
            }
            val numDefaults = mapOf(
                "b_max_len" to 0, "batter_count" to 8, "batter_interval" to 10,
                "batter_long" to 15, "combo_count" to 999, "combo_rate" to 3,
                "float_dim" to 100, "float_delay" to 5,
                "panel_blur_radius" to 240, "panel_mask_alpha" to 100,
                "panel_gradient_alpha" to 60, "panel_corner_radius" to 25,
            )
            val numCfg = numDefaults.entries.joinToString("") { (k, def) ->
                "\\n$k=" + prefs.getInt(k, def)
            }
            val shieldWords = (prefs.getString("b_shield_words", "") ?: "")
                .replace("\n", " ").replace("=", " ").take(500)
                .takeIf { it.matches(Regex("[a-z0-9-]{1,40}")) } ?: "no-skin"
            val barrageExt = prefs.getBoolean("barrage_ext", false)
            val pkgs = (prefs.getStringSet("barrage_pkgs", emptySet()) ?: emptySet())
                .filter { it.matches(Regex("[A-Za-z0-9._-]+")) }
                .sorted()
                .joinToString(",")
            val cmd = "setprop persist.gameshook.enabled " + (if (enabled) "1" else "0") +
                "; setprop persist.gameshook.burn " + (if (burn) "1" else "0") +
                "; setprop persist.gameshook.perflabel " + perfLabel +
                "; setprop persist.gameshook.barrageext " + (if (barrageExt) "1" else "0") +
                "; setprop persist.gameshook.unlockall " + (if (unlockAny) "1" else "0") +
                "; d=/sdcard/Android/data/com.oplus.games/files; mkdir -p \$d" +
                "; printf 'enabled=" + (if (enabled) "1" else "0") + "\\nburn_mode=" + (if (burn) "1" else "0") +
                "\\nperf_label=" + perfLabel + "\\nunlock_all=" + (if (unlockAny) "1" else "0") +
                "\\nunlock_ids=" + unlockIds +
                "\\nbarrage_ext=" + (if (barrageExt) "1" else "0") +
                "\\nbarrage_pkgs=" + pkgs +
                "\\nbstyle_on=" + (if (bStyleOn) "1" else "0") +
                "\\nbstyle_entry=" + (if (bStyleEntry) "1" else "0") +
                "\\nb_alpha=" + bAlpha + "\\nb_count=" + bCount + "\\nb_speed=" + bSpeed +
                "\\nb_bg=" + (if (bBg) "1" else "0") +
                "\\ncloud_all=" + (if (cloudAll) "1" else "0") +
                "\\nno_red=" + (if (noRed) "1" else "0") +
                "\\nno_promo=" + (if (noPromo) "1" else "0") +
                "\\nforce_game=" + (if (forceGame) "1" else "0") +
                "\\ntemp_limit=" + tempLimit +
                "\\ntemp_unlimited=" + (if (tempUnlimited) "1" else "0") +
                "\\ndisturb_count=" + disturbCount + extraStr +
                "\\nb_shield_words=" + shieldWords + numCfg + "\\n' > \$d/hook_settings.txt" +
                "; chmod 666 \$d/hook_settings.txt"
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val rc = p.waitFor()
            Log.i("GamesHookUI", "sync settings rc=$rc enabled=$enabled burn=$burn perf=$perfLabel barrageExt=$barrageExt pkgs=${pkgs.count { it == ',' } + if (pkgs.isEmpty()) 0 else 1}")
        } catch (t: Throwable) {
            Log.e("GamesHookUI", "sync settings failed: $t")
        }
    }.start()
}

/** 重启作用域：通过 su 强制停止游戏助手，让 LSPosed 重新加载模块与设置。 */
private fun restartScope() {
    uiLog("restart clicked")
    try {
        val cmd = arrayOf("su", "-c", "am force-stop com.oplus.games")
        val rc = Runtime.getRuntime().exec(cmd).waitFor()
        uiLog("force-stop rc=$rc")
        Toast.makeText(
            appContext,
            if (rc == 0) "已重启作用域：游戏助手已停止，请重新打开" else "重启命令返回 $rc",
            Toast.LENGTH_SHORT,
        ).show()
    } catch (t: Throwable) {
        uiLog("restart failed: $t")
        Toast.makeText(appContext, "重启失败：" + t.message, Toast.LENGTH_LONG).show()
    }
}

/** 把 UI 操作写到 app 外部目录的 ui.log，方便排查点击无反应。 */
private fun uiLog(msg: String) {
    try {
        val dir = appContext.getExternalFilesDir(null) ?: return
        if (!dir.exists()) dir.mkdirs()
        val f = java.io.File(dir, "ui.log")
        java.io.FileWriter(f, true).use {
            it.write(java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date()) + " " + msg + "\n")
        }
        Log.i("GamesHookUI", msg)
    } catch (_: Throwable) {
    }
}

/** 长条 + 底色胶囊滑块的 N 选一控件：点哪段胶囊就滑到哪段，长按膨胀后可拖动。 */
@Composable
private fun ModeSegmentedControl(labels: List<String>, selected: Int, onSelected: (Int) -> Unit) {
    // 暗一点的底槽，把 X 模式 / 燃模式 两段框在同一个胶囊里
    val trackColor = MiuixTheme.colorScheme.surfaceContainerHighest
    val thumbColor = MiuixTheme.colorScheme.primary
    val selectedTextColor = MiuixTheme.colorScheme.onPrimary
    val unselectedTextColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val context = LocalContext.current
    val density = LocalDensity.current
    var inflated by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(trackColor),
    ) {
        val margin = 4.dp
        val count = labels.size.coerceAtLeast(1)
        val itemWidth = (maxWidth - margin * 2) / count
        val itemWidthPx = with(density) { itemWidth.toPx() }
        val marginPx = with(density) { margin.toPx() }
        val trackPx = with(density) { maxWidth.toPx() }
        val segWidthPx = trackPx / count
        // 胶囊从 margin 处到右边 margin 处，可移动距离 = 总宽 - 2*margin - 胶囊宽
        val maxTravelPx = trackPx - marginPx * 2f - itemWidthPx

        // 胶囊滑块位置：拖动时跟手，松手后弹簧动画吸附到选中项
        val settledOffsetPx = itemWidthPx * selected.coerceIn(0, count - 1)
        val animatedOffsetPx by animateFloatAsState(
            targetValue = if (dragging) dragOffsetPx else settledOffsetPx,
            // 拖动时也走弹簧平滑：长按换位置时不会瞬移，而是快速滑过去；
            // 手指移动目标不断更新，胶囊会柔和地跟随手指。
            animationSpec = if (dragging) spring(
                dampingRatio = 0.85f,
                stiffness = Spring.StiffnessHigh,
            ) else spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "thumbOffsetPx",
        )
        // 长按/拖动时胶囊膨胀（更快的反应，轻微回弹）
        val scale by animateFloatAsState(
            targetValue = if (inflated || dragging) 1.08f else 1f,
            animationSpec = spring(
                dampingRatio = 0.55f,
                stiffness = Spring.StiffnessHigh,
            ),
            label = "thumbScale",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset((marginPx + animatedOffsetPx).roundToInt(), marginPx.roundToInt()) }
                .width(itemWidth)
                .height(42.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(21.dp))
                .background(thumbColor),
        )
        // 胶囊左右边界（含膨胀缩放）
        val thumbLeftPx = marginPx + animatedOffsetPx - itemWidthPx * (scale - 1f) / 2f
        val thumbRightPx = marginPx + animatedOffsetPx + itemWidthPx + itemWidthPx * (scale - 1f) / 2f
        Row(
            modifier = Modifier.fillMaxSize(),
        ) {
            labels.forEachIndexed { index, label ->
                // 两层文字：底层是未选中色，上层是选中色，但只按胶囊覆盖的像素范围裁剪绘制。
                // Row 里两段各占底槽宽度的一半（maxWidth/2），裁剪坐标要按实际段宽算，
                // 否则右侧那段会错位到 margin 处，看起来右边覆盖范围偏宽。
                val segStartPx = index * segWidthPx
                val clipLeft = (thumbLeftPx - segStartPx).coerceIn(0f, segWidthPx)
                val clipRight = (thumbRightPx - segStartPx).coerceIn(0f, segWidthPx)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = unselectedTextColor,
                    )
                    if (clipRight > clipLeft) {
                        Text(
                            text = label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawWithContent {
                                    clipRect(
                                        left = clipLeft,
                                        top = 0f,
                                        right = clipRight,
                                        bottom = size.height,
                                    ) {
                                        this@drawWithContent.drawContent()
                                    }
                                },
                            textAlign = TextAlign.Center,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = selectedTextColor,
                        )
                    }
                }
            }
        }
        // 手势层：点按切换、长按膨胀+震动、按住拖动滑块（胶囊中心始终跟手）。
        // 纵向滑动（滚动页面）时不拦截事件：手指上下滑超过 slop 就放弃本次手势，让页面正常滚动。
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(itemWidthPx, selected, labels) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        var lastX = downX
                        val startThumbPx = itemWidthPx * selected.coerceIn(0, count - 1)
                        var cur = startThumbPx
                        var longPressed = false
                        var startedDrag = false
                        // 把手指位置换算成胶囊左边偏移（胶囊中心对准手指）
                        fun followX(x: Float): Float =
                            (x - itemWidthPx / 2f).coerceIn(0f, maxTravelPx)

                        // 快速长按：160ms 就膨胀（系统默认 ~500ms 太慢）
                        val lpT = 160L
                        val downTime = System.currentTimeMillis()
                        val slop = viewConfiguration.touchSlop
                        var cancel = false
                        // 等待：长按超时 / 横向滑动超 slop / 纵向滑动超 slop / 抬手
                        while (true) {
                            val remaining = lpT - (System.currentTimeMillis() - downTime)
                            val ev = if (remaining > 0) withTimeoutOrNull(remaining) { awaitPointerEvent() } else null
                            if (ev == null) {
                                longPressed = true
                                inflated = true
                                dragging = true
                                // 长按在哪里就让胶囊滑到哪里（不是从当前选中位置开始拖）
                                cur = followX(lastX)
                                dragOffsetPx = cur
                                vibrateOnce(context)
                                break
                            }
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            lastX = ch.position.x
                            val dx = ch.position.x - downX
                            val dy = ch.position.y - down.position.y
                            if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                                // 纵向滑动：放弃，不消费事件，页面正常滚动
                                cancel = true
                                break
                            }
                            if (!ch.pressed) {
                                if (kotlin.math.abs(dx) <= slop && kotlin.math.abs(dy) <= slop) {
                                    val idx = ((downX / segWidthPx).toInt()).coerceIn(0, count - 1)
                                    inflated = false
                                    dragging = false
                                    if (idx != selected) vibrateOnce(context)
                                    onSelected(idx)
                                }
                                return@awaitEachGesture
                            }
                            if (kotlin.math.abs(dx) > slop) {
                                ch.consume()
                                startedDrag = true
                                dragging = true
                                cur = followX(ch.position.x)
                                dragOffsetPx = cur
                                break
                            }
                        }
                        if (cancel) {
                            inflated = false
                            dragging = false
                            return@awaitEachGesture
                        }
                        if (!longPressed && !startedDrag) {
                            inflated = false
                            dragging = false
                            return@awaitEachGesture
                        }
                        // 拖动：胶囊中心跟随手指，限制在底槽范围内。
                        // 如果拖到一半手指改成纵向滑（想滚页面），就放弃本次操作，不改变选中项。
                        val downY = down.position.y
                        var dragCancel = false
                        // 胶囊当前占用位置对应的段索引（松手时才提交，取消时不改）
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            val dx = ch.position.x - downX
                            val dy = ch.position.y - downY
                            if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                                dragCancel = true
                                break
                            }
                            cur = followX(ch.position.x)
                            dragOffsetPx = cur
                            ch.consume()
                        }
                        if (dragCancel) {
                            inflated = false
                            dragging = false
                            return@awaitEachGesture
                        }
                        val idx = ((cur + itemWidthPx / 2f) / segWidthPx).toInt().coerceIn(0, count - 1)
                        inflated = false
                        dragging = false
                        if (idx != selected) vibrateOnce(context)
                        onSelected(idx)
                    }
                }
        )
    }
}

/** 轻震一下：长按胶囊膨胀时反馈。 */
private fun vibrateOnce(context: Context) {
    try {
        val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vib != null && vib.hasVibrator()) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vib.vibrate(18)
            }
        }
    } catch (_: Throwable) {
    }
}

/** 功能搜索：功能项元数据（key、标题、说明）。 */
private data class FeatureMeta(val key: String, val title: String, val summary: String)

private val featureMetas: List<FeatureMeta> = listOf(
        FeatureMeta("no_barrage_click", "禁止点击弹幕", "点弹幕直接穿透到游戏，回复和屏蔽按钮也不可用"),
        FeatureMeta("focus_notify", "全沉浸：允许下拉通知栏", "全沉浸模式下仍可下拉通知栏"),
        FeatureMeta("focus_no_mute", "全沉浸：禁止切换静音", "进入全沉浸时不切换为静音"),
        FeatureMeta("focus_no_dnd", "全沉浸：禁止强制免打扰", "沿用游戏免打扰设置，不屏蔽全部通知"),
        FeatureMeta("focus_no_clean", "全沉浸：禁止清理后台", "进入赛事沉浸时不结束后台应用"),
        FeatureMeta("focus_barrage", "全沉浸：保留弹幕通知", "进入全沉浸时不关闭弹幕"),
        FeatureMeta("all_game_voice", "允许所有游戏变声", "解除游戏变声的白名单与云控限制"),
        FeatureMeta("custom_skin", "解锁自定义全局皮肤", "打开游戏助手内置皮肤页（原为定制机型专用）"),
        FeatureMeta("no_root_check", "移除 Root 检测", "让游戏滤镜等安全检测不再因 Root 拦截"),
        FeatureMeta("low_batt_boost", "低电量仍开画质增强", "电量 ≤20% 时也放开超分 / 超帧 / 超高清"),
        FeatureMeta("sr_frame_both", "超分与超帧同开", "解除超级分辨率与超级帧率的互斥限制"),
        FeatureMeta("esports_focus", "解锁赛事沉浸模式", "解除设备与云控门槛"),
        FeatureMeta("gungod_all", "枪神模式全游戏可用", "解除枪神模式的游戏白名单限制"),
        FeatureMeta("st_anim_off", "关闭启动动画", "跳过启动动画特性初始化"),
        FeatureMeta("float_keep", "悬浮条不自动变暗", "延长悬浮条变暗延迟（待机长时间保持）"),
        FeatureMeta("float_click_panel", "单击悬浮条打开面板", "单击悬浮条直接打开游戏面板，这次点击不再传给下方的游戏"),
        FeatureMeta("panel_default_page", "记住面板默认页", "打开面板时沿用上次的页面"),
        FeatureMeta("hide_perf_dialog", "隐藏切换确认弹窗", "点选性能模式后直接切换，不弹确认窗"),
        FeatureMeta("hide_flash_anim", "隐藏闪电启动动画", "游戏闪电启动时不再显示动画"),
        FeatureMeta("panel_no_ad", "隐藏面板广告", "隐藏游戏助手中的面板广告位"),
        FeatureMeta("oneplus_feat", "解锁 OnePlus 特性", "放开 OnePlus 设备专属特性"),
        FeatureMeta("voice_vip", "解锁变声器会员", "解除变声器会员校验"),
        FeatureMeta("combo_entry", "显示「游戏指令」入口", "在工具列表加入游戏指令入口"),
        FeatureMeta("combo_whitelist", "解除游戏指令白名单限制", "解除云控黑名单与按游戏包名的白名单限制，所有游戏都能用游戏指令"),
        FeatureMeta("hummingbird_anim", "强制开启一加风驰游戏内核动画", "强制开启风驰游戏内核与 hyper boost 启动动画，解除机型/高刷/能力门槛"),
        FeatureMeta("gt_anim_block", "屏蔽真我性能引擎动画", "屏蔽真我机型进入游戏时播放的 GT 性能引擎全屏动画"),
        FeatureMeta("music_card_whitelist", "移除音乐卡片白名单", "移除游戏侧边栏控制音乐卡片的白名单限制"),
        FeatureMeta("panel_temp_display", "性能面板显示温度", "将性能面板顶部的电量替换为原厂温度读数"),
        FeatureMeta("toolbar_temp_display", "工具栏显示温度", "将工具栏顶部的电量替换为原厂温度读数"),
        FeatureMeta("dev_options_entry", "游戏助手开发者模式", "在游戏助手设置里连点版本号 5 次，打开内部调试选项"),
        FeatureMeta("fps_entry", "显示「射击辅助」入口", "在工具列表加入辅助准星入口"),
        FeatureMeta("focus_nav", "全沉浸：允许导航手势", "进入全沉浸时不再屏蔽导航手势和虚拟按键"),
        FeatureMeta("focus_whitelist", "全沉浸：允许运行应用", "全沉浸下允许白名单应用正常打开"),
        FeatureMeta("combo_alpha_zero", "允许按键完全透明", "指令和连点的按键不透明度可以调到 0"),
        FeatureMeta("b_auto_reply", "弹幕自动回复", "开启游戏助手的弹幕自动回复"),
        FeatureMeta("sidebar_unlock", "侧边栏应用不设上限", "解除侧边栏快捷应用最多 20 个的限制"),
        FeatureMeta("game_photo", "解锁游戏相机", "解除设备与云控门槛，开放游戏相机全部功能"),
        FeatureMeta("filter_vip", "解锁游戏滤镜会员", "游戏滤镜按会员处理，可自由使用"),
        FeatureMeta("net_vip", "解锁网络加速会员", "迅游网络加速按有效会员处理"),
        FeatureMeta("ace_label", "模式名显示为 ACE 模式", "把性能面板上的 Pro Gamer 改名为 ACE 模式"),
        FeatureMeta("ace_engine", "解锁 Ace Engine 三芯片功能", "开放增强网络、疾速触控与新版性能面板门槛"),
        FeatureMeta("ace_skin", "ACE 皮肤（伪装 realme 机型）", "放出 realme 专属 ACE 主题与 ACE ENGINE 标识，可能影响其它 realme 专属逻辑"),
        FeatureMeta("geek_panel", "极客性能面板", "均衡/节能模式下也能调 CPU/GPU 频率"),
        FeatureMeta("auto_hfr", "自动高刷模式", "解除机型门槛，任何机型都能开启"),
        FeatureMeta("eye_protect", "游戏护眼 / AI 护眼", "解除设备与云控门槛，护眼可在所有游戏使用"),
        FeatureMeta("no_bi", "屏蔽埋点上报", "拦截游戏助手的 BI 事件上报"),
        FeatureMeta("super_frame_all", "全应用超级帧率", "解除超帧的包名白名单与云控/设备门槛"),
        FeatureMeta("panel_blur_custom", "自定义模糊效果", "自定义悬浮面板背景模糊强度"),
        FeatureMeta("panel_edge_gradient", "自定义侧边渐变", "自定义悬浮面板侧边渐变透明度"),
        FeatureMeta("panel_mask_alpha_custom", "自定义遮罩透明度", "自定义悬浮面板遮罩透明度"),
        FeatureMeta("panel_corner_custom", "自定义圆角", "自定义悬浮面板圆角大小"),
)

/** 搜索功能弹窗：按标题/说明/key 过滤所有可开关功能，直接切换。 */
@Composable
private fun FeatureSearchDialog(
    extra: Map<String, Boolean>,
    onExtra: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = remember(q, extra) {
        if (q.isEmpty()) featureMetas
        else featureMetas.filter {
            it.title.lowercase().contains(q) || it.summary.lowercase().contains(q) ||
                it.key.contains(q)
        }
    }
    OverlayDialog(
        show = true,
        title = "搜索功能",
        summary = if (q.isEmpty()) "共 ${featureMetas.size} 项功能，输入关键词筛选"
        else "找到 ${results.size} 项匹配功能",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = "功能名称 / 说明 / key",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (results.isEmpty()) {
                    Text(
                        "没有匹配的功能",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                results.forEach { meta ->
                    EnhanceSwitchRow(
                        title = meta.title,
                        summary = meta.summary,
                        checked = extra[meta.key] ?: false,
                        onCheckedChange = { onExtra(meta.key, it) },
                    )
                }
            }
            TextButton(text = "关闭", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
