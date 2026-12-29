# ACG Studio 构建配置包

本包包含 GitHub Actions 工作流和本地构建脚本。请将本包解压到 ACG Studio 源码项目根目录，并允许覆盖同名配置文件。

## GitHub Actions 构建

1. 将源码包解压后上传到自己的 GitHub 仓库。
2. 将本包中的 `.github/`、`scripts/` 和根目录配置文件合并到仓库根目录。
3. 打开仓库的 **Actions** 页面。
4. 选择 **Android Build**，点击 **Run workflow**。
5. 构建结束后，在该次运行的 Artifacts 区域下载 `ACG-Studio-debug-apk`。

工作流会安装 JDK 17、Android SDK 和 Gradle 9.9.3，然后执行 `:app:assembleDebug`。

## 本地构建

需要 Android SDK、JDK 17 和 Gradle 9.9.3。

- macOS / Linux：`bash scripts/build-local.sh`
- Windows：双击 `scripts/build-local.bat`，或在项目根目录运行它。

输出路径：`app/build/outputs/apk/debug/app-debug.apk`

## 说明

当前环境没有 Android SDK 和 Gradle，因此没有在本地执行 Android 编译。本工作流是可重复的远程构建入口，首次运行后请以 GitHub Actions 日志确认实际编译结果。
