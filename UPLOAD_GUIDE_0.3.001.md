# ACG Studio 0.3.001 上传与构建指南

仓库：`ACG-Sakura/ACG-Studio`

1. 下载 `ACG-Studio-Complete-0.3.001.zip`。
2. 在仓库首页选择 **Add file → Upload files**，上传 ZIP 到仓库根目录并 Commit。
3. 打开 `.github/workflows/import-source.yml`，确认 `ARCHIVE` 为 `ACG-Studio-Complete-0.3.001.zip`；若不同则修改并 Commit。
4. 打开 **Actions → Import ACG Studio Source → Run workflow**，选择 `main` 并运行。
5. 导入工作流成功后，打开 **Actions → Android Build → Run workflow**，选择 `main` 并运行。
6. 构建成功后，在该次运行的 Artifacts 下载 `ACG-Studio-debug-apk`，解压并安装 APK。

## 手机验收重点

- 首页点击“开始视频编码”，系统出现屏幕共享授权界面。
- 授权后状态显示“硬件编码中”，编码帧数持续增加。
- 页面显示实际硬件编码器名称、分辨率、FPS、输出码率和 I 帧数。
- 停止后帧数停止增长，系统通知状态更新，重新启动后能再次编码。
- 横竖屏变化后编码器可恢复；若设备或系统不允许重建，应显示明确错误且应用不闪退。
- 编码同时打开麦克风、系统声音采集，验证相互不干扰。
- 观察 10–15 分钟运行期间的温度、耗电、卡顿和帧率波动。

注意：0.3.001 还没有音频混音、AAC、音画复用或推流功能。首页的编码统计不代表直播已开始。
