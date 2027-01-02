# ACG Studio

**ACG Studio — Mobile Live Streaming Studio**  
Android 移动直播工作室

当前开发版本：`0.3.001`（H.264 硬件视频编码）  
Android `versionCode`：`3001`

## 项目目标

ACG Studio 面向 Android 手游直播场景，优先解决低功耗、多平台推流，以及系统声音和麦克风的独立采集控制问题。界面采用 Material Design 3（MD3）浅色简约风格，不因品牌名称而限定为二次元视觉风格。

## 0.3.001 本次实现

- 新增 `SurfaceVideoEncoder`，使用 Android `MediaCodec` 的 Surface 输入模式编码 H.264。
- MediaProjection 的 `VirtualDisplay` 直接输出到 MediaCodec 输入 Surface，不再通过 ImageReader 将整帧像素复制到 CPU 后再处理。
- 优先选择支持目标尺寸和帧率的 H.264 硬件编码器；找不到合适硬件编码器时明确报错，不静默改用软件编码。
- 初始编码长边限制为 1280 像素，目标帧率 30 FPS，目标码率 4 Mbps，I 帧间隔 2 秒，使用 VBR。
- 编码输出线程持续回收 MediaCodec 输出缓冲区，统计已编码帧数、关键帧数、实际输出 FPS 和近似输出码率。
- 首页显示当前硬件编码状态、编码器名称、分辨率、帧数、FPS 和码率。
- 屏幕停止时释放编码器；若系统声音仍使用同一 MediaProjection 会话，则保留原 VirtualDisplay 并解除 Surface，重新开始时复用该 VirtualDisplay，避免对同一授权重复创建 VirtualDisplay。
- 屏幕尺寸变化时重建编码器输入 Surface，并将新的 Surface 重新挂接到现有 VirtualDisplay。

## 当前版本的边界

0.3.001 只完成 H.264 硬件视频编码链路，不是可直播版本：

- 编码后的 H.264 输出目前只用于统计并及时释放，不写入文件、不进行音视频复用，也不发送网络。
- 当前没有实时画面预览。首页显示的是编码状态和编码统计，不代表正在推流。
- 系统声音与麦克风仍按 0.2.001 的方式独立采集和显示电平；尚未混音，音量滑块仍只保存设置值，没有应用到 PCM 数据。
- 尚未接入 AAC 编码、音画同步、RTMP/RTMPS、多平台分发或断线重连。
- 实际编码 FPS、码率和可用分辨率由设备硬件编码器决定；界面展示的是编码输出的短窗口统计，不是直播平台实际接收码率。
- 部分应用可能禁止系统播放音频采集，相关限制与 0.2.001 相同。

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

本交付在当前容器中完成源代码更新；当前环境没有 Android SDK / Gradle，因此未在本地执行 Android 编译。请先用仓库现有 GitHub Actions 工作流完成首次构建，再在 OnePlus Ace5 Pro（Android 16）上验证编码器启动、编码帧统计、停止清理、屏幕旋转重建，以及系统声音采集与屏幕编码同时工作时的行为。

## 项目结构

```text
ACGStudio/
├── app/src/main/java/com/acgstudio/mobile/
│   ├── MainActivity.kt
│   ├── capture/
│   │   ├── CaptureService.kt
│   │   └── CaptureStateStore.kt
│   ├── encoder/
│   │   └── SurfaceVideoEncoder.kt
│   └── ui/
├── .github/workflows/
├── docs/
├── scripts/
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```
