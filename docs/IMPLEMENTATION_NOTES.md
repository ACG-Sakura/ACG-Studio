# 实现说明

## 音频控制状态约束

- `systemAudioCapturing` / `microphoneCapturing` 表示输入采集状态。
- 系统声音和麦克风各有独立 `AudioRecord` 实例和独立读取线程。
- UI 混音音量设置独立保存，不参与采集启停条件；在 0.3.002 混音器接入前，音量值仅作为配置保留。
- 关闭一路采集时只释放对应输入流，不重置另一输入流，也不改写任何音量值。

## H.264 Surface 编码（0.3.001）

- 屏幕编码由 `SurfaceVideoEncoder` 管理，使用 `MediaCodec` 的 `COLOR_FormatSurface` 输入模式。
- `MediaProjection` 创建的单个 `VirtualDisplay` 直接渲染到编码器 `inputSurface`，不再使用 ImageReader 做 CPU 像素回读。
- 优先选择支持目标宽高、目标帧率和 Surface 输入的硬件 AVC encoder；如果没有合适硬件编码器，向 UI 返回错误，不静默降级为软件编码。
- 初始目标长边上限 1280、帧率提示 30 FPS、码率目标 4 Mbps、VBR、I 帧间隔 2 秒。编码器实际输出能力以设备为准。
- 编码输出线程持续 dequeue 并及时 release 输出缓冲区。当前版本统计帧数、关键帧数、FPS 和输出字节速率后释放编码数据；不保存、不复用、不发送 H.264 数据。
- 停止屏幕编码时释放 MediaCodec 与 input Surface。若系统声音仍持有同一 MediaProjection，会保留 VirtualDisplay 并 detach Surface；恢复屏幕编码时复用 VirtualDisplay，避免二次创建。
- `onCapturedContentResize` 触发时，重新配置编码器尺寸并把新的 input Surface 挂回现有 VirtualDisplay。

## MediaProjection 使用约束

- 授权通过 `MediaProjectionManager.createScreenCaptureIntent()` 由可见 Activity 发起。
- 在调用 `getMediaProjection()` 前，先将 `CaptureService` 提升为 `mediaProjection` 类型前台服务。
- 每个 MediaProjection 会话最多创建一个 VirtualDisplay。若系统声音仍在同一 projection 会话中采集，用户暂停屏幕编码时只将 VirtualDisplay 的 Surface 置空；恢复时复用既有 display，不重复创建。
- MediaProjection 的 `onStop()` 回调负责清理屏幕编码资源并停止系统声音 AudioRecord。

## Android 前台服务与权限

- 屏幕采集声明 `FOREGROUND_SERVICE_MEDIA_PROJECTION`，并以 `mediaProjection` 前台服务类型运行。
- 麦克风采集声明 `FOREGROUND_SERVICE_MICROPHONE`，要求 RECORD_AUDIO 已授权，并从可见 Activity 启动服务，以满足 while-in-use 限制。
- 系统播放音频采集依赖 MediaProjection 与 RECORD_AUDIO 权限，使用 AudioPlaybackCaptureConfiguration 过滤 GAME、MEDIA、UNKNOWN usage。
- 系统来源应用可以禁止 playback capture；必须把零电平/无音频提示作为兼容性问题处理，不能宣称所有游戏都可采集。

## 低功耗架构原则

- 视频链路优先采用 Surface 直连 MediaCodec，避免 CPU 回读整帧像素。
- 规划为一次视频编码、多路网络发送，避免每个平台重复编码。
- 只有在需要采集时才保留对应资源；关闭某一路输入时停止该路读取线程和 AudioRecord。
- 音频电平更新节流到约 10 次/秒，避免不必要的 UI 重组。
- 编码 FPS/码率在首页显示的是输出短窗口统计，不是目标平台实收数据。
- 温度与网络自适应策略应以安全稳定为先，不应突然改变用户主动设置的采集状态或音量配置。
