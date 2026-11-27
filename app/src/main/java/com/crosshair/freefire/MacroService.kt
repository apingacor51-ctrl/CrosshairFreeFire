package com.crosshair.freefire

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Foreground service: menampilkan marker titik klik + panel kontrol macro yang mengambang. */
class MacroService : Service() {

    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var overlay: MacroOverlay? = null

    override fun onCreate() {
        super.onCreate()
        MacroStore.init(applicationContext)
        createChannel()
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }

        val o = MacroOverlay(this, wm) { MacroEngine.stop(); stopSelf() }
        overlay = o
        o.show()
        running.value = true

        scope.launch {
            combine(
                MacroEngine.state, MacroEngine.count, MacroEngine.message,
                MacroStore.state, editing
            ) { st, c, m, s, e -> Snap(st, c, m, s, e) }
                .collect { o.render(it.state, it.count, it.msg, it.s, it.editing) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EMERGENCY) {
            MacroEngine.stop()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        MacroEngine.stop()
        overlay?.destroy()
        overlay = null
        running.value = false
        editing.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "RUMPIN Macro", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 11, Intent(this, MacroService::class.java).setAction(ACTION_EMERGENCY),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("RUMPIN Macro aktif")
            .setContentText("Gunakan tombol berhenti darurat bila perlu")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "BERHENTI DARURAT", stop)
            .build()
    }

    private data class Snap(
        val state: MacroState, val count: Int, val msg: String?,
        val s: MacroSettings, val editing: Boolean
    )

    companion object {
        const val CHANNEL = "macro_overlay"
        const val NOTIF_ID = 1002
        const val ACTION_EMERGENCY = "com.crosshair.freefire.MACRO_EMERGENCY"
        val running = MutableStateFlow(false)
        val editing = MutableStateFlow(false)
    }
}

/** Lingkaran penanda titik klik. */
class MarkerView(ctx: Context) : View(ctx) {
    var editing = false
        set(v) { field = v; invalidate() }
    var active = false
        set(v) { field = v; invalidate() }

    private val d = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * d }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(45, 0, 179, 255) }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 4f * d
        val col = if (active) Color.parseColor("#00F0FF") else Color.parseColor("#00B3FF")
        ring.color = col
        dot.color = col
        ring.pathEffect = if (editing) DashPathEffect(floatArrayOf(10f * d, 6f * d), 0f) else null
        if (editing) c.drawCircle(cx, cy, r, fill)
        c.drawCircle(cx, cy, r, ring)
        c.drawLine(cx - r * 0.5f, cy, cx + r * 0.5f, cy, ring)
        c.drawLine(cx, cy - r * 0.5f, cx, cy + r * 0.5f, ring)
        c.drawCircle(cx, cy, 3f * d, dot)
    }
}

/** Marker titik klik + panel kontrol (bisa dipindahkan, Pause/Resume, berhenti darurat). */
class MacroOverlay(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onEmergency: () -> Unit
) {
    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val neon = Color.parseColor("#00B3FF")
    private val cyan = Color.parseColor("#00F0FF")
    private val pink = Color.parseColor("#FF2E93")
    private val amber = Color.parseColor("#FFC107")
    private val bgColor = Color.parseColor("#F2050A18")
    private val cardColor = Color.parseColor("#14224A")
    private val dim = Color.parseColor("#B3FFFFFF")
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun params(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private val markerLp = params(dp(64), dp(64), baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
    private val panelLp = params(dp(250), wrap, baseFlags).apply { x = dp(16); y = dp(40) }

    private var marker: MarkerView? = null
    private var panel: LinearLayout? = null
    private var shown = false
    private var updating = false
    private var lastState = MacroState.IDLE

    private lateinit var tvStatus: TextView
    private lateinit var tvInfo: TextView
    private lateinit var tvMsg: TextView
    private lateinit var btnMain: TextView
    private lateinit var btnPoint: TextView
    private lateinit var seekLevel: SeekBar

    fun show() {
        val m = MarkerView(ctx)
        var lx = 0f
        var ly = 0f
        m.setOnTouchListener { _, e ->
            if (!MacroService.editing.value) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { lx = e.rawX; ly = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    val (sw, sh) = screenSize(ctx)
                    val dx = e.rawX - lx
                    val dy = e.rawY - ly
                    lx = e.rawX; ly = e.rawY
                    MacroStore.update {
                        it.copy(fx = (it.fx + dx / sw).coerceIn(0f, 1f), fy = (it.fy + dy / sh).coerceIn(0f, 1f))
                    }
                }
            }
            true
        }
        placeMarker(MacroStore.state.value, false)
        try { wm.addView(m, markerLp); marker = m } catch (e: Exception) { }

        val p = buildPanel()
        clampPanel()
        try { wm.addView(p, panelLp); panel = p } catch (e: Exception) { }
        shown = true
        MacroEngine.panelRectProvider = { panelRect() }
    }

    fun destroy() {
        shown = false
        MacroEngine.panelRectProvider = null
        marker?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        marker = null; panel = null
    }

    fun render(state: MacroState, count: Int, msg: String?, s: MacroSettings, editing: Boolean) {
        if (!shown) return
        lastState = state
        marker?.let {
            it.editing = editing
            it.active = state == MacroState.RUNNING
        }
        placeMarker(s, editing)
        updating = true
        tvStatus.text = when (state) {
            MacroState.IDLE -> "● IDLE"
            MacroState.STARTING -> "● MULAI…"
            MacroState.RUNNING -> "● RUNNING"
            MacroState.PAUSED -> "● PAUSED"
        }
        tvStatus.setTextColor(
            when (state) {
                MacroState.IDLE -> dim
                MacroState.STARTING -> amber
                MacroState.RUNNING -> cyan
                MacroState.PAUSED -> amber
            }
        )
        val rep = if (s.repeat == 0) "∞" else s.repeat.toString()
        tvInfo.text = "Lv ${s.level}${if (s.custom) " (kustom)" else ""} • ${s.intervalMs()} ms\nKlik: $count / $rep"
        btnMain.text = when (state) {
            MacroState.IDLE -> "▶ START"
            MacroState.STARTING -> "… BATAL"
            MacroState.RUNNING -> "⏸ PAUSE"
            MacroState.PAUSED -> "▶ RESUME"
        }
        btnPoint.text = if (editing) "✔ SELESAI" else "◎ ATUR TITIK"
        seekLevel.progress = (s.level - 1).coerceIn(0, 9)
        tvMsg.visibility = if (msg.isNullOrBlank()) View.GONE else View.VISIBLE
        tvMsg.text = msg ?: ""
        updating = false
    }

    private fun placeMarker(s: MacroSettings, editing: Boolean) {
        val (sw, sh) = screenSize(ctx)
        markerLp.x = (s.fx * sw - markerLp.width / 2f).toInt()
        markerLp.y = (s.fy * sh - markerLp.height / 2f).toInt()
        markerLp.flags = if (editing) baseFlags else baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        marker?.let { try { wm.updateViewLayout(it, markerLp) } catch (e: Exception) { } }
    }

    private fun panelRect(): Rect? {
        val v = panel ?: return null
        val w = if (v.width > 0) v.width else panelLp.width
        val h = if (v.height > 0) v.height else dp(200)
        return Rect(panelLp.x, panelLp.y, panelLp.x + w, panelLp.y + h)
    }

    private fun clampPanel() {
        val (sw, sh) = screenSize(ctx)
        val h = panel?.height?.takeIf { it > 0 } ?: dp(200)
        panelLp.x = panelLp.x.coerceIn(0, maxOf(0, sw - panelLp.width))
        panelLp.y = panelLp.y.coerceIn(0, maxOf(0, sh - h))
    }

    private fun buildPanel(): LinearLayout {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = rounded(bgColor, dp(18), dp(1), neon)
        }
        val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(label("MACRO", 15f, neon, true))
        tvStatus = label("● IDLE", 11f, dim, true).apply { setPadding(dp(10), 0, 0, 0) }
        header.addView(tvStatus, LinearLayout.LayoutParams(0, wrap, 1f))
        header.addView(chip("—") {
            body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        root.addView(header, match, wrap)
        makeDraggable(header, root)

        tvInfo = label("", 12f, Color.WHITE, false)
        body.addView(tvInfo, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        tvMsg = label("", 11f, pink, false).apply { visibility = View.GONE }
        body.addView(tvMsg, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(4) })

        val r1 = row()
        btnMain = chip("▶ START") {
            MacroService.editing.value = false
            when (lastState) {
                MacroState.IDLE -> MacroEngine.start(ctx, 600)
                MacroState.STARTING -> MacroEngine.stop()
                MacroState.RUNNING -> MacroEngine.pause()
                MacroState.PAUSED -> MacroEngine.resume()
            }
        }
        r1.addView(btnMain, weighted())
        r1.addView(chip("⏹ STOP") { MacroEngine.stop() }, weighted())
        body.addView(r1, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })

        body.addView(label("Kecepatan (1 tercepat, 10 terlambat)", 11f, dim, false),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        seekLevel = SeekBar(ctx).apply {
            max = 9
            progressTintList = android.content.res.ColorStateList.valueOf(neon)
            thumbTintList = android.content.res.ColorStateList.valueOf(cyan)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser && !updating) MacroStore.update { it.copy(level = p + 1, custom = false) }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        body.addView(seekLevel, match, wrap)

        val r2 = row()
        btnPoint = chip("◎ ATUR TITIK") {
            if (lastState == MacroState.RUNNING) {
                MacroEngine.message.value = "Jeda macro dulu untuk mengatur titik."
            } else {
                MacroService.editing.value = !MacroService.editing.value
            }
        }
        r2.addView(btnPoint, weighted())
        r2.addView(chip("⛔ DARURAT") { onEmergency() }.apply { setTextColor(pink) }, weighted())
        body.addView(r2, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })

        root.addView(body, match, wrap)
        return root
    }

    private fun makeDraggable(handle: View, target: View) {
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = panelLp.x; oy = panelLp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - sx).toInt()
                    val dy = (e.rawY - sy).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    if (moved) {
                        panelLp.x = ox + dx; panelLp.y = oy + dy
                        clampPanel()
                        try { wm.updateViewLayout(target, panelLp) } catch (ex: Exception) { }
                    }
                }
            }
            true
        }
    }

    private fun rounded(color: Int, r: Int, stroke: Int = 0, sc: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = r.toFloat()
        if (stroke > 0) setStroke(stroke, sc)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(ctx).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun chip(text: String, onClick: (() -> Unit)? = null) = TextView(ctx).apply {
        this.text = text
        textSize = 12f
        setTextColor(neon)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = rounded(cardColor, dp(10))
        setPadding(dp(8), dp(9), dp(8), dp(9))
        if (onClick != null) setOnClickListener { onClick() }
    }

    private fun row() = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun weighted() = LinearLayout.LayoutParams(0, wrap, 1f).apply {
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }
}
