package com.crosshair.freefire

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

val Bg = Color(0xFF050A18)
val CardBg = Color(0xFF0C1530)
val Card2 = Color(0xFF14224A)
val NeonBlue = Color(0xFF00B3FF)
val NeonCyan = Color(0xFF00F0FF)
val NeonPink = Color(0xFFFF2E93)

@Composable
fun CrosshairTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NeonBlue, onPrimary = Color.Black,
            secondary = NeonCyan, tertiary = NeonPink,
            background = Bg, surface = CardBg, surfaceVariant = Card2,
            onBackground = Color.White, onSurface = Color.White
        ),
        content = content
    )
}

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    accent: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardBg)
            .border(BorderStroke(1.dp, accent.copy(alpha = 0.3f)), shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun SectionTitle(text: String, color: Color = NeonCyan) {
    Text(text.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
}

@Composable
fun GameBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF10265A), Color(0xFF050A18))))
            .drawBehind {
                val step = 28.dp.toPx()
                val line = Color.White.copy(alpha = 0.05f)
                var x = 0f
                while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height)); x += step }
                var y = 0f
                while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y)); y += step }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun CrosshairPreview(s: CrosshairSettings, modifier: Modifier = Modifier, fit: Boolean = false) {
    AndroidView(
        factory = { CrosshairView(it) },
        update = { it.fitToView = fit; it.settings = s },
        modifier = modifier
    )
}

@Composable
fun StatusChip(active: Boolean, activeText: String = "Aktif", inactiveText: String = "Belum Aktif") {
    val c = if (active) NeonBlue else NeonPink
    Text(
        if (active) activeText else inactiveText,
        color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(c.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun SliderRow(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    valueText: String = value.roundToInt().toString(), onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            Text(valueText, color = NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = NeonBlue, activeTrackColor = NeonBlue,
                inactiveTrackColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}

@Composable
fun CreditFooter() {
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("RUMPIN", color = NeonBlue, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 4.sp)
        Text("Developed by ApinBackEra", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
    }
}
