package dev.gameassistant.gameshook

/**
 * 「全部特性」逐项解锁目录：每个条目对应一组游戏助手的设备能力 key、
 * w1c 能力方法或特性类（isFeatureEnabled）。
 */
object UnlockCatalog {
    data class Item(
        val id: String,
        val label: String,
        val desc: String,
        val keys: List<String> = emptyList(),
        val methods: List<String> = emptyList(),
        val classes: List<String> = emptyList(),
    )

    val items: List<Item> = listOf(
        // ---------- 显示 / 画质 ----------
        Item("ofrc", "插帧 OFRC", "帧率优化插帧", keys = listOf("oplus.software.display.game.ofrc_enable"), methods = listOf("A")),
        Item("ifs", "插帧 IFS", "游戏插帧", keys = listOf("oplus.software.display.game.ifs_enable"), methods = listOf("N")),
        Item("memc", "MEMC 插帧", "MEMC / Novatek 插帧", keys = listOf(
            "oplus.software.display.game.memc_enable",
            "oplus.software.display.game.memc_increase_fps_mode",
            "oplus.software.display.novatek.game_memc_enable"), methods = listOf("z", "O", "S", "k")),
        Item("sr", "超分 SR", "超分辨率", keys = listOf(
            "oplus.software.display.game.sr_enable",
            "oplus.software.display.game.sr.fully_enable",
            "oplus.software.display.novatek.game.sr_enable"), methods = listOf("e0", "C", "l")),
        Item("osr", "超帧 OSR", "超帧", keys = listOf("oplus.software.display.game.osr_enable"), methods = listOf("f0")),
        Item("otsr", "超帧 OTSR", "超帧", keys = listOf("oplus.software.display.game.otsr_enable"), methods = listOf("g0")),
        Item("aisr", "AI 超分", "AI 超分辨率", keys = listOf("oplus.software.display.ai_sr_support"), methods = listOf("o")),
        Item("dsr", "DSR 动态分辨率", "动态分辨率", keys = listOf("oplus.software.display.dsr_support"), methods = listOf("v")),
        Item("dapr", "DAPR", "动态自适应刷新", keys = listOf("oplus.software.display.game.dapr_enable"), methods = listOf("w")),
        Item("color", "色彩增强", "色彩增强 1.0 / 2.0 / 色彩空间", keys = listOf(
            "oplus.software.display.game_color_enhance_1.0",
            "oplus.software.display.game_color_enhance_2.0",
            "oplus.software.display.game_color_space_support"), methods = listOf("D", "E", "F")),
        Item("filter", "游戏滤镜 2.0", "游戏滤镜", keys = listOf("oplus.software.display.game_filter_2.0"), methods = listOf("H")),
        Item("sdr2hdr", "SDR2HDR", "SDR 转 HDR", keys = listOf("oplus.software.display.game_color_plus_iris_sdr2hdr_support"), methods = listOf("J")),
        Item("hdr", "HDR", "Novatek HDR", keys = listOf("oplus.software.display.novatek.game.hdr_enable"), methods = listOf("j")),
        Item("dc", "DC 调光", "低亮度 DC 调光", keys = listOf("oplus.hardware.display.dc_min_2nit"), methods = listOf("x")),
        Item("displaychip", "显示芯片", "独立显示芯片", keys = listOf("oplus.software.game.display_chip_support"), methods = listOf("G")),
        Item("vulkan", "Vulkan", "游戏 Vulkan 支持", keys = listOf("oplus.software.display.game.support_vulkan"), methods = listOf("j0")),
        Item("playmode", "画质模式", "游戏画质模式", keys = listOf("oplus.software.game.playmode_enable"), methods = listOf("X")),
        Item("pel", "PEL/LOL 增强", "PEL / LOL 专项增强", keys = listOf("oplus.software.game.pel_support", "oplus.software.game.lol_support"), methods = listOf("Y")),
        Item("panel2k", "2K 面板", "X7P 2K 面板", keys = listOf("oplus.software.display.pixelworks_x7p_panel_2k_enable", "oplus.software.display.pixelworks_x7p_enable"), methods = listOf("B")),
        Item("novatek", "Novatek 显示", "Novatek 芯片能力", keys = listOf("oplus.software.display.novatek.enable"), methods = listOf("T")),
        Item("productlight", "产品灯效", "产品灯效 / 呼吸灯", keys = listOf("oplus.software.support_gp.product_light_h", "oplus.software.support_gp.product_light"), methods = listOf("h", "i")),
        Item("hbanim", "HB 动画", "HB 动画支持", methods = listOf("M")),
        Item("pixelmemc", "Pixelworks 多 MEMC", "多 MEMC 支持", keys = listOf("oplus.software.display.pixelworks_multi_memc_support"), methods = listOf("a0")),
        Item("gpu", "GPU 控制面板", "GPU 控制面板", keys = listOf("oplus.gpu.controlpanel.support"), methods = listOf("L")),
        // ---------- 音频 / 触控 / 输入 ----------
        Item("multivolume", "多应用音量", "多应用音量调节", keys = listOf("oplus.software.multi_app.volume.adjust.support"), methods = listOf("Q")),
        Item("touchsync", "触控同步", "触控显示同步", keys = listOf("oplus.touchdisplay.synchronization.support"), methods = listOf("i0")),
        Item("richtap", "RichTap 震动", "RichTap 触感", keys = listOf("oplus.software.vibrator_richctap"), methods = listOf("K")),
        Item("shoulderkey", "肩键支持", "物理肩键", keys = listOf("oplus.software.shoulderkey_support"), methods = listOf("d")),
        // ---------- 散热 / 网络 / 其它 ----------
        Item("cooling", "散热背夹", "散热背夹 / 风扇", keys = listOf(
            "oplus.misc.fan.extra_v2.support", "oplus.misc.fan.extra_v3.support", "oplus.misc.fan.external.support",
            "oplus.software.joystick.game_betop_joystick_support"), methods = listOf("a", "b0", "W", "r")),
        Item("dualps", "双卡 PS", "双卡数据", keys = listOf("oplus.software.radio.dual_ps"), methods = listOf("y")),
        Item("rficc", "RF ICC", "射频增强", keys = listOf("oplus.software.radio.rf_icc_support"), methods = listOf("Z")),
        Item("wlanchip", "WiFi 游戏芯片", "WLAN 游戏芯片", keys = listOf("oplus.software.wlan.game_chip", "sys.oplus.wlan.game_chip"), methods = listOf("c0", "U")),
        Item("landmode", "横屏兼容", "横屏游戏模式", keys = listOf("oplus.software.compat.land_game_mode"), methods = listOf("V")),
        Item("game3chip", "游戏 3 芯片", "隐藏游戏 3 芯片", keys = listOf("oplus.software.hide.game_3_chip"), methods = listOf("f")),
        Item("deloading", "卸载预加载", "输入卸载", keys = listOf("oplus.software.input.game.deloading.enable"), methods = listOf("P")),
        Item("bypasscharge", "旁路充电", "全场景旁路充电", keys = listOf("com.oplus.fullscene_plc_charge.support"), methods = listOf("p")),
        Item("breathlight", "呼吸灯", "呼吸灯支持", methods = listOf("s", "t")),
        Item("srcombo", "SR 组合", "SR/超帧组合支持", methods = listOf("R")),
        Item("memccombo", "MEMC 组合", "Novatek 组合支持", methods = listOf("m")),
        // ---------- 功能模块（isFeatureEnabled） ----------
        Item("f_barrage", "弹幕通知", "GameBarrageFeature", classes = listOf("com.oplus.feature.barragenotification.GameBarrageFeature")),
        Item("f_oaf", "OAF 功能", "OafFeature", classes = listOf("com.oplus.feature.oaf.OafFeature")),
        Item("f_aiagent", "AI 助手", "AiAgentFeature", classes = listOf("com.oplus.games.aiagent.AiAgentFeature")),
        Item("f_aiplay", "AI 玩法", "AIPlayParentFeature", classes = listOf("com.oplus.games.feature.aiplay.AIPlayParentFeature")),
        Item("f_caring", "关怀提醒", "GameCaringReminderFeature", classes = listOf("com.oplus.games.feature.caringreminder.GameCaringReminderFeature")),
        Item("f_exciting", "精彩录制", "ExcitingScreenRecordFeature", classes = listOf("com.oplus.games.feature.excitingrecord.ExcitingScreenRecordFeature")),
        Item("f_exitgame", "退出游戏弹窗", "ExitGameDialogFeature", classes = listOf("com.oplus.games.feature.exitgame.ExitGameDialogFeature")),
        Item("f_aitool", "AI 工具", "GameAiToolFeature", classes = listOf(
            "com.oplus.games.feature.gameaitool.game.GameAiToolFeature",
            "com.oplus.games.feature.gameaitool.sgame.SGameAiToolFeature")),
        Item("f_automation", "游戏自动化", "GameAutomationFeature", classes = listOf("com.oplus.games.feature.gameautomation.GameAutomationFeature")),
        Item("f_bp", "游戏背包", "GameBpFeature", classes = listOf(
            "com.oplus.games.feature.gamebp.bp.manager.GameBpFeature",
            "com.oplus.games.feature.gamebp.bp.manager.GameBp5v5Feature")),
        Item("f_pubg", "吃鸡广场引导", "PubgSquareGuideFeature", classes = listOf("com.oplus.games.feature.gamebp.pubgsquareguide.manager.PubgSquareGuideFeature")),
        Item("f_multipad", "多指操控", "GameMultiPadFeature", classes = listOf("com.oplus.games.feature.gamemultipad.GameMultiPadFeature")),
        Item("f_ocr", "游戏 OCR", "GameOCRFeature", classes = listOf("com.oplus.games.feature.gameocr.GameOCRFeature")),
        Item("f_keymap", "键鼠映射", "KeyMapWindowManager / KeyMouseMappingFeature", classes = listOf(
            "com.oplus.games.feature.gamepad.KeyMapWindowManager",
            "com.oplus.games.feature.keymousemapping.KeyMouseMappingFeature")),
        Item("f_gungod", "枪神模式", "GunGodModeFeature", classes = listOf("com.oplus.games.feature.gungodmode.GunGodModeFeature")),
        Item("f_roulette", "转盘自定义", "RouletteCustomizationFeature", classes = listOf("com.oplus.games.feature.roulettecustomization.RouletteCustomizationFeature")),
        Item("f_sceneaux", "场景辅助", "SceneAuxFeature", classes = listOf("com.oplus.games.feature.sceneaux.SceneAuxFeature")),
        Item("f_screenshare", "屏幕共享", "ScreenShareFeature", classes = listOf("com.oplus.games.feature.screenshare.ScreenShareFeature")),
        Item("f_shoulder", "肩键功能", "ShoulderKeyFeature", classes = listOf(
            "com.oplus.games.feature.shoulderkey.ShoulderKeyFeature",
            "com.oplus.games.feature.shoulderkey.ShoulderKeyApiFeature")),
        Item("f_smartvoice", "智能语音", "SmartVoiceFeature", classes = listOf("com.oplus.games.feature.smartvoice.SmartVoiceFeature")),
        Item("f_voicebroadcast", "语音播报", "VoiceBroadCastFeature", classes = listOf("com.oplus.games.feature.voicebroadcast.VoiceBroadCastFeature")),
        Item("f_voicesnippets", "语音片段", "VoiceSnippetsFeature", classes = listOf("com.oplus.games.feature.voicesnippets.VoiceSnippetsFeature")),
        Item("f_ambient", "氛围灯", "AmbientLightFeature", classes = listOf("com.oplus.games.gamelight.feature.AmbientLightFeature")),
        Item("f_fingerlight", "指纹灯效", "FingerLightEffectFeature", classes = listOf("com.oplus.games.gamelight.feature.FingerLightEffectFeature")),
        Item("f_mlbb", "屏幕动画", "MLBBScreenAnimationFeature", classes = listOf("com.oplus.games.gamelight.feature.MLBBScreenAnimationFeature")),
        Item("f_legacyvol", "多音量旧版", "LegacyMultiVolumeFeature", classes = listOf("com.oplus.games.legacy.multivolume.LegacyMultiVolumeFeature")),
        Item("f_lxkey", "LxKey 肩键", "LxKeyFeature", classes = listOf("com.oplus.games.lxkey.feature.LxKeyFeature")),
        Item("f_playwhile", "边听边玩", "PlayWhileListenMonitorFeature", classes = listOf("com.oplus.games.musicplayer.playwhilelisten.PlayWhileListenMonitorFeature")),
        Item("f_breathe", "realme 呼吸灯", "BreatheLightRlmFeature", classes = listOf("com.realmefeature.breathelight_rlm.BreatheLightRlmFeature")),
    )

    val allIds: List<String> = items.map { it.id }
}
