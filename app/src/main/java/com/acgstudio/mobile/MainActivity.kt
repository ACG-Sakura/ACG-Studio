package com.acgstudio.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.acgstudio.mobile.capture.CaptureService
import com.acgstudio.mobile.capture.CaptureStateStore
import com.acgstudio.mobile.overlay.OverlayControlService
import com.acgstudio.mobile.ui.ACGStudioApp
import com.acgstudio.mobile.ui.theme.ACGStudioTheme

class MainActivity : ComponentActivity() {
    private enum class PendingCaptureAction {
        SCREEN,
        SYSTEM_AUDIO,
        MICROPHONE
    }

    private var pendingCaptureAction: PendingCaptureAction? = null
    private var overlayEnabled by mutableStateOf(false)
    private lateinit var projectionLauncher: ActivityResultLauncher<Intent>
    private lateinit var audioPermissionLauncher: ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        overlayEnabled = getSharedPreferences(OVERLAY_PREFS, MODE_PRIVATE).getBoolean(OVERLAY_ENABLED, false) && Settings.canDrawOverlays(this)

        projectionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val action = pendingCaptureAction
            pendingCaptureAction = null
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null && action != null) {
                CaptureStateStore.clearError()
                CaptureService.startProjection(
                    context = this,
                    resultCode = result.resultCode,
                    resultData = data,
                    captureScreen = action == PendingCaptureAction.SCREEN,
                    captureSystemAudio = action == PendingCaptureAction.SYSTEM_AUDIO
                )
            } else if (action != null) {
                CaptureStateStore.setError("你取消了屏幕采集授权。采集功能尚未启动。")
            }
        }

        audioPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingCaptureAction
            pendingCaptureAction = null
            if (!granted || action == null) {
                CaptureStateStore.setError("未获得录音权限，因此无法启动所选音频采集。")
                return@registerForActivityResult
            }
            continueCaptureRequest(action)
        }

        setContent {
            ACGStudioTheme {
                ACGStudioApp(
                    onScreenCaptureToggle = ::setScreenCapture,
                    onSystemAudioToggle = ::setSystemAudioCapture,
                    onMicrophoneToggle = ::setMicrophoneCapture,
                    overlayEnabled = overlayEnabled,
                    onOverlayToggle = ::handleOverlayToggle
                )
            }
        }
        handleOverlayAction(intent)
    }

    override fun onResume() {
        super.onResume()
        val requested = getSharedPreferences(OVERLAY_PREFS, MODE_PRIVATE).getBoolean(OVERLAY_ENABLED, false)
        val allowed = Settings.canDrawOverlays(this)
        overlayEnabled = requested && allowed
        if (requested && allowed) {
            OverlayControlService.start(this)
        } else if (requested && !allowed) {
            getSharedPreferences(OVERLAY_PREFS, MODE_PRIVATE).edit().putBoolean(OVERLAY_ENABLED, false).apply()
            OverlayControlService.stop(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOverlayAction(intent)
    }

    private fun handleOverlayAction(intent: Intent?) {
        when (intent?.action) {
            ACTION_OVERLAY_ENABLE_SYSTEM_AUDIO -> setSystemAudioCapture(true)
            ACTION_OVERLAY_ENABLE_MICROPHONE -> setMicrophoneCapture(true)
        }
    }

    private fun handleOverlayToggle(enabled: Boolean) {
        val prefs = getSharedPreferences(OVERLAY_PREFS, MODE_PRIVATE)
        if (!enabled) {
            prefs.edit().putBoolean(OVERLAY_ENABLED, false).apply()
            overlayEnabled = false
            OverlayControlService.stop(this)
            return
        }
        prefs.edit().putBoolean(OVERLAY_ENABLED, true).apply()
        if (Settings.canDrawOverlays(this)) {
            overlayEnabled = true
            OverlayControlService.start(this)
        } else {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                overlayEnabled = false
                prefs.edit().putBoolean(OVERLAY_ENABLED, false).apply()
                CaptureStateStore.setError("无法打开悬浮窗权限设置，请在系统应用权限中手动允许。")
            }
        }
    }

    private fun setScreenCapture(enabled: Boolean) {
        if (!enabled) {
            CaptureService.stopScreen(this)
            return
        }
        CaptureStateStore.clearError()
        if (CaptureStateStore.state.projectionActive) {
            CaptureService.startScreen(this)
        } else {
            requestProjection(PendingCaptureAction.SCREEN)
        }
    }

    private fun setSystemAudioCapture(enabled: Boolean) {
        if (!enabled) {
            CaptureService.stopSystemAudio(this)
            return
        }
        CaptureStateStore.clearError()
        requestRecordAudioPermissionOrContinue(PendingCaptureAction.SYSTEM_AUDIO)
    }

    private fun setMicrophoneCapture(enabled: Boolean) {
        if (!enabled) {
            CaptureService.stopMicrophone(this)
            return
        }
        CaptureStateStore.clearError()
        requestRecordAudioPermissionOrContinue(PendingCaptureAction.MICROPHONE)
    }

    private fun requestRecordAudioPermissionOrContinue(action: PendingCaptureAction) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            continueCaptureRequest(action)
        } else {
            pendingCaptureAction = action
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun continueCaptureRequest(action: PendingCaptureAction) {
        when (action) {
            PendingCaptureAction.SCREEN -> {
                if (CaptureStateStore.state.projectionActive) CaptureService.startScreen(this)
                else requestProjection(action)
            }
            PendingCaptureAction.SYSTEM_AUDIO -> {
                if (android.os.Build.VERSION.SDK_INT < 29) {
                    CaptureStateStore.setError("系统声音采集需要 Android 10 或更高版本。")
                } else if (CaptureStateStore.state.projectionActive) {
                    CaptureService.startSystemAudio(this)
                } else {
                    requestProjection(action)
                }
            }
            PendingCaptureAction.MICROPHONE -> CaptureService.startMicrophone(this)
        }
    }

    companion object {
        const val ACTION_OVERLAY_ENABLE_SYSTEM_AUDIO = "com.acgstudio.mobile.overlay.ENABLE_SYSTEM_AUDIO"
        const val ACTION_OVERLAY_ENABLE_MICROPHONE = "com.acgstudio.mobile.overlay.ENABLE_MICROPHONE"
        private const val OVERLAY_PREFS = "acg_overlay_preferences"
        private const val OVERLAY_ENABLED = "overlay_enabled"
    }

    private fun requestProjection(action: PendingCaptureAction) {
        pendingCaptureAction = action
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            projectionLauncher.launch(manager.createScreenCaptureIntent())
        } catch (error: Exception) {
            pendingCaptureAction = null
            CaptureStateStore.setError("无法打开屏幕采集授权：${error.message ?: error.javaClass.simpleName}")
        }
    }
}
