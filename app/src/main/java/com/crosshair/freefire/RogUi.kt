package com.crosshair.freefire

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/**
 * Komponen visual untuk panel "Gaming Assistant" (tema gelap, aksen neon merah/biru/ungu).
 * Semua ikon digambar sendiri dengan Canvas (desain original, tanpa aset/logo pihak lain)
 * sehingga ringan dan tajam di semua ukuran layar.
 */
object RogColors {
    val red = Color.parseColor("#FF2D55")
    val blue = Color.parseColor("#00B3FF")
    val purple = Color.parseColor("#8A4DFF")
    val amber = Color.parseColor("#FFC107")
    val off = Color.parseColor("#5A617A")
    val dim = Color.parseColor("#9AA3B8")
    val white = Color.WHITE
    val panel = Color.parseColor("#D80A0B12")   // ~85% opak: tembus pandang + blur di belakangnya
    val card = Color.parseColor("#CC1A1D2B")
    val stroke = Color.parseColor("#2E3350")
    val pillBg = Color.parseColor("#E60A0B12")

    fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or ((a and 0xFF) shl 24)
}

enum class RogIcon {
    LOGO, CROSSHAIR, MACRO, SPEED, SIZE, MOVE, LOCK, UNLOCK, MINIMIZE, CLOSE,
    UP, DOWN, LEFT, RIGHT, TARGET
}

object RogIcons {
    private val path = Path()
    private val rect = RectF()

    private fun poly(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint, close: Boolean, vararg v: Float) {
        path.reset()
        var i = 0
        while (i + 1 < v.size) {
            val x = cx + v[i] * r
            val y = cy + v[i + 1] * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            i += 2
        }
        if (close) path.close()
        c.drawPath(path, p)
    }

    private fun dot(c: Canvas, cx: Float, cy: Float, rad: Float, p: Paint) {
        val old = p.style
        p.style = Paint.Style.FILL
        c.drawCircle(cx, cy, rad, p)
        p.style = old
    }

    /** Menggambar ikon dengan pusat (cx, cy) dan "jari-jari" r. Paint harus bergaya STROKE. */
    fun draw(c: Canvas, icon: RogIcon, cx: Float, cy: Float, r: Float, p: Paint) {
        p.style = Paint.Style.STROKE
        when (icon) {
            RogIcon.CROSSHAIR -> {
                c.drawCircle(cx, cy, r * 0.58f, p)
                c.drawLine(cx, cy - r, cx, cy - r * 0.3f, p)
                c.drawLine(cx, cy + r * 0.3f, cx, cy + r, p)
                c.drawLine(cx - r, cy, cx - r * 0.3f, cy, p)
                c.drawLine(cx + r * 0.3f, cy, cx + r, cy, p)
                dot(c, cx, cy, r * 0.12f, p)
            }
            RogIcon.MACRO -> {
                poly(c, cx, cy, r, p, true,
                    -0.55f, -0.85f, -0.55f, 0.6f, -0.22f, 0.3f, 0.02f, 0.9f,
                    0.3f, 0.78f, 0.07f, 0.22f, 0.5f, 0.22f)
            }
            RogIcon.SPEED -> {
                poly(c, cx, cy, r, p, true,
                    0.2f, -1f, -0.5f, 0.1f, -0.05f, 0.1f, -0.2f, 1f, 0.5f, -0.15f, 0.05f, -0.15f)
            }
            RogIcon.SIZE -> {
                poly(c, cx, cy, r, p, false, -0.85f, -0.4f, -0.85f, -0.85f, -0.4f, -0.85f)
                poly(c, cx, cy, r, p, false, 0.85f, 0.4f, 0.85f, 0.85f, 0.4f, 0.85f)
                c.drawLine(cx - r * 0.45f, cy - r * 0.45f, cx + r * 0.45f, cy + r * 0.45f, p)
            }
            RogIcon.MOVE -> {
                c.drawLine(cx - r, cy, cx + r, cy, p)
                c.drawLine(cx, cy - r, cx, cy + r, p)
                poly(c, cx, cy, r, p, false, -0.3f, -0.62f, 0f, -0.95f, 0.3f, -0.62f)
                poly(c, cx, cy, r, p, false, -0.3f, 0.62f, 0f, 0.95f, 0.3f, 0.62f)
                poly(c, cx, cy, r, p, false, -0.62f, -0.3f, -0.95f, 0f, -0.62f, 0.3f)
                poly(c, cx, cy, r, p, false, 0.62f, -0.3f, 0.95f, 0f, 0.62f, 0.3f)
            }
            RogIcon.LOCK, RogIcon.UNLOCK -> {
                rect.set(cx - r * 0.65f, cy - r * 0.1f, cx + r * 0.65f, cy + r * 0.85f)
                c.drawRoundRect(rect, r * 0.18f, r * 0.18f, p)
                path.reset()
                path.moveTo(cx - r * 0.38f, cy - r * 0.1f)
                path.lineTo(cx - r * 0.38f, cy - r * 0.42f)
                rect.set(cx - r * 0.38f, cy - r * 0.9f, cx + r * 0.38f, cy - r * 0.05f)
                path.arcTo(rect, 180f, 180f)
                if (icon == RogIcon.LOCK) path.lineTo(cx + r * 0.38f, cy - r * 0.1f)
                c.drawPath(path, p)
                dot(c, cx, cy + r * 0.38f, r * 0.1f, p)
            }
            RogIcon.MINIMIZE -> c.drawLine(cx - r * 0.7f, cy + r * 0.5f, cx + r * 0.7f, cy + r * 0.5f, p)
            RogIcon.CLOSE -> {
                c.drawLine(cx - r * 0.6f, cy - r * 0.6f, cx + r * 0.6f, cy + r * 0.6f, p)
                c.drawLine(cx + r * 0.6f, cy - r * 0.6f, cx - r * 0.6f, cy + r * 0.6f, p)
            }
            RogIcon.UP -> poly(c, cx, cy, r, p, false, -0.6f, 0.3f, 0f, -0.4f, 0.6f, 0.3f)
            RogIcon.DOWN -> poly(c, cx, cy, r, p, false, -0.6f, -0.3f, 0f, 0.4f, 0.6f, -0.3f)
            RogIcon.LEFT -> poly(c, cx, cy, r, p, false, 0.3f, -0.6f, -0.4f, 0f, 0.3f, 0.6f)
            RogIcon.RIGHT -> poly(c, cx, cy, r, p, false, -0.3f, -0.6f, 0.4f, 0f, -0.3f, 0.6f)
            RogIcon.TARGET -> {
                c.drawCircle(cx, cy, r * 0.62f, p)
                dot(c, cx, cy, r * 0.16f, p)
            }
            RogIcon.LOGO -> {
                poly(c, cx, cy, r, p, true,
                    0f, -1f, 0.87f, -0.5f, 0.87f, 0.5f, 0f, 1f, -0.87f, 0.5f, -0.87f, -0.5f)
                poly(c, cx, cy, r, p, false, -0.42f, -0.2f, 0f, 0.25f, 0.42f, -0.2f)
                c.drawLine(cx - r * 0.3f, cy - r * 0.55f, cx + r * 0.3f, cy - r * 0.55f, p)
            }
        }
    }
}

/** View ikon satu warna. */
class RogIconView(ctx: Context, icon: RogIcon, tint: Int, private val strokeDp: Float = 1.8f) : View(ctx) {
    var icon: RogIcon = icon
        set(v) { if (field != v) { field = v; invalidate() } }
    var tint: Int = tint
        set(v) { if (field != v) { field = v; invalidate() } }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(c: Canvas) {
        p.strokeWidth = strokeDp * resources.displayMetrics.density
        p.color = tint
        RogIcons.draw(c, icon, width / 2f, height / 2f, min(width, height) / 2f * 0.78f, p)
    }
}

/**
 * Pengontrol mini (satu View, digambar langsung): logo + status Crosshair + status Macro.
 * Mode NUB = hanya garis tipis di tepi layar (panel disembunyikan).
 */
class RogMiniView(ctx: Context) : View(ctx) {
    var nub = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var onRight = true
        set(v) { if (field != v) { field = v; invalidate() } }
    var locked = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var crosshairOn = true
        set(v) { if (field != v) { field = v; invalidate() } }
    var macro = MacroState.IDLE
        set(v) { if (field != v) { field = v; invalidate() } }

    private val d = resources.displayMetrics.density
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = RogColors.pillBg }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f * d }
    private val nubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; alpha = 200 }
    private val ico = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 1.7f * d
    }
    private val led = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val sh = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(RogColors.red, RogColors.purple, RogColors.blue), null, Shader.TileMode.CLAMP)
        border.shader = sh
        nubPaint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
            intArrayOf(RogColors.red, RogColors.purple, RogColors.blue), null, Shader.TileMode.CLAMP)
    }

    private fun macroColor() = when (macro) {
        MacroState.RUNNING -> RogColors.red
        MacroState.STARTING, MacroState.PAUSED -> RogColors.amber
        MacroState.IDLE -> RogColors.off
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (nub) {
            val bar = 6f * d
            val left = if (onRight) w - bar else 0f
            rect.set(left, 0f, left + bar, h)
            c.drawRoundRect(rect, bar / 2, bar / 2, nubPaint)
            return
        }
        val inset = border.strokeWidth / 2
        rect.set(inset, inset, w - inset, h - inset)
        c.drawRoundRect(rect, 14f * d, 14f * d, bg)
        c.drawRoundRect(rect, 14f * d, 14f * d, border)

        val cx = w / 2
        // logo
        ico.shader = border.shader
        ico.color = RogColors.white
        RogIcons.draw(c, RogIcon.LOGO, cx, h * 0.24f, 12f * d, ico)
        ico.shader = null

        // status crosshair
        val chCol = if (crosshairOn) RogColors.blue else RogColors.off
        ico.color = chCol
        RogIcons.draw(c, RogIcon.CROSSHAIR, cx - 2f * d, h * 0.53f, 8.5f * d, ico)
        led.color = chCol
        c.drawCircle(cx + 11f * d, h * 0.53f - 7f * d, 2.4f * d, led)

        // status macro
        val mc = macroColor()
        ico.color = mc
        RogIcons.draw(c, RogIcon.MACRO, cx - 2f * d, h * 0.79f, 8.5f * d, ico)
        led.color = mc
        c.drawCircle(cx + 11f * d, h * 0.79f - 7f * d, 2.4f * d, led)

        if (locked) {
            ico.color = RogColors.dim
            ico.strokeWidth = 1.2f * d
            RogIcons.draw(c, RogIcon.LOCK, cx + 12f * d, h - 9f * d, 4.2f * d, ico)
            ico.strokeWidth = 1.7f * d
        }
    }
}

/** ScrollView dengan tinggi maksimum (dipakai di jendela WRAP_CONTENT supaya tidak melebihi layar). */
class RogMaxHeightScroll(ctx: Context) : ScrollView(ctx) {
    var maxHeightPx: Int = Int.MAX_VALUE
        set(v) { if (field != v) { field = v; requestLayout() } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val hs = if (maxHeightPx == Int.MAX_VALUE) heightMeasureSpec
        else MeasureSpec.makeMeasureSpec(max(1, maxHeightPx), MeasureSpec.AT_MOST)
        super.onMeasure(widthMeasureSpec, hs)
    }
}

/** Kartu toggle besar (ikon + nama + status ON/OFF). */
class RogToggle(ctx: Context, icon: RogIcon, title: String) : LinearLayout(ctx) {
    private val d = resources.displayMetrics.density
    private val iv = RogIconView(ctx, icon, RogColors.off, 1.9f)
    private val tvTitle = TextView(ctx)
    private val tvState = TextView(ctx)
    private var lastOn: Boolean? = null
    private var lastAccent = 0

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding((8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
        addView(iv, LayoutParams((30 * d).toInt(), (30 * d).toInt()))
        tvTitle.apply {
            text = title; textSize = 10f; letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(RogColors.white); gravity = Gravity.CENTER
            setSingleLine(true)
        }
        addView(tvTitle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * d).toInt() })
        tvState.apply {
            textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setSingleLine(true)
        }
        addView(tvState, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        set(false, "OFF", RogColors.blue)
    }

    fun set(on: Boolean, state: String, accent: Int) {
        tvState.text = state
        tvState.setTextColor(if (on) accent else RogColors.dim)
        iv.tint = if (on) accent else RogColors.off
        if (lastOn == on && lastAccent == accent) return
        lastOn = on; lastAccent = accent
        background = GradientDrawable().apply {
            cornerRadius = 14 * d
            setColor(if (on) RogColors.alpha(accent, 0x2E) else RogColors.card)
            setStroke(((if (on) 1.6f else 1f) * d).toInt().coerceAtLeast(1), if (on) accent else RogColors.stroke)
        }
    }
}

/** Latar panel: bingkai gradasi merah-ungu-biru + isi gelap transparan, sudut membulat. */
fun rogPanelBackground(d: Float, radiusDp: Float): Drawable {
    val border = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(RogColors.red, RogColors.purple, RogColors.blue)
    ).apply { cornerRadius = radiusDp * d }
    val inner = GradientDrawable().apply {
        setColor(RogColors.panel)
        cornerRadius = (radiusDp - 1.5f) * d
    }
    val w = max(1, (1.5f * d).toInt())
    return LayerDrawable(arrayOf<Drawable>(border, inner)).apply { setLayerInset(1, w, w, w, w) }
}

/** Garis tipis gradasi (pemisah header). */
fun rogDivider(d: Float): Drawable = GradientDrawable(
    GradientDrawable.Orientation.LEFT_RIGHT,
    intArrayOf(RogColors.red, RogColors.purple, RogColors.blue)
).apply { cornerRadius = d }
