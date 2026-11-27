package com.crosshair.freefire

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Jendela melayang: tombol "R" kecil di atas game. Ketuk -> panel kontrol (bentuk, warna,
 * ukuran, ketebalan, transparansi, posisi) sehingga tidak perlu keluar dari game.
 */
class FloatingPanel(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onStop: () -> Unit
) {
    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private val handler = Handler(Looper.getMainLooper())

    private val neon = Color.parseColor("#00B3FF")
    private val cyan = Color.parseColor("#00F0FF")
    private val bgColor = Color.parseColor("#F2050A18")
    private val cardColor = Color.parseColor("#14224A")
    private val dim = Color.parseColor("#B3FFFFFF")
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private var bubble: View? = null
    private var panel: View? = null
    private var updating = false

    private var tvProfile: TextView? = null
    private var tvStyle: TextView? = null
    private var btnVisible: TextView? = null
    private var btnDrag: TextView? = null
    private var sbSize: SeekBar? = null
    private var tvSize: TextView? = null
    private var sbThick: SeekBar? = null
    private var tvThick: TextView? = null
    private var sbOpa: SeekBar? = null
    private var tvOpa: TextView? = null

    private var lastS: CrosshairSettings? = null
    private var lastProfile = SettingsStore.DEFAULT_PROFILE
    private var lastDrag = false
    private var lastVisible = true
    private var labelKey = ""
    private var labelText = ""

    private fun params(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private val bubbleLp = params(dp(48), dp(48)).apply { x = dp(10); y = dp(100) }
    private val panelLp = params(dp(290), dp(360)).apply { x = dp(20); y = dp(30) }

    // ───────── public API ─────────

    fun setEnabled(e: Boolean) {
        if (e) {
            if (bubble == null && panel == null) addBubble()
        } else {
            removeBubble(); removePanel()
        }
    }

    fun render(s: CrosshairSettings, profile: String, drag: Boolean, visible: Boolean) {
        lastS = s; lastProfile = profile; lastDrag = drag; lastVisible = visible
        renderLast()
    }

    fun destroy() {
        removeBubble(); removePanel()
        handler.removeCallbacksAndMessages(null)
    }

    // ───────── bubble ─────────

    private fun addBubble() {
        val v = TextView(ctx).apply {
            text = "R"
            setTextColor(cyan)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6050A18"))
                setStroke(dp(2), neon)
            }
        }
        makeDraggable(v, bubbleLp, v) { expand() }
        clamp(bubbleLp)
        try { wm.addView(v, bubbleLp); bubble = v } catch (e: Exception) { }
    }

    private fun removeBubble() {
        bubble?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        bubble = null
    }

    // ───────── panel ─────────

    private fun expand() {
        removeBubble()
        val sh = ctx.resources.displayMetrics.heightPixels
        panelLp.height = min(dp(380), sh - dp(24))
        clamp(panelLp)
        val v = buildPanel()
        try {
            wm.addView(v, panelLp); panel = v
        } catch (e: Exception) {
            addBubble(); return
        }
        renderLast()
    }

    private fun collapse() {
        removePanel(); addBubble()
    }

    private fun removePanel() {
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel = null
        tvProfile = null; tvStyle = null; btnVisible = null; btnDrag = null
        sbSize = null; tvSize = null; sbThick = null; tvThick = null; sbOpa = null; tvOpa = null
    }

    private fun buildPanel(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(bgColor, dp(18), dp(1), neon)
        }

        // header (bisa diseret untuk memindahkan panel)
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(label("RUMPIN", 16f, neon, true))
        val tp = label("", 11f, dim, false)
        tvProfile = tp
        titleBox.addView(tp)
        header.addView(titleBox, LinearLayout.LayoutParams(0, wrap, 1f))
        header.addView(chip("—  kecilkan") { collapse() })
        root.addView(header, match, wrap)
        makeDraggable(header, panelLp, root)

        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(match, 0, 1f))

        // ON/OFF + atur posisi
        val r1 = row()
        val bv = chip("") { OverlayState.crosshairVisible.value = !OverlayState.crosshairVisible.value }
        val bd = chip("") { OverlayState.dragMode.value = !OverlayState.dragMode.value }
        btnVisible = bv; btnDrag = bd
        r1.addView(bv, weighted()); r1.addView(bd, weighted())
        content.addView(r1, match, wrap)

        // bentuk
        content.addView(label("BENTUK", 11f, dim, true), topMargin())
        val r2 = row()
        r2.addView(chip("◀") { cycle(-1) }, LinearLayout.LayoutParams(dp(44), wrap))
        val ts = label("", 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        tvStyle = ts
        r2.addView(ts, LinearLayout.LayoutParams(0, wrap, 1f))
        r2.addView(chip("▶") { cycle(1) }, LinearLayout.LayoutParams(dp(44), wrap))
        content.addView(r2, match, wrap)

        // warna
        content.addView(label("WARNA", 11f, dim, true), topMargin())
        val r3 = row()
        listOf("#39FF14", "#00B3FF", "#00F0FF", "#FF2E93", "#FF0000", "#FFFF00", "#FFFFFF")
            .forEach { r3.addView(swatch(Color.parseColor(it))) }
        content.addView(r3, match, wrap)

        // slider
        content.addView(spacer(6))
        val (s1, t1) = sliderRow(content, "Ukuran", 12, 160) { v -> upd { it.copy(sizeDp = v.toFloat()) } }
        sbSize = s1; tvSize = t1
        val (s2, t2) = sliderRow(content, "Ketebalan", 10, 80) { v -> upd { it.copy(thicknessDp = v / 10f) } }
        sbThick = s2; tvThick = t2
        val (s3, t3) = sliderRow(content, "Transparansi", 10, 100) { v -> upd { it.copy(opacity = v / 100f) } }
        sbOpa = s3; tvOpa = t3

        // posisi (tahan untuk geser cepat)
        content.addView(label("POSISI (tahan untuk geser cepat)", 11f, dim, true), topMargin())
        val r4 = row()
        r4.addView(repeatChip("◀") { upd { it.copy(offsetXdp = it.offsetXdp - 1f) } }, weighted())
        r4.addView(repeatChip("▲") { upd { it.copy(offsetYdp = it.offsetYdp - 1f) } }, weighted())
        r4.addView(repeatChip("▼") { upd { it.copy(offsetYdp = it.offsetYdp + 1f) } }, weighted())
        r4.addView(repeatChip("▶") { upd { it.copy(offsetXdp = it.offsetXdp + 1f) } }, weighted())
        r4.addView(chip("⌖") { upd { it.copy(offsetXdp = 0f, offsetYdp = 0f) } }, weighted())
        content.addView(r4, match, wrap)

        // stop
        content.addView(spacer(8))
        content.addView(
            chip("STOP CROSSHAIR") { onStop() }.apply { setTextColor(Color.parseColor("#FF2E93")) },
            LinearLayout.LayoutParams(match, wrap)
        )
        return root
    }

    private fun renderLast() {
        val s = lastS ?: return
        if (panel == null) return
        updating = true
        if (labelKey != lastProfile) {
            labelKey = lastProfile
            labelText = if (lastProfile == SettingsStore.DEFAULT_PROFILE) "Profil umum" else appLabel(ctx, lastProfile)
        }
        tvProfile?.text = labelText
        tvStyle?.text = s.style.label
        btnVisible?.text = if (lastVisible) "CROSSHAIR: ON" else "CROSSHAIR: OFF"
        btnVisible?.setTextColor(if (lastVisible) neon else Color.parseColor("#FF2E93"))
        btnDrag?.text = if (lastDrag) "SELESAI ATUR" else "ATUR POSISI"
        val size = s.sizeDp.roundToInt()
        sbSize?.progress = (size - 12).coerceIn(0, 148); tvSize?.text = "$size dp"
        val th = (s.thicknessDp * 10).roundToInt()
        sbThick?.progress = (th - 10).coerceIn(0, 70); tvThick?.text = "%.1f dp".format(s.thicknessDp)
        val op = (s.opacity * 100).roundToInt()
        sbOpa?.progress = (op - 10).coerceIn(0, 90); tvOpa?.text = "$op%"
        updating = false
    }

    // ───────── helpers ─────────

    private fun upd(t: (CrosshairSettings) -> CrosshairSettings) = SettingsStore.update(t)

    private fun cycle(delta: Int) {
        val all = CrosshairStyle.entries
        upd { s -> s.copy(style = all[(all.indexOf(s.style) + delta + all.size) % all.size]) }
    }

    private fun clamp(lp: WindowManager.LayoutParams) {
        val sw = ctx.resources.displayMetrics.widthPixels
        val sh = ctx.resources.displayMetrics.heightPixels
        lp.x = lp.x.coerceIn(0, max(0, sw - lp.width))
        lp.y = lp.y.coerceIn(0, max(0, sh - lp.height))
    }

    private fun makeDraggable(handle: View, lp: WindowManager.LayoutParams, target: View, onClick: (() -> Unit)? = null) {
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - sx).toInt()
                    val dy = (e.rawY - sy).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    if (moved) {
                        lp.x = ox + dx; lp.y = oy + dy
                        clamp(lp)
                        try { wm.updateViewLayout(target, lp) } catch (ex: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) onClick?.invoke()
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
        textSize = 13f
        setTextColor(neon)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = rounded(cardColor, dp(10))
        setPadding(dp(8), dp(9), dp(8), dp(9))
        if (onClick != null) setOnClickListener { onClick() }
    }

    private fun repeatChip(text: String, action: () -> Unit): TextView {
        val v = chip(text)
        val rep = object : Runnable {
            override fun run() { action(); handler.postDelayed(this, 45) }
        }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { action(); handler.postDelayed(rep, 350) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(rep)
            }
            true
        }
        return v
    }

    private fun swatch(c: Int): View = View(ctx).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL; setColor(c); setStroke(dp(1), Color.WHITE)
        }
        layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
        setOnClickListener { upd { s -> s.copy(color = c) } }
    }

    private fun row() = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun weighted() = LinearLayout.LayoutParams(0, wrap, 1f).apply {
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun topMargin() = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) }

    private fun spacer(h: Int) = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(match, dp(h)) }

    private fun sliderRow(
        parent: LinearLayout, title: String, lo: Int, hi: Int, onChange: (Int) -> Unit
    ): Pair<SeekBar, TextView> {
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(label(title, 12f, dim, false), LinearLayout.LayoutParams(0, wrap, 1f))
        val tv = label("", 12f, cyan, true)
        head.addView(tv)
        val sb = SeekBar(ctx).apply {
            max = hi - lo
            progressTintList = ColorStateList.valueOf(neon)
            thumbTintList = ColorStateList.valueOf(cyan)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser && !updating) onChange(p + lo)
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        parent.addView(head, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(4) })
        parent.addView(sb, match, wrap)
        return sb to tv
    }
}
