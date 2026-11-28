package com.crosshair.freefire

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

data class PermState(val overlay: Boolean, val notif: Boolean, val battery: Boolean)

fun readPerms(c: Context): PermState {
    val overlay = Settings.canDrawOverlays(c)
    val notif = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val pm = c.getSystemService(Context.POWER_SERVICE) as PowerManager
    return PermState(overlay, notif, pm.isIgnoringBatteryOptimizations(c.packageName))
}

fun openOverlaySettings(c: Context) {
    c.startActivity(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

fun openBatterySettings(c: Context) {
    try {
        c.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        c.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsStore.init(applicationContext)
        GameStore.init(applicationContext)
        MacroStore.init(applicationContext)
        GfxStore.init(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT)
        )
        setContent { CrosshairTheme { AppRoot() } }
    }

    override fun onStart() {
        super.onStart()
        MacroEngine.appForeground = true
    }

    override fun onStop() {
        MacroEngine.appForeground = false
        super.onStop()
    }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    var perms by remember { mutableStateOf(readPerms(ctx)) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perms = readPerms(ctx); tick++ }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        perms = readPerms(ctx)
    }
    val running by OverlayState.running.collectAsState()
    val drag by OverlayState.dragMode.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var showDialog by remember { mutableStateOf(false) }

    val serviceIntent = Intent(ctx, CrosshairService::class.java)

    val onToggle: () -> Unit = {
        if (running) {
            ctx.stopService(serviceIntent)
        } else if (!perms.overlay) {
            showDialog = true
        } else {
            if (Build.VERSION.SDK_INT >= 33 && !perms.notif) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            ContextCompat.startForegroundService(ctx, serviceIntent)
        }
    }
    val onPlay: (String) -> Unit = { pkg ->
        SettingsStore.switchProfile(pkg)
        if (!perms.overlay) {
            showDialog = true
        } else {
            if (!running) {
                if (Build.VERSION.SDK_INT >= 33 && !perms.notif) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                ContextCompat.startForegroundService(ctx, serviceIntent)
            }
            val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) ctx.startActivity(launch)
            else Toast.makeText(ctx, "Game tidak bisa dibuka", Toast.LENGTH_SHORT).show()
        }
    }
    val onDrag: () -> Unit = { OverlayState.dragMode.value = !OverlayState.dragMode.value }
    val onNotif: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else Toast.makeText(ctx, "Izin notifikasi sudah aktif", Toast.LENGTH_SHORT).show()
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = CardBg,
            title = { Text("Izin diperlukan") },
            text = {
                Text(
                    "Agar crosshair bisa tampil di atas game, aktifkan \"Tampil di atas aplikasi lain\" " +
                        "untuk aplikasi ini, lalu kembali dan tekan START lagi."
                )
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false; openOverlaySettings(ctx) }) {
                    Text("Buka Pengaturan", color = NeonBlue)
                }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Batal") } }
        )
    }

    val tabs = listOf("Game" to "▶", "Beranda" to "◎", "Crosshair" to "✛", "Atur" to "⚙", "Macro" to "⚡", "Grafis" to "▣")
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(icon) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NeonBlue, selectedTextColor = NeonBlue,
                            indicatorColor = Card2,
                            unselectedIconColor = Color.White.copy(alpha = 0.6f),
                            unselectedTextColor = Color.White.copy(alpha = 0.6f)
                        )
                    )
                }
            }
        }
    ) { inner ->
        AnimatedContent(
            targetState = tab,
            modifier = Modifier.padding(inner),
            transitionSpec = {
                if (GfxStore.lightUi) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(250)) + slideInHorizontally(tween(250)) { dir * it / 8 }) togetherWith
                        (fadeOut(tween(150)) + slideOutHorizontally(tween(250)) { -dir * it / 8 })
                }
            },
            label = "tabs"
        ) { t ->
            when (t) {
                0 -> GameScreen(running, onPlay)
                1 -> DashboardScreen(
                    perms, running, drag, onToggle, onDrag,
                    onOverlay = { openOverlaySettings(ctx) }, onNotif = onNotif,
                    onBattery = { openBatterySettings(ctx) }
                )
                2 -> PickScreen()
                3 -> SettingsScreen(running, drag, onDrag)
                4 -> MacroScreen(tick) { openOverlaySettings(ctx) }
                else -> GraphicsScreen(tick)
            }
        }
    }
}
