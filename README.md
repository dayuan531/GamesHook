# Games Hook

一个面向 OPPO / 一加 ColorOS「游戏助手」的 LSPosed / Xposed 模块，用于放开游戏助手里被设备、云控限制的功能。

> 适配说明：本模块完整适配游戏助手 **11.4.0 / 11.3.3 / 11.3.1**，通过扫描游戏助手 APK 的 dex 按方法签名与字符串特征动态匹配功能角色（不依赖混淆类名或版本号分支），这三个版本上功能正常；**其它版本部分功能可能不生效**。

## 功能

- **X 模式 / 燃模式**：绕过云控、散热背夹连接与温度门槛，性能面板可显示并选择 X 模式；记忆上次选择的模式。
- **特性解锁**：按项勾选放开游戏助手的设备能力（插帧、超分、超帧、色彩增强、HDR、显示芯片、输入与外设等，共 68 项）。
- **弹幕通知**：把原本只支持微信/QQ/短信的弹幕通知扩展到任意已勾选应用；支持自定义最大长度、屏蔽词与自动回复。
- **悬浮条**：待机不透明度、变暗延迟可调，支持单击打开面板。
- **自动指令 / 连点**：连点次数与间隔、长按时长、指令执行速率与次数上限可调；按键不透明度可调到 0。
- **更多增强**：自定义全局皮肤、全沉浸模式放宽、云控/红点/推广/温度策略等一批开关。

## 安装

1. 安装 APK，在 LSPosed 中启用 **Games Hook**。
2. 作用域只勾选 **游戏助手**（`com.oplus.games`）。
3. 改动设置后点游戏助手右上角的重启图标（强制停止游戏助手），重新进入游戏生效。

## 构建

需要 JDK 17 与 Android SDK（compileSdk 37）。

```bash
./gradlew :app:assembleDebug
```

签名配置从 `local.properties` 读取（不要提交该文件）：

```properties
sdk.dir=/path/to/android-sdk
signing.storeFile=/path/to/your.keystore
signing.storePassword=******
signing.keyAlias=your-alias
signing.keyPassword=******
```

未配置签名时会回退到 Gradle 默认的 debug 签名。

## 界面与第三方

- UI 使用 [Miuix](https://github.com/compose-miuix-ui/miuix)（Apache License 2.0）及其图标、模糊、玻璃组件。
- `glass/` 目录下的液体玻璃实现改编自 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache License 2.0），并经 compose-miuix-ui 示例镜像，保留原许可。

本项目的整体许可为 Apache License 2.0，见 [LICENSE](LICENSE)。

## 其它

- **本应用由 AI 辅助开发。**
- 作者酷安主页：<https://www.coolapk.com/u/39409452>
- 纯公益分享，仅供学习研究使用。
