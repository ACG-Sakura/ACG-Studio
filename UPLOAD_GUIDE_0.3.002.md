# ACG Studio 0.3.002 GitHub 上传指南

仓库：`ACG-Sakura/ACG-Studio`

## 1. 上传完整项目包

将 `ACG-Studio-Complete-0.3.002.zip` 上传到仓库根目录并提交。

## 2. 修改导入工作流

打开 `.github/workflows/import-source.yml`，将：

```bash
ARCHIVE="ACG-Studio-Complete-0.3.001.zip"
```

改为：

```bash
ARCHIVE="ACG-Studio-Complete-0.3.002.zip"
```

建议同步将提交说明改为：

```bash
git commit -m "Import ACG Studio 0.3.002 source"
```

保存并提交工作流修改。

## 3. 导入源码

进入 **Actions → Import ACG Studio Source → Run workflow**，分支选择 `main` 后运行。等待绿色成功标记。

## 4. 构建 APK

进入 **Actions → Android Build → Run workflow**，分支选择 `main` 后运行。成功后下载 `ACG-Studio-debug-apk`。

## 5. 首次开启悬浮窗

1. 安装 ACG Studio 0.3.002。
2. 打开 ACG Studio → 设置 → 悬浮控制窗。
3. 开启“显示悬浮球与快捷栏”。
4. 系统会跳转到“显示在其他应用上层”权限页，请允许 ACG Studio。
5. 返回应用后，悬浮球出现。点击头像展开快捷栏。

## 6. 交互测试

- 点击头像：展开/收起横向快捷栏。
- 点击状态/隐私/音频图标：显示对应的单一详情面板。
- 点击 `▼`：仅关闭详情面板，保留快捷栏。
- 拖动头像：移动悬浮窗，松手后吸附到左右边缘。
- 音频开关：开启时会回到主界面完成 Android 权限/服务启动；关闭时停止对应输入。
- 结束：先显示确认面板；确认后停止本次屏幕与音频采集。

注意：0.3.002 尚未接入直播推流，因此隐私模式暂不可用，直播连接与网速也不会显示真实值；横向栏计时为采集运行时长。
