package com.acgstudio.mobile.encoder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.SystemClock
import android.view.Surface
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * H.264 surface-input encoder used by the screen-capture VirtualDisplay.
 * Encoded output is drained and measured in 0.3.001; muxing and network output
 * are intentionally left for later milestones.
 */
data class VideoEncoderStats(
    val encodedFrameCount: Long = 0L,
    val keyFrameCount: Long = 0L,
    val framesPerSecond: Float = 0f,
    val bitrateBitsPerSecond: Int = 0
)

class SurfaceVideoEncoder(
    val width: Int,
    val height: Int,
    private val targetBitrate: Int = DEFAULT_BITRATE,
    private val targetFrameRate: Int = DEFAULT_FRAME_RATE,
    private val onStats: (VideoEncoderStats) -> Unit,
    private val onError: (String) -> Unit
) {
    companion object {
        const val MIME_TYPE = MediaFormat.MIMETYPE_VIDEO_AVC
        const val DEFAULT_FRAME_RATE = 30
        const val DEFAULT_BITRATE = 4_000_000
        private const val I_FRAME_INTERVAL_SECONDS = 2
        private const val OUTPUT_POLL_TIMEOUT_US = 10_000L
        private const val STATS_INTERVAL_MS = 500L

        private fun isHardwareEncoder(info: MediaCodecInfo): Boolean {
            return if (Build.VERSION.SDK_INT >= 29) {
                info.isHardwareAccelerated && !info.isSoftwareOnly
            } else {
                val name = info.name.lowercase()
                !name.startsWith("omx.google.") &&
                    !name.startsWith("c2.android.") &&
                    !name.startsWith("omx.android.") &&
                    !name.contains("software")
            }
        }

        private fun supportsSurfaceAvc(
            info: MediaCodecInfo,
            width: Int,
            height: Int,
            frameRate: Int
        ): Boolean {
            if (!info.isEncoder || info.supportedTypes.none { it.equals(MIME_TYPE, ignoreCase = true) }) {
                return false
            }
            return try {
                val capabilities = info.getCapabilitiesForType(MIME_TYPE)
                if (!capabilities.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)) {
                    return false
                }
                val video = capabilities.videoCapabilities ?: return false
                video.areSizeAndRateSupported(width, height, frameRate.toDouble())
            } catch (_: Exception) {
                false
            }
        }

        private fun chooseHardwareEncoder(width: Int, height: Int, frameRate: Int): MediaCodecInfo {
            val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { supportsSurfaceAvc(it, width, height, frameRate) }
                .filter(::isHardwareEncoder)
            return candidates.firstOrNull()
                ?: throw IllegalStateException(
                    "没有找到支持 ${width}×${height} @ ${frameRate} FPS 的 H.264 硬件编码器。"
                )
        }
    }

    private val running = AtomicBoolean(false)
    private val encodedFrames = AtomicLong(0L)
    private val keyFrames = AtomicLong(0L)

    @Volatile
    private var codec: MediaCodec? = null

    @Volatile
    private var drainThread: Thread? = null

    @Volatile
    var inputSurface: Surface? = null
        private set

    @Volatile
    var codecName: String = ""
        private set

    fun start() {
        check(!running.get()) { "视频编码器已经启动" }
        require(width >= 2 && height >= 2 && width % 2 == 0 && height % 2 == 0) {
            "H.264 编码分辨率必须为正偶数"
        }

        val codecInfo = chooseHardwareEncoder(width, height, targetFrameRate)
        val mediaFormat = MediaFormat.createVideoFormat(MIME_TYPE, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, targetFrameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL_SECONDS)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
        }

        val createdCodec = MediaCodec.createByCodecName(codecInfo.name)
        var createdSurface: Surface? = null
        try {
            createdCodec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            createdSurface = createdCodec.createInputSurface()
            createdCodec.start()

            codec = createdCodec
            inputSurface = createdSurface
            codecName = codecInfo.name
            encodedFrames.set(0L)
            keyFrames.set(0L)
            running.set(true)

            val thread = Thread({ drainOutput(createdCodec) }, "ACG-H264-Drain").apply {
                priority = Thread.NORM_PRIORITY
                start()
            }
            drainThread = thread
        } catch (error: Exception) {
            try { createdCodec.stop() } catch (_: Exception) { }
            try { createdCodec.release() } catch (_: Exception) { }
            try { createdSurface?.release() } catch (_: Exception) { }
            codec = null
            inputSurface = null
            throw error
        }
    }

    private fun drainOutput(activeCodec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var windowStartMs = SystemClock.elapsedRealtime()
        var windowFrames = 0L
        var windowBytes = 0L

        try {
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val outputIndex = activeCodec.dequeueOutputBuffer(info, OUTPUT_POLL_TIMEOUT_US)
                when {
                    outputIndex >= 0 -> {
                        try {
                            val isCodecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            val isEndOfStream = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            if (info.size > 0 && !isCodecConfig && !isEndOfStream) {
                                encodedFrames.incrementAndGet()
                                windowFrames++
                                windowBytes += info.size.toLong()
                                if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) {
                                    keyFrames.incrementAndGet()
                                }
                            }
                        } finally {
                            activeCodec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        // The encoder's negotiated format is available from getOutputFormat().
                        // The current milestone only needs the stream statistics.
                        activeCodec.outputFormat
                    }
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                }

                val now = SystemClock.elapsedRealtime()
                val elapsed = now - windowStartMs
                if (elapsed >= STATS_INTERVAL_MS) {
                    val fps = if (elapsed > 0L) windowFrames * 1000f / elapsed.toFloat() else 0f
                    val bitrate = if (elapsed > 0L) {
                        ((windowBytes * 8_000L) / elapsed).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    } else {
                        0
                    }
                    onStats(
                        VideoEncoderStats(
                            encodedFrameCount = encodedFrames.get(),
                            keyFrameCount = keyFrames.get(),
                            framesPerSecond = fps,
                            bitrateBitsPerSecond = bitrate
                        )
                    )
                    windowStartMs = now
                    windowFrames = 0L
                    windowBytes = 0L
                }
            }
        } catch (error: Exception) {
            if (running.compareAndSet(true, false)) {
                onError("H.264 编码输出异常：${error.message ?: error.javaClass.simpleName}")
            }
        }
    }

    fun stop() {
        running.set(false)
        val thread = drainThread
        thread?.interrupt()
        if (thread != null && Thread.currentThread() !== thread) {
            try {
                thread.join(500L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        drainThread = null

        val oldCodec = codec
        codec = null
        try { oldCodec?.stop() } catch (_: Exception) { }
        try { oldCodec?.release() } catch (_: Exception) { }

        val oldSurface = inputSurface
        inputSurface = null
        try { oldSurface?.release() } catch (_: Exception) { }
    }
}
