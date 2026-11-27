@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.crosshair.freefire

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

data class AppEntry(val pkg: String, val label: String)

@Suppress("DEPRECATION")
fun isInstalled(ctx: Context, pkg: String): Boolean =
    try { ctx.packageManager.getPackageInfo(pkg, 0); true } catch (e: Exception) { false }

@Suppress("DEPRECATION")
fun appLabel(ctx: Context, pkg: String): String =
    try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

@Suppress("DEPRECATION")
fun loadLaunchables(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.pkg != ctx.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun AppIcon(pkg: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) {
        try { ctx.packageManager.getApplicationIcon(pkg).toBitmap(128, 128).asImageBitmap() }
        catch (e: Exception) { null }
    }
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = modifier.size(size))
    } else {
        Box(modifier.size(size).background(Card2))
    }
}

@Composable
fun ProfileChip() {
    val ctx = LocalContext.current
    val key by SettingsStore.profile.collectAsState()
    val label = if (key == SettingsStore.DEFAULT_PROFILE) "Umum (semua game)" else appLabel(ctx, key)
    Text(
        "Profil: $label", color = NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(NeonCyan.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun GameScreen(running: Boolean, onPlay: (String) -> Unit) {
    val ctx = LocalContext.current
    val games by GameStore.games.collectAsState()
    val active by SettingsStore.profile.collectAsState()
    val s by SettingsStore.state.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<String?>(null) }
    val installed = games.filter { isInstalled(ctx, it) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("PILIH GAME", fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text(
                    "Setiap game punya profil crosshair sendiri. Ketuk kartu untuk memilih profil, " +
                        "tekan MAIN untuk membuka game dengan crosshair otomatis aktif. Tahan kartu untuk menghapus.",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
                )
                NeonCard(accent = NeonCyan) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        ProfileChip()
                        StatusChip(running, "Overlay ON", "Overlay OFF")
                    }
                    Spacer(Modifier.height(10.dp))
                    GameBackdrop(Modifier.fillMaxWidth().height(100.dp)) { CrosshairPreview(s, Modifier.fillMaxSize()) }
                    if (active != SettingsStore.DEFAULT_PROFILE) {
                        TextButton(onClick = { SettingsStore.switchProfile(SettingsStore.DEFAULT_PROFILE) }, contentPadding = PaddingValues(0.dp)) {
                            Text("Pakai profil umum  →", color = NeonCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        items(installed, key = { it }) { pkg ->
            GameCard(
                pkg, selected = pkg == active,
                onSelect = { SettingsStore.switchProfile(pkg) },
                onPlay = { onPlay(pkg) },
                onLong = { removeTarget = pkg }
            )
        }
        item {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.fillMaxWidth().height(190.dp).clip(shape).background(CardBg)
                    .border(1.dp, NeonBlue.copy(alpha = 0.4f), shape)
                    .clickable { showAdd = true },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text("+", color = NeonBlue, fontSize = 44.sp, fontWeight = FontWeight.Black)
                Text("Tambah Game", color = NeonBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { CreditFooter() }
    }

    if (showAdd) AddGameDialog(onDismiss = { showAdd = false }, existing = games)

    removeTarget?.let { pkg ->
        AlertDialog(
            onDismissRequest = { removeTarget = null }, containerColor = CardBg,
            title = { Text("Hapus dari daftar?") },
            text = { Text("${appLabel(ctx, pkg)} akan dihapus dari daftar game (aplikasinya tidak dihapus).") },
            confirmButton = {
                TextButton(onClick = {
                    GameStore.remove(pkg)
                    if (SettingsStore.profile.value == pkg) SettingsStore.switchProfile(SettingsStore.DEFAULT_PROFILE)
                    removeTarget = null
                }) { Text("Hapus", color = NeonPink) }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun GameCard(pkg: String, selected: Boolean, onSelect: () -> Unit, onPlay: () -> Unit, onLong: () -> Unit) {
    val ctx = LocalContext.current
    val label = remember(pkg) { appLabel(ctx, pkg) }
    val border by animateColorAsState(if (selected) NeonBlue else Color.White.copy(alpha = 0.08f), label = "game")
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CardBg)
            .border(if (selected) 2.dp else 1.dp, border, shape)
            .combinedClickable(onClick = onSelect, onLongClick = onLong)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(pkg, 64.dp, Modifier.clip(RoundedCornerShape(16.dp)))
        Spacer(Modifier.height(8.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(
            if (selected) "Profil aktif" else "Ketuk untuk pilih", fontSize = 11.sp,
            color = if (selected) NeonBlue else Color.White.copy(alpha = 0.5f)
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(NeonBlue).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center
        ) { Text("MAIN + CROSSHAIR", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp) }
    }
}

@Composable
private fun AddGameDialog(onDismiss: () -> Unit, existing: List<String>) {
    val ctx = LocalContext.current
    val apps = remember { loadLaunchables(ctx) }
    var q by remember { mutableStateOf("") }
    val filtered = apps.filter { it.label.contains(q, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardBg,
        title = { Text("Tambah Game") },
        text = {
            Column {
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    placeholder = { Text("Cari aplikasi…") }, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(filtered, key = { it.pkg }) { a ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    GameStore.add(a.pkg)
                                    Toast.makeText(ctx, "${a.label} ditambahkan", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(a.pkg, 40.dp, Modifier.clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (a.pkg in existing) Text("Sudah di daftar", fontSize = 11.sp, color = NeonBlue)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
