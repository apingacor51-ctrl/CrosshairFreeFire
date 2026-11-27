package com.crosshair.freefire

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Foreground service yang menampilkan crosshair lewat WindowManager (TYPE_APPLICATION_OVERLAY).
 * Hanya menggambar di atas layar; tidak menyentuh proses/memori game apa pun.
 */
class CrosshairService : Service() {

    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private var view: CrosshairView? = null
    private var panel: FloatingPanel? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.CENTER
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(applicationContext)
        createChannel()
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val v = CrosshairView(this)
        val s = SettingsStore.state.value
        layout(s, false)
        v.settings = s
        try {
            wm.addView(v, lp)
        } catch (e: Exception) {
            stopSelf()
            return
        }
        view = v
        OverlayState.running.value = true

        panel = FloatingPanel(this, wm) { stopSelf() }
        scope.launch {
            combine(
                SettingsStore.state, OverlayState.dragMode, OverlayState.crosshairVisible,
                SettingsStore.profile, SettingsStore.panelEnabled
            ) { st, d, vis, prof, pe -> Snap(st, d, vis, prof, pe) }
                .collect { sn ->
                    apply(sn.s, sn.drag)
                    view?.visibility = if (sn.visible || sn.drag) View.VISIBLE else View.INVISIBLE
                    panel?.setEnabled(sn.panelOn)
                    panel?.render(sn.s, sn.profile, sn.drag, sn.visible)
                }
        }
    }

    private fun layout(s: CrosshairSettings, drag: Boolean) {
        val d = resources.displayMetrics.density
        val pad = 10f * d
        var side = s.sizeDp * d + pad * 2
        if (drag) side = max(side, 120f * d)
        lp.width = side.toInt()
        lp.height = side.toInt()
        lp.x = (s.offsetXdp * d).toInt()
        lp.y = (s.offsetYdp * d).toInt()
        lp.flags = if (drag) baseFlags else baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }

    private fun apply(s: CrosshairSettings, drag: Boolean) {
        val v = view ?: return
        layout(s, drag)
        v.settings = s
        v.dragMode = drag
        try {
            wm.updateViewLayout(v, lp)
        } catch (e: Exception) { /* view sudah dilepas */ }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_TOGGLE_DRAG -> OverlayState.dragMode.value = !OverlayState.dragMode.value
            ACTION_TOGGLE_PANEL -> SettingsStore.setPanelEnabled(!SettingsStore.panelEnabled.value)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        panel?.destroy()
        panel = null
        view?.let {
            try { wm.removeView(it) } catch (e: Exception) { }
        }
        view = null
        OverlayState.running.value = false
        OverlayState.dragMode.value = false
        OverlayState.crosshairVisible.value = true
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "RUMPIN Overlay", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CrosshairService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val drag = PendingIntent.getService(
            this, 2, Intent(this, CrosshairService::class.java).setAction(ACTION_TOGGLE_DRAG),
            PendingIntent.FLAG_IMMUTABLE
        )
        val panelToggle = PendingIntent.getService(
            this, 3, Intent(this, CrosshairService::class.java).setAction(ACTION_TOGGLE_PANEL),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("RUMPIN aktif")
            .setContentText("Ketuk untuk membuka aplikasi")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Atur Posisi", drag)
            .addAction(0, "Panel", panelToggle)
            .addAction(0, "Stop", stop)
            .build()
    }

    private data class Snap(
        val s: CrosshairSettings, val drag: Boolean, val visible: Boolean,
        val profile: String, val panelOn: Boolean
    )

    companion object {
        const val CHANNEL = "crosshair_overlay"
        const val NOTIF_ID = 1001
        const val ACTION_STOP = "com.crosshair.freefire.STOP"
        const val ACTION_TOGGLE_DRAG = "com.crosshair.freefire.TOGGLE_DRAG"
        const val ACTION_TOGGLE_PANEL = "com.crosshair.freefire.TOGGLE_PANEL"
    }
}
