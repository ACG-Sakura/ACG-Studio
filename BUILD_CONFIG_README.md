# ACG Studio 0.2.001 构建配置包

本包包含 GitHub Actions 工作流和本地构建脚本。将 `.github/`、`scripts/` 及根目录构建配置合并到 ACG Studio 项目根目录。

## GitHub Actions 构建

1. 确认仓库中的 `.github/workflows/android-build.yml` 使用 Android SDK 37.0、JDK 17、Gradle 9.8.1。
2. 打开仓库的 Actions 页面，选择 **Android Build**。
3. 点击 **Run workflow** 并选择 `main`。
4. 成功后在 Artifacts 下载 `ACG-Studio-debug-apk`。

工作流执行 `:app:assembleDebug`，输出 `app/build/outputs/apk/debug/app-debug.apk`。

## 将 0.2.001 完整项目导入现有仓库

1. 将 `ACG-Studio-Complete-0.2.001.zip` 上传到 GitHub 仓库根目录。
2. 编辑现有 `.github/workflows/import-source.yml`，把 `ARCHIVE` 的文件名改为 `ACG-Studio-Complete-0.2.001.zip`。
3. 保存后，进入 Actions → Import ACG Studio Source → Run workflow。
4. 导入成功后，运行 Android Build。

导入工作流会过滤压缩包内的 `.github` 目录，以避免由 Actions token 写入工作流文件时出现权限错误。因此，仓库中原有的 Android Build 工作流会保留；如需更新构建配置，再用本包单独合并。

## 本地构建

需要 Android SDK 37.0、JDK 17 和 Gradle 9.8.1。

- macOS / Linux：`bash scripts/build-local.sh`
- Windows：运行 `scripts/build-local.bat`

## 版本与验证

- Android Gradle Plugin：9.4.1
- Gradle：9.8.1
- Kotlin Compose Compiler Plugin：2.5.0
- Compose BOM：2026.09.00
- Compile SDK：37
- Target SDK：36
- Minimum SDK：26

当前开发容器没有 Android SDK，因此本包尚未在本地执行 Android 编译。首次构建以 GitHub Actions 日志为准；安装后还需在真机验证采集授权与音频兼容性。
