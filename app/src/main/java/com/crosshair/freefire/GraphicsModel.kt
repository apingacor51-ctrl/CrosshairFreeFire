package com.crosshair.freefire

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.view.Display
import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

const val MC_PKG = "com.mojang.minecraftpe"

// ───────────────────────── preset ─────────────────────────

/** PACK = butuh resource pack (diterapkan lewat impor resmi Minecraft). GUIDE = pengaturan video di dalam game. */
enum class ApplyMethod { PACK, GUIDE }
enum class Level { OK, WARN, NO }
enum class Tier(val label: String) { LOW("RENDAH"), MID("MENENGAH"), HIGH("TINGGI") }

enum class GfxPreset(
    val id: String,
    val title: String,
    val desc: String,
    @DrawableRes val big: Int,
    @DrawableRes val thumb: Int,
    @DrawableRes val strip: Int,
    val method: ApplyMethod,
    val lightMode: Boolean,
    val minRamMb: Int,
    val needGles3: Boolean,
    val packRes: String,
    val pixelStrip: Boolean,
    val guide: List<Pair<String, String>>
) {
    DEFAULT(
        "default", "Default Graphics",
        "Tampilan standar game tanpa perubahan. Dipakai sebagai pembanding SEBELUM.",
        R.drawable.gfx_default, R.drawable.gfx_t_default, R.drawable.gfx_s_default,
        ApplyMethod.GUIDE, false, 0, false, "16x", true,
        listOf(
            "Sumber Daya Global" to "Nonaktifkan semua resource pack aktif",
            "Pengaturan > Video" to "Kembalikan opsi ke nilai bawaan game"
        )
    ),
    SMOOTH(
        "smooth", "Smooth Graphics",
        "Pencahayaan halus dan tepi lebih lembut. Tetap ringan, tanpa pack tambahan.",
        R.drawable.gfx_smooth, R.drawable.gfx_t_smooth, R.drawable.gfx_s_smooth,
        ApplyMethod.GUIDE, false, 3000, false, "16x", true,
        listOf(
            "Pencahayaan Halus (Smooth Lighting)" to "Aktif",
            "Grafis Mewah (Fancy Graphics)" to "Aktif",
            "Langit Indah (Beautiful Skies)" to "Aktif",
            "Jarak Render" to "8 – 10 chunk"
        )
    ),
    HD(
        "hd", "HD Texture Preview",
        "Tekstur 32x – 64x: serat dan detail permukaan lebih tajam. Butuh resource pack HD milikmu.",
        R.drawable.gfx_hd, R.drawable.gfx_t_hd, R.drawable.gfx_s_hd,
        ApplyMethod.PACK, false, 4000, true, "32x – 64x", false,
        listOf(
            "Sumber Daya Global" to "Aktifkan resource pack HD yang sudah diimpor",
            "Pengaturan > Video" to "Pencahayaan Halus aktif, Jarak Render 8 – 10"
        )
    ),
    REALISTIC(
        "realistic", "Realistic Texture Preview",
        "Tekstur 64x – 128x dengan kesan relief dan bayangan lembut. Paling berat; butuh pack realistis milikmu.",
        R.drawable.gfx_realistic, R.drawable.gfx_t_realistic, R.drawable.gfx_s_realistic,
        ApplyMethod.PACK, false, 6000, true, "64x – 128x", false,
        listOf(
            "Sumber Daya Global" to "Aktifkan resource pack realistis yang sudah diimpor",
            "Pengaturan > Video" to "Jarak Render 6 – 8, Pencahayaan Halus aktif"
        )
    ),
    COLORS(
        "colors", "Enhanced Colors",
        "Warna lebih hidup dan kontras lebih kuat dengan tekstur 16x. Butuh resource pack warna milikmu.",
        R.drawable.gfx_colors, R.drawable.gfx_t_colors, R.drawable.gfx_s_colors,
        ApplyMethod.PACK, false, 2000, false, "16x – 32x", true,
        listOf(
            "Sumber Daya Global" to "Aktifkan resource pack warna yang sudah diimpor"
        )
    ),
    LIGHTING(
        "lighting", "Improved Lighting Preview",
        "Bayangan dan oklusi sudut lebih kaya. Efek penuh hanya jika versi game dan HP-mu menyediakannya.",
        R.drawable.gfx_lighting, R.drawable.gfx_t_lighting, R.drawable.gfx_s_lighting,
        ApplyMethod.GUIDE, false, 4000, true, "16x", true,
        listOf(
            "Pencahayaan Halus (Smooth Lighting)" to "Aktif",
            "Grafis Mewah (Fancy Graphics)" to "Aktif",
            "Visual lanjutan / Vibrant Visuals" to "Aktifkan hanya jika opsinya muncul di game-mu",
            "Jarak Render" to "8 chunk"
        )
    ),
    LOW(
        "low", "Low Graphics Mode",
        "Grafis lebih sederhana untuk HP menengah ke bawah. Frame rate lebih stabil.",
        R.drawable.gfx_low, R.drawable.gfx_t_low, R.drawable.gfx_s_low,
        ApplyMethod.GUIDE, true, 0, false, "16x", true,
        listOf(
            "Grafis Mewah (Fancy Graphics)" to "Nonaktif",
            "Daun Mewah (Fancy Leaves)" to "Nonaktif",
            "Langit Indah (Beautiful Skies)" to "Nonaktif",
            "Pencahayaan Halus (Smooth Lighting)" to "Nonaktif",
            "Jarak Render" to "4 – 6 chunk"
        )
    ),
    PERF(
        "perf", "Performance Mode",
        "Prioritas performa maksimal: tampilan paling sederhana, jarak pandang pendek, untuk HP terbatas.",
        R.drawable.gfx_perf, R.drawable.gfx_t_perf, R.drawable.gfx_s_perf,
        ApplyMethod.GUIDE, true, 0, false, "16x", true,
        listOf(
            "Grafis Mewah, Daun Mewah, Langit Indah" to "Semua nonaktif",
            "Pencahayaan Halus" to "Nonaktif",
            "Jarak Render" to "2 – 4 chunk",
            "Frame rate maks." to "30 – 60 FPS",
            "Resource pack aktif" to "Nonaktifkan semuanya"
        )
    );

    companion object {
        fun byId(id: String?): GfxPreset = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

// ───────────────────────── perangkat ─────────────────────────

data class DeviceInfo(
    val model: String,
    val androidRelease: String,
    val sdk: Int,
    val ramMb: Int,
    val lowRam: Boolean,
    val cores: Int,
    val glesMajor: Int,
    val glesText: String,
    val glProbed: Boolean,
    val gpu: String,
    val maxTex: Int,
    val etc2: Boolean,
    val astc: Boolean,
    val s3tc: Boolean,
    val vulkan: Boolean,
    val refreshHz: Int
) {
    val tier: Tier
        get() {
            var t = when {
                ramMb < 3500 -> Tier.LOW
                ramMb < 7000 -> Tier.MID
                else -> Tier.HIGH
            }
            if (lowRam || glesMajor < 3) t = Tier.LOW
            if (sdk < 28 && t == Tier.HIGH) t = Tier.MID
            return t
        }
}

object DeviceProbe {
    @Volatile private var cached: DeviceInfo? = null

    suspend fun get(ctx: Context): DeviceInfo {
        cached?.let { return it }
        val app = ctx.applicationContext
        val info = withContext(Dispatchers.Default) { probe(app) }
        cached = info
        return info
    }

    private class GlInfo(val renderer: String, val ext: String, val maxTex: Int)

    private fun probe(ctx: Context): DeviceInfo {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val ramMb = (mi.totalMem / (1024L * 1024L)).toInt()
        val ver = try { am.deviceConfigurationInfo.reqGlEsVersion } catch (e: Throwable) { 0x20000 }
        val major = ver shr 16
        val minor = ver and 0xFFFF
        val gl = probeGl()
        val pm = ctx.packageManager
        val vulkan = try { pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) } catch (e: Throwable) { false }
        val hz = try {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            (dm.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f).toInt()
        } catch (e: Throwable) { 60 }
        val ext = gl?.ext ?: ""
        return DeviceInfo(
            model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidRelease = Build.VERSION.RELEASE ?: "?",
            sdk = Build.VERSION.SDK_INT,
            ramMb = ramMb,
            lowRam = am.isLowRamDevice,
            cores = Runtime.getRuntime().availableProcessors(),
            glesMajor = major,
            glesText = "$major.$minor",
            glProbed = gl != null,
            gpu = gl?.renderer?.takeIf { it.isNotBlank() } ?: "Tidak terdeteksi",
            maxTex = gl?.maxTex ?: 0,
            etc2 = major >= 3,
            astc = ext.contains("texture_compression_astc"),
            s3tc = ext.contains("texture_compression_s3tc") || ext.contains("texture_compression_dxt1"),
            vulkan = vulkan,
            refreshHz = hz
        )
    }

    /** Konteks OpenGL ES sementara (pbuffer 1x1) hanya untuk membaca nama GPU & daftar ekstensi. */
    private fun probeGl(): GlInfo? {
        var display = EGL14.EGL_NO_DISPLAY
        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val v = IntArray(2)
            if (!EGL14.eglInitialize(display, v, 0, v, 1)) return null
            val cfgAttr = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val cfgs = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            if (!EGL14.eglChooseConfig(display, cfgAttr, 0, cfgs, 0, 1, n, 0) || n[0] == 0) return null
            val ctxAttr = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, cfgs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0)
            if (context == EGL14.EGL_NO_CONTEXT) return null
            val sAttr = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, cfgs[0], sAttr, 0)
            if (surface == EGL14.EGL_NO_SURFACE) return null
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: ""
            val ext = GLES20.glGetString(GLES20.GL_EXTENSIONS) ?: ""
            val mt = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, mt, 0)
            GlInfo(renderer, ext, mt[0])
        } catch (e: Throwable) {
            null
        } finally {
            try {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                }
            } catch (e: Throwable) { }
        }
    }
}

fun fmtRam(mb: Int): String = String.format(Locale.US, "%.1f GB", mb / 1024.0)

// ───────────────────────── kompatibilitas ─────────────────────────

data class Compat(val level: Level, val reasons: List<String>, val alt: GfxPreset?)

private fun evaluate(p: GfxPreset, d: DeviceInfo): Pair<Level, List<String>> {
    var level = Level.OK
    val reasons = mutableListOf<String>()
    fun bad(r: String) { level = Level.NO; reasons += r }
    fun warn(r: String) { if (level != Level.NO) level = Level.WARN; reasons += r }
    if (p.minRamMb > 0) {
        if (d.ramMb < p.minRamMb * 0.9) bad("RAM ${fmtRam(d.ramMb)} di bawah kebutuhan sekitar ${fmtRam(p.minRamMb)}.")
        else if (d.ramMb < p.minRamMb * 1.15) warn("RAM ${fmtRam(d.ramMb)} pas-pasan untuk preset ini.")
    }
    if (p.needGles3 && d.glesMajor < 3) bad("OpenGL ES ${d.glesText} terdeteksi, dibutuhkan 3.0 atau lebih baru.")
    if (p.minRamMb >= 4000 && d.lowRam) bad("Android menandai perangkat ini sebagai perangkat RAM rendah.")
    if (p.method == ApplyMethod.PACK && p.minRamMb >= 4000 && d.glProbed && !d.etc2 && !d.astc && !d.s3tc) {
        warn("Format kompresi tekstur GPU tidak terdeteksi; tekstur besar bisa memakan banyak memori.")
    }
    return level to reasons
}

private fun fallbacks(p: GfxPreset): List<GfxPreset> = when (p) {
    GfxPreset.REALISTIC -> listOf(GfxPreset.HD, GfxPreset.COLORS, GfxPreset.SMOOTH, GfxPreset.LOW)
    GfxPreset.HD -> listOf(GfxPreset.COLORS, GfxPreset.SMOOTH, GfxPreset.LOW)
    GfxPreset.LIGHTING -> listOf(GfxPreset.SMOOTH, GfxPreset.LOW)
    GfxPreset.COLORS -> listOf(GfxPreset.SMOOTH, GfxPreset.LOW)
    GfxPreset.SMOOTH -> listOf(GfxPreset.LOW, GfxPreset.PERF)
    else -> emptyList()
}

fun GfxPreset.compat(d: DeviceInfo): Compat {
    val (lv, rs) = evaluate(this, d)
    val alt = if (lv == Level.NO) fallbacks(this).firstOrNull { evaluate(it, d).first != Level.NO } else null
    return Compat(lv, rs, alt)
}

/** Preset yang direkomendasikan berdasarkan kemampuan perangkat. */
fun recommend(d: DeviceInfo): GfxPreset = when (d.tier) {
    Tier.LOW -> if (d.ramMb < 2500 || d.lowRam) GfxPreset.PERF else GfxPreset.LOW
    Tier.MID -> GfxPreset.SMOOTH
    Tier.HIGH -> if (GfxPreset.REALISTIC.compat(d).level != Level.NO) GfxPreset.REALISTIC else GfxPreset.HD
}

fun tierSettings(t: Tier): List<Pair<String, String>> = when (t) {
    Tier.LOW -> listOf(
        "Jarak Render" to "2 – 4 chunk", "Grafis Mewah / Daun Mewah" to "Nonaktif",
        "Langit Indah" to "Nonaktif", "Pencahayaan Halus" to "Nonaktif",
        "Frame rate maks." to "30 – 60 FPS", "Resource pack" to "Maks. 16x, atau tanpa pack"
    )
    Tier.MID -> listOf(
        "Jarak Render" to "6 – 10 chunk", "Grafis Mewah" to "Aktif",
        "Daun Mewah" to "Opsional", "Pencahayaan Halus" to "Aktif",
        "Frame rate maks." to "60 FPS", "Resource pack" to "Hingga 32x – 64x"
    )
    Tier.HIGH -> listOf(
        "Jarak Render" to "10 – 16 chunk", "Grafis Mewah" to "Aktif",
        "Pencahayaan Halus" to "Aktif", "Frame rate maks." to "Sesuai layar",
        "Resource pack" to "Hingga 64x – 128x"
    )
}

// ───────────────────────── resource pack milik pengguna ─────────────────────────

data class PackInfo(
    val name: String,
    val version: String,
    val textures: Int,
    val maxRes: Int,
    val medRes: Int,
    val sizeBytes: Long,
    val errors: List<String>,
    val notes: List<String>
) {
    val valid: Boolean get() = errors.isEmpty()

    fun toJson(): String = JSONObject().apply {
        put("name", name); put("version", version); put("textures", textures)
        put("maxRes", maxRes); put("medRes", medRes); put("size", sizeBytes)
        put("errors", JSONArray(errors)); put("notes", JSONArray(notes))
    }.toString()

    companion object {
        fun fromJson(s: String?): PackInfo? {
            if (s.isNullOrBlank()) return null
            return try {
                val o = JSONObject(s)
                fun list(k: String): List<String> {
                    val a = o.optJSONArray(k) ?: return emptyList()
                    return (0 until a.length()).map { a.optString(it) }
                }
                PackInfo(
                    o.optString("name"), o.optString("version"), o.optInt("textures"),
                    o.optInt("maxRes"), o.optInt("medRes"), o.optLong("size"), list("errors"), list("notes")
                )
            } catch (e: Exception) { null }
        }
    }
}

/** Penilaian kompatibilitas pack terhadap perangkat (berdasarkan resolusi tekstur terbesar). */
fun packCompat(p: PackInfo, d: DeviceInfo): Compat {
    val reasons = mutableListOf<String>()
    var level = Level.OK
    val limitOk = when (d.tier) { Tier.LOW -> 32; Tier.MID -> 64; Tier.HIGH -> 128 }
    val res = if (p.maxRes > 0) p.maxRes else 0
    if (res > limitOk * 2) {
        level = Level.NO
        reasons += "Tekstur pack ${res}x terlalu berat untuk kelas perangkat ${d.tier.label} (RAM ${fmtRam(d.ramMb)}). Batas nyaman sekitar ${limitOk}x."
    } else if (res > limitOk) {
        level = Level.WARN
        reasons += "Tekstur pack ${res}x di atas batas nyaman ${limitOk}x; kemungkinan lag atau game tertutup sendiri."
    }
    val mb = p.sizeBytes / (1024 * 1024)
    val sizeLimit = when (d.tier) { Tier.LOW -> 40L; Tier.MID -> 120L; Tier.HIGH -> 250L }
    if (mb > sizeLimit * 2) {
        level = Level.NO
        reasons += "Ukuran pack ${mb} MB terlalu besar untuk perangkat ini."
    } else if (mb > sizeLimit && level != Level.NO) {
        level = Level.WARN
        reasons += "Ukuran pack ${mb} MB cukup besar untuk perangkat ini."
    }
    val alt = if (level == Level.NO) recommend(d) else null
    return Compat(level, reasons, alt)
}

// ───────────────────────── status & penyimpanan ─────────────────────────

/**
 * Status penerapan. RUMPIN tidak bisa membaca isi game, jadi tidak pernah menyatakan
 * "berhasil diterapkan": hanya Preview, Dikirim, Panduan ditampilkan, atau Ditandai aktif oleh pengguna.
 */
enum class GfxStage { NONE, SENT, GUIDE, CONFIRMED }

object GfxStore {
    private var prefs: SharedPreferences? = null

    var selected by mutableStateOf(GfxPreset.DEFAULT); private set
    var stage by mutableStateOf(GfxStage.NONE); private set
    var stagePreset by mutableStateOf<GfxPreset?>(null); private set
    var lightUi by mutableStateOf(false); private set
    var pack by mutableStateOf<PackInfo?>(null); private set
    var lightUiChosen = false; private set

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("gfx", Context.MODE_PRIVATE)
        prefs = p
        selected = GfxPreset.byId(p.getString("selected", null))
        stage = GfxStage.entries.firstOrNull { it.name == p.getString("stage", null) } ?: GfxStage.NONE
        stagePreset = p.getString("stage_preset", null)?.let { GfxPreset.byId(it) }
        lightUi = p.getBoolean("light_ui", false)
        lightUiChosen = p.contains("light_ui")
        pack = PackInfo.fromJson(p.getString("pack", null))
    }

    fun select(p: GfxPreset) {
        selected = p
        prefs?.edit()?.putString("selected", p.id)?.apply()
    }

    fun updateStage(s: GfxStage, p: GfxPreset?) {
        stage = s; stagePreset = p
        prefs?.edit()?.putString("stage", s.name)?.putString("stage_preset", p?.id)?.apply()
    }

    fun updateLightUi(v: Boolean) {
        lightUi = v; lightUiChosen = true
        prefs?.edit()?.putBoolean("light_ui", v)?.apply()
    }

    fun updatePack(p: PackInfo?) {
        pack = p
        prefs?.edit()?.putString("pack", p?.toJson())?.apply()
    }

    /** Kembali ke Default: pilihan & status direset di dalam RUMPIN saja. */
    fun resetToDefault() {
        select(GfxPreset.DEFAULT)
        updateStage(GfxStage.NONE, null)
    }
}
