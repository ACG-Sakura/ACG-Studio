package com.acgstudio.mobile.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import com.acgstudio.mobile.MainActivity
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Owns the long-lived capture resources. Audio is measured locally only in 0.2.001;
 * encoding, mixing and network transmission are intentionally not part of this version.
 */
class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var projectionForegroundRequested = false
    private var microphoneForegroundRequested = false
    private var isForeground = false

    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var screenHandlerThread: HandlerThread? = null
    private val screenFrames = AtomicLong(0L)
    private var lastFrameStateUpdateMs = 0L

    private var systemAudioSession: AudioCaptureSession? = null
    private var microphoneSession: AudioCaptureSession? = null

    private data class AudioCaptureSession(
        val recorder: AudioRecord,
        val running: AtomicBoolean,
        val thread: Thread
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_PROJECTION -> startProjectionFromIntent(intent)
            ACTION_START_SCREEN -> startScreenCapture()
            ACTION_STOP_SCREEN -> stopScreenCapture()
            ACTION_START_SYSTEM_AUDIO -> startSystemAudioCapture()
            ACTION_STOP_SYSTEM_AUDIO -> stopSystemAudioCapture()
            ACTION_START_MICROPHONE -> startMicrophoneCapture()
            ACTION_STOP_MICROPHONE -> stopMicrophoneCapture()
            ACTION_STOP_ALL -> stopEverything()
            else -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startProjectionFromIntent(command: Intent) {
        if (projection != null) {
            if (command.getBooleanExtra(EXTRA_CAPTURE_SCREEN, false)) startScreenCapture()
            if (command.getBooleanExtra(EXTRA_CAPTURE_SYSTEM_AUDIO, false)) startSystemAudioCapture()
            return
        }

        val resultCode = command.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = getResultData(command)
        if (resultData == null || resultCode == 0) {
            reportError("没有取得屏幕采集授权，请重新尝试。")
            stopIfIdle()
            return
        }

        projectionForegroundRequested = true
        try {
            updateForegroundNotification()
            val manager = getSystemService(MediaProjectionManager::class.java)
            val createdProjection = manager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("系统未能创建屏幕采集会话")
                
            projection = createdProjection
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    handleProjectionStopped()
                }

                override fun onCapturedContentResize(width: Int, height: Int) {
                    resizeScreenCapture(width, height)
                }
            }
            projectionCallback = callback
            createdProjection.registerCallback(callback, Handler(Looper.getMainLooper()))
            CaptureStateStore.update { it.copy(projectionActive = true, errorMessage = null) }

            if (command.getBooleanExtra(EXTRA_CAPTURE_SCREEN, false)) startScreenCapture()
            if (command.getBooleanExtra(EXTRA_CAPTURE_SYSTEM_AUDIO, false)) startSystemAudioCapture()
            updateForegroundNotification()
        } catch (security: SecurityException) {
            projectionForegroundRequested = false
            reportError("系统拒绝了屏幕采集权限：${security.message ?: "权限不可用"}")
            releaseProjection(stopPlatformProjection = true)
            updateForegroundOrStop()
        } catch (error: Exception) {
            projectionForegroundRequested = false
            reportError("无法启动屏幕采集：${error.message ?: error.javaClass.simpleName}")
            releaseProjection(stopPlatformProjection = true)
            updateForegroundOrStop()
        }
    }

    @Suppress("DEPRECATION")
    private fun getResultData(command: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= 33) {
            command.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            command.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    private fun startScreenCapture() {
        val activeProjection = projection
        if (activeProjection == null) {
            reportError("屏幕采集会话尚未授权，请重新打开屏幕采集。")
            return
        }
        val existingDisplay = virtualDisplay
        val existingReader = imageReader
        if (existingDisplay != null && existingReader != null) {
            // Android 14+ permits only one VirtualDisplay creation per MediaProjection token.
            // Reuse the existing display surface when screen capture is resumed during an
            // active system-audio projection session.
            existingDisplay.setSurface(existingReader.surface)
            screenFrames.set(0L)
            CaptureStateStore.update {
                it.copy(
                    screenCapturing = true,
                    screenFrameCount = 0L,
                    errorMessage = null
                )
            }
            updateForegroundNotification()
            return
        }

        try {
            val (width, height) = getCaptureSize()
            val densityDpi = resources.displayMetrics.densityDpi
            val reader = createImageReader(width, height)
            val handlerThread = HandlerThread("ACG-ScreenCapture").apply { start() }
            screenHandlerThread = handlerThread
            reader.setOnImageAvailableListener({ source ->
                val image = try {
                    source.acquireLatestImage()
                } catch (_: IllegalStateException) {
                    null
                }
                if (image != null) {
                    image.close()
                    screenFrames.incrementAndGet()
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastFrameStateUpdateMs >= 500L) {
                        lastFrameStateUpdateMs = now
                        CaptureStateStore.update {
                            it.copy(screenFrameCount = screenFrames.get(), screenCapturing = true)
                        }
                    }
                }
            }, Handler(handlerThread.looper))

            val display = activeProjection.createVirtualDisplay(
                "ACGStudioScreenCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                Handler(handlerThread.looper)
            ) ?: throw IllegalStateException("系统没有创建虚拟显示屏")

            imageReader = reader
            virtualDisplay = display
            screenFrames.set(0L)
            lastFrameStateUpdateMs = 0L
            CaptureStateStore.update {
                it.copy(
                    screenCapturing = true,
                    screenFrameCount = 0L,
                    screenWidth = width,
                    screenHeight = height,
                    errorMessage = null
                )
            }
            updateForegroundNotification()
        } catch (error: Exception) {
            releaseScreenResources()
            reportError("屏幕画面采集启动失败：${error.message ?: error.javaClass.simpleName}")
            stopProjectionIfUnused()
        }
    }

    private fun createImageReader(width: Int, height: Int): ImageReader {
        return ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
    }

    @Suppress("DEPRECATION")
    private fun getCaptureSize(): Pair<Int, Int> {
        val metrics = DisplayMetrics()
        val windowManager = getSystemService(WindowManager::class.java)
        val bounds = if (Build.VERSION.SDK_INT >= 30) {
            windowManager.maximumWindowMetrics.bounds
        } else {
            windowManager.defaultDisplay.getRealMetrics(metrics)
            android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }

        // Keep the first capture target modest. The encoder stage can later expose 720p/1080p choices.
        val scale = min(1f, MAX_CAPTURE_LONG_EDGE.toFloat() / max(bounds.width(), bounds.height()).toFloat())
        val width = max(2, ((bounds.width() * scale).toInt() / 2) * 2)
        val height = max(2, ((bounds.height() * scale).toInt() / 2) * 2)
        return width to height
    }

    private fun resizeScreenCapture(sourceWidth: Int, sourceHeight: Int) {
        if (!CaptureStateStore.state.screenCapturing || virtualDisplay == null || sourceWidth <= 0 || sourceHeight <= 0) return
        try {
            val scale = min(1f, MAX_CAPTURE_LONG_EDGE.toFloat() / max(sourceWidth, sourceHeight).toFloat())
            val width = max(2, ((sourceWidth * scale).toInt() / 2) * 2)
            val height = max(2, ((sourceHeight * scale).toInt() / 2) * 2)
            val oldReader = imageReader ?: return
            val newReader = createImageReader(width, height)
            val handler = screenHandlerThread?.looper?.let(::Handler) ?: Handler(Looper.getMainLooper())
            newReader.setOnImageAvailableListener({ source ->
                val image = try { source.acquireLatestImage() } catch (_: IllegalStateException) { null }
                if (image != null) {
                    image.close()
                    screenFrames.incrementAndGet()
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastFrameStateUpdateMs >= 500L) {
                        lastFrameStateUpdateMs = now
                        CaptureStateStore.update { it.copy(screenFrameCount = screenFrames.get(), screenCapturing = true) }
                    }
                }
            }, handler)
            virtualDisplay?.resize(width, height, resources.displayMetrics.densityDpi)
            virtualDisplay?.setSurface(newReader.surface)
            oldReader.setOnImageAvailableListener(null, null)
            imageReader = newReader
            oldReader.close()
            CaptureStateStore.update { it.copy(screenWidth = width, screenHeight = height) }
        } catch (error: Exception) {
            reportError("屏幕尺寸调整失败：${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun stopScreenCapture() {
        // If system-audio capture still owns the projection token, retain the one VirtualDisplay
        // object and detach its surface. This avoids creating a second VirtualDisplay with the
        // same one-use MediaProjection token if the user resumes screen capture.
        if (systemAudioSession != null && virtualDisplay != null) {
            try { virtualDisplay?.setSurface(null) } catch (_: Exception) { }
        } else {
            releaseScreenResources()
        }
        CaptureStateStore.update {
            it.copy(screenCapturing = false, screenFrameCount = 0L)
        }
        stopProjectionIfUnused()
    }

    private fun releaseScreenResources() {
        try { virtualDisplay?.setSurface(null) } catch (_: Exception) { }
        try { virtualDisplay?.release() } catch (_: Exception) { }
        virtualDisplay = null
        try { imageReader?.setOnImageAvailableListener(null, null) } catch (_: Exception) { }
        try { imageReader?.close() } catch (_: Exception) { }
        imageReader = null
        screenHandlerThread?.quitSafely()
        screenHandlerThread = null
    }

    private fun startSystemAudioCapture() {
        if (systemAudioSession != null) return
        if (Build.VERSION.SDK_INT < 29) {
            reportError("系统声音采集需要 Android 10 或更高版本。")
            return
        }
        val activeProjection = projection
        if (activeProjection == null) {
            reportError("系统声音采集需要先取得屏幕采集授权。")
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            reportError("尚未获得录音权限，系统声音采集需要此权限。")
            stopProjectionIfUnused()
            return
        }

        try {
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(AUDIO_SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()
            val minBuffer = AudioRecord.getMinBufferSize(
                AUDIO_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IllegalStateException("设备不支持所需的系统音频格式")

            val config = AudioPlaybackCaptureConfiguration.Builder(activeProjection)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            val recorder = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(max(minBuffer * 2, AUDIO_SAMPLE_RATE * 2 * 2 / 5))
                .setAudioPlaybackCaptureConfig(config)
                .build()
            startAudioRecorder(recorder, channels = 2, systemAudio = true)
        } catch (security: SecurityException) {
            reportError("系统声音采集权限不足：${security.message ?: "请检查授权"}")
            stopProjectionIfUnused()
        } catch (error: Exception) {
            reportError("系统声音采集启动失败：${error.message ?: error.javaClass.simpleName}")
            stopProjectionIfUnused()
        }
    }

    private fun startMicrophoneCapture() {
        if (microphoneSession != null) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            reportError("尚未获得麦克风权限。")
            return
        }

        microphoneForegroundRequested = true
        try {
            updateForegroundNotification()
            val channelMask = AudioFormat.CHANNEL_IN_MONO
            val minBuffer = AudioRecord.getMinBufferSize(
                AUDIO_SAMPLE_RATE,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IllegalStateException("设备不支持所需的麦克风格式")
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(AUDIO_SAMPLE_RATE)
                .setChannelMask(channelMask)
                .build()
            val recorder = AudioRecord.Builder()
                .setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                .setAudioFormat(format)
                .setBufferSizeInBytes(max(minBuffer * 2, AUDIO_SAMPLE_RATE * 2 / 5))
                .build()
            startAudioRecorder(recorder, channels = 1, systemAudio = false)
        } catch (security: SecurityException) {
            microphoneForegroundRequested = false
            reportError("麦克风权限不足：${security.message ?: "请检查授权"}")
            updateForegroundOrStop()
        } catch (error: Exception) {
            microphoneForegroundRequested = false
            reportError("麦克风采集启动失败：${error.message ?: error.javaClass.simpleName}")
            updateForegroundOrStop()
        }
    }

    private fun startAudioRecorder(recorder: AudioRecord, channels: Int, systemAudio: Boolean) {
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("AudioRecord 初始化失败")
        }
        recorder.startRecording()
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            throw IllegalStateException("AudioRecord 未进入录音状态")
        }

        val running = AtomicBoolean(true)
        val label = if (systemAudio) "ACG-SystemAudio" else "ACG-Microphone"
        lateinit var session: AudioCaptureSession
        val audioThread = Thread({
            val samples = ShortArray(AUDIO_READ_SAMPLES * channels)
            var lastUiUpdate = 0L
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val count = try {
                    recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                } catch (error: Exception) {
                    if (running.get()) {
                        mainHandler.post {
                            val active = if (systemAudio) systemAudioSession else microphoneSession
                            if (running.get() && active === session) onAudioReadFailure(systemAudio, session, error)
                        }
                    }
                    break
                }
                if (count > 0 && running.get()) {
                    var sumSquares = 0.0
                    for (index in 0 until count) {
                        val value = samples[index].toDouble() / Short.MAX_VALUE.toDouble()
                        sumSquares += value * value
                    }
                    val rms = sqrt(sumSquares / count.toDouble()).toFloat().coerceIn(0f, 1f)
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastUiUpdate >= 100L && running.get()) {
                        lastUiUpdate = now
                        // Re-check the active session on the main thread so a late read result
                        // from a stopped recorder cannot overwrite the stopped/zero meter state.
                        mainHandler.post {
                            val active = if (systemAudio) systemAudioSession else microphoneSession
                            if (running.get() && active === session) {
                                if (systemAudio) {
                                    CaptureStateStore.update { it.copy(systemAudioLevel = rms) }
                                } else {
                                    CaptureStateStore.update { it.copy(microphoneLevel = rms) }
                                }
                            }
                        }
                    }
                } else if (count < 0 && running.get()) {
                    mainHandler.post {
                        val active = if (systemAudio) systemAudioSession else microphoneSession
                        if (running.get() && active === session) {
                            onAudioReadFailure(systemAudio, session, IllegalStateException("AudioRecord read error: $count"))
                        }
                    }
                    break
                }
            }
        }, label).apply { priority = Thread.NORM_PRIORITY }
        session = AudioCaptureSession(recorder, running, audioThread)
        if (systemAudio) {
            systemAudioSession = session
            CaptureStateStore.update { it.copy(systemAudioCapturing = true, systemAudioLevel = 0f, errorMessage = null) }
        } else {
            microphoneSession = session
            CaptureStateStore.update { it.copy(microphoneCapturing = true, microphoneLevel = 0f, errorMessage = null) }
        }
        audioThread.start()
        updateForegroundNotification()
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun onAudioReadFailure(systemAudio: Boolean, failedSession: AudioCaptureSession, error: Exception) {
        val currentSession = if (systemAudio) systemAudioSession else microphoneSession
        if (currentSession !== failedSession) return
        if (systemAudio) {
            stopSystemAudioRecorderOnly()
            CaptureStateStore.update { it.copy(systemAudioCapturing = false, systemAudioLevel = 0f) }
        } else {
            stopMicrophoneRecorderOnly()
            CaptureStateStore.update { it.copy(microphoneCapturing = false, microphoneLevel = 0f) }
            microphoneForegroundRequested = false
        }
        reportError("音频采集已中断：${error.message ?: error.javaClass.simpleName}")
        stopProjectionIfUnused()
        updateForegroundOrStop()
    }

    private fun stopSystemAudioCapture() {
        stopSystemAudioRecorderOnly()
        CaptureStateStore.update { it.copy(systemAudioCapturing = false, systemAudioLevel = 0f) }
        stopProjectionIfUnused()
        updateForegroundOrStop()
    }

    private fun stopSystemAudioRecorderOnly() {
        stopAudioSession(systemAudioSession)
        systemAudioSession = null
    }

    private fun stopMicrophoneCapture() {
        stopMicrophoneRecorderOnly()
        microphoneForegroundRequested = false
        CaptureStateStore.update { it.copy(microphoneCapturing = false, microphoneLevel = 0f) }
        updateForegroundOrStop()
    }

    private fun stopMicrophoneRecorderOnly() {
        stopAudioSession(microphoneSession)
        microphoneSession = null
    }

    private fun stopAudioSession(session: AudioCaptureSession?) {
        if (session == null) return
        session.running.set(false)
        try {
            if (session.recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) session.recorder.stop()
        } catch (_: Exception) { }
        try { session.recorder.release() } catch (_: Exception) { }
        session.thread.interrupt()
        if (Thread.currentThread() !== session.thread) {
            try {
                session.thread.join(250L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    private fun stopProjectionIfUnused() {
        if (!CaptureStateStore.state.screenCapturing && !CaptureStateStore.state.systemAudioCapturing) {
            releaseProjection(stopPlatformProjection = true)
        }
        updateForegroundOrStop()
    }

    private fun releaseProjection(stopPlatformProjection: Boolean) {
        val oldProjection = projection
        projection = null
        projectionCallback?.let { callback ->
            try { oldProjection?.unregisterCallback(callback) } catch (_: Exception) { }
        }
        projectionCallback = null
        releaseScreenResources()
        if (systemAudioSession != null) stopSystemAudioRecorderOnly()
        projectionForegroundRequested = false
        CaptureStateStore.update {
            it.copy(
                projectionActive = false,
                screenCapturing = false,
                screenFrameCount = 0L,
                screenWidth = 0,
                screenHeight = 0,
                systemAudioCapturing = false,
                systemAudioLevel = 0f
            )
        }
        if (stopPlatformProjection) {
            try { oldProjection?.stop() } catch (_: Exception) { }
        }
    }

    private fun handleProjectionStopped() {
        releaseProjection(stopPlatformProjection = false)
        reportError("屏幕采集授权已结束。需要继续采集时，请重新授权。")
        updateForegroundOrStop()
    }

    private fun stopEverything() {
        stopSystemAudioRecorderOnly()
        stopMicrophoneRecorderOnly()
        microphoneForegroundRequested = false
        releaseProjection(stopPlatformProjection = true)
        CaptureStateStore.update {
            it.copy(
                projectionActive = false,
                screenCapturing = false,
                systemAudioCapturing = false,
                microphoneCapturing = false,
                screenFrameCount = 0L,
                systemAudioLevel = 0f,
                microphoneLevel = 0f
            )
        }
        updateForegroundOrStop()
    }

    private fun reportError(message: String) {
        CaptureStateStore.setError(message)
    }

    private fun stopIfIdle() {
        if (!microphoneForegroundRequested && !projectionForegroundRequested) stopSelf()
    }

    private fun updateForegroundOrStop() {
        if (!projectionForegroundRequested && !microphoneForegroundRequested) {
            if (isForeground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                isForeground = false
            }
            stopSelf()
        } else {
            updateForegroundNotification()
        }
    }

    private fun updateForegroundNotification() {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 30) {
            var serviceTypes = 0
            if (projectionForegroundRequested) serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (microphoneForegroundRequested) serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (serviceTypes == 0) {
                if (isForeground) stopForeground(STOP_FOREGROUND_REMOVE)
                isForeground = false
                return
            }
            startForeground(NOTIFICATION_ID, notification, serviceTypes)
        } else if (Build.VERSION.SDK_INT >= 29 && projectionForegroundRequested) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForeground = true
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "ACG Studio 采集状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "当屏幕或音频采集运行时显示"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openApp = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val activeSources = buildList {
            if (CaptureStateStore.state.screenCapturing) add("屏幕")
            if (CaptureStateStore.state.systemAudioCapturing) add("系统声音")
            if (CaptureStateStore.state.microphoneCapturing) add("麦克风")
        }
        val text = when {
            activeSources.isNotEmpty() -> "${activeSources.joinToString("、")}采集中"
            projectionForegroundRequested -> "屏幕采集授权已建立"
            microphoneForegroundRequested -> "麦克风采集准备中"
            else -> "采集服务运行中"
        }
        return Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("ACG Studio")
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 2001
        private const val NOTIFICATION_CHANNEL_ID = "acg_studio_capture"
        private const val MAX_CAPTURE_LONG_EDGE = 1600
        private const val AUDIO_SAMPLE_RATE = 48_000
        private const val AUDIO_READ_SAMPLES = 4_800

        private const val ACTION_START_PROJECTION = "com.acgstudio.mobile.capture.START_PROJECTION"
        private const val ACTION_START_SCREEN = "com.acgstudio.mobile.capture.START_SCREEN"
        private const val ACTION_STOP_SCREEN = "com.acgstudio.mobile.capture.STOP_SCREEN"
        private const val ACTION_START_SYSTEM_AUDIO = "com.acgstudio.mobile.capture.START_SYSTEM_AUDIO"
        private const val ACTION_STOP_SYSTEM_AUDIO = "com.acgstudio.mobile.capture.STOP_SYSTEM_AUDIO"
        private const val ACTION_START_MICROPHONE = "com.acgstudio.mobile.capture.START_MICROPHONE"
        private const val ACTION_STOP_MICROPHONE = "com.acgstudio.mobile.capture.STOP_MICROPHONE"
        private const val ACTION_STOP_ALL = "com.acgstudio.mobile.capture.STOP_ALL"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"
        private const val EXTRA_CAPTURE_SCREEN = "capture_screen"
        private const val EXTRA_CAPTURE_SYSTEM_AUDIO = "capture_system_audio"

        fun startProjection(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            captureScreen: Boolean,
            captureSystemAudio: Boolean
        ) {
            val command = Intent(context, CaptureService::class.java)
                .setAction(ACTION_START_PROJECTION)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, resultData)
                .putExtra(EXTRA_CAPTURE_SCREEN, captureScreen)
                .putExtra(EXTRA_CAPTURE_SYSTEM_AUDIO, captureSystemAudio)
            context.startForegroundService(command)
        }

        fun startScreen(context: Context) = sendForegroundCommand(context, ACTION_START_SCREEN)
        fun stopScreen(context: Context) = sendCommand(context, ACTION_STOP_SCREEN)
        fun startSystemAudio(context: Context) = sendCommand(context, ACTION_START_SYSTEM_AUDIO)
        fun stopSystemAudio(context: Context) = sendCommand(context, ACTION_STOP_SYSTEM_AUDIO)
        fun startMicrophone(context: Context) = sendForegroundCommand(context, ACTION_START_MICROPHONE)
        fun stopMicrophone(context: Context) = sendCommand(context, ACTION_STOP_MICROPHONE)
        fun stopAll(context: Context) = sendCommand(context, ACTION_STOP_ALL)

        private fun sendForegroundCommand(context: Context, action: String) {
            context.startForegroundService(Intent(context, CaptureService::class.java).setAction(action))
        }

        private fun sendCommand(context: Context, action: String) {
            context.startService(Intent(context, CaptureService::class.java).setAction(action))
        }
    }
}
