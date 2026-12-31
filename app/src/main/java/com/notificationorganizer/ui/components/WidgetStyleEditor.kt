package com.notificationorganizer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notificationorganizer.widget.WidgetStyle
import com.notificationorganizer.widget.WidgetTheme
import kotlin.math.roundToInt

/**
 * Pick the widget's theme and background opacity, with a live preview drawn over a sample
 * wallpaper so transparency is visible. [onChange] is called when the user lets go of the slider
 * or taps a theme/preset.
 */
@Composable
fun WidgetStyleEditor(theme: WidgetTheme, opacity: Float, onChange: (WidgetTheme, Float) -> Unit) {
    var live by remember(opacity) { mutableFloatStateOf(opacity) }
    val style = WidgetStyle(theme, live)

    WidgetPreview(style)
    Spacer(Modifier.height(16.dp))

    Text("Theme", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        WidgetTheme.entries.forEach { t ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onChange(t, live) }) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(t.start, t.end)))
                        .border(
                            width = if (t == theme) 3.dp else 1.dp,
                            color = if (t == theme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        ),
                )
                Spacer(Modifier.height(4.dp))
                Text(t.label, style = MaterialTheme.typography.labelSmall,
                    color = if (t == theme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Background opacity", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("${(live * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall)
    }
    Slider(
        value = live,
        onValueChange = { live = (it * 20).roundToInt() / 20f }, // 5% steps
        onValueChangeFinished = { onChange(theme, live) },
        valueRange = 0f..1f,
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1f to "Solid", 0.75f to "75%", 0.5f to "50%", 0.25f to "25%", 0f to "Clear").forEach { (v, label) ->
            FilterChip(
                selected = (live - v).let { it < 0.01f && it > -0.01f },
                onClick = { live = v; onChange(theme, v) },
                label = { Text(label) },
            )
        }
    }
    if (live < 0.35f) Text(
        "Tip: with a see-through widget, white text reads best on darker wallpapers.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** A Compose mock of the wide widget on a sample wallpaper. */
@Composable
private fun WidgetPreview(style: WidgetStyle) {
    val text = if (style.darkText) Color(0xFF191919) else Color.White
    val soft = if (style.darkText) Color(0xFF4A4A55) else Color.White.copy(alpha = 0.85f)
    val tile = if (style.darkText) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.15f)
    Box(
        Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(20.dp))
            // Sample "wallpaper": colourful blobs so transparency is obvious.
            .background(Brush.linearGradient(listOf(Color(0xFF1E3A5F), Color(0xFF3B6E8F), Color(0xFFE9A96E)))),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset((-90).dp, (-40).dp).size(110.dp).clip(CircleShape).background(Color(0xFFF2C14E).copy(alpha = 0.8f)))
        Box(Modifier.offset(100.dp, 45.dp).size(130.dp).clip(CircleShape).background(Color(0xFF7DD3C0).copy(alpha = 0.7f)))
        Column(
            Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(style.theme.start.copy(alpha = style.opacity), style.theme.end.copy(alpha = style.opacity))))
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⏰  Tasks", color = text, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("🔔 24 · 3 to act on", color = soft, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("1", "Overdue", true), Triple("3", "Today", false), Triple("5", "Next 7 days", false)).forEach { (n, l, alert) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (alert) Color(0xFFFF6B6B) else tile)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(n, color = if (alert) Color.White else text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(l, color = if (alert) Color.White else soft, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
