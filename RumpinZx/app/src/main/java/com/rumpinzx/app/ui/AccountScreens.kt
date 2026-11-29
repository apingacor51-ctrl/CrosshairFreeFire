package com.rumpinzx.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rumpinzx.app.AppViewModel

@Composable
fun ProfileScreen(vm: AppViewModel, onFavorites: () -> Unit, onSettings: () -> Unit, onPremium: () -> Unit) {
    val u = vm.user
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(16.dp))
        Box(Modifier.size(96.dp).clip(CircleShape).background(Neon), contentAlignment = Alignment.Center) {
            Text(
                (u?.displayName ?: u?.email ?: "?").take(1).uppercase(),
                fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color.Black
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(u?.displayName ?: "Pengguna RumpinZx", style = MaterialTheme.typography.headlineSmall)
        Text(u?.email ?: "", color = TextDim)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("${vm.favorites.size}", "Favorit")
            Stat("${vm.playlists.size}", "Playlist")
            Stat("${vm.history.size}", "Riwayat")
        }
        Spacer(Modifier.height(16.dp))
        MenuItem(Icons.Filled.Favorite, "Lagu Favorit", onFavorites)
        MenuItem(Icons.Filled.Star, "RumpinZx Premium", onPremium)
        MenuItem(Icons.Filled.Settings, "Pengaturan", onSettings)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) { Text("Keluar") }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Neon)
        Text(label, color = TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun MenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null, tint = Neon) },
        trailingContent = { Icon(Icons.Filled.ChevronRight, null, tint = TextDim) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Pengaturan", onBack)

        SectionTitle("Sleep timer")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Mati", 15 to "15 mnt", 30 to "30 mnt", 60 to "60 mnt").forEach { (min, label) ->
                OutlinedButton(onClick = { vm.setSleepTimer(min) }) { Text(label) }
            }
        }
        if (vm.sleepEndsAt > 0) {
            val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(vm.sleepEndsAt))
            Text("Musik berhenti pukul $fmt", color = Neon, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }

        SectionTitle("Akun")
        ListItem(
            headlineContent = { Text("Kirim email reset password") },
            supportingContent = { Text(vm.user?.email ?: "", color = TextDim) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { vm.resetPassword(vm.user?.email ?: "") }
        )
        ListItem(
            headlineContent = { Text("Hapus riwayat putar") },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { confirmClear = true }
        )

        SectionTitle("Tentang")
        Text(
            "RumpinZx v1.0.0\nKatalog musik disediakan Jamendo (lisensi Creative Commons). " +
                "Lirik dari LRCLIB. Hak cipta tetap pada masing-masing artis.",
            color = TextDim, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, containerColor = Surface2,
        title = { Text("Hapus riwayat?") }, text = { Text("Semua riwayat putar akan dihapus.") },
        confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("Hapus", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Batal") } }
    )
}

@Composable
fun PremiumScreen(vm: AppViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Premium", onBack)
        Column(Modifier.padding(20.dp)) {
            Text("RumpinZx Premium", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Neon)
            Spacer(Modifier.height(8.dp))
            Text("Segera hadir. Daftar tunggu untuk jadi yang pertama tahu.", color = TextDim)
            Spacer(Modifier.height(20.dp))
            listOf(
                "Kualitas audio lebih tinggi",
                "Unduh lagu untuk offline",
                "Tanpa batas lompat lagu",
                "Dukung artis independen langsung"
            ).forEach {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = Neon)
                    Spacer(Modifier.width(12.dp))
                    Text(it)
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { vm.joinPremiumWaitlist() }, enabled = !vm.onWaitlist,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.Black)
            ) { Text(if (vm.onWaitlist) "Kamu sudah di daftar tunggu" else "Masuk daftar tunggu", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            Text(
                "Pembayaran belum diaktifkan di versi ini (butuh integrasi Google Play Billing).",
                color = TextDim, fontSize = 12.sp
            )
        }
    }
}
