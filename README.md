# ACG Studio

**ACG Studio — Mobile Live Streaming Studio**  
Android 移动直播工作室

当前开发版本：`0.2.001`（屏幕与音频采集基础）  
Android `versionCode`：`2001`

## 项目目标

ACG Studio 面向 Android 手游直播场景，优先解决低功耗、多平台推流，以及系统声音和麦克风的独立采集控制问题。界面采用 Material Design 3（MD3）浅色简约风格，不因品牌名称而限定为二次元视觉风格。

## 0.2.001 本次实现

- 增加独立 CaptureService 前台服务，负责屏幕和音频采集资源的生命周期。
- 使用 MediaProjection 获取用户授权，并创建一个受控的 VirtualDisplay / ImageReader 屏幕采集通道。
- 初始屏幕采集长边限制为 1600 像素，避免一开始就以设备原生最高分辨率持续搬运画面；后续编码阶段将改用更适合硬件编码器的 Surface 管线。
- 增加 AudioPlaybackCapture 系统播放声音采集（Android 10 / API 29 及以上），采集范围包含 GAME、MEDIA、UNKNOWN usage。
- 增加 AudioRecord 麦克风采集与录音权限请求。
- 系统声音与麦克风独立启停；其中系统声音依赖 MediaProjection 授权，麦克风使用独立的录音权限和麦克风前台服务类型。
- 两路采集各自计算输入 RMS 电平并在音频页面显示。
- 采集开关只控制对应 AudioRecord / VirtualDisplay 的采集生命周期；混音音量设置保留独立状态，不被采集开关改写；0.2.001 暂未接入混音，滑块当前仅保存设置。
- 增加采集错误提示、MediaProjection 被系统停止时的资源清理，以及持续采集时的前台通知。

## 当前版本的边界

0.2.001 是采集基础版本，不是可直播版本：

- 当前捕获到的 PCM 只用于本地输入电平计算，尚未接入音频混音、AAC 编码或网络发送。
- 当前屏幕帧送入 ImageReader 后立即释放，只统计帧到达情况；尚未显示实时画面预览，也未接入 MediaCodec。
- 音量滑块的独立值已保留，但实际增益应用要等音频混音器阶段接入。
- 受 Android 音频策略限制，其他应用必须允许 playback capture；部分游戏或播放器可能无法被采集，电平保持为零不一定代表本软件故障。
- MediaProjection 需要用户每次主动授权。用户可随时在系统界面停止屏幕/系统音频采集。
- 系统声音采集需要 Android 10 / API 29 及以上和 RECORD_AUDIO 权限。
- Android 对麦克风前台服务有 while-in-use 限制，因此麦克风采集应从应用处于前台时启动。

## 权限说明

Manifest 声明了 `RECORD_AUDIO`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PROJECTION`、`FOREGROUND_SERVICE_MICROPHONE` 和 `POST_NOTIFICATIONS`。录音权限在用户开启系统声音或麦克风采集时按需请求。屏幕授权通过 Android MediaProjection 系统对话框完成。

## 技术基线

- Android Gradle Plugin：9.4.1
- Gradle：9.8.1（CI 使用）
- Kotlin Compose Compiler Plugin：2.5.0
- Jetpack Compose BOM：2026.09.00
- AndroidX Activity Compose：1.13.1
- Compile SDK：37（Android 37.0 平台包）
- Target SDK：36
- Minimum SDK：26
- JDK：17

## 构建

打开项目根目录，或通过 `.github/workflows/android-build.yml` 在 GitHub Actions 中手动运行构建。成功后下载 `ACG-Studio-debug-apk` 工件。

此交付是在当前容器中完成的源代码更新；当前环境没有 Android SDK，因此没有在本地执行 Android 编译。请用仓库现有 GitHub Actions 工作流进行首次构建验证，再在 OnePlus Ace5 Pro（Android 16）上测试授权、实际采集、音量/开关独立性和退出清理。

## 项目结构

```text
ACGStudio/
├── app/src/main/java/com/acgstudio/mobile/
│   ├── MainActivity.kt
│   ├── capture/
│   │   ├── CaptureService.kt
│   │   └── CaptureStateStore.kt
│   └── ui/
├── .github/workflows/
├── docs/
├── scripts/
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```
