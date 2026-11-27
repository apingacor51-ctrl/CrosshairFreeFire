package com.crosshair.freefire

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Hanya dipakai untuk satu hal: mengetuk satu titik layar yang ditentukan pengguna.
 * Tidak membaca isi layar (canRetrieveWindowContent = false) dan tidak mendengarkan event.
 */
class MacroAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* sengaja kosong */ }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        connected.value = false
        MacroEngine.stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        connected.value = false
        super.onDestroy()
    }

    /** Mengetuk (x, y) selama durMs. true bila gestur selesai, false bila ditolak/dibatalkan. */
    suspend fun tap(x: Float, y: Float, durMs: Long): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durMs.coerceAtLeast(1)))
            .build()
        val cb = object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { if (cont.isActive) cont.resume(true) }
            override fun onCancelled(g: GestureDescription?) { if (cont.isActive) cont.resume(false) }
        }
        val accepted = try { dispatchGesture(gesture, cb, null) } catch (e: Exception) { false }
        if (!accepted && cont.isActive) cont.resume(false)
    }

    companion object {
        @Volatile var instance: MacroAccessibilityService? = null
        val connected = MutableStateFlow(false)
    }
}
