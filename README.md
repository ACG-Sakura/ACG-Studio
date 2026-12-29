# ACG Studio

**ACG Studio — Mobile Live Streaming Studio**  
Android 移动直播工作室

当前版本：`0.1.001`（界面与项目骨架）

## 项目目标

ACG Studio 面向 Android 手游直播场景，优先解决低功耗、多平台推流，以及系统声音和麦克风的独立采集控制问题。界面采用 Material Design 3（MD3）浅色简约风格，不因品牌名称而限定为二次元视觉风格。

## 当前版本已完成

- Kotlin + Jetpack Compose + Material 3 项目骨架。
- MD3 浅色主题和四个主页面：首页、推流、音频、设置。
- 音频控制台交互原型：系统声音、麦克风分别有独立采集开关和独立音量滑块。
- 采集开关与音量滑块使用完全独立的状态变量：开关只改变采集状态变量，不会修改音量值；音量滑块只修改音量值，不会改变采集状态。
- 首页预览占位、推流平台空状态、设置说明。

## 当前版本尚未实现

此版本是可运行的 UI 基础版，不是可直播版本。以下能力还未接入：

- MediaProjection 屏幕采集和系统播放音频采集。
- 麦克风 AudioRecord 采集与运行时权限。
- 音频混音、音量电平监测与音画同步。
- MediaCodec 硬件编码。
- RTMP/RTMPS 推流、多平台分发和断线重连。
- 本地录制、悬浮控制栏和温控策略。

界面中尚未接入的能力均以说明文字标出，不会伪装成已经可用的功能。

## 技术基线

- Android Gradle Plugin：9.6.0
- Gradle：9.9.3（CI 使用）
- Kotlin：2.5.0（AGP 内置 Kotlin，Compose 编译器插件单独应用）
- Jetpack Compose BOM：2026.12.00
- AndroidX Activity Compose：1.13.1
- Compile / Target SDK：36
- Minimum SDK：26
- JDK：17

## 构建

推荐使用 Android Studio 打开项目根目录。CI 构建工作流位于 `.github/workflows/android-build.yml`，可在 GitHub Actions 中手动运行并下载 `ACG-Studio-debug-apk` 工件。

本执行环境没有安装 Android SDK、Gradle 或 Android Studio，因此本次没有在本地生成 APK，也没有声称已通过实际 Android 编译。请通过 GitHub Actions 首次构建验证依赖解析和编译结果。

## 项目结构

```text
ACGStudio/
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/acgstudio/mobile/
│       │   ├── MainActivity.kt
│       │   └── ui/
│       │       ├── ACGStudioApp.kt
│       │       └── theme/
│       └── res/values/styles.xml
├── .github/workflows/android-build.yml
├── docs/ROADMAP.md
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```
