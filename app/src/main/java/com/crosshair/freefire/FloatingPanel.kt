package com.crosshair.freefire

import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Gaming Assistant mengambang (terinspirasi dashboard game-genie, desain original).
 *
 *  - PILL : ikon mini di tepi layar (logo + status Crosshair + status Macro). Ketuk atau geser
 *           ke dalam untuk membuka dashboard, geser ke luar untuk menyembunyikan. Bisa diseret.
 *  - NUB  : hanya garis tipis di tepi layar (tersembunyi). Ketuk / geser ke dalam untuk kembali.
 *  - DASH : dashboard kontrol cepat. Tombol minimize mengembalikannya ke PILL.
 *
 * Semua jendela memakai TYPE_APPLICATION_OVERLAY, hanya seukuran isinya (bagian layar lain tetap
 * menerima sentuhan game), dan tidak mengambil fokus.
 */
class FloatingPanel(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onStop: () -> Unit
) {
    private enum class Mode { PILL, NUB, DASH }

    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private fun dpf(v: Float) = v * d
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs = ctx.applicationContext.getSharedPreferences("rog_panel", Context.MODE_PRIVATE)
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    // ───────── state ─────────
    private var enabled = false
    private var mode = Mode.PILL
    private var locked = prefs.getBoolean("locked", false)
    private var hidden = prefs.getBoolean("hidden", false)
    private var xFrac = prefs.getFloat("xf", 1f)
    private var yFrac = prefs.getFloat("yf", 0.35f)
    private var sw = 0
    private var sh = 0
    private var ax = 0      // posisi kiri-atas ikon mini (px)
    private var ay = 0
    private var updating = false
    private var advOpen = false

    private var lastS: CrosshairSettings? = null
    private var lastProfile = SettingsStore.DEFAULT_PROFILE
    private var lastDrag = false
    private var lastVisible = true
    private var labelKey = ""
    private var labelText = ""

    private var macroState = MacroState.IDLE
    private var macroMsg: String? = null
    private var macroSet = MacroSettings()

    // ───────── views ─────────
    private var handleView: RogMiniView? = null
    private var dash: View? = null
    private val leaving = mutableSetOf<View>()

    private var tvSub: TextView? = null
    private var lockBtn: RogIconView? = null
    private var togCross: RogToggle? = null
    private var togMacro: RogToggle? = null
    private var tvMsg: TextView? = null
    private var sbSpeed: SeekBar? = null
    private var tvSpeed: TextView? = null
    private var sbSize: SeekBar? = null
    private var tvSize: TextView? = null
    private var sbThick: SeekBar? = null
    private var tvThick: TextView? = null
    private var sbOpa: SeekBar? = null
    private var tvOpa: TextView? = null
    private var tvStyle: TextView? = null
    private var btnDrag: TextView? = null
    private var dashScroll: RogMaxHeightScroll? = null

    // ───────── geometry ─────────
    private val pillW = dp(46)
    private val pillH = dp(92)
    private val nubW = dp(18)
    private val nubH = dp(72)
    private fun dashW() = min(dp(284), max(dp(200), sw - dp(16)))
    private fun scrollMax() = max(dp(140), sh - dp(24) - dp(66))

    private val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun params(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private val handleLp = params(pillW, pillH)
    private val dashLp = params(dp(284), wrap)

    private var cbRegistered = false
    private val callbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            // beri waktu sistem memperbarui ukuran layar setelah rotasi
            handler.postDelayed({ onScreenChanged() }, 150)
        }
        override fun onLowMemory() {}
    }

    init {
        MacroStore.init(ctx.applicationContext)
        macroSet = MacroStore.state.value
        scope.launch {
            combine(MacroEngine.state, MacroEngine.message, MacroStore.state) { st, m, s -> Triple(st, m, s) }
                .collect {
                    macroState = it.first; macroMsg = it.second; macroSet = it.third
                    renderAll()
                }
        }
    }

    // ───────── public API ─────────

    fun setEnabled(e: Boolean) {
        if (e == enabled) return
        enabled = e
        if (e) {
            refreshScreen()
            anchorFromFrac()
            mode = if (hidden) Mode.NUB else Mode.PILL
            if (!cbRegistered) {
                try { ctx.registerComponentCallbacks(callbacks); cbRegistered = true } catch (x: Exception) { }
            }
            MacroEngine.dockRectProvider = { currentRect() }
            showHandle(true)
        } else {
            teardown()
        }
    }

    fun render(s: CrosshairSettings, profile: String, drag: Boolean, visible: Boolean) {
        lastS = s; lastProfile = profile; lastDrag = drag; lastVisible = visible
        renderAll()
    }

    fun destroy() {
        enabled = false
        teardown()
        scope.cancel()
    }

    private fun teardown() {
        handler.removeCallbacksAndMessages(null)
        MacroEngine.dockRectProvider = null
        removeHandle()
        dash?.let { it.animate().cancel(); try { wm.removeView(it) } catch (x: Exception) { } }
        dash = null
        releaseDashRefs()
        for (v in leaving) { v.animate().cancel(); try { wm.removeView(v) } catch (x: Exception) { } }
        leaving.clear()
        if (cbRegistered) {
            try { ctx.unregisterComponentCallbacks(callbacks) } catch (x: Exception) { }
            cbRegistered = false
        }
    }

    // ───────── layar & posisi ─────────

    private fun refreshScreen() {
        val (w, h) = screenSize(ctx)
        sw = w; sh = h
    }

    private fun onRight() = ax + pillW / 2 > sw / 2

    private fun anchorFromFrac() {
        ax = (xFrac.coerceIn(0f, 1f) * max(0, sw - pillW)).toInt()
        ay = (yFrac.coerceIn(0f, 1f) * max(0, sh - pillH)).toInt()
    }

    private fun saveAnchor() {
        ax = ax.coerceIn(0, max(0, sw - pillW))
        ay = ay.coerceIn(0, max(0, sh - pillH))
        xFrac = if (sw > pillW) ax.toFloat() / (sw - pillW) else 1f
        yFrac = if (sh > pillH) ay.toFloat() / (sh - pillH) else 0f
        prefs.edit().putFloat("xf", xFrac).putFloat("yf", yFrac).apply()
    }

    /** Menempel ke tepi bila dilepas dekat tepi layar. */
    private fun snapEdge() {
        val m = dp(28)
        if (ax < m) ax = 0 else if (ax > sw - pillW - m) ax = sw - pillW
    }

    private fun clampLp(lp: WindowManager.LayoutParams, h: Int = lp.height) {
        lp.x = lp.x.coerceIn(0, max(0, sw - lp.width))
        lp.y = lp.y.coerceIn(0, max(0, sh - h))
    }

    private fun onScreenChanged() {
        if (!enabled) return
        refreshScreen()
        anchorFromFrac()
        when (mode) {
            Mode.PILL, Mode.NUB -> {
                handleView?.let {
                    it.onRight = onRight()
                    placeHandle()
                    updateLayout(it, handleLp)
                }
            }
            Mode.DASH -> {
                dashScroll?.maxHeightPx = scrollMax()
                positionDash()
                dash?.let { updateLayout(it, dashLp) }
            }
        }
    }

    private fun updateLayout(v: View, lp: WindowManager.LayoutParams) {
        try { wm.updateViewLayout(v, lp) } catch (x: Exception) { }
    }

    private fun currentRect(): Rect? {
        val dv = dash
        if (dv != null) {
            val h = if (dv.height > 0) dv.height else dp(420)
            return Rect(dashLp.x, dashLp.y, dashLp.x + dashLp.width, dashLp.y + h)
        }
        if (handleView != null) {
            return Rect(handleLp.x, handleLp.y, handleLp.x + handleLp.width, handleLp.y + handleLp.height)
        }
        return null
    }

    // ───────── ikon mini / tepi ─────────

    private fun placeHandle() {
        val nub = mode == Mode.NUB
        handleLp.width = if (nub) nubW else pillW
        handleLp.height = if (nub) nubH else pillH
        if (nub) {
            handleLp.x = if (onRight()) sw - nubW else 0
            handleLp.y = (ay + (pillH - nubH) / 2).coerceIn(0, max(0, sh - nubH))
        } else {
            handleLp.x = ax.coerceIn(0, max(0, sw - pillW))
            handleLp.y = ay.coerceIn(0, max(0, sh - pillH))
        }
    }

    private fun showHandle(animate: Boolean) {
        removeHandle()
        if (!enabled) return
        val v = RogMiniView(ctx)
        v.nub = mode == Mode.NUB
        v.onRight = onRight()
        v.crosshairOn = lastVisible
        v.macro = macroState
        v.locked = locked
        placeHandle()
        attachHandleTouch(v)
        if (animate) { v.alpha = 0f; v.scaleX = 0.8f; v.scaleY = 0.8f }
        try { wm.addView(v, handleLp) } catch (x: Exception) { return }
        handleView = v
        if (animate) v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
    }

    private fun removeHandle() {
        handleView?.let { it.animate().cancel(); try { wm.removeView(it) } catch (x: Exception) { } }
        handleView = null
    }

    private fun refreshHandleMode() {
        val v = handleView ?: return
        v.nub = mode == Mode.NUB
        v.onRight = onRight()
        placeHandle()
        updateLayout(v, handleLp)
    }

    private fun hideToNub() {
        if (mode != Mode.PILL) return
        ax = if (onRight()) sw - pillW else 0
        saveAnchor()
        mode = Mode.NUB
        hidden = true
        prefs.edit().putBoolean("hidden", true).apply()
        refreshHandleMode()
    }

    private fun showFromNub() {
        if (mode != Mode.NUB) return
        mode = Mode.PILL
        hidden = false
        prefs.edit().putBoolean("hidden", false).apply()
        refreshHandleMode()
    }

    private fun attachHandleTouch(v: RogMiniView) {
        var downX = 0f; var downY = 0f
        var startX = 0; var startY = 0
        var dragging = false
        var vt: VelocityTracker? = null
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = handleLp.x; startY = handleLp.y
                    dragging = false
                    vt?.recycle()
                    vt = VelocityTracker.obtain()
                    vt?.addMovement(e)
                }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && !locked && mode == Mode.PILL && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        handleLp.x = startX + dx.toInt()
                        handleLp.y = startY + dy.toInt()
                        clampLp(handleLp)
                        updateLayout(v, handleLp)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vt?.addMovement(e)
                    vt?.computeCurrentVelocity(1000)
                    val vx = vt?.xVelocity ?: 0f
                    val vy = vt?.yVelocity ?: 0f
                    vt?.recycle(); vt = null
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    val cancelled = e.actionMasked == MotionEvent.ACTION_CANCEL
                    val moved = abs(dx) > slop || abs(dy) > slop
                    val flick = !cancelled && abs(vx) > dp(450) && abs(vx) > abs(vy) * 1.5f && abs(dx) > dp(16)
                    if (flick) {
                        placeHandle()
                        updateLayout(v, handleLp)
                        val inward = if (onRight()) vx < 0 else vx > 0
                        if (inward) openDashboard() else hideToNub()
                    } else if (dragging && !cancelled) {
                        ax = handleLp.x; ay = handleLp.y
                        snapEdge()
                        saveAnchor()
                        v.onRight = onRight()
                        placeHandle()
                        updateLayout(v, handleLp)
                    } else if (!moved && !cancelled) {
                        if (mode == Mode.NUB) showFromNub() else openDashboard()
                    } else {
                        placeHandle()
                        updateLayout(v, handleLp)
                    }
                }
            }
            true
        }
    }

    // ───────── dashboard: buka / tutup ─────────

    private fun positionDash() {
        dashLp.width = dashW()
        val right = onRight()
        dashLp.x = if (right) ax + pillW - dashLp.width else ax
        dashLp.y = ay
        dashLp.flags = flags
        val lightUi = ctx.applicationContext.getSharedPreferences("gfx", Context.MODE_PRIVATE).getBoolean("light_ui", false)
        if (Build.VERSION.SDK_INT >= 31 && !lightUi) {
            try {
                if (wm.isCrossWindowBlurEnabled) {
                    dashLp.flags = dashLp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    dashLp.blurBehindRadius = dp(16)
                }
            } catch (x: Throwable) { }
        }
        clampDash()
    }

    private fun clampDash() {
        val h = dash?.height?.takeIf { it > 0 } ?: dp(420)
        dashLp.x = dashLp.x.coerceIn(0, max(0, sw - dashLp.width))
        dashLp.y = dashLp.y.coerceIn(0, max(0, sh - h))
    }

    private fun openDashboard() {
        if (!enabled || mode == Mode.DASH) return
        if (mode == Mode.NUB) { hidden = false; prefs.edit().putBoolean("hidden", false).apply() }
        removeHandle()
        mode = Mode.DASH
        refreshScreen()
        val v = buildDashboard()
        positionDash()
        val right = onRight()
        v.alpha = 0f; v.scaleX = 0.9f; v.scaleY = 0.9f
        v.translationX = (if (right) 1 else -1) * dpf(36f)
        v.pivotX = if (right) dashLp.width.toFloat() else 0f
        v.pivotY = dpf(30f)
        try {
            wm.addView(v, dashLp)
        } catch (x: Exception) {
            releaseDashRefs()
            mode = Mode.PILL
            showHandle(false)
            return
        }
        dash = v
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f)
            .setDuration(220).setInterpolator(DecelerateInterpolator(1.6f)).start()
        renderAll()
    }

    private fun syncAnchorFromDash() {
        ax = if (dashLp.x + dashLp.width / 2 > sw / 2) dashLp.x + dashLp.width - pillW else dashLp.x
        ay = dashLp.y
        snapEdge()
        saveAnchor()
    }

    private fun minimizeDashboard() {
        val v = dash ?: return
        syncAnchorFromDash()
        dash = null
        releaseDashRefs()
        leave(v)
        mode = Mode.PILL
        showHandle(true)
    }

    private fun leave(v: View) {
        val right = dashLp.x + dashLp.width / 2 > sw / 2
        leaving.add(v)
        v.pivotX = if (right) v.width.toFloat() else 0f
        v.pivotY = dpf(30f)
        v.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f)
            .translationX((if (right) 1 else -1) * dpf(30f))
            .setDuration(160)
            .withEndAction {
                leaving.remove(v)
                try { wm.removeView(v) } catch (x: Exception) { }
            }.start()
    }

    private fun closePanel() {
        Toast.makeText(
            ctx, "Panel ditutup. Aktifkan lagi lewat notifikasi atau switch di Beranda.", Toast.LENGTH_LONG
        ).show()
        // layanan mengamati panelEnabled lalu memanggil setEnabled(false)
        SettingsStore.setPanelEnabled(false)
    }

    private fun toggleLock() {
        locked = !locked
        prefs.edit().putBoolean("locked", locked).apply()
        renderAll()
    }

    private fun releaseDashRefs() {
        tvSub = null; lockBtn = null; togCross = null; togMacro = null; tvMsg = null
        sbSpeed = null; tvSpeed = null; sbSize = null; tvSize = null
        sbThick = null; tvThick = null; sbOpa = null; tvOpa = null
        tvStyle = null; btnDrag = null; dashScroll = null
    }

    // ───────── aksi ─────────

    private fun toggleCrosshair() {
        OverlayState.crosshairVisible.value = !OverlayState.crosshairVisible.value
    }

    private fun toggleMacro() {
        when (macroState) {
            MacroState.IDLE -> MacroEngine.start(ctx, 400)
            MacroState.STARTING, MacroState.RUNNING -> MacroEngine.stop()
            MacroState.PAUSED -> MacroEngine.resume()
        }
    }

    private fun upd(t: (CrosshairSettings) -> CrosshairSettings) = SettingsStore.update(t)

    private fun cycle(delta: Int) {
        val all = CrosshairStyle.entries
        upd { s -> s.copy(style = all[(all.indexOf(s.style) + delta + all.size) % all.size]) }
    }

    // ───────── render ─────────

    private fun renderAll() {
        handleView?.let {
            it.crosshairOn = lastVisible
            it.macro = macroState
            it.locked = locked
        }
        if (dash == null) return
        updating = true
        if (labelKey != lastProfile) {
            labelKey = lastProfile
            labelText = if (lastProfile == SettingsStore.DEFAULT_PROFILE) "Profil umum" else appLabel(ctx, lastProfile)
        }
        tvSub?.text = "GAMING ASSISTANT  •  " + labelText.uppercase()
        lockBtn?.let {
            it.icon = if (locked) RogIcon.LOCK else RogIcon.UNLOCK
            it.tint = if (locked) RogColors.amber else RogColors.dim
        }
        togCross?.set(lastVisible, if (lastVisible) "ON" else "OFF", RogColors.blue)
        val ms = macroState
        togMacro?.set(
            ms != MacroState.IDLE,
            when (ms) {
                MacroState.IDLE -> "OFF"
                MacroState.STARTING -> "MULAI…"
                MacroState.RUNNING -> "ON"
                MacroState.PAUSED -> "PAUSED"
            },
            if (ms == MacroState.PAUSED || ms == MacroState.STARTING) RogColors.amber else RogColors.red
        )
        tvMsg?.let {
            val m = macroMsg
            if (m.isNullOrBlank()) it.visibility = View.GONE else { it.visibility = View.VISIBLE; it.text = m }
        }
        sbSpeed?.progress = (macroSet.level - 1).coerceIn(0, 9)
        tvSpeed?.text = "Lv ${macroSet.level} • ${macroSet.intervalMs()} ms"

        val s = lastS
        if (s != null) {
            val size = s.sizeDp.roundToInt()
            sbSize?.progress = (size - 12).coerceIn(0, 148); tvSize?.text = "$size dp"
            val th = (s.thicknessDp * 10).roundToInt()
            sbThick?.progress = (th - 10).coerceIn(0, 70); tvThick?.text = "%.1f dp".format(s.thicknessDp)
            val op = (s.opacity * 100).roundToInt()
            sbOpa?.progress = (op - 10).coerceIn(0, 90); tvOpa?.text = "$op%"
            tvStyle?.text = s.style.label
        }
        btnDrag?.text = if (lastDrag) "SELESAI ATUR POSISI" else "ATUR POSISI DI LAYAR"
        updating = false
    }

    // ───────── membangun dashboard ─────────

    private fun buildDashboard(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rogPanelBackground(d, 20f)
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }

        // header (bisa diseret)
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(RogIconView(ctx, RogIcon.LOGO, RogColors.red, 1.9f), LinearLayout.LayoutParams(dp(28), dp(28)))
        val titles = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, dp(4), 0)
        }
        titles.addView(txt("RUMPIN", 14f, RogColors.white, true).apply { letterSpacing = 0.14f })
        val sub = txt("", 8.5f, RogColors.dim, false).apply {
            letterSpacing = 0.08f
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        tvSub = sub
        titles.addView(sub)
        header.addView(titles, LinearLayout.LayoutParams(0, wrap, 1f))
        val lb = iconBtn(RogIcon.UNLOCK, RogColors.dim) { toggleLock() }
        lockBtn = lb
        header.addView(lb)
        header.addView(iconBtn(RogIcon.MINIMIZE, RogColors.blue) { minimizeDashboard() })
        header.addView(iconBtn(RogIcon.CLOSE, RogColors.red) { closePanel() })
        root.addView(header, match, wrap)
        attachDashDrag(header)

        root.addView(
            View(ctx).apply { background = rogDivider(d) },
            LinearLayout.LayoutParams(match, max(2, dp(2))).apply { topMargin = dp(8); bottomMargin = dp(8) }
        )

        val scroll = RogMaxHeightScroll(ctx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            maxHeightPx = scrollMax()
        }
        dashScroll = scroll
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, ViewGroup.LayoutParams(match, wrap))
        root.addView(scroll, LinearLayout.LayoutParams(match, wrap))

        // 1-2) toggle Crosshair & Macro
        val r1 = row()
        val tc = RogToggle(ctx, RogIcon.CROSSHAIR, "CROSSHAIR").apply { setOnClickListener { toggleCrosshair() } }
        val tm = RogToggle(ctx, RogIcon.MACRO, "MACRO").apply {
            setOnClickListener { toggleMacro() }
            setOnLongClickListener { MacroEngine.stop(); true }
        }
        togCross = tc; togMacro = tm
        r1.addView(tc, weighted()); r1.addView(tm, weighted())
        content.addView(r1, match, wrap)

        val msg = txt("", 10.5f, RogColors.red, false).apply { visibility = View.GONE }
        tvMsg = msg
        content.addView(msg, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(4) })

        // 3) macro speed
        content.addView(spacer(8))
        val (s1, t1) = sliderRow(content, RogIcon.SPEED, "MACRO SPEED  (1 = tercepat)", RogColors.red, 1, 10) { v ->
            MacroStore.update { it.copy(level = v, custom = false) }
        }
        sbSpeed = s1; tvSpeed = t1

        // 5) crosshair size
        val (s2, t2) = sliderRow(content, RogIcon.SIZE, "CROSSHAIR SIZE", RogColors.blue, 12, 160) { v ->
            upd { it.copy(sizeDp = v.toFloat()) }
        }
        sbSize = s2; tvSize = t2

        // 4) crosshair position
        content.addView(sectionHead(RogIcon.MOVE, "CROSSHAIR POSITION", RogColors.purple), topMargin(10))
        val pad = row()
        pad.addView(padBtn(RogIcon.LEFT, true) { upd { it.copy(offsetXdp = it.offsetXdp - 1f) } }, padLp())
        pad.addView(padBtn(RogIcon.UP, true) { upd { it.copy(offsetYdp = it.offsetYdp - 1f) } }, padLp())
        pad.addView(padBtn(RogIcon.DOWN, true) { upd { it.copy(offsetYdp = it.offsetYdp + 1f) } }, padLp())
        pad.addView(padBtn(RogIcon.RIGHT, true) { upd { it.copy(offsetXdp = it.offsetXdp + 1f) } }, padLp())
        pad.addView(padBtn(RogIcon.TARGET, false) { upd { it.copy(offsetXdp = 0f, offsetYdp = 0f) } }, padLp())
        content.addView(pad, match, wrap)

        // lanjutan
        val advHead = row().apply {
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener { toggleAdvanced() }
        }
        advHead.addView(txt("LANJUTAN", 10f, RogColors.dim, true).apply { letterSpacing = 0.12f }, LinearLayout.LayoutParams(0, wrap, 1f))
        val chev = RogIconView(ctx, if (advOpen) RogIcon.UP else RogIcon.DOWN, RogColors.dim, 1.8f)
        advHead.addView(chev, LinearLayout.LayoutParams(dp(20), dp(20)))
        content.addView(advHead, topMargin(8))
        val adv = buildAdvanced()
        adv.visibility = if (advOpen) View.VISIBLE else View.GONE
        content.addView(adv, match, wrap)
        advHead.tag = Pair(adv, chev)

        // saat tinggi berubah (mis. membuka "Lanjutan"), jaga agar jendela tetap di dalam layar
        root.addOnLayoutChangeListener { v, _, t, _, b, _, ot, _, ob ->
            if (b - t != ob - ot) {
                val ox = dashLp.x; val oy = dashLp.y
                clampDash()
                if (ox != dashLp.x || oy != dashLp.y) updateLayout(v, dashLp)
            }
        }
        return root
    }

    private fun toggleAdvanced() {
        val dv = dash as? ViewGroup ?: return
        advOpen = !advOpen
        val scroll = dashScroll ?: return
        val content = scroll.getChildAt(0) as? ViewGroup ?: return
        for (i in 0 until content.childCount) {
            val c = content.getChildAt(i)
            val tag = c.tag
            if (tag is Pair<*, *>) {
                (tag.first as? View)?.visibility = if (advOpen) View.VISIBLE else View.GONE
                (tag.second as? RogIconView)?.icon = if (advOpen) RogIcon.UP else RogIcon.DOWN
            }
        }
        dv.requestLayout()
        if (advOpen) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun buildAdvanced(): LinearLayout {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        box.addView(sectionHead(RogIcon.CROSSHAIR, "BENTUK", RogColors.blue), topMargin(4))
        val r2 = row()
        r2.addView(chip("◀", RogColors.blue) { cycle(-1) }, LinearLayout.LayoutParams(dp(44), wrap))
        val ts = txt("", 13f, RogColors.white, true).apply { gravity = Gravity.CENTER }
        tvStyle = ts
        r2.addView(ts, LinearLayout.LayoutParams(0, wrap, 1f))
        r2.addView(chip("▶", RogColors.blue) { cycle(1) }, LinearLayout.LayoutParams(dp(44), wrap))
        box.addView(r2, match, wrap)

        box.addView(sectionHead(RogIcon.TARGET, "WARNA", RogColors.purple), topMargin(8))
        val r3 = row()
        listOf("#39FF14", "#00B3FF", "#00F0FF", "#FF2D55", "#8A4DFF", "#FFFF00", "#FFFFFF")
            .forEach { r3.addView(swatch(Color.parseColor(it))) }
        box.addView(r3, match, wrap)

        val (s3, t3) = sliderRow(box, RogIcon.MOVE, "KETEBALAN", RogColors.blue, 10, 80) { v ->
            upd { it.copy(thicknessDp = v / 10f) }
        }
        sbThick = s3; tvThick = t3
        val (s4, t4) = sliderRow(box, RogIcon.SIZE, "TRANSPARANSI", RogColors.blue, 10, 100) { v ->
            upd { it.copy(opacity = v / 100f) }
        }
        sbOpa = s4; tvOpa = t4

        box.addView(spacer(8))
        val bd = chip("ATUR POSISI DI LAYAR", RogColors.blue) {
            OverlayState.dragMode.value = !OverlayState.dragMode.value
        }
        btnDrag = bd
        box.addView(bd, LinearLayout.LayoutParams(match, wrap))
        box.addView(
            chip("STOP CROSSHAIR", RogColors.red) { onStop() },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) }
        )
        return box
    }

    private fun attachDashDrag(handle: View) {
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = dashLp.x; oy = dashLp.y; moved = false }
                MotionEvent.ACTION_MOVE -> if (!locked) {
                    val dx = (e.rawX - sx).toInt()
                    val dy = (e.rawY - sy).toInt()
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        dashLp.x = ox + dx; dashLp.y = oy + dy
                        clampDash()
                        dash?.let { updateLayout(it, dashLp) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (moved) syncAnchorFromDash()
            }
            true
        }
    }

    // ───────── helper UI ─────────

    private fun rounded(color: Int, r: Int, stroke: Int = 0, sc: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = r.toFloat()
        if (stroke > 0) setStroke(stroke, sc)
    }

    private fun txt(text: String, size: Float, color: Int, bold: Boolean) = TextView(ctx).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun chip(text: String, accent: Int, onClick: (() -> Unit)? = null) = TextView(ctx).apply {
        this.text = text
        textSize = 12f
        setTextColor(accent)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = rounded(RogColors.card, dp(10), max(1, dp(1)), RogColors.stroke)
        setPadding(dp(8), dp(9), dp(8), dp(9))
        if (onClick != null) setOnClickListener { onClick() }
    }

    private fun iconBtn(icon: RogIcon, tint: Int, onClick: () -> Unit) = RogIconView(ctx, icon, tint, 1.8f).apply {
        background = rounded(RogColors.card, dp(10), max(1, dp(1)), RogColors.stroke)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6) }
    }

    private fun padBtn(icon: RogIcon, repeating: Boolean, action: () -> Unit): View {
        val v = RogIconView(ctx, icon, RogColors.blue, 2f).apply {
            background = rounded(RogColors.card, dp(10), max(1, dp(1)), RogColors.stroke)
        }
        if (!repeating) {
            v.setOnClickListener { action() }
            return v
        }
        val rep = object : Runnable {
            override fun run() { action(); handler.postDelayed(this, 45) }
        }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.tint = RogColors.white; action(); handler.postDelayed(rep, 350) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.tint = RogColors.blue; handler.removeCallbacks(rep) }
            }
            true
        }
        return v
    }

    private fun padLp() = LinearLayout.LayoutParams(0, dp(38), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }

    private fun swatch(c: Int): View = View(ctx).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL; setColor(c); setStroke(max(1, dp(1)), Color.WHITE)
        }
        layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
        setOnClickListener { upd { s -> s.copy(color = c) } }
    }

    private fun row() = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun weighted() = LinearLayout.LayoutParams(0, wrap, 1f).apply {
        setMargins(dp(3), dp(2), dp(3), dp(2))
    }

    private fun topMargin(v: Int) = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(v) }

    private fun spacer(h: Int) = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(match, dp(h)) }

    private fun sectionHead(icon: RogIcon, title: String, accent: Int): View {
        val r = row()
        r.addView(RogIconView(ctx, icon, accent, 1.8f), LinearLayout.LayoutParams(dp(16), dp(16)))
        r.addView(
            txt(title, 10f, RogColors.dim, true).apply { letterSpacing = 0.1f },
            LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(6) }
        )
        return r
    }

    private fun sliderRow(
        parent: LinearLayout, icon: RogIcon, title: String, accent: Int, lo: Int, hi: Int,
        onChange: (Int) -> Unit
    ): Pair<SeekBar, TextView> {
        val head = row()
        head.addView(RogIconView(ctx, icon, accent, 1.8f), LinearLayout.LayoutParams(dp(16), dp(16)))
        head.addView(
            txt(title, 10f, RogColors.dim, true).apply { letterSpacing = 0.1f },
            LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(6) }
        )
        val tv = txt("", 11f, accent, true)
        head.addView(tv)
        val sb = SeekBar(ctx).apply {
            max = hi - lo
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(RogColors.stroke)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser && !updating) onChange(p + lo)
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        parent.addView(head, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        parent.addView(sb, match, wrap)
        return sb to tv
    }
}
