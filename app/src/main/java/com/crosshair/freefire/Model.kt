package com.crosshair.freefire

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class CrosshairStyle(val label: String) {
    DOT("Dot"),
    CROSS("Cross"),
    CROSS_GAP("Cross Gap"),
    T_SHAPE("T-Shape"),
    X_SHAPE("X-Shape"),
    CIRCLE("Circle"),
    CIRCLE_DOT("Circle Dot"),
    CIRCLE_CROSS("Circle Cross"),
    DIAMOND("Diamond"),
    BRACKETS("Brackets"),
    CHEVRON("Chevron"),
    DOT_RING("Dot Ring")
}

data class CrosshairSettings(
    val style: CrosshairStyle = CrosshairStyle.CROSS_GAP,
    val color: Int = 0xFF39FF14.toInt(),
    val sizeDp: Float = 40f,
    val thicknessDp: Float = 2f,
    val opacity: Float = 1f,
    val offsetXdp: Float = 0f,
    val offsetYdp: Float = 0f,
    val outline: Boolean = true
)

/** Status runtime overlay (tidak disimpan ke disk). */
object OverlayState {
    val running = MutableStateFlow(false)
    val dragMode = MutableStateFlow(false)
    val crosshairVisible = MutableStateFlow(true)
}

/** Pengaturan crosshair per profil (profil "default" atau nama package game). */
object SettingsStore {
    const val DEFAULT_PROFILE = "default"
    private var app: Context? = null
    private val _panel = MutableStateFlow(true)
    val panelEnabled: StateFlow<Boolean> = _panel

    fun setPanelEnabled(b: Boolean) {
        _panel.value = b
        app?.getSharedPreferences("meta", Context.MODE_PRIVATE)?.edit()?.putBoolean("panel", b)?.apply()
    }

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(CrosshairSettings())
    val state: StateFlow<CrosshairSettings> = _state
    private val _profile = MutableStateFlow(DEFAULT_PROFILE)
    val profile: StateFlow<String> = _profile

    fun init(context: Context) {
        if (app != null) return
        val a = context.applicationContext
        app = a
        _panel.value = a.getSharedPreferences("meta", Context.MODE_PRIVATE).getBoolean("panel", true)
        val key = a.getSharedPreferences("meta", Context.MODE_PRIVATE)
            .getString("profile", DEFAULT_PROFILE) ?: DEFAULT_PROFILE
        load(key)
    }

    fun switchProfile(key: String) {
        val a = app ?: return
        a.getSharedPreferences("meta", Context.MODE_PRIVATE).edit().putString("profile", key).apply()
        load(key)
    }

    private fun prefsName(key: String) = if (key == DEFAULT_PROFILE) "crosshair" else "crosshair_$key"

    private fun load(key: String) {
        val a = app ?: return
        val p = a.getSharedPreferences(prefsName(key), Context.MODE_PRIVATE)
        prefs = p
        _profile.value = key
        if (p.contains("style")) {
            _state.value = read(p)
        } else {
            // profil baru: mulai dari tampilan yang sedang dipakai
            save(p, _state.value)
        }
    }

    private fun read(p: SharedPreferences): CrosshairSettings {
        val d = CrosshairSettings()
        val styleName = p.getString("style", d.style.name)
        return CrosshairSettings(
            style = CrosshairStyle.entries.firstOrNull { it.name == styleName } ?: d.style,
            color = p.getInt("color", d.color),
            sizeDp = p.getFloat("size", d.sizeDp),
            thicknessDp = p.getFloat("thick", d.thicknessDp),
            opacity = p.getFloat("opacity", d.opacity),
            offsetXdp = p.getFloat("ox", d.offsetXdp),
            offsetYdp = p.getFloat("oy", d.offsetYdp),
            outline = p.getBoolean("outline", d.outline)
        )
    }

    private fun save(p: SharedPreferences, s: CrosshairSettings) {
        val e = p.edit()
        e.putString("style", s.style.name)
        e.putInt("color", s.color)
        e.putFloat("size", s.sizeDp)
        e.putFloat("thick", s.thicknessDp)
        e.putFloat("opacity", s.opacity)
        e.putFloat("ox", s.offsetXdp)
        e.putFloat("oy", s.offsetYdp)
        e.putBoolean("outline", s.outline)
        e.apply()
    }

    fun update(transform: (CrosshairSettings) -> CrosshairSettings) {
        _state.update(transform)
        prefs?.let { save(it, _state.value) }
    }

    fun reset() = update { CrosshairSettings() }
}

/** Daftar game yang tampil di menu Pilih Game. */
object GameStore {
    val KNOWN = listOf(
        "com.dts.freefireth", "com.dts.freefiremax", "com.mobile.legends", "com.roblox.client",
        "com.tencent.ig", "com.activision.callofduty.shooter", "com.mojang.minecraftpe",
        "com.miHoYo.GenshinImpact"
    )
    private var prefs: SharedPreferences? = null
    private val _games = MutableStateFlow<List<String>>(emptyList())
    val games: StateFlow<List<String>> = _games

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("games", Context.MODE_PRIVATE)
        prefs = p
        var list = (p.getString("list", "") ?: "").split(",").filter { it.isNotBlank() }
        if (!p.getBoolean("seeded", false)) {
            val pm = ctx.packageManager
            val found = KNOWN.filter {
                try { pm.getPackageInfo(it, 0); true } catch (e: Exception) { false }
            }
            list = (list + found).distinct()
            p.edit().putBoolean("seeded", true).putString("list", list.joinToString(",")).apply()
        }
        _games.value = list
    }

    fun add(pkg: String) {
        if (pkg in _games.value) return
        _games.value = _games.value + pkg
        prefs?.edit()?.putString("list", _games.value.joinToString(","))?.apply()
    }

    fun remove(pkg: String) {
        _games.value = _games.value - pkg
        prefs?.edit()?.putString("list", _games.value.joinToString(","))?.apply()
    }
}
