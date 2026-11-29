package com.rumpinzx.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Neon = Color(0xFF39FF14)
val NeonDim = Color(0xFF1F9E0C)
val Bg = Color(0xFF000000)
val Surface1 = Color(0xFF0F0F0F)
val Surface2 = Color(0xFF1B1B1B)
val TextDim = Color(0xFFB3B3B3)

@Composable
fun RumpinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon,
            onPrimary = Color.Black,
            secondary = NeonDim,
            background = Bg,
            onBackground = Color.White,
            surface = Surface1,
            onSurface = Color.White,
            surfaceVariant = Surface2,
            onSurfaceVariant = TextDim,
            error = Color(0xFFFF5252)
        ),
        content = content
    )
}
