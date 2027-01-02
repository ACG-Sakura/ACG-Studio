package com.acgstudio.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acgstudio.mobile.R
import com.acgstudio.mobile.capture.CaptureStateStore
import com.acgstudio.mobile.ui.theme.BrandBlue
import com.acgstudio.mobile.ui.theme.BrandBlueContainer
import com.acgstudio.mobile.ui.theme.Canvas
import com.acgstudio.mobile.ui.theme.OutlineSoft
import com.acgstudio.mobile.ui.theme.SuccessContainer
import com.acgstudio.mobile.ui.theme.SuccessGreen
import com.acgstudio.mobile.ui.theme.TextPrimary
import com.acgstudio.mobile.ui.theme.TextSecondary
import com.acgstudio.mobile.ui.theme.WarningContainer
import com.acgstudio.mobile.ui.theme.WarningText

private enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Outlined.Home),
    STREAM("推流", Icons.Outlined.Cast),
    AUDIO("音频", Icons.Outlined.GraphicEq),
    SETTINGS("设置", Icons.Outlined.Settings)
}

@Composable
fun ACGStudioApp(
    onScreenCaptureToggle: (Boolean) -> Unit,
    onSystemAudioToggle: (Boolean) -> Unit,
    onMicrophoneToggle: (Boolean) -> Unit,
    overlayEnabled: Boolean,
    onOverlayToggle: (Boolean) -> Unit
) {
    var selectedTabName by rememberSaveable { mutableStateOf(AppTab.HOME.name) }
    var systemVolume by rememberSaveable { mutableFloatStateOf(0.80f) }
    var microphoneVolume by rememberSaveable { mutableFloatStateOf(0.75f) }
    val captureState = CaptureStateStore.state
    val selectedTab = AppTab.valueOf(selectedTabName)

    Scaffold(
        containerColor = Canvas,
        bottomBar = {
            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 0.dp
            ) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTabName = tab.name },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BrandBlue,
                            selectedTextColor = BrandBlue,
                            indicatorColor = BrandBlueContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            AppTab.HOME -> HomeScreen(
                modifier = Modifier.padding(innerPadding),
                screenCapturing = captureState.screenCapturing,
                screenFrameCount = captureState.screenFrameCount,
                screenWidth = captureState.screenWidth,
                screenHeight = captureState.screenHeight,
                videoCodecName = captureState.videoCodecName,
                videoFramesPerSecond = captureState.videoFramesPerSecond,
                videoBitrateBitsPerSecond = captureState.videoBitrateBitsPerSecond,
                videoKeyFrameCount = captureState.videoKeyFrameCount,
                captureError = captureState.errorMessage,
                onScreenCaptureToggle = onScreenCaptureToggle,
                onConfigureStream = { selectedTabName = AppTab.STREAM.name },
                onOpenAudio = { selectedTabName = AppTab.AUDIO.name }
            )
            AppTab.STREAM -> StreamScreen(Modifier.padding(innerPadding))
            AppTab.AUDIO -> AudioScreen(
                modifier = Modifier.padding(innerPadding),
                systemEnabled = captureState.systemAudioCapturing,
                onSystemEnabledChange = onSystemAudioToggle,
                systemVolume = systemVolume,
                onSystemVolumeChange = { systemVolume = it },
                systemLevel = captureState.systemAudioLevel,
                microphoneEnabled = captureState.microphoneCapturing,
                onMicrophoneEnabledChange = onMicrophoneToggle,
                microphoneVolume = microphoneVolume,
                onMicrophoneVolumeChange = { microphoneVolume = it },
                microphoneLevel = captureState.microphoneLevel,
                captureError = captureState.errorMessage
            )
            AppTab.SETTINGS -> SettingsScreen(Modifier.padding(innerPadding), overlayEnabled, onOverlayToggle)
        }
    }
}

@Composable
private fun PageColumn(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        content()
    }
}

@Composable
private fun BrandHeader(eyebrow: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.acg_studio_avatar),
                contentDescription = "ACG Studio 图标",
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(11.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("ACG Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(eyebrow ?: "移动直播工作室", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(50),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Text(
                "0.3.002",
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                color = TextSecondary,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    screenCapturing: Boolean,
    screenFrameCount: Long,
    screenWidth: Int,
    screenHeight: Int,
    videoCodecName: String,
    videoFramesPerSecond: Float,
    videoBitrateBitsPerSecond: Int,
    videoKeyFrameCount: Long,
    captureError: String?,
    onScreenCaptureToggle: (Boolean) -> Unit,
    onConfigureStream: () -> Unit,
    onOpenAudio: () -> Unit
) {
    PageColumn(modifier) {
        BrandHeader()
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("准备好开始直播了吗？", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("把画面、声音和平台连接在一起。", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        PreviewCard(
            screenCapturing = screenCapturing,
            screenFrameCount = screenFrameCount,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            videoCodecName = videoCodecName,
            videoFramesPerSecond = videoFramesPerSecond,
            videoBitrateBitsPerSecond = videoBitrateBitsPerSecond,
            videoKeyFrameCount = videoKeyFrameCount,
            onToggle = { onScreenCaptureToggle(!screenCapturing) }
        )
        if (captureError != null) CaptureErrorCard(captureError)
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("直播准备", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    StatusPill("尚未开播", WarningContainer, WarningText)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("推流平台", "0 个", Icons.Outlined.Cast, Modifier.weight(1f))
                    MetricTile(
                        "音频输入",
                        "${(if (CaptureStateStore.state.systemAudioCapturing) 1 else 0) + (if (CaptureStateStore.state.microphoneCapturing) 1 else 0)} / 2",
                        Icons.Outlined.GraphicEq,
                        Modifier.weight(1f)
                    )
                }
                HorizontalDivider(color = OutlineSoft)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("H.264 硬件视频编码已接入；音频混音与推流仍在开发中。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onConfigureStream,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("配置推流")
            }
            OutlinedButton(
                onClick = onOpenAudio,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("音频设置")
            }
        }
        Text("设计目标：轻量、稳定、清晰可控。", color = TextSecondary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun PreviewCard(
    screenCapturing: Boolean,
    screenFrameCount: Long,
    screenWidth: Int,
    screenHeight: Int,
    videoCodecName: String,
    videoFramesPerSecond: Float,
    videoBitrateBitsPerSecond: Int,
    videoKeyFrameCount: Long,
    onToggle: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("视频编码", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                StatusPill(
                    if (screenCapturing) "硬件编码中" else "未启动",
                    if (screenCapturing) SuccessContainer else BrandBlueContainer,
                    if (screenCapturing) SuccessGreen else BrandBlue
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Color(0xFFF0F3F8)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Monitor, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(25.dp))
                    }
                    Text(
                        if (screenCapturing) "画面正在直接送入 H.264 硬件编码器" else "点击下方按钮开始屏幕硬件编码",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (screenCapturing) {
                        Text(
                            "${screenWidth} × ${screenHeight} · 已编码 $screenFrameCount 帧",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            "${videoCodecName.ifBlank { "H.264" }} · ${videoFramesPerSecond.toInt()} FPS · ${formatVideoBitrate(videoBitrateBitsPerSecond)} · I 帧 $videoKeyFrameCount",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (screenCapturing) "停止视频编码" else "开始视频编码")
            }
        }
    }
}

private fun formatVideoBitrate(bitsPerSecond: Int): String {
    if (bitsPerSecond <= 0) return "码率统计中"
    return "%.2f Mbps".format(java.util.Locale.US, bitsPerSecond / 1_000_000f)
}

@Composable
private fun CaptureErrorCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF1F0)),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF4C7C3))
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = Color(0xFFB3261E), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(9.dp))
            Text(message, color = Color(0xFF7F1D1D), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color(0xFFF7F9FC),
        shape = RoundedCornerShape(15.dp)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(9.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, background: Color, foreground: Color) {
    Surface(color = background, shape = RoundedCornerShape(50)) {
        Text(text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = foreground, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StreamScreen(modifier: Modifier = Modifier) {
    PageColumn(modifier) {
        BrandHeader("推流管理")
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("推流平台", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("管理直播目标，准备多平台同步推流。", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(BrandBlueContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Cast, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(30.dp))
                }
                Text("还没有添加推流平台", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("后续版本将支持添加 RTMP / RTMPS 推流地址，并查看每个平台的连接状态。", color = TextSecondary, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                StatusPill("推流引擎开发中", WarningContainer, WarningText)
            }
        }
        SectionTitle("第一阶段计划")
        InfoRow("多平台连接", "同一编码流分发到多个目标")
        InfoRow("连接状态", "分别显示连接、重连与错误状态")
        InfoRow("本地配置", "推流密钥仅保存在设备本地")
    }
}

@Composable
private fun AudioScreen(
    modifier: Modifier = Modifier,
    systemEnabled: Boolean,
    onSystemEnabledChange: (Boolean) -> Unit,
    systemVolume: Float,
    onSystemVolumeChange: (Float) -> Unit,
    systemLevel: Float,
    microphoneEnabled: Boolean,
    onMicrophoneEnabledChange: (Boolean) -> Unit,
    microphoneVolume: Float,
    onMicrophoneVolumeChange: (Float) -> Unit,
    microphoneLevel: Float,
    captureError: String?
) {
    PageColumn(modifier) {
        BrandHeader("音频控制")
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("音频控制台", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("分别管理系统声音与麦克风输入。", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        if (captureError != null) CaptureErrorCard(captureError)
        AudioSourceCard(
            title = "系统声音",
            description = "采集手机内部播放的声音，例如游戏音效。",
            icon = Icons.Outlined.VolumeUp,
            enabled = systemEnabled,
            onEnabledChange = onSystemEnabledChange,
            volume = systemVolume,
            onVolumeChange = onSystemVolumeChange,
            inputLevel = systemLevel
        )
        AudioSourceCard(
            title = "麦克风",
            description = "采集麦克风输入，例如主播解说。",
            icon = Icons.Outlined.Mic,
            enabled = microphoneEnabled,
            onEnabledChange = onMicrophoneEnabledChange,
            volume = microphoneVolume,
            onVolumeChange = onMicrophoneVolumeChange,
            inputLevel = microphoneLevel
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("输入电平监测", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("电平来自当前设备输入。0.2.001 仅采集与监测，尚未混音或推流；部分应用可能禁止系统声音采集。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Text(
                    "系统声音：${(CaptureStateStore.state.systemAudioLevel * 100).toInt()}%    麦克风：${(CaptureStateStore.state.microphoneLevel * 100).toInt()}%",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun AudioSourceCard(
    title: String,
    description: String,
    icon: ImageVector,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    inputLevel: Float
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
    ) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(BrandBlueContainer), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(if (enabled) "采集开关：已开启" else "采集开关：已关闭", color = if (enabled) SuccessGreen else TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            Text(description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("实时输入电平", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                Text("${(inputLevel * 100).toInt()}%", color = BrandBlue, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
            LinearProgressIndicator(
                progress = { inputLevel.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(8.dp)),
                color = BrandBlue,
                trackColor = Color(0xFFE7EBF2)
            )
            HorizontalDivider(color = OutlineSoft)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("混音音量", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = BrandBlue, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f
            )
            Text("当前版本先保存此设置；混音功能接入后生效，不影响采集开关。", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier, overlayEnabled: Boolean, onOverlayToggle: (Boolean) -> Unit) {
    PageColumn(modifier) {
        BrandHeader("应用设置")
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("基础偏好与项目信息。", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("直播参数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                InfoRow("默认分辨率", "后续支持 720p / 1080p")
                HorizontalDivider(color = OutlineSoft)
                InfoRow("默认帧率", "后续支持 30 / 60 FPS")
                HorizontalDivider(color = OutlineSoft)
                InfoRow("编码策略", "优先使用设备硬件编码")
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("悬浮控制窗", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("显示悬浮球与快捷栏", fontWeight = FontWeight.Medium)
                        Text("需要允许 ACG Studio 显示在其他应用上层。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = overlayEnabled, onCheckedChange = onOverlayToggle)
                }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("外观", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("浅色主题", fontWeight = FontWeight.Medium)
                        Text("当前版本采用 MD3 浅色简约风格。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill("默认", SuccessContainer, SuccessGreen)
                }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSoft)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("关于 ACG Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("版本 0.3.002 · 悬浮控制窗", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Text("低功耗 · 多平台推流 · 独立音频采集", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun InfoRow(title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(12.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary, textAlign = TextAlign.End)
    }
}
