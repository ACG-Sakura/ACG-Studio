# ACG Studio 0.3.002 构建配置包

本包保留项目当前已验证的 Android 构建工具链，不升级 AGP、Gradle、Kotlin 或 SDK：

- Android Gradle Plugin：9.4.1
- Gradle：9.8.1
- Kotlin Compose Compiler Plugin：2.5.0
- Compose BOM：2026.09.00
- JDK：17
- Compile SDK：37（Android 37.0 平台包）
- Target SDK：36
- Minimum SDK：26

## GitHub Actions 构建

1. 将本包的 `.github/`、`scripts/` 和根目录 Gradle 配置合并到仓库根目录。
2. 现有 `android-build.yml` 继续使用 Android SDK 37.0、JDK 17、Gradle 9.8.1。
3. 在 Actions 页面运行 **Android Build**。
4. 成功后从 Artifacts 下载 `ACG-Studio-debug-apk`。

## 导入 0.3.002 完整项目

1. 上传 `ACG-Studio-Complete-0.3.002.zip` 到仓库根目录。
2. 修改仓库现有 `.github/workflows/import-source.yml` 的 `ARCHIVE` 文件名为 `ACG-Studio-Complete-0.3.002.zip`。
3. 可将提交说明同步修改为 `Import ACG Studio 0.3.002 source`。
4. 运行 **Import ACG Studio Source**，成功后运行 **Android Build**。

导入工作流会过滤压缩包中的 `.github` 目录，以保留仓库现有工作流；因此本包中的构建配置目录如需单独更新，应手动合并。

## 版本信息

- versionName：`0.3.002`
- versionCode：`3002`
