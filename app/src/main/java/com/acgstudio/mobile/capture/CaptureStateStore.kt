package com.acgstudio.mobile.capture

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** UI-facing capture state. All updates are marshalled onto the main thread. */
data class CaptureUiState(
    val projectionActive: Boolean = false,
    val screenCapturing: Boolean = false,
    val screenFrameCount: Long = 0L,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val videoEncoderActive: Boolean = false,
    val videoCodecName: String = "",
    val videoFramesPerSecond: Float = 0f,
    val videoBitrateBitsPerSecond: Int = 0,
    val videoKeyFrameCount: Long = 0L,
    val systemAudioCapturing: Boolean = false,
    val systemAudioLevel: Float = 0f,
    val microphoneCapturing: Boolean = false,
    val microphoneLevel: Float = 0f,
    val errorMessage: String? = null,
    val captureSessionStartedAtElapsedRealtime: Long = 0L
)

object CaptureStateStore {
    private val mainHandler = Handler(Looper.getMainLooper())

    var state by mutableStateOf(CaptureUiState())
        private set

    fun update(transform: (CaptureUiState) -> CaptureUiState) {
        val apply = {
            val previous = state
            val transformed = transform(previous)
            val wasActive = previous.screenCapturing || previous.systemAudioCapturing || previous.microphoneCapturing
            val isActive = transformed.screenCapturing || transformed.systemAudioCapturing || transformed.microphoneCapturing
            val sessionStart = when {
                !wasActive && isActive -> SystemClock.elapsedRealtime()
                !isActive -> 0L
                else -> previous.captureSessionStartedAtElapsedRealtime
            }
            state = transformed.copy(captureSessionStartedAtElapsedRealtime = sessionStart)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) apply() else mainHandler.post { apply() }
    }

    fun setError(message: String?) {
        update { it.copy(errorMessage = message) }
    }

    fun clearError() = setError(null)
}
