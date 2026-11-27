package com.crosshair.freefire

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max

/** Batas aman: satu siklus (durasi klik + jeda) tidak boleh lebih cepat dari 80 ms. */
data class MacroSettings(
    val level: Int = 5,
    val custom: Boolean = false,
    val customGapMs: Int = 200,
    val pressMs: Int = 40,
    val repeat: Int = 0,          // 0 = tanpa batas
    val fx: Float = 0.5f,         // posisi titik klik (pecahan lebar layar)
    val fy: Float = 0.5f          // posisi titik klik (pecahan tinggi layar)
) {
    fun gapMs(): Int {
        val raw = if (custom) customGapMs else LEVEL_GAP[(level - 1).coerceIn(0, 9)]
        return max(max(raw, MIN_CYCLE - pressMs), 10)
    }
    fun intervalMs(): Int = pressMs + gapMs()

    companion object {
        // Level 1 = tercepat yang stabil (80 ms), level 10 = paling lambat (~940 ms)
        val LEVEL_GAP = intArrayOf(40, 70, 110, 160, 220, 300, 400, 520, 700, 900)
        const val MIN_CYCLE = 80
    }
}

object MacroStore {
    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(MacroSettings())
    val state: StateFlow<MacroSettings> = _state

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("macro", Context.MODE_PRIVATE)
        prefs = p
        val d = MacroSettings()
        _state.value = MacroSettings(
            level = p.getInt("level", d.level),
            custom = p.getBoolean("custom", d.custom),
            customGapMs = p.getInt("gap", d.customGapMs),
            pressMs = p.getInt("press", d.pressMs),
            repeat = p.getInt("repeat", d.repeat),
            fx = p.getFloat("fx", d.fx),
            fy = p.getFloat("fy", d.fy)
        )
    }

    fun update(t: (MacroSettings) -> MacroSettings) {
        _state.update(t)
        val s = _state.value
        val e = prefs?.edit() ?: return
        e.putInt("level", s.level); e.putBoolean("custom", s.custom); e.putInt("gap", s.customGapMs)
        e.putInt("press", s.pressMs); e.putInt("repeat", s.repeat)
        e.putFloat("fx", s.fx); e.putFloat("fy", s.fy)
        e.apply()
    }
}

// ───────── Cek kompatibilitas perangkat ─────────

data class CompatItem(val label: String, val ok: Boolean, val detail: String)

data class CompatResult(val items: List<CompatItem>) {
    val ready: Boolean get() = items.all { it.ok }
    val firstProblem: String get() = items.firstOrNull { !it.ok }?.detail ?: ""
}

object MacroCompat {
    fun isAccessibilityEnabled(ctx: Context): Boolean {
        val cn = ComponentName(ctx, MacroAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == cn }
    }

    fun check(ctx: Context): CompatResult {
        val items = mutableListOf<CompatItem>()
        val api = Build.VERSION.SDK_INT
        items += CompatItem(
            "Versi Android", api >= 24,
            if (api >= 24) "Android ${Build.VERSION.RELEASE} (API $api) mendukung gestur"
            else "Android ${Build.VERSION.RELEASE} terlalu lama. Dibutuhkan Android 7.0 ke atas."
        )
        val overlay = Settings.canDrawOverlays(ctx)
        items += CompatItem(
            "Izin tampil di atas aplikasi lain", overlay,
            if (overlay) "Aktif" else "Aktifkan izin \"Tampil di atas aplikasi lain\" untuk RUMPIN."
        )
        val a11y = isAccessibilityEnabled(ctx)
        items += CompatItem(
            "Layanan Accessibility RUMPIN", a11y,
            if (a11y) "Aktif" else "Belum aktif. Aktifkan sendiri di Pengaturan > Aksesibilitas > RUMPIN."
        )
        val svc = MacroAccessibilityService.instance
        val canGesture = svc != null &&
            ((svc.serviceInfo?.capabilities ?: 0) and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES) != 0
        items += CompatItem(
            "Kemampuan melakukan ketukan", canGesture,
            if (canGesture) "Didukung perangkat ini"
            else "Belum terhubung. Matikan lalu nyalakan lagi layanan RUMPIN di Aksesibilitas."
        )
        return CompatResult(items)
    }
}

@Suppress("DEPRECATION")
fun screenSize(ctx: Context): Pair<Int, Int> {
    val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    return if (Build.VERSION.SDK_INT >= 30) {
        val b = wm.maximumWindowMetrics.bounds
        b.width() to b.height()
    } else {
        val m = android.util.DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(m)
        m.widthPixels to m.heightPixels
    }
}

// ───────── Mesin macro ─────────

enum class MacroState { IDLE, STARTING, RUNNING, PAUSED }

object MacroEngine {
    val state = MutableStateFlow(MacroState.IDLE)
    val count = MutableStateFlow(0)
    val message = MutableStateFlow<String?>(null)

    @Volatile var appForeground = false
    @Volatile var panelRectProvider: (() -> Rect?)? = null
    /** Area jendela Gaming Assistant (panel/ikon mini) agar macro tidak mengetuk panel sendiri. */
    @Volatile var dockRectProvider: (() -> Rect?)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var gen = 0

    fun start(ctx: Context, delayMs: Long) {
        if (state.value != MacroState.IDLE) return
        val app = ctx.applicationContext
        MacroStore.init(app)
        val c = MacroCompat.check(app)
        if (!c.ready) { message.value = c.firstProblem; return }
        count.value = 0
        message.value = if (delayMs >= 1500) "Mulai dalam ${delayMs / 1000} detik. Buka game sekarang." else null
        state.value = MacroState.STARTING
        val g = ++gen
        job = scope.launch { loop(app, delayMs, g) }
    }

    fun pause() { if (state.value == MacroState.RUNNING) state.value = MacroState.PAUSED }

    fun resume() {
        if (state.value == MacroState.PAUSED) { message.value = null; state.value = MacroState.RUNNING }
    }

    fun stop() {
        gen++
        job?.cancel(); job = null
        state.value = MacroState.IDLE
    }

    private fun pauseWith(msg: String) { message.value = msg; state.value = MacroState.PAUSED }

    private suspend fun loop(ctx: Context, delayMs: Long, g: Int) {
        try {
            delay(delayMs)
            message.value = null
            state.value = MacroState.RUNNING
            var fails = 0
            while (true) {
                if (state.value == MacroState.PAUSED) {
                    state.first { it != MacroState.PAUSED }
                    continue
                }
                val svc = MacroAccessibilityService.instance
                if (svc == null) { message.value = "Layanan Accessibility terputus. Aktifkan kembali."; break }
                if (appForeground) {
                    pauseWith("Dijeda: aplikasi RUMPIN sedang terbuka. Buka game lalu tekan RESUME.")
                    continue
                }
                val s = MacroStore.state.value
                val (sw, sh) = screenSize(ctx)
                val x = s.fx * sw
                val y = s.fy * sh
                val blocked = panelRectProvider?.invoke()
                if (blocked != null && blocked.contains(x.toInt(), y.toInt())) {
                    pauseWith("Dijeda: titik klik tertutup panel macro. Pindahkan titik atau panel.")
                    continue
                }
                val dock = dockRectProvider?.invoke()
                if (dock != null && dock.contains(x.toInt(), y.toInt())) {
                    pauseWith("Dijeda: titik klik tertutup panel Gaming Assistant. Pindahkan panel atau titik klik.")
                    continue
                }
                val ok = svc.tap(x, y, s.pressMs.toLong())
                if (ok) fails = 0 else {
                    fails++
                    if (fails >= 5) { message.value = "Dihentikan: ketukan gagal berulang kali."; break }
                }
                count.value = count.value + 1
                if (s.repeat > 0 && count.value >= s.repeat) break
                delay(s.gapMs().toLong())
            }
        } finally {
            if (g == gen) state.value = MacroState.IDLE
        }
    }
}
