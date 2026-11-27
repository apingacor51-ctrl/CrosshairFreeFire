package com.crosshair.freefire

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

private fun startMacroService(ctx: Context) {
    ContextCompat.startForegroundService(ctx, Intent(ctx, MacroService::class.java))
}

private fun stopMacroService(ctx: Context) {
    ctx.stopService(Intent(ctx, MacroService::class.java))
}

@Composable
fun MacroScreen(tick: Int, onOverlay: () -> Unit) {
    val ctx = LocalContext.current
    val s by MacroStore.state.collectAsState()
    val st by MacroEngine.state.collectAsState()
    val count by MacroEngine.count.collectAsState()
    val msg by MacroEngine.message.collectAsState()
    val svcOn by MacroService.running.collectAsState()
    val editing by MacroService.editing.collectAsState()
    val connected by MacroAccessibilityService.connected.collectAsState()
    val compat = remember(tick, connected, svcOn) { MacroCompat.check(ctx) }
    var showConsent by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text("MACRO", fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, color = NeonBlue)
            Text("Auto clicker satu titik  •  by ApinBackEra", color = NeonCyan.copy(alpha = 0.8f), fontSize = 12.sp, letterSpacing = 1.sp)
        }

        NeonCard(accent = NeonPink) {
            SectionTitle("Peringatan", NeonPink)
            Spacer(Modifier.height(6.dp))
            Text(
                "Auto-click pada game online (termasuk Free Fire) bisa melanggar aturan game dan berisiko membuat " +
                    "akun diblokir. Gunakan hanya di tempat yang diizinkan. Tanggung jawab ada pada Anda.",
                color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp
            )
        }

        // ── Kompatibilitas & izin ──
        NeonCard(accent = NeonCyan) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Cek Perangkat")
                StatusChip(compat.ready, "Siap", "Belum siap")
            }
            Spacer(Modifier.height(8.dp))
            compat.items.forEach { CompatRow(it) }
            if (!compat.ready) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Macro tidak akan dijalankan sampai semua syarat terpenuhi. Aplikasi tidak memaksa macro di perangkat yang tidak kompatibel.",
                    color = NeonPink.copy(alpha = 0.9f), fontSize = 12.sp
                )
            }
            val overlayOk = compat.items.getOrNull(1)?.ok == true
            val a11yOk = compat.items.getOrNull(2)?.ok == true
            if (!overlayOk) TextButton(onClick = onOverlay, contentPadding = PaddingValues(0.dp)) {
                Text("Aktifkan izin overlay  →", color = NeonCyan, fontWeight = FontWeight.Bold)
            }
            if (!a11yOk) TextButton(onClick = { showConsent = true }, contentPadding = PaddingValues(0.dp)) {
                Text("Buka pengaturan Aksesibilitas  →", color = NeonCyan, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 8.dp))
            Text("Panduan mengaktifkan izin", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "1. Tekan \"Buka pengaturan Aksesibilitas\", cari RUMPIN (di Layanan terpasang / Aplikasi terunduh), lalu aktifkan sendiri.\n" +
                    "2. Android 13+: jika tombol aktifkan abu-abu, buka Info Aplikasi RUMPIN, ketuk ⋮ lalu \"Izinkan setelan terbatas\", kemudian ulangi langkah 1.\n" +
                    "3. Kembali ke sini sampai semua baris Cek Perangkat bertanda ✔.\n" +
                    "4. Nyalakan Macro, atur titik klik, buka game/aplikasi, lalu tekan START di panel mengambang.",
                color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
            )
        }

        // ── ON/OFF ──
        NeonCard(accent = NeonBlue) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Macro")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (svcOn) "ON: panel kontrol dan titik klik tampil di layar." else "OFF: tidak ada yang tampil di layar.",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
                    )
                }
                Switch(
                    checked = svcOn,
                    onCheckedChange = { on ->
                        if (on) {
                            if (!Settings.canDrawOverlays(ctx)) onOverlay() else startMacroService(ctx)
                        } else {
                            MacroEngine.stop(); stopMacroService(ctx)
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = NeonBlue)
                )
            }
        }

        // ── Kecepatan ──
        NeonCard(accent = NeonBlue) {
            SectionTitle("Kecepatan")
            SliderRow("Level (1 tercepat, 10 terlambat)", s.level.toFloat(), 1f..10f, "Level ${s.level}") { v ->
                MacroStore.update { it.copy(level = v.roundToInt(), custom = false) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Interval kustom (ms)", fontSize = 14.sp)
                    Text("Atur jeda sendiri dalam milidetik", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                }
                Switch(
                    checked = s.custom, onCheckedChange = { c -> MacroStore.update { it.copy(custom = c) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = NeonBlue)
                )
            }
            if (s.custom) {
                SliderRow("Jeda antar klik", s.customGapMs.toFloat(), 10f..3000f, "${s.customGapMs} ms") { v ->
                    MacroStore.update { it.copy(customGapMs = v.roundToInt()) }
                }
            }
            SliderRow("Durasi klik", s.pressMs.toFloat(), 20f..300f, "${s.pressMs} ms") { v ->
                MacroStore.update { it.copy(pressMs = v.roundToInt()) }
            }
            SliderRow("Jumlah pengulangan (0 = tanpa batas)", s.repeat.toFloat(), 0f..500f, if (s.repeat == 0) "∞" else "${s.repeat}x") { v ->
                MacroStore.update { it.copy(repeat = v.roundToInt()) }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Interval total: ${s.intervalMs()} ms  (≈ ${"%.1f".format(1000f / s.intervalMs())} klik/detik). " +
                    "Batas aman: minimal ${MacroSettings.MIN_CYCLE} ms per klik agar layar dan sistem tetap stabil.",
                color = NeonCyan, fontSize = 12.sp
            )
        }

        // ── Titik klik ──
        NeonCard(accent = NeonCyan) {
            SectionTitle("Titik Klik")
            SliderRow("Posisi X", s.fx * 100, 0f..100f, "${(s.fx * 100).roundToInt()}%") { v ->
                MacroStore.update { it.copy(fx = v / 100f) }
            }
            SliderRow("Posisi Y", s.fy * 100, 0f..100f, "${(s.fy * 100).roundToInt()}%") { v ->
                MacroStore.update { it.copy(fy = v / 100f) }
            }
            Spacer(Modifier.height(6.dp))
            NeonButton(
                if (editing) "SELESAI ATUR TITIK" else "ATUR TITIK DI LAYAR (SERET)",
                NeonCyan, enabled = st != MacroState.RUNNING, modifier = Modifier.fillMaxWidth()
            ) {
                if (!Settings.canDrawOverlays(ctx)) { onOverlay() }
                else {
                    if (!svcOn) startMacroService(ctx)
                    MacroService.editing.value = !editing
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Lingkaran biru di layar adalah titik ketukan. Titik disimpan sebagai persen layar sehingga tetap pas saat layar diputar.",
                color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp
            )
        }

        // ── Kontrol ──
        NeonCard(accent = NeonBlue) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Kontrol")
                Text(
                    when (st) {
                        MacroState.IDLE -> "IDLE"; MacroState.STARTING -> "MULAI…"
                        MacroState.RUNNING -> "RUNNING"; MacroState.PAUSED -> "PAUSED"
                    } + "  •  $count klik",
                    color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton("START MACRO", NeonBlue, enabled = st == MacroState.IDLE, modifier = Modifier.weight(1f)) {
                    if (!compat.ready) {
                        Toast.makeText(ctx, compat.firstProblem, Toast.LENGTH_LONG).show()
                    } else {
                        MacroService.editing.value = false
                        if (!svcOn) startMacroService(ctx)
                        MacroEngine.start(ctx, 3000)
                    }
                }
                NeonButton("STOP MACRO", NeonCyan, enabled = st != MacroState.IDLE, modifier = Modifier.weight(1f)) {
                    MacroEngine.stop()
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    if (st == MacroState.PAUSED) "RESUME" else "PAUSE", Color(0xFFFFC107),
                    enabled = st == MacroState.RUNNING || st == MacroState.PAUSED, modifier = Modifier.weight(1f)
                ) {
                    if (st == MacroState.PAUSED) MacroEngine.resume() else MacroEngine.pause()
                }
                NeonButton("BERHENTI DARURAT", NeonPink, modifier = Modifier.weight(1f)) {
                    MacroEngine.stop(); stopMacroService(ctx)
                }
            }
            if (!msg.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(msg ?: "", color = NeonPink, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "START dari sini punya hitung mundur 3 detik: segera buka game/aplikasi tujuan. " +
                    "Macro otomatis dijeda bila aplikasi RUMPIN dibuka, supaya tidak mengetuk tombol RUMPIN sendiri. " +
                    "Jangan letakkan titik klik di bawah panel atau tombol \"R\".",
                color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp
            )
        }

        CreditFooter()
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false }, containerColor = CardBg,
            title = { Text("Izin Aksesibilitas") },
            text = {
                Text(
                    "RUMPIN memakai layanan Accessibility HANYA untuk melakukan ketukan di titik layar yang Anda tentukan.\n\n" +
                        "RUMPIN tidak membaca isi layar, kata sandi, pesan, atau data lain, dan tidak mengaktifkan layanan ini otomatis. " +
                        "Anda sendiri yang menyalakannya di pengaturan, dan bisa mematikannya kapan saja.\n\n" +
                        "Lanjut membuka pengaturan Aksesibilitas?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("Saya setuju, buka", color = NeonBlue) }
            },
            dismissButton = { TextButton(onClick = { showConsent = false }) { Text("Batal") } }
        )
    }
}

@Composable
private fun CompatRow(item: CompatItem) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(
            if (item.ok) "✔" else "✖", color = if (item.ok) NeonBlue else NeonPink,
            fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.width(26.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(item.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(item.detail, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun NeonButton(
    text: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit
) {
    val c = if (enabled) color else Color.Gray.copy(alpha = 0.35f)
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(c)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp) }
}
