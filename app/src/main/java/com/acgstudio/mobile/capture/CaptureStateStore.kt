package com.acgstudio.mobile.capture

import android.os.Handler
import android.os.Looper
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
    val errorMessage: String? = null
)

object CaptureStateStore {
    private val mainHandler = Handler(Looper.getMainLooper())

    var state by mutableStateOf(CaptureUiState())
        private set

    fun update(transform: (CaptureUiState) -> CaptureUiState) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            state = transform(state)
        } else {
            mainHandler.post { state = transform(state) }
        }
    }

    fun setError(message: String?) {
        update { it.copy(errorMessage = message) }
    }

    fun clearError() = setError(null)
}
