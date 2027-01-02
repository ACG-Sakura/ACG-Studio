# ACG Studio 0.2.001 — GitHub 上传与构建说明

## 本次升级内容

此版本在 0.1.002 的基础上接入基础屏幕与音频采集：MediaProjection 屏幕捕获、AudioPlaybackCapture 系统播放音频采集、AudioRecord 麦克风采集、独立前台服务生命周期，以及两路独立 RMS 电平监测。

0.2.001 还不是直播版本：没有音频混音、MediaCodec 编码、RTMP 推流或多平台分发。音量滑块当前保留用户设置，实际增益待混音模块接入后生效。

## 上传到现有仓库

仓库：`ACG-Sakura/ACG-Studio`
分支：`main`

1. 下载 `ACG-Studio-Complete-0.2.001.zip`，不要先解压。
2. 打开 GitHub 仓库 Code 页面，选择 **Add file → Upload files**，将 ZIP 上传到仓库根目录并提交。
3. 打开现有文件 `.github/workflows/import-source.yml`，点击编辑。
4. 将 `ARCHIVE="ACG-Studio-Complete-0.1.002.zip"` 改为 `ARCHIVE="ACG-Studio-Complete-0.2.001.zip"`。
5. 同一文件中的 git commit message 可改成 `Import ACG Studio 0.2.001 source`，然后提交修改。
6. 打开 Actions，运行 **Import ACG Studio Source**。成功后，ZIP 会被移除，工程源码会被导入仓库。压缩包里的 `.github` 目录会被导入脚本有意排除，因此现有工作流文件会保留。
7. 导入成功后，再运行 **Android Build**。构建通过后，从 Artifacts 下载 `ACG-Studio-debug-apk`。

## 首次真机测试清单

- 安装并启动后，确认应用显示版本 0.2.001。
- 在首页开启屏幕采集，完成系统授权；确认采集状态、分辨率和帧计数更新。
- 停止屏幕采集，再重新开始，确认授权/恢复流程正常。
- 在音频页单独开启麦克风，观察输入电平；关闭后确认状态和电平归零。
- 单独开启系统声音采集，选择允许系统播放采集的游戏/应用，观察电平；部分应用可能禁止采集，零电平不一定代表软件故障。
- 交叉测试两路音频：关闭其中一路时，另一条仍保持工作。
- 调节混音音量设置，确认采集开关状态不变。当前版本没有混音器，因此滑块仅保存设置，不会改变正在采集的原始输入电平。
- 测试拒绝录音权限、取消屏幕授权、系统主动停止授权、横竖屏变化、应用退到后台等情况。

## 已知限制

- 当前屏幕捕获送入 ImageReader，仅统计帧到达后立即释放；没有屏幕预览、视频编码或推流。
- 系统声音采集依赖 Android 10/API 29+、录音权限和 MediaProjection 授权，并受源应用音频采集策略约束。
- 麦克风需要用户授予录音权限，并从前台 Activity 启动对应前台服务。
- 当前容器没有 Android SDK/Gradle，未在本地完成 APK 编译。本次必须以 GitHub Actions 的实际构建结果和目标设备测试为准。
