package com.crosshair.freefire

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val NeonRed = Color(0xFFFF2D55)
val NeonPurple = Color(0xFF8A4DFF)
private val AmberC = Color(0xFFFFC107)

// ───────────────────────── util ─────────────────────────

private fun toast(ctx: android.content.Context, msg: String) =
    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

@Composable
private fun gfxBitmap(@DrawableRes id: Int, light: Boolean): ImageBitmap {
    val ctx = LocalContext.current
    return remember(id, light) {
        val o = BitmapFactory.Options().apply { inSampleSize = if (light) 2 else 1 }
        (BitmapFactory.decodeResource(ctx.resources, id, o)
            ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)).asImageBitmap()
    }
}

private fun levelColor(l: Level?) = when (l) {
    Level.OK -> NeonBlue
    Level.WARN -> AmberC
    Level.NO -> NeonRed
    null -> Color.Gray
}

private class GfxActions(
    val device: DeviceInfo?,
    val mcInstalled: Boolean,
    val light: Boolean,
    val importing: Boolean,
    val onSelect: (GfxPreset) -> Unit,
    val onApply: (GfxPreset) -> Unit,
    val onReset: (GfxPreset) -> Unit,
    val onRestore: () -> Unit,
    val onImport: () -> Unit
)

// ───────────────────────── komponen dasar ─────────────────────────

@Composable
private fun GfxGlow(light: Boolean) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Bg)
            if (!light) {
                drawRect(Brush.radialGradient(
                    listOf(NeonBlue.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.95f, size.height * 0.05f), radius = size.width * 0.8f))
                drawRect(Brush.radialGradient(
                    listOf(NeonPurple.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(size.width * 0.05f, size.height * 0.45f), radius = size.width * 0.8f))
                drawRect(Brush.radialGradient(
                    listOf(NeonRed.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.95f), radius = size.width * 0.8f))
            }
        }
    )
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color = NeonBlue,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xB30C1530))
            .border(
                1.dp,
                Brush.linearGradient(listOf(NeonRed.copy(alpha = 0.5f), NeonPurple.copy(alpha = 0.5f), accent.copy(alpha = 0.6f))),
                shape
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun Chip(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun GfxButton(
    text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit
) {
    val c = if (enabled) color else Color.Gray.copy(alpha = 0.5f)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.height(42.dp).clip(shape)
            .then(if (filled) Modifier.background(c) else Modifier.background(c.copy(alpha = 0.10f)).border(1.dp, c.copy(alpha = 0.7f), shape))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (filled) Color.Black else c, fontWeight = FontWeight.Black,
            fontSize = 11.sp, letterSpacing = 0.5.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Body(text: String, alpha: Float = 0.7f, color: Color = Color.White) {
    Text(text, color = color.copy(alpha = alpha), fontSize = 12.sp, lineHeight = 17.sp)
}

// ───────────────────────── slider sebelum / sesudah ─────────────────────────

@Composable
private fun BeforeAfter(before: ImageBitmap, after: ImageBitmap, modifier: Modifier = Modifier) {
    var frac by rememberSaveable { mutableFloatStateOf(0.5f) }
    Box(
        modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTapGestures { o -> frac = (o.x / size.width).coerceIn(0f, 1f) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> frac = (o.x / size.width).coerceIn(0f, 1f) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        frac = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val dst = IntSize(size.width.roundToInt(), size.height.roundToInt())
            drawImage(
                after, srcSize = IntSize(after.width, after.height), dstSize = dst,
                filterQuality = FilterQuality.Medium
            )
            val x = size.width * frac
            clipRect(left = 0f, top = 0f, right = x, bottom = size.height) {
                drawImage(
                    before, srcSize = IntSize(before.width, before.height), dstSize = dst,
                    filterQuality = FilterQuality.Medium
                )
            }
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            val cy = size.height / 2
            val r = 17.dp.toPx()
            drawCircle(Color(0xFF0C1530), r, Offset(x, cy))
            drawCircle(
                Brush.linearGradient(listOf(NeonRed, NeonPurple, NeonBlue), Offset(x - r, cy - r), Offset(x + r, cy + r)),
                r, Offset(x, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )
            val a = 5.dp.toPx()
            val sw = 2.dp.toPx()
            drawLine(Color.White, Offset(x - 4 * a / 5, cy), Offset(x - 2 * a, cy - a), sw, StrokeCap.Round)
            drawLine(Color.White, Offset(x - 4 * a / 5, cy), Offset(x - 2 * a, cy + a), sw, StrokeCap.Round)
            drawLine(Color.White, Offset(x + 4 * a / 5, cy), Offset(x + 2 * a, cy - a), sw, StrokeCap.Round)
            drawLine(Color.White, Offset(x + 4 * a / 5, cy), Offset(x + 2 * a, cy + a), sw, StrokeCap.Round)
        }
        Text(
            "SEBELUM", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50))
                .background(Color(0xB3050A18)).padding(horizontal = 10.dp, vertical = 4.dp)
        )
        Text(
            "SESUDAH", color = NeonBlue, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50))
                .background(Color(0xB3050A18)).padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StripRow(label: String, @DrawableRes res: Int, pixel: Boolean, light: Boolean, color: Color) {
    val bmp = gfxBitmap(res, false)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Image(
            bitmap = bmp, contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f).clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.FillBounds,
            filterQuality = if (pixel) FilterQuality.None else FilterQuality.Medium
        )
    }
}

// ───────────────────────── kartu preset ─────────────────────────

@Composable
private fun CompatBanner(p: GfxPreset, c: Compat, a: GfxActions) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(NeonRed.copy(alpha = 0.12f))
            .border(1.dp, NeonRed.copy(alpha = 0.5f), shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            if (p.method == ApplyMethod.PACK) "Tekstur belum tersedia di HP kamu." else "Pengaturan ini belum tersedia di HP kamu.",
            color = NeonRed, fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
        c.reasons.forEach { Body("• $it") }
        val alt = c.alt
        if (alt != null) {
            Body("Alternatif yang kompatibel: ${alt.title}", 0.9f, NeonCyan)
            GfxButton("LIHAT ${alt.title.uppercase()}", NeonCyan, Modifier.fillMaxWidth()) { a.onSelect(alt) }
        }
    }
}

@Composable
private fun PresetCard(p: GfxPreset, a: GfxActions, modifier: Modifier = Modifier) {
    val selected = GfxStore.selected == p
    val c = a.device?.let { p.compat(it) }
    val thumb = gfxBitmap(p.thumb, false)
    GlassCard(modifier, accent = if (selected) NeonBlue else Color.White) {
        Row(verticalAlignment = Alignment.Top) {
            Image(
                bitmap = thumb, contentDescription = p.title,
                modifier = Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
                    .then(if (selected) Modifier.border(2.dp, NeonBlue, RoundedCornerShape(10.dp)) else Modifier)
                    .clickable { a.onSelect(p) },
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Body(p.desc)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (p.method == ApplyMethod.PACK) "BUTUH PACK ${p.packRes}" else "PANDUAN PENGATURAN", NeonPurple)
            Chip(
                when (c?.level) {
                    Level.OK -> "KOMPATIBEL"
                    Level.WARN -> "PAS-PASAN"
                    Level.NO -> "TIDAK DIDUKUNG"
                    null -> "MEMERIKSA…"
                },
                levelColor(c?.level)
            )
        }
        if (c != null && c.level == Level.NO) CompatBanner(p, c, a)
        if (c != null && c.level == Level.WARN) c.reasons.forEach { Body("⚠ $it", 0.85f, AmberC) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GfxButton("APPLY", NeonBlue, Modifier.weight(1f), filled = true) { a.onApply(p) }
            GfxButton("RESET", NeonRed, Modifier.weight(1f)) { a.onReset(p) }
        }
    }
}

@Composable
private fun CardGrid(items: List<GfxPreset>, wide: Boolean, a: GfxActions) {
    if (wide) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                row.forEach { PresetCard(it, a, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        items.forEach { PresetCard(it, a) }
    }
}

// ───────────────────────── status, pack, kompatibilitas ─────────────────────────

@Composable
private fun StatusCard(a: GfxActions) {
    val stage = GfxStore.stage
    val sp = GfxStore.stagePreset
    val label: String
    val color: Color
    val text: String
    when (stage) {
        GfxStage.NONE -> {
            label = "PREVIEW VISUAL"; color = NeonBlue
            text = "Yang kamu lihat di RUMPIN hanya simulasi tampilan. Belum ada perubahan apa pun di game."
        }
        GfxStage.SENT -> {
            label = "MENUNGGU AKTIVASI"; color = AmberC
            text = "Pack untuk ${sp?.title ?: "preset"} sudah dikirim ke Minecraft. Ikuti dialog impor di game, lalu buka " +
                "Pengaturan > Sumber Daya Global > Pack Saya dan aktifkan. RUMPIN tidak bisa melihat apakah impor berhasil."
        }
        GfxStage.GUIDE -> {
            label = "PANDUAN DITAMPILKAN"; color = AmberC
            text = "Panduan untuk ${sp?.title ?: "preset"} sudah ditampilkan. RUMPIN tidak mengubah pengaturan game; " +
                "atur sendiri di Pengaturan > Video lalu konfirmasi di sini."
        }
        GfxStage.CONFIRMED -> {
            label = "DITANDAI AKTIF OLEH KAMU"; color = NeonPurple
            text = "Kamu menandai ${sp?.title ?: "preset"} sudah aktif di game. Ini catatan darimu; RUMPIN tidak dapat memverifikasi isi game."
        }
    }
    GlassCard(accent = color) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Status Penerapan", color)
            Chip(label, color)
        }
        Body(text, 0.85f)
        if (stage == GfxStage.SENT || stage == GfxStage.GUIDE) {
            GfxButton("SUDAH KUAKTIFKAN DI GAME", NeonPurple, Modifier.fillMaxWidth()) {
                GfxStore.updateStage(GfxStage.CONFIRMED, sp)
            }
        }
        GfxButton("RESTORE DEFAULT", NeonRed, Modifier.fillMaxWidth()) { a.onRestore() }
    }
}

@Composable
private fun PackCard(a: GfxActions) {
    val ctx = LocalContext.current
    val pack = GfxStore.pack
    GlassCard(accent = NeonPurple) {
        SectionTitle("Resource Pack Milikmu", NeonPurple)
        Body(
            "Impor texture pack Minecraft Bedrock (.mcpack / .zip) yang kamu punya. RUMPIN hanya memeriksa isinya, " +
                "lalu membukanya lewat jalur impor resmi Minecraft. RUMPIN tidak menulis ke folder game dan tidak " +
                "menyertakan atau mengunduh tekstur apa pun."
        )
        if (a.importing) Body("Memeriksa pack…", 0.9f, NeonCyan)
        if (pack != null) {
            Text(pack.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Body(
                "Versi ${pack.version.ifBlank { "-" }}  •  ${pack.textures} tekstur  •  " +
                    (if (pack.maxRes > 0) "resolusi hingga ${pack.maxRes}x" else "resolusi tidak terdeteksi") +
                    "  •  ${pack.sizeBytes / (1024 * 1024)} MB"
            )
            pack.notes.forEach { Body("ℹ $it", 0.75f, NeonCyan) }
            val d = a.device
            val pc = if (d != null) packCompat(pack, d) else null
            if (pc != null && pc.level == Level.NO) {
                CompatBanner(GfxPreset.HD, pc, a)
            } else if (pc != null && pc.level == Level.WARN) {
                pc.reasons.forEach { Body("⚠ $it", 0.85f, AmberC) }
            } else if (pc != null) {
                Body("✔ Ukuran dan resolusi pack sesuai kemampuan HP kamu.", 0.85f, NeonBlue)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GfxButton(if (pack == null) "IMPOR PACK" else "GANTI PACK", NeonPurple, Modifier.weight(1f), enabled = !a.importing) { a.onImport() }
            if (pack != null) {
                GfxButton("HAPUS", NeonRed, Modifier.weight(1f)) {
                    PackTools.delete(ctx); GfxStore.updatePack(null)
                }
            }
        }
        if (pack != null) {
            val d = a.device
            val blocked = d != null && packCompat(pack, d).level == Level.NO
            GfxButton(
                "KIRIM KE MINECRAFT", NeonBlue, Modifier.fillMaxWidth(), filled = true,
                enabled = a.mcInstalled && !blocked && d != null
            ) {
                val err = PackTools.sendToMinecraft(ctx)
                if (err != null) toast(ctx, err) else {
                    GfxStore.updateStage(GfxStage.SENT, GfxStore.selected)
                    toast(ctx, "Pack dikirim ke Minecraft. Ikuti dialog impor di game.")
                }
            }
        }
        if (!a.mcInstalled) Body("Minecraft (Bedrock) belum terpasang di HP ini.", 0.9f, NeonRed)
        Body("Hanya Minecraft Bedrock (Android). Edition Java atau launcher pihak ketiga tidak didukung.", 0.5f)
    }
}

@Composable
private fun CompatRow(label: String, value: String, level: Level) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, modifier = Modifier.weight(0.42f))
        Text(
            value, color = levelColor(level), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End, modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun CompatCard(a: GfxActions) {
    val d = a.device
    GlassCard(accent = NeonBlue) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Kompatibilitas Perangkat")
            if (d != null) Chip("KELAS ${d.tier.label}", when (d.tier) { Tier.LOW -> AmberC; Tier.MID -> NeonBlue; Tier.HIGH -> NeonPurple })
        }
        if (d == null) {
            Body("Memeriksa perangkat…", 0.9f, NeonCyan)
            return@GlassCard
        }
        CompatRow("Perangkat", d.model, Level.OK)
        CompatRow("RAM", fmtRam(d.ramMb) + if (d.lowRam) " (low-RAM)" else "", if (d.ramMb < 3500 || d.lowRam) Level.WARN else Level.OK)
        CompatRow("Android", "${d.androidRelease} (API ${d.sdk})", if (d.sdk < 28) Level.WARN else Level.OK)
        CompatRow("GPU", d.gpu, if (d.glProbed) Level.OK else Level.WARN)
        CompatRow("OpenGL ES", d.glesText, if (d.glesMajor >= 3) Level.OK else Level.NO)
        CompatRow("Vulkan", if (d.vulkan) "Didukung" else "Tidak terdeteksi", if (d.vulkan) Level.OK else Level.WARN)
        val fmts = buildList {
            if (d.etc2) add("ETC2")
            if (d.astc) add("ASTC")
            if (d.s3tc) add("S3TC")
        }
        CompatRow("Format tekstur", if (fmts.isEmpty()) "Tidak terdeteksi" else fmts.joinToString(" • "), if (fmts.isEmpty()) Level.WARN else Level.OK)
        if (d.maxTex > 0) CompatRow("Ukuran tekstur maks.", "${d.maxTex} px", Level.OK)
        CompatRow("CPU / Layar", "${d.cores} core • ${d.refreshHz} Hz", Level.OK)
        CompatRow("Minecraft", if (a.mcInstalled) "Terpasang" else "Belum terpasang", if (a.mcInstalled) Level.OK else Level.WARN)
        val ok = GfxPreset.entries.count { it.compat(d).level != Level.NO }
        CompatRow("Preset didukung", "$ok dari ${GfxPreset.entries.size}", if (ok == GfxPreset.entries.size) Level.OK else Level.WARN)
        Body("Pemeriksaan GPU memakai konteks OpenGL ES sesaat (1x1 piksel) yang langsung ditutup. Hasil bersifat perkiraan.", 0.5f)
    }
}

// ───────────────────────── isi tab ─────────────────────────

@Composable
private fun TextureTab(wide: Boolean, a: GfxActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Preset Tekstur & Grafis", NeonPurple)
        CardGrid(GfxPreset.entries.filter { !it.lightMode }, wide, a)
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { PackCard(a); StatusCard(a) }
                Column(Modifier.weight(1f)) { CompatCard(a) }
            }
        } else {
            PackCard(a); StatusCard(a); CompatCard(a)
        }
    }
}

@Composable
private fun LightTab(wide: Boolean, a: GfxActions) {
    val d = a.device
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(accent = NeonPurple) {
            SectionTitle("Rekomendasi Untuk HP Kamu", NeonPurple)
            if (d == null) {
                Body("Memeriksa perangkat…", 0.9f, NeonCyan)
            } else {
                val rec = recommend(d)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        bitmap = gfxBitmap(rec.thumb, false), contentDescription = rec.title,
                        modifier = Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rec.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Chip("KELAS ${d.tier.label}", NeonPurple)
                    }
                }
                Body(
                    "Berdasarkan RAM ${fmtRam(d.ramMb)}, Android ${d.androidRelease}, dan OpenGL ES ${d.glesText}, " +
                        "preset ini paling seimbang antara tampilan dan kelancaran."
                )
                GfxButton("LIHAT PREVIEW REKOMENDASI", NeonPurple, Modifier.fillMaxWidth()) { a.onSelect(rec) }
            }
        }
        GlassCard(accent = NeonBlue) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("Mode Hemat RUMPIN")
                    Body(
                        "Mematikan animasi perpindahan halaman dan efek glow, memakai gambar preview beresolusi setengah " +
                            "(hemat RAM), dan menonaktifkan blur pada panel melayang. Hanya memengaruhi RUMPIN, bukan game."
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = GfxStore.lightUi, onCheckedChange = { GfxStore.updateLightUi(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = NeonBlue)
                )
            }
        }
        SectionTitle("Mode Grafis Ringan", NeonPurple)
        CardGrid(GfxPreset.entries.filter { it.lightMode }, wide, a)
        GlassCard(accent = NeonCyan) {
            SectionTitle("Pengaturan Performa Disarankan", NeonCyan)
            Body(
                "Panduan untuk kelas perangkat ${d?.tier?.label ?: "-"}. Ubah sendiri di Pengaturan > Video " +
                    "(nama opsi bisa sedikit berbeda antarversi). RUMPIN tidak mengubah pengaturan game."
            )
            if (d != null) tierSettings(d.tier).forEach { (k, v) -> CompatRow(k, v, Level.OK) }
        }
        CompatCard(a)
    }
}

// ───────────────────────── halaman utama ─────────────────────────

@Composable
fun GraphicsScreen(tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val light = GfxStore.lightUi
    val device by produceState<DeviceInfo?>(initialValue = null) { value = DeviceProbe.get(ctx) }
    var mcInstalled by remember { mutableStateOf(isInstalled(ctx, MC_PKG)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { mcInstalled = isInstalled(ctx, MC_PKG) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var guide by remember { mutableStateOf<GfxPreset?>(null) }
    var needPack by remember { mutableStateOf<GfxPreset?>(null) }
    var restoreDlg by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var rejected by remember { mutableStateOf<ImportReject?>(null) }

    LaunchedEffect(device) {
        val d = device
        if (d != null && !GfxStore.lightUiChosen && d.tier == Tier.LOW) GfxStore.updateLightUi(true)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                val r = PackTools.import(ctx, uri)
                importing = false
                if (r.accepted && r.info != null) {
                    GfxStore.updatePack(r.info)
                    toast(ctx, "Pack \"${r.info.name}\" diimpor. Ini baru tersimpan di RUMPIN, belum diterapkan ke game.")
                } else {
                    rejected = ImportReject(r.info?.errors ?: listOfNotNull(r.error))
                }
            }
        }
    }

    fun doApply(p: GfxPreset) {
        GfxStore.select(p)
        val d = device
        if (d == null) { toast(ctx, "Sedang memeriksa perangkat, coba lagi sebentar."); return }
        val c = p.compat(d)
        if (c.level == Level.NO) {
            toast(ctx, "Tekstur belum tersedia di HP kamu. " + (c.alt?.let { "Alternatif: ${it.title}." } ?: ""))
            return
        }
        if (p.method == ApplyMethod.GUIDE) {
            GfxStore.updateStage(GfxStage.GUIDE, p)
            guide = p
            return
        }
        val pk = GfxStore.pack
        if (pk == null) { needPack = p; return }
        if (packCompat(pk, d).level == Level.NO) {
            toast(ctx, "Tekstur belum tersedia di HP kamu. Pack ini terlalu berat untuk perangkat ini.")
            return
        }
        if (!mcInstalled) { toast(ctx, "Minecraft (Bedrock) belum terpasang."); return }
        val err = PackTools.sendToMinecraft(ctx)
        if (err != null) toast(ctx, err) else {
            GfxStore.updateStage(GfxStage.SENT, p)
            toast(ctx, "Pack dikirim ke Minecraft. Ikuti dialog impor di game, lalu aktifkan packnya.")
        }
    }

    fun doReset(p: GfxPreset) {
        if (GfxStore.selected == p || GfxStore.stagePreset == p) {
            val had = GfxStore.stage != GfxStage.NONE
            GfxStore.resetToDefault()
            if (had) restoreDlg = true else toast(ctx, "Pilihan dikembalikan ke Default Graphics.")
        } else {
            toast(ctx, "Preset ini sedang tidak dipilih.")
        }
    }

    val actions = GfxActions(
        device = device, mcInstalled = mcInstalled, light = light, importing = importing,
        onSelect = { GfxStore.select(it) },
        onApply = { doApply(it) },
        onReset = { doReset(it) },
        onRestore = { GfxStore.resetToDefault(); restoreDlg = true },
        onImport = { picker.launch(arrayOf("*/*")) }
    )

    // ── dialog ──
    guide?.let { p ->
        AlertDialog(
            onDismissRequest = { guide = null },
            containerColor = CardBg,
            title = { Text("Panduan: ${p.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Body(
                        "RUMPIN tidak mengubah pengaturan atau file game. Atur sendiri di Minecraft " +
                            "(Pengaturan > Video / Sumber Daya Global):", 0.8f
                    )
                    p.guide.forEach { (k, v) ->
                        Text("• $k → $v", color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    TextButton(onClick = {
                        if (!PackTools.openMinecraft(ctx)) toast(ctx, "Minecraft tidak bisa dibuka.")
                    }) { Text("Buka Minecraft", color = NeonBlue) }
                }
            },
            confirmButton = {
                TextButton(onClick = { GfxStore.updateStage(GfxStage.CONFIRMED, p); guide = null }) {
                    Text("Sudah saya atur", color = NeonPurple)
                }
            },
            dismissButton = { TextButton(onClick = { guide = null }) { Text("Tutup") } }
        )
    }
    needPack?.let { p ->
        AlertDialog(
            onDismissRequest = { needPack = null },
            containerColor = CardBg,
            title = { Text("Butuh resource pack") },
            text = {
                Text(
                    "${p.title} diterapkan lewat resource pack ${p.packRes} milikmu. RUMPIN tidak menyertakan atau " +
                        "mengunduh tekstur game. Impor file .mcpack/.zip pilihanmu, lalu tekan Apply lagi."
                )
            },
            confirmButton = {
                TextButton(onClick = { needPack = null; picker.launch(arrayOf("*/*")) }) { Text("Impor pack", color = NeonBlue) }
            },
            dismissButton = { TextButton(onClick = { needPack = null }) { Text("Batal") } }
        )
    }
    rejected?.let { r ->
        AlertDialog(
            onDismissRequest = { rejected = null },
            containerColor = CardBg,
            title = { Text("Pack ditolak") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.errors.forEach { Text("• $it", fontSize = 13.sp) }
                }
            },
            confirmButton = { TextButton(onClick = { rejected = null }) { Text("OK", color = NeonBlue) } }
        )
    }
    if (restoreDlg) {
        AlertDialog(
            onDismissRequest = { restoreDlg = false },
            containerColor = CardBg,
            title = { Text("Restore Default") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Di RUMPIN, pilihan dan status sudah dikembalikan ke Default Graphics.", fontSize = 13.sp)
                    Text(
                        "Di Minecraft (manual, RUMPIN tidak mengubah data game):\n" +
                            "1. Pengaturan > Sumber Daya Global > Pack Aktif, lalu nonaktifkan pack yang kamu pasang.\n" +
                            "2. Pengaturan > Video: kembalikan opsi yang tadi kamu ubah.",
                        fontSize = 13.sp, lineHeight = 18.sp
                    )
                    TextButton(onClick = {
                        if (!PackTools.openMinecraft(ctx)) toast(ctx, "Minecraft tidak bisa dibuka.")
                    }) { Text("Buka Minecraft", color = NeonBlue) }
                }
            },
            confirmButton = { TextButton(onClick = { restoreDlg = false }) { Text("Tutup", color = NeonBlue) } }
        )
    }

    // ── halaman ──
    val sel = GfxStore.selected
    val before = gfxBitmap(GfxPreset.DEFAULT.big, light)
    val after = gfxBitmap(sel.big, light)

    Box(Modifier.fillMaxSize()) {
        GfxGlow(light)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 640.dp
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 780.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(
                            "GRAPHICS ENGINE",
                            style = androidx.compose.ui.text.TextStyle(
                                brush = Brush.horizontalGradient(listOf(NeonRed, NeonPurple, NeonBlue)),
                                fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp
                            )
                        )
                        Text(
                            "RUMPIN 01  •  Minecraft Graphics & Texture", color = NeonCyan.copy(alpha = 0.8f),
                            fontSize = 12.sp, letterSpacing = 1.sp
                        )
                    }

                    GlassCard(accent = NeonBlue) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Perbandingan Grafis")
                            Chip(sel.title.uppercase(), NeonPurple)
                        }
                        if (wide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                BeforeAfter(before, after, Modifier.weight(1.5f))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StripRow("TEKSTUR SEBELUM • 16x", GfxPreset.DEFAULT.strip, true, light, Color.White)
                                    StripRow("TEKSTUR SESUDAH • ${sel.packRes}", sel.strip, sel.pixelStrip, light, NeonBlue)
                                }
                            }
                        } else {
                            BeforeAfter(before, after, Modifier.fillMaxWidth())
                            StripRow("TEKSTUR SEBELUM • 16x", GfxPreset.DEFAULT.strip, true, light, Color.White)
                            StripRow("TEKSTUR SESUDAH • ${sel.packRes}", sel.strip, sel.pixelStrip, light, NeonBlue)
                        }
                        if (sel == GfxPreset.DEFAULT) Body("Pilih preset lain di bawah untuk melihat perbedaannya.", 0.8f, NeonCyan)
                        Body(
                            "PREVIEW VISUAL: simulasi adegan voxel buatan RUMPIN untuk menggambarkan tingkat kualitas, " +
                                "bukan tangkapan layar game dan bukan hasil yang sudah diterapkan. Geser garis untuk membandingkan.",
                            0.55f
                        )
                    }

                    // tab
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x99050A18)).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("TEKSTUR", "MODE RINGAN").forEachIndexed { i, t ->
                            val on = tab == i
                            Box(
                                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (on) Brush.horizontalGradient(listOf(NeonRed.copy(alpha = 0.35f), NeonPurple.copy(alpha = 0.35f), NeonBlue.copy(alpha = 0.35f))) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                                    .clickable { tab = i },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    t, color = if (on) Color.White else Color.White.copy(alpha = 0.55f),
                                    fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 2.sp
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            if (light) EnterTransition.None togetherWith ExitTransition.None
                            else {
                                val dir = if (targetState > initialState) 1 else -1
                                (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { dir * it / 10 }) togetherWith
                                    (fadeOut(tween(120)) + slideOutHorizontally(tween(220)) { -dir * it / 10 })
                            }
                        },
                        label = "gfxTabs"
                    ) { t ->
                        if (t == 0) TextureTab(wide, actions) else LightTab(wide, actions)
                    }
                    CreditFooter()
                }
            }
        }
    }
}

private class ImportReject(val errors: List<String>)
