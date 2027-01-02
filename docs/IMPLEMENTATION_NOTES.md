# 实现说明

## 悬浮控制窗（0.3.002）

- `OverlayControlService` 只负责悬浮 UI 和用户交互，不拥有 MediaProjection、AudioRecord 或 MediaCodec 资源。
- 悬浮窗使用 `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY`；用户必须先在系统设置中授予 `SYSTEM_ALERT_WINDOW` / “显示在其他应用上层”权限。
- 悬浮窗由设置页显式开启，位置以应用私有 SharedPreferences 保存；拖动结束时吸附到左右边缘。
- 点击头像展开或收起横向栏；状态、隐私、音频入口切换唯一详情面板；`▼` 只关闭详情面板；直播时长直接显示在快捷栏。
- 当前快捷栏时长表示本次本地采集会话运行时间。待 0.4.001 有真实推流会话后，改为直播时长。
- 状态面板展示本地编码数据；当前无网络推流，因此不展示虚构的连接状态或网速。
- 隐私模式面板在本版本明确禁用。该功能需在推流层暂停音视频输出并保留 socket/会话连接，不能简单停止采集器；留待 0.4.001 实现。
- 结束操作经二次确认后调用 `CaptureService.stopAll()`；在 RTMP 接入前语义为结束本次采集。
- 音频采集开关与 CaptureService 共享真实状态。开始麦克风或系统声音采集时，OverlayControlService 将 Activity 拉回前台，由 MainActivity 处理权限、MediaProjection 授权和服务启动。

## Android 权限与服务边界

- `SYSTEM_ALERT_WINDOW` 由用户通过 `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` 手动授权，并通过 `Settings.canDrawOverlays()` 检查。
- `OverlayControlService` 是普通 started Service；浮窗本身由 WindowManager 管理。真正采集和编码仍由 `CaptureService` 前台服务负责。
- Android 14+ 的麦克风前台服务受 while-in-use 限制，不能从后台悬浮窗直接尝试绕过限制；需要开启麦克风时先回到可见 Activity。

## 音频控制状态约束

- `systemAudioCapturing` / `microphoneCapturing` 表示输入采集状态。
- 系统声音和麦克风有独立 AudioRecord 实例和独立读取线程。
- 混音音量设置独立保存，不参与采集启停条件；实际增益将在 0.3.003 接入。
- 关闭一路采集时只释放对应输入流，不重置另一输入流，也不改写任何音量值。

## MediaProjection 使用约束

- 授权通过 `MediaProjectionManager.createScreenCaptureIntent()` 由可见 Activity 发起。
- 在调用 `getMediaProjection()` 前，先将 CaptureService 提升为 mediaProjection 类型前台服务。
- 每个 MediaProjection 会话最多创建一个 VirtualDisplay；系统声音仍使用同一授权会话时，暂停屏幕只解除 Surface，恢复时复用已有 VirtualDisplay。
- MediaProjection 的 `onStop()` 回调负责清理屏幕资源并停止系统声音 AudioRecord。

## 低功耗架构原则

- 视频编码使用 MediaCodec 硬件编码，并从 Surface 直连，避免 CPU 回读整帧像素。
- 规划为一次编码、多路网络发送，避免每个平台重复编码。
- 只有在需要采集时才保留对应资源；关闭某一路输入时停止该路读取线程和 AudioRecord。
- 音频电平更新节流，避免不必要的 UI 重组。
