package com.crosshair.freefire

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.min

/** Menggambar bentuk crosshair. Dipakai bersama oleh overlay dan preview agar hasilnya identik. */
object CrosshairPainter {
    fun draw(c: Canvas, cx: Float, cy: Float, size: Float, p: Paint, style: CrosshairStyle) {
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        val h = size / 2f
        val g = size * 0.16f

        fun dot(r: Float) {
            p.style = Paint.Style.FILL_AND_STROKE
            c.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.STROKE
        }

        when (style) {
            CrosshairStyle.DOT -> dot(size * 0.12f)
            CrosshairStyle.CROSS -> {
                c.drawLine(cx - h, cy, cx + h, cy, p)
                c.drawLine(cx, cy - h, cx, cy + h, p)
            }
            CrosshairStyle.CROSS_GAP -> {
                c.drawLine(cx - h, cy, cx - g, cy, p)
                c.drawLine(cx + g, cy, cx + h, cy, p)
                c.drawLine(cx, cy - h, cx, cy - g, p)
                c.drawLine(cx, cy + g, cx, cy + h, p)
            }
            CrosshairStyle.T_SHAPE -> {
                c.drawLine(cx - h, cy, cx - g, cy, p)
                c.drawLine(cx + g, cy, cx + h, cy, p)
                c.drawLine(cx, cy + g, cx, cy + h, p)
            }
            CrosshairStyle.X_SHAPE -> {
                val d = h * 0.7071f
                val dg = g * 0.7071f
                c.drawLine(cx - d, cy - d, cx - dg, cy - dg, p)
                c.drawLine(cx + dg, cy + dg, cx + d, cy + d, p)
                c.drawLine(cx + d, cy - d, cx + dg, cy - dg, p)
                c.drawLine(cx - dg, cy + dg, cx - d, cy + d, p)
            }
            CrosshairStyle.CIRCLE -> c.drawCircle(cx, cy, h, p)
            CrosshairStyle.CIRCLE_DOT -> {
                c.drawCircle(cx, cy, h, p)
                dot(size * 0.07f)
            }
            CrosshairStyle.CIRCLE_CROSS -> {
                val r = h * 0.6f
                c.drawCircle(cx, cy, r, p)
                c.drawLine(cx - h, cy, cx - r, cy, p)
                c.drawLine(cx + r, cy, cx + h, cy, p)
                c.drawLine(cx, cy - h, cx, cy - r, p)
                c.drawLine(cx, cy + r, cx, cy + h, p)
            }
            CrosshairStyle.DIAMOND -> {
                val path = Path().apply {
                    moveTo(cx, cy - h); lineTo(cx + h, cy); lineTo(cx, cy + h); lineTo(cx - h, cy); close()
                }
                c.drawPath(path, p)
            }
            CrosshairStyle.BRACKETS -> {
                val l = h * 0.45f
                val path = Path().apply {
                    moveTo(cx - h, cy - h + l); lineTo(cx - h, cy - h); lineTo(cx - h + l, cy - h)
                    moveTo(cx + h - l, cy - h); lineTo(cx + h, cy - h); lineTo(cx + h, cy - h + l)
                    moveTo(cx + h, cy + h - l); lineTo(cx + h, cy + h); lineTo(cx + h - l, cy + h)
                    moveTo(cx - h + l, cy + h); lineTo(cx - h, cy + h); lineTo(cx - h, cy + h - l)
                }
                c.drawPath(path, p)
            }
            CrosshairStyle.CHEVRON -> {
                val path = Path().apply {
                    moveTo(cx - h * 0.7f, cy + h * 0.35f)
                    lineTo(cx, cy - h * 0.35f)
                    lineTo(cx + h * 0.7f, cy + h * 0.35f)
                }
                c.drawPath(path, p)
            }
            CrosshairStyle.DOT_RING -> {
                c.drawCircle(cx, cy, h * 0.55f, p)
                dot(size * 0.06f)
            }
        }
    }
}

class CrosshairView(context: Context) : View(context) {
    var settings: CrosshairSettings = CrosshairSettings()
        set(v) { field = v; invalidate() }
    var dragMode: Boolean = false
        set(v) { field = v; invalidate() }
    /** true = ukuran menyesuaikan view (untuk preview/tile), false = ukuran sesuai pengaturan. */
    var fitToView: Boolean = false
        set(v) { field = v; invalidate() }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.argb(200, 0, 229, 255)
        pathEffect = DashPathEffect(floatArrayOf(14f * density, 8f * density), 0f)
    }
    private val dragFill = Paint().apply { color = Color.argb(40, 0, 229, 255) }

    private var lastX = 0f
    private var lastY = 0f
    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                SettingsStore.update {
                    it.copy(sizeDp = (it.sizeDp * detector.scaleFactor).coerceIn(12f, 160f))
                }
                return true
            }
        })

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val s = settings
        val size = if (fitToView) min(width, height) * 0.62f else s.sizeDp * density
        val th = if (fitToView) s.thicknessDp.coerceAtMost(3f) * density else s.thicknessDp * density
        val a = (s.opacity * 255f).toInt().coerceIn(0, 255)

        if (dragMode) {
            val m = 2f * density
            canvas.drawRect(m, m, width - m, height - m, dragFill)
            canvas.drawRect(m, m, width - m, height - m, dashPaint)
        }
        if (s.outline) {
            outlinePaint.color = Color.argb(a, 0, 0, 0)
            outlinePaint.strokeWidth = th + 2f * density
            CrosshairPainter.draw(canvas, cx, cy, size, outlinePaint, s.style)
        }
        paint.color = (s.color and 0x00FFFFFF) or (a shl 24)
        paint.strokeWidth = th
        CrosshairPainter.draw(canvas, cx, cy, size, paint, s.style)
    }

    /** Hanya aktif pada Mode Atur Posisi: geser = pindah, cubit = ubah ukuran. */
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!dragMode) return false
        scaleDetector.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = e.rawX; lastY = e.rawY }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount == 1 && !scaleDetector.isInProgress) {
                    val dx = (e.rawX - lastX) / density
                    val dy = (e.rawY - lastY) / density
                    SettingsStore.update {
                        it.copy(offsetXdp = it.offsetXdp + dx, offsetYdp = it.offsetYdp + dy)
                    }
                }
                lastX = e.rawX; lastY = e.rawY
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                lastX = e.rawX; lastY = e.rawY
            }
        }
        return true
    }
}
