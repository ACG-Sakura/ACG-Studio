# 实现说明

## 音频控制状态约束

- `systemAudioCapturing` / `microphoneCapturing` 表示输入采集状态。
- 系统声音和麦克风各有独立 `AudioRecord` 实例和独立读取线程。
- UI 混音音量设置独立保存，不参与采集启停条件；在混音器接入前，音量值仅作为配置保留，界面明确标注后续生效。
- 关闭一路采集时只释放对应输入流，不重置另一输入流，也不改写任何音量值。

## MediaProjection 使用约束

- 授权通过 `MediaProjectionManager.createScreenCaptureIntent()` 由可见 Activity 发起。
- 在调用 `getMediaProjection()` 前，先将 `CaptureService` 提升为 `mediaProjection` 类型前台服务。
- 每个 MediaProjection 会话最多创建一个 VirtualDisplay。若系统声音仍在同一 projection 会话中采集，用户暂停屏幕采集时只将 VirtualDisplay 的 Surface 置空；恢复时复用既有 display，不重复创建。
- MediaProjection 的 `onStop()` 回调负责清理屏幕资源并停止系统声音 AudioRecord。
- 屏幕帧目前送入限长边 1600 的 ImageReader，仅确认帧到达并及时释放 Image。编码阶段应迁移到 MediaCodec input Surface，避免长期使用 CPU 可读像素缓冲。

## Android 前台服务与权限

- 屏幕采集声明 `FOREGROUND_SERVICE_MEDIA_PROJECTION`，并以 `mediaProjection` 前台服务类型运行。
- 麦克风采集声明 `FOREGROUND_SERVICE_MICROPHONE`，要求 RECORD_AUDIO 已授权，并从可见 Activity 启动服务，以满足 while-in-use 限制。
- 系统播放音频采集依赖 MediaProjection 与 RECORD_AUDIO 权限，使用 AudioPlaybackCaptureConfiguration 过滤 GAME、MEDIA、UNKNOWN usage。
- 系统来源应用可以禁止 playback capture；必须把零电平/无音频提示作为兼容性问题处理，不能宣称所有游戏都可采集。

## 低功耗架构原则

- 后续视频编码优先使用 MediaCodec 硬件编码，并从 Surface 直连，避免 CPU 回读视频帧。
- 规划为一次视频编码、多路网络发送，避免每个平台重复编码。
- 只有在需要采集时才保留对应资源；关闭某一路输入时停止该路读取线程和 AudioRecord。
- 音频电平更新节流到约 10 次/秒，避免不必要的 UI 重组。
- 温度与网络自适应策略应以安全稳定为先，不应突然改变用户主动设置的采集状态或音量配置。
