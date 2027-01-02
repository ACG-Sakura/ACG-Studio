package com.acgstudio.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.acgstudio.mobile.capture.CaptureService
import com.acgstudio.mobile.capture.CaptureStateStore
import com.acgstudio.mobile.ui.ACGStudioApp
import com.acgstudio.mobile.ui.theme.ACGStudioTheme

class MainActivity : ComponentActivity() {
    private enum class PendingCaptureAction {
        SCREEN,
        SYSTEM_AUDIO,
        MICROPHONE
    }

    private var pendingCaptureAction: PendingCaptureAction? = null
    private lateinit var projectionLauncher: ActivityResultLauncher<Intent>
    private lateinit var audioPermissionLauncher: ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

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
                    onMicrophoneToggle = ::setMicrophoneCapture
                )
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
