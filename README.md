# ACG Studio

**ACG Studio — Mobile Live Streaming Studio**  
Android 移动直播工作室

当前开发版本：`0.3.002`（悬浮控制窗与品牌图标）  
Android `versionCode`：`3002`

## 项目目标

ACG Studio 面向 Android 手游直播场景，优先解决低功耗、多平台推流，以及系统声音和麦克风的独立采集控制问题。主界面采用 Material Design 3（MD3）浅色简约风格；游戏内悬浮控制窗采用半透明深色样式。

## 0.3.002 本次实现

- 新增原创二次元品牌图标：桌面图标使用完整方形插画；应用内部和悬浮球使用同一图标资源，悬浮球以圆形裁切显示。
- 新增 `OverlayControlService`，通过 `WindowManager` 的 `TYPE_APPLICATION_OVERLAY` 显示悬浮控制窗。
- 设置页增加悬浮控制窗开关，并引导用户在 Android 系统设置中授予“显示在其他应用上层”权限。
- 点击软件头像展开/收起横向快捷栏；快捷栏仅显示图标和运行时长。
- 点击直播状态、隐私模式、音频控制图标时，在快捷栏下方显示对应的单一详情面板；点击 `▼` 只收起详情面板，保留快捷栏。
- 悬浮球支持拖动、左右边缘吸附，并将位置保存在应用本地设置中；横向栏计时读取采集会话开始时间，即使在采集开始后才显示悬浮窗也会显示已运行时长。
- 直播状态面板显示本地 H.264 编码器、分辨率、FPS、编码码率和关键帧统计。
- 音频面板显示系统声音、麦克风的独立采集开关和输入电平。开启采集时由主界面 Activity 处理权限和 Android 前台服务启动条件。
- 结束操作有二次确认；当前尚未接入推流，因此确认后结束本次采集会话。

## 当前版本的边界

0.3.002 是悬浮控制与交互版本，不是可直播版本：

- RTMP/RTMPS 尚未接入，直播状态面板会明确显示“尚未推流”；真实连接状态和网络速度需等 0.4.001。
- 隐私模式开关暂不可用。推流模块接入后才会暂停发送画面和音频，同时保持直播连接；它不会改动系统声音、麦克风采集状态或音量设置。
- 当前横向栏中的计时表示本次采集运行时间，不是直播平台计时。
- 音频混音和两路独立增益将在 0.3.003 接入。
- Android 要求用户通过系统授权页面允许应用显示在其他应用上层。该权限由用户主动开启，也可以随时在系统设置中撤销。
- Android 14 及以上对麦克风前台服务有 while-in-use 限制，因此从悬浮窗开启麦克风时，应用会先回到主界面完成权限检查及启动，不会在后台直接绕过系统限制。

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

本次源代码与资源包已整理，但当前执行环境没有 Android SDK / Gradle，未在本地完成 Android 编译。请先用仓库现有 GitHub Actions 工作流构建，再在 OnePlus Ace5 Pro（Android 16）上验证悬浮窗授权、拖动吸边、图标点击展开/收起、单一详情面板切换、音频开关及结束确认。
