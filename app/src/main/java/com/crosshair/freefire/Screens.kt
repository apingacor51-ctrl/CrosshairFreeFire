package com.crosshair.freefire

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// ───────────────────────── DASHBOARD ─────────────────────────

@Composable
fun DashboardScreen(
    perms: PermState, running: Boolean, drag: Boolean,
    onToggle: () -> Unit, onDrag: () -> Unit,
    onOverlay: () -> Unit, onNotif: () -> Unit, onBattery: () -> Unit
) {
    val s by SettingsStore.state.collectAsState()
    val panelOn by SettingsStore.panelEnabled.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                "RUMPIN",
                style = TextStyle(
                    brush = Brush.horizontalGradient(listOf(NeonBlue, NeonCyan)),
                    fontSize = 36.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp
                )
            )
            Text("CROSSHAIR OVERLAY  •  by ApinBackEra", color = NeonCyan.copy(alpha = 0.8f), fontSize = 12.sp, letterSpacing = 2.sp)
        }

        NeonCard(accent = NeonCyan) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Preview Langsung")
                StatusChip(running, "Overlay ON", "Overlay OFF")
            }
            Spacer(Modifier.height(12.dp))
            GameBackdrop(Modifier.fillMaxWidth().height(170.dp)) {
                CrosshairPreview(s, Modifier.fillMaxSize())
            }
        }

        StartStopButton(running, onToggle)

        AnimatedVisibility(visible = running) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDrag, modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan)
                ) {
                    Text(if (drag) "SELESAI ATUR POSISI" else "ATUR POSISI DI LAYAR", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Mode atur posisi: seret crosshair untuk memindahkan, cubit dengan dua jari untuk mengubah ukuran. " +
                        "Saat di dalam game, tombol \"Atur Posisi\" juga ada di notifikasi.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp
                )
            }
        }

        NeonCard(accent = NeonBlue) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Jendela Melayang")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Gaming Assistant mengambang di tepi layar: ketuk atau geser untuk membuka dashboard (Crosshair, Macro, kecepatan, ukuran, posisi) tanpa keluar dari game.",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = panelOn, onCheckedChange = { SettingsStore.setPanelEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = NeonBlue)
                )
            }
        }

        NeonCard(accent = NeonPink) {
            SectionTitle("Status Izin Android", NeonPink)
            Spacer(Modifier.height(8.dp))
            PermRow(
                "Tampil di atas aplikasi lain",
                "Wajib. Dibutuhkan agar crosshair bisa muncul di atas game.",
                perms.overlay, "Aktifkan", onOverlay
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 10.dp))
            PermRow(
                "Notifikasi (layanan latar belakang)",
                "Layanan Foreground menampilkan notifikasi permanen agar tetap berjalan saat Anda bermain.",
                perms.notif, "Izinkan", onNotif
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 10.dp))
            PermRow(
                "Pengecualian hemat baterai",
                "Opsional. Jika crosshair sering hilang (Xiaomi, Oppo, Vivo, Samsung), set baterai aplikasi ke \"Tanpa batasan\" / izinkan berjalan di latar belakang.",
                perms.battery, "Buka", onBattery, activeText = "Aktif", inactiveText = "Disarankan"
            )
        }
        CreditFooter()
    }
}

@Composable
private fun StartStopButton(running: Boolean, onClick: () -> Unit) {
    val color by animateColorAsState(if (running) NeonPink else NeonBlue, label = "btn")
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulse by inf.animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
    val shape = RoundedCornerShape(18.dp)
    val glow = if (running) (8f + 14f * pulse).dp else 10.dp
    Box(
        Modifier.fillMaxWidth().height(66.dp)
            .shadow(glow, shape, ambientColor = color, spotColor = color)
            .clip(shape).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (running) "STOP CROSSHAIR" else "START CROSSHAIR",
            color = Color.Black, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 2.sp
        )
    }
}

@Composable
private fun PermRow(
    title: String, desc: String, active: Boolean, action: String, onAction: () -> Unit,
    activeText: String = "Aktif", inactiveText: String = "Belum Aktif"
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            StatusChip(active, activeText, inactiveText)
        }
        Text(desc, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        if (!active) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) {
                Text("$action  →", color = NeonCyan, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ───────────────────────── PILIH CROSSHAIR ─────────────────────────

@Composable
fun PickScreen() {
    val s by SettingsStore.state.collectAsState()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("PILIH CROSSHAIR", fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                ProfileChip()
                GameBackdrop(Modifier.fillMaxWidth().height(120.dp)) { CrosshairPreview(s, Modifier.fillMaxSize()) }
                Spacer(Modifier.height(2.dp))
            }
        }
        items(CrosshairStyle.entries.toList()) { st ->
            StyleTile(st, st == s.style, s.color) { SettingsStore.update { it.copy(style = st) } }
        }
    }
}

@Composable
private fun StyleTile(st: CrosshairStyle, selected: Boolean, color: Int, onClick: () -> Unit) {
    val border by animateColorAsState(if (selected) NeonBlue else Color.White.copy(alpha = 0.08f), label = "tile")
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.clip(shape).background(CardBg)
            .border(if (selected) 2.dp else 1.dp, border, shape)
            .clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GameBackdrop(Modifier.fillMaxWidth().aspectRatio(1f)) {
            CrosshairPreview(CrosshairSettings(style = st, color = color), Modifier.fillMaxSize(), fit = true)
        }
        Spacer(Modifier.height(6.dp))
        Text(st.label, fontSize = 12.sp, color = if (selected) NeonBlue else Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold)
    }
}

// ───────────────────────── PENGATURAN ─────────────────────────

private val swatches = listOf(
    0xFF39FF14, 0xFF00E5FF, 0xFFFF2E93, 0xFFFF0000, 0xFFFFFF00,
    0xFFFFFFFF, 0xFFFF9100, 0xFF9D4EDD, 0xFF2979FF, 0xFFFF00FF
).map { it.toInt() }

@Composable
fun SettingsScreen(running: Boolean, drag: Boolean, onDrag: () -> Unit) {
    val s by SettingsStore.state.collectAsState()
    fun up(t: (CrosshairSettings) -> CrosshairSettings) = SettingsStore.update(t)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("PENGATURAN", fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
        ProfileChip()

        GameBackdrop(Modifier.fillMaxWidth().height(130.dp)) { CrosshairPreview(s, Modifier.fillMaxSize()) }

        NeonCard(accent = NeonBlue) {
            SectionTitle("Warna", NeonBlue)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                swatches.forEach { c ->
                    val sel = c == s.color
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                            .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable { up { it.copy(color = c) } }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(s.color, it) }
            SliderRow("Warna custom (hue)", hsv[0], 0f..360f, "${hsv[0].roundToInt()}°") { h ->
                up { it.copy(color = android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f))) }
            }
        }

        NeonCard(accent = NeonCyan) {
            SectionTitle("Tampilan")
            SliderRow("Ukuran", s.sizeDp, 12f..160f, "${s.sizeDp.roundToInt()} dp") { v -> up { it.copy(sizeDp = v) } }
            SliderRow("Ketebalan", s.thicknessDp, 1f..8f, "%.1f dp".format(s.thicknessDp)) { v -> up { it.copy(thicknessDp = v) } }
            SliderRow("Transparansi (opasitas)", s.opacity, 0.1f..1f, "${(s.opacity * 100).roundToInt()}%") { v -> up { it.copy(opacity = v) } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Outline gelap", fontSize = 14.sp)
                    Text("Agar tetap terlihat di latar terang", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                }
                Switch(
                    checked = s.outline, onCheckedChange = { c -> up { it.copy(outline = c) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = NeonBlue)
                )
            }
        }

        NeonCard(accent = NeonPink) {
            SectionTitle("Posisi", NeonPink)
            SliderRow("Geser horizontal (X)", s.offsetXdp, -500f..500f, "${s.offsetXdp.roundToInt()} dp") { v -> up { it.copy(offsetXdp = v) } }
            SliderRow("Geser vertikal (Y)", s.offsetYdp, -300f..300f, "${s.offsetYdp.roundToInt()} dp") { v -> up { it.copy(offsetYdp = v) } }
            Spacer(Modifier.height(6.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NudgeButton("▲") { up { it.copy(offsetYdp = it.offsetYdp - 1f) } }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NudgeButton("◀") { up { it.copy(offsetXdp = it.offsetXdp - 1f) } }
                    NudgeButton("⌖") { up { it.copy(offsetXdp = 0f, offsetYdp = 0f) } }
                    NudgeButton("▶") { up { it.copy(offsetXdp = it.offsetXdp + 1f) } }
                }
                NudgeButton("▼") { up { it.copy(offsetYdp = it.offsetYdp + 1f) } }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onDrag, enabled = running, modifier = Modifier.fillMaxWidth().height(48.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (running) NeonCyan else Color.Gray)
            ) {
                Text(
                    when {
                        !running -> "START CROSSHAIR DULU UNTUK ATUR LANGSUNG"
                        drag -> "SELESAI ATUR POSISI"
                        else -> "ATUR POSISI: SERET & CUBIT DI LAYAR"
                    },
                    color = if (running) NeonCyan else Color.Gray, fontWeight = FontWeight.Bold, fontSize = 13.sp
                )
            }
        }

        OutlinedButton(onClick = { SettingsStore.reset() }, modifier = Modifier.fillMaxWidth()) {
            Text("RESET KE DEFAULT", color = Color.White.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun NudgeButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Card2).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = NeonCyan, fontSize = 20.sp) }
}
