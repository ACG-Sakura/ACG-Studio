# ACG Studio 0.1.002 构建配置包

本包包含 GitHub Actions Android 构建工作流和本地构建脚本。将本包解压到 ACG Studio 项目根目录并合并目录结构。

## GitHub Actions 构建

1. 确认工作流位于 `.github/workflows/android-build.yml`。
2. 打开仓库的 Actions 页面。
3. 选择 **Android Build**，点击 **Run workflow**，分支选择 `main`。
4. 构建结束后，在运行页面的 Artifacts 区域下载 `ACG-Studio-debug-apk`。

CI 使用 JDK 17、Android SDK 37.0 平台、Android Build Tools 36.0.0 和 Gradle 9.8.1，执行 `:app:assembleDebug`。

## 本地构建

需要 Android SDK（平台 API 37）、JDK 17 和 Gradle 9.8.1。

- macOS / Linux：`bash scripts/build-local.sh`
- Windows：运行 `scripts/build-local.bat`

输出路径：`app/build/outputs/apk/debug/app-debug.apk`

## 说明

0.1.002 将 `versionName` 设置为 `0.1.002`，`versionCode` 设置为 `1002`。本次 CI 构建以仓库当前已成功通过的 Android SDK 37.0 / Gradle 9.8.1 组合为基线。
