package com.acgstudio.mobile.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.acgstudio.mobile.MainActivity
import com.acgstudio.mobile.R
import com.acgstudio.mobile.capture.CaptureService
import com.acgstudio.mobile.capture.CaptureStateStore
import java.util.Locale
import kotlin.math.abs

/** Lightweight overlay UI. CaptureService remains the owner of capture/codec resources. */
class OverlayControlService : Service() {
    private enum class Panel { NONE, STATUS, PRIVACY, AUDIO, END_CONFIRM }

    private lateinit var windowManager: WindowManager
    private lateinit var windowParams: WindowManager.LayoutParams
    private lateinit var root: LinearLayout
    private lateinit var toolbar: LinearLayout
    private lateinit var detail: LinearLayout
    private lateinit var avatar: ImageView
    private lateinit var timer: TextView
    private lateinit var stateDot: TextView
    private var expanded = false
    private var panel = Panel.NONE
    private var attached = false
    private var snappedRight = false
    private var systemSwitch: Switch? = null
    private var micSwitch: Switch? = null
    private var systemMeter: ProgressBar? = null
    private var micMeter: ProgressBar? = null
    private var statusLabel: TextView? = null
    private val statusValueViews = mutableListOf<TextView>()
    private val handler = Handler(Looper.getMainLooper())
    private var downRawX = 0f
    private var downRawY = 0f
    private var downWindowX = 0
    private var downWindowY = 0
    private var dragging = false
    private var renderPosted = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!attached) return
            try {
                refreshValues()
            } catch (error: Exception) {
                Log.e(TAG, "Failed to refresh overlay values", error)
            }
            if (attached) handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请先允许 ACG Studio 显示在其他应用上层。", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }

        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            buildViews()
            windowManager.addView(root, windowParams)
            attached = true
            handler.post(ticker)
        } catch (error: Exception) {
            Log.e(TAG, "Failed to create or attach overlay window", error)
            if (::windowManager.isInitialized && ::root.isInitialized) {
                try {
                    if (root.parent != null) windowManager.removeView(root)
                } catch (cleanupError: Exception) {
                    Log.w(TAG, "Overlay cleanup after startup failure also failed", cleanupError)
                }
            }
            Toast.makeText(
                this,
                "悬浮窗启动失败：${error.message ?: error.javaClass.simpleName}",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    private fun buildViews() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = rounded(DARK_PANEL, dp(22), BORDER)
        }
        avatar = ImageView(this).apply {
            setImageResource(R.drawable.acg_studio_avatar)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(DARK_AVATAR, dp(50), BORDER)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            contentDescription = "展开或收起 ACG Studio 悬浮栏"
            setOnClickListener {
                expanded = !expanded
                if (!expanded) panel = Panel.NONE
                requestRender()
            }
            setOnTouchListener(::onAvatarTouch)
        }
        timer = TextView(this).apply {
            text = "00:00:00"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, dp(8), 0)
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = "本次采集运行时长"
        }
        stateDot = TextView(this).apply {
            text = "●"
            textSize = 12f
            setTextColor(IDLE_COLOR)
            gravity = Gravity.CENTER
        }
        detail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(DARK_DETAIL, dp(18), BORDER)
        }
        render()
    }

    /**
     * Rebuild the overlay hierarchy. This method is only invoked during initial view
     * creation or from requestRender(), which posts work after the active touch callback.
     */
    private fun render() {
        root.removeAllViews()
        toolbar.removeAllViews()

        if (!expanded) {
            toolbar.background = rounded(DARK_PANEL, dp(50), BORDER)
            toolbar.addView(avatar, LinearLayout.LayoutParams(dp(46), dp(46)))
            root.addView(toolbar)
            detail.removeAllViews()
        } else {
            toolbar.background = rounded(DARK_PANEL, dp(22), BORDER)
            toolbar.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))

            val clock = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            clock.addView(stateDot, LinearLayout.LayoutParams(dp(14), dp(36)))
            clock.addView(timer)
            toolbar.addView(clock)
            toolbar.addView(verticalDivider(), LinearLayout.LayoutParams(dp(1), dp(28)).apply {
                leftMargin = dp(2)
                rightMargin = dp(3)
            })
            toolbar.addView(iconButton("▤", "直播状态", if (panel == Panel.STATUS) ACCENT_COLOR else Color.WHITE) {
                showPanel(Panel.STATUS)
            })
            toolbar.addView(iconButton("◉", "隐私模式", if (panel == Panel.PRIVACY) ACCENT_COLOR else Color.WHITE) {
                showPanel(Panel.PRIVACY)
            })
            toolbar.addView(iconButton("♫", "音频控制", if (panel == Panel.AUDIO) ACCENT_COLOR else Color.WHITE) {
                showPanel(Panel.AUDIO)
            })
            toolbar.addView(iconButton("■", "结束直播", END_COLOR) {
                showPanel(Panel.END_CONFIRM)
            })
            toolbar.addView(iconButton("▼", "收起详情面板") {
                panel = Panel.NONE
                requestRender()
            })
            root.addView(toolbar)

            if (panel != Panel.NONE) {
                buildPanel()
                root.addView(
                    detail,
                    LinearLayout.LayoutParams(overlayWidth(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(7)
                    }
                )
            } else {
                detail.removeAllViews()
            }
        }

        val width = if (expanded) overlayWidth() else dp(62)
        if (!::windowParams.isInitialized) {
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val savedX = prefs.getInt(PREF_X, dp(12))
            snappedRight = prefs.getBoolean(PREF_RIGHT, savedX > resources.displayMetrics.widthPixels / 2)
            windowParams = WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = savedX
                y = prefs.getInt(PREF_Y, dp(120))
            }
        } else {
            windowParams.width = width
            windowParams.height = WindowManager.LayoutParams.WRAP_CONTENT
            if (snappedRight) {
                windowParams.x = (resources.displayMetrics.widthPixels - width).coerceAtLeast(0)
            }
            if (attached) {
                try {
                    windowManager.updateViewLayout(root, windowParams)
                    root.post { clampVerticalPosition() }
                } catch (error: Exception) {
                    Log.w(TAG, "Unable to update overlay window layout", error)
                }
            }
        }
    }

    /** Schedule view re-parenting after Android finishes dispatching the current click. */
    private fun requestRender() {
        if (renderPosted || !attached) return
        renderPosted = true
        handler.post {
            renderPosted = false
            if (!attached) return@post
            try {
                render()
            } catch (error: Exception) {
                Log.e(TAG, "Failed to render overlay", error)
                Toast.makeText(
                    this,
                    "悬浮窗显示异常，已关闭控制窗。采集服务不会因此主动停止。",
                    Toast.LENGTH_LONG
                ).show()
                stopSelf()
            }
        }
    }

    private fun clampVerticalPosition() {
        if (!attached) return
        val maxY = (resources.displayMetrics.heightPixels - root.height - dp(64)).coerceAtLeast(dp(36))
        if (windowParams.y > maxY) {
            windowParams.y = maxY
            try {
                windowManager.updateViewLayout(root, windowParams)
            } catch (error: Exception) {
                Log.w(TAG, "Unable to clamp overlay vertical position", error)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::windowParams.isInitialized) return
        windowParams.width = if (expanded) overlayWidth() else dp(62)
        if (snappedRight) {
            windowParams.x = (resources.displayMetrics.widthPixels - windowParams.width).coerceAtLeast(0)
        }
        if (attached) {
            try {
                windowManager.updateViewLayout(root, windowParams)
                root.post { clampVerticalPosition() }
            } catch (error: Exception) {
                Log.w(TAG, "Unable to update overlay after configuration change", error)
            }
        }
    }

    private fun buildPanel() {
        detail.removeAllViews()
        systemSwitch = null
        micSwitch = null
        systemMeter = null
        micMeter = null
        statusLabel = null
        statusValueViews.clear()
        when (panel) {
            Panel.STATUS -> buildStatusPanel()
            Panel.PRIVACY -> buildPrivacyPanel()
            Panel.AUDIO -> buildAudioPanel()
            Panel.END_CONFIRM -> buildEndPanel()
            Panel.NONE -> Unit
        }
    }

    private fun buildStatusPanel() {
        val s = CaptureStateStore.state
        addTitle("直播状态")
        statusLabel = addText(
            if (s.videoEncoderActive) "● 本地编码中"
            else if (s.screenCapturing || s.systemAudioCapturing || s.microphoneCapturing) "● 正在采集"
            else "○ 尚未开始采集",
            14f,
            if (s.videoEncoderActive) LIVE_COLOR else MUTED_COLOR
        )
        infoRow("视频编码", if (s.videoEncoderActive) "H.264（硬件）" else "未启动")
        infoRow("编码器", s.videoCodecName.ifBlank { "—" })
        infoRow("分辨率", if (s.screenWidth > 0) "${s.screenWidth} × ${s.screenHeight}" else "—")
        infoRow(
            "FPS",
            if (s.videoFramesPerSecond > 0f) String.format(Locale.US, "%.1f FPS", s.videoFramesPerSecond) else "—"
        )
        infoRow("编码码率", formatBitrate(s.videoBitrateBitsPerSecond))
        infoRow("关键帧", s.videoKeyFrameCount.toString())
        infoRow("连接状态", "尚未推流（0.4.001 接入）")
        infoRow("实时网速", "推流接入后显示")
        detail.addView(divider(), dividerParams())
        detail.addView(textView("当前版本显示本地采集与编码状态，尚未连接直播平台。", 11f, MUTED_COLOR))
    }

    private fun buildPrivacyPanel() {
        addTitle("隐私模式")
        addText("暂时停止向直播间发送画面和音频，同时保持直播连接。", 13f, Color.WHITE)
        val control = Switch(this).apply {
            isEnabled = false
            isChecked = false
            text = "推流模块接入后启用"
            textSize = 12f
            setTextColor(MUTED_COLOR)
        }
        detail.addView(control)
        detail.addView(
            textView(
                "当前版本尚未接入 RTMP 推流，因此此开关暂不可用。后续会实现独立输出暂停，不改变系统声音、麦克风的采集开关或音量。",
                11f,
                MUTED_COLOR
            )
        )
    }

    private fun buildAudioPanel() {
        val s = CaptureStateStore.state
        addTitle("音频控制")
        systemSwitch = audioSwitchRow("系统声音", s.systemAudioCapturing, true)
        systemMeter = levelRow("系统声音电平", s.systemAudioLevel)
        detail.addView(divider(), dividerParams())
        micSwitch = audioSwitchRow("麦克风", s.microphoneCapturing, false)
        micMeter = levelRow("麦克风电平", s.microphoneLevel)
        detail.addView(divider(), dividerParams())
        detail.addView(textView("采集开关只控制对应输入的启停；独立混音音量将在 0.3.003 接入。", 11f, MUTED_COLOR))
    }

    private fun audioSwitchRow(label: String, checked: Boolean, system: Boolean): Switch {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(textView(label, 14f, Color.WHITE), LinearLayout.LayoutParams(0, dp(44), 1f))
        val control = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, enabled ->
                if (system) {
                    if (!enabled) CaptureService.stopSystemAudio(this@OverlayControlService)
                    else openMainForAction(MainActivity.ACTION_OVERLAY_ENABLE_SYSTEM_AUDIO)
                } else {
                    if (!enabled) CaptureService.stopMicrophone(this@OverlayControlService)
                    else openMainForAction(MainActivity.ACTION_OVERLAY_ENABLE_MICROPHONE)
                }
            }
        }
        row.addView(control)
        detail.addView(row)
        return control
    }

    private fun buildEndPanel() {
        addTitle("结束本次直播")
        addText("当前版本尚未连接直播平台。确认后将停止本次屏幕、系统声音和麦克风采集。", 13f, Color.WHITE)
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        actions.addView(actionButton("继续", false) {
            panel = Panel.NONE
            requestRender()
        })
        actions.addView(
            actionButton("结束采集", true) {
                CaptureService.stopAll(this@OverlayControlService)
                stopSelf()
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)).apply {
                leftMargin = dp(8)
            }
        )
        detail.addView(actions)
    }

    private fun showPanel(target: Panel) {
        // Selecting a toolbar icon always shows that panel; only the ▼ control closes it.
        panel = target
        expanded = true
        requestRender()
    }

    private fun refreshValues() {
        val s = CaptureStateStore.state
        val active = s.screenCapturing || s.systemAudioCapturing || s.microphoneCapturing
        val now = SystemClock.elapsedRealtime()
        val sessionStart = s.captureSessionStartedAtElapsedRealtime
        val elapsed = if (active && sessionStart > 0L) (now - sessionStart) / 1000L else 0L
        timer.text = String.format(Locale.US, "%02d:%02d:%02d", elapsed / 3600, (elapsed % 3600) / 60, elapsed % 60)
        stateDot.setTextColor(if (s.videoEncoderActive) LIVE_COLOR else if (active) WARNING_COLOR else IDLE_COLOR)
        statusLabel?.text = if (s.videoEncoderActive) "● 本地编码中" else if (active) "● 正在采集" else "○ 尚未开始采集"
        refreshSwitch(systemSwitch, s.systemAudioCapturing, true)
        refreshSwitch(micSwitch, s.microphoneCapturing, false)
        systemMeter?.progress = (s.systemAudioLevel * 100).toInt().coerceIn(0, 100)
        micMeter?.progress = (s.microphoneLevel * 100).toInt().coerceIn(0, 100)

        if (panel == Panel.STATUS && statusValueViews.size == 8) {
            val values = listOf(
                if (s.videoEncoderActive) "H.264（硬件）" else "未启动",
                s.videoCodecName.ifBlank { "—" },
                if (s.screenWidth > 0) "${s.screenWidth} × ${s.screenHeight}" else "—",
                if (s.videoFramesPerSecond > 0f) String.format(Locale.US, "%.1f FPS", s.videoFramesPerSecond) else "—",
                formatBitrate(s.videoBitrateBitsPerSecond),
                s.videoKeyFrameCount.toString(),
                "尚未推流（0.4.001 接入）",
                "推流接入后显示"
            )
            statusValueViews.forEachIndexed { index, view ->
                view.text = values[index]
            }
        }
    }

    private fun refreshSwitch(control: Switch?, checked: Boolean, system: Boolean) {
        if (control == null || control.isChecked == checked) return
        control.setOnCheckedChangeListener(null)
        control.isChecked = checked
        control.setOnCheckedChangeListener { _, enabled ->
            if (system) {
                if (!enabled) CaptureService.stopSystemAudio(this)
                else openMainForAction(MainActivity.ACTION_OVERLAY_ENABLE_SYSTEM_AUDIO)
            } else {
                if (!enabled) CaptureService.stopMicrophone(this)
                else openMainForAction(MainActivity.ACTION_OVERLAY_ENABLE_MICROPHONE)
            }
        }
    }

    private fun openMainForAction(action: String) {
        try {
            startActivity(Intent(this, MainActivity::class.java).apply {
                this.action = action
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        } catch (error: Exception) {
            Log.w(TAG, "Unable to open the main activity for an overlay action", error)
            Toast.makeText(this, "请返回 ACG Studio 主界面完成该操作。", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onAvatarTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downWindowX = windowParams.x
                downWindowY = windowParams.y
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && (abs(dx) > dp(6) || abs(dy) > dp(6))) dragging = true
                if (dragging && attached) {
                    windowParams.x = (downWindowX + dx).toInt().coerceAtLeast(0)
                    windowParams.y = (downWindowY + dy).toInt().coerceAtLeast(0)
                    try {
                        windowManager.updateViewLayout(root, windowParams)
                    } catch (error: Exception) {
                        Log.w(TAG, "Unable to move overlay while dragging", error)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) snapToEdge() else view.performClick()
                return true
            }
        }
        return true
    }

    private fun snapToEdge() {
        val screenWidth = resources.displayMetrics.widthPixels
        snappedRight = windowParams.x + root.width / 2 >= screenWidth / 2
        windowParams.x = if (snappedRight) (screenWidth - root.width).coerceAtLeast(0) else 0
        windowParams.y = windowParams.y.coerceIn(
            dp(36),
            (resources.displayMetrics.heightPixels - root.height - dp(80)).coerceAtLeast(dp(36))
        )
        try {
            windowManager.updateViewLayout(root, windowParams)
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt(PREF_X, windowParams.x)
                .putInt(PREF_Y, windowParams.y)
                .putBoolean(PREF_RIGHT, snappedRight)
                .apply()
        } catch (error: Exception) {
            Log.w(TAG, "Unable to snap overlay to screen edge", error)
        }
    }

    private fun iconButton(
        glyph: String,
        description: String,
        color: Int = Color.WHITE,
        action: () -> Unit
    ): TextView = TextView(this).apply {
        text = glyph
        textSize = 20f
        setTextColor(color)
        gravity = Gravity.CENTER
        contentDescription = description
        isClickable = true
        isFocusable = false
        background = rounded(0x33FFFFFF, dp(12), 0)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(44))
    }

    private fun addTitle(value: String) {
        detail.addView(textView(value, 15f, Color.WHITE).apply {
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
    }

    private fun addText(value: String, size: Float, color: Int): TextView = textView(value, size, color).also {
        detail.addView(
            it,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        )
    }

    private fun infoRow(label: String, value: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        row.addView(
            textView(label, 12f, MUTED_COLOR),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val valueView = textView(value, 12f, Color.WHITE).apply { gravity = Gravity.END }
        row.addView(valueView)
        statusValueViews.add(valueView)
        detail.addView(row)
    }

    private fun levelRow(label: String, value: Float): ProgressBar {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(textView(label, 11f, MUTED_COLOR), LinearLayout.LayoutParams(dp(96), dp(24)))
        val meter = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = (value * 100).toInt().coerceIn(0, 100)
            progressDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(4).toFloat()
                setColor(ACCENT_COLOR)
            }
        }
        row.addView(meter, LinearLayout.LayoutParams(0, dp(7), 1f))
        detail.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)))
        return meter
    }

    private fun actionButton(label: String, primary: Boolean, action: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(14), 0, dp(14), 0)
        background = rounded(if (primary) END_COLOR else 0xFF39445B.toInt(), dp(12), 0)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42))
    }

    private fun textView(value: String, size: Float, color: Int): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun divider(): View = View(this).apply { setBackgroundColor(0x44FFFFFF) }

    private fun dividerParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(1)
    ).apply {
        topMargin = dp(8)
        bottomMargin = dp(8)
    }

    private fun verticalDivider(): View = View(this).apply { setBackgroundColor(0x55FFFFFF) }

    private fun rounded(fill: Int, radius: Int, stroke: Int): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius.toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun overlayWidth(): Int = (resources.displayMetrics.widthPixels - dp(24))
        .coerceAtLeast(dp(280))
        .coerceAtMost(dp(460))

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun formatBitrate(value: Int): String = if (value <= 0) "—" else
        String.format(Locale.US, "%.2f Mbps", value / 1_000_000f)

    @Suppress("DEPRECATION")
    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE
    }

    override fun onDestroy() {
        attached = false
        renderPosted = false
        handler.removeCallbacksAndMessages(null)
        if (::windowManager.isInitialized && ::root.isInitialized) {
            try {
                if (root.parent != null) windowManager.removeView(root)
            } catch (error: Exception) {
                Log.w(TAG, "Overlay window was already detached during destruction", error)
            }
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ACGOverlay"
        private const val PREFS = "acg_overlay"
        private const val PREF_X = "x"
        private const val PREF_Y = "y"
        private const val PREF_RIGHT = "right"
        private val DARK_PANEL = 0xDD202A40.toInt()
        private val DARK_DETAIL = 0xE8222D45.toInt()
        private val DARK_AVATAR = 0xFF42318D.toInt()
        private val BORDER = 0x55FFFFFF
        private val ACCENT_COLOR = 0xFFB59AFF.toInt()
        private val LIVE_COLOR = 0xFF5DE08C.toInt()
        private val WARNING_COLOR = 0xFFFFC85C.toInt()
        private val IDLE_COLOR = 0xFF9AA3B4.toInt()
        private val MUTED_COLOR = 0xFFB9C2D2.toInt()
        private val END_COLOR = 0xFFE54B5B.toInt()

        fun start(context: Context) {
            if (Settings.canDrawOverlays(context)) {
                context.startService(Intent(context, OverlayControlService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayControlService::class.java))
        }
    }
}
