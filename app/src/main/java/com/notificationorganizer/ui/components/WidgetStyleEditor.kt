package com.notificationorganizer.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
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
    Row(Modifier.fillMaxWidth()) {
        WidgetTheme.entries.forEach { t ->
            val selected = t == theme
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onChange(t, live) }.padding(vertical = 4.dp),
            ) {
                Box(
                    Modifier.size(44.dp)
                        // Outer ring: always visible (so Dark shows on a dark screen); thicker + coloured when selected.
                        .border(if (selected) 2.5.dp else 1.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .padding(if (selected) 4.dp else 2.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(t.start, t.end))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Text("✓", color = if (t.darkText) Color(0xFF4338CA) else Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    t.label, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Background opacity", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("${(live * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall)
    }
    OpacitySlider(live, onValueChange = { live = it }, onValueChangeFinished = { onChange(theme, live) })
    Spacer(Modifier.height(4.dp))
    // Equal-width presets: always fit on one line, nothing cut off.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1f to "Solid", 0.75f to "75%", 0.5f to "50%", 0.25f to "25%", 0f to "Clear").forEach { (v, label) ->
            val selected = kotlin.math.abs(live - v) < 0.01f
            Surface(
                onClick = { live = v; onChange(theme, v) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).height(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label, maxLines = 1, style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (live < 0.35f) Text(
        "Tip: with a see-through widget, white text reads best on darker wallpapers.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** 0–100% slider with a round handle and a filled track, snapping to 5% steps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpacitySlider(value: Float, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    Slider(
        value = value,
        onValueChange = { onValueChange((it * 20).roundToInt() / 20f) },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = 0f..1f,
        modifier = Modifier.fillMaxWidth(),
        thumb = {
            Box(
                Modifier.size(24.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                    .background(primary).border(3.dp, Color.White, CircleShape)
            )
        },
        track = { state ->
            val fraction = ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(trackBg)) {
                Box(Modifier.fillMaxWidth(fraction).height(8.dp).clip(CircleShape).background(primary))
            }
        },
    )
}

/** A Compose mock of the wide widget on a sample wallpaper. */
@Composable
private fun WidgetPreview(style: WidgetStyle) {
    val text = if (style.darkText) Color(0xFF191919) else Color.White
    val soft = if (style.darkText) Color(0xFF4A4A55) else Color.White.copy(alpha = 0.85f)
    val tile = if (style.darkText) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.15f)
    Box(
        Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(20.dp))
            // Sample "wallpaper": colourful blobs so transparency is obvious.
            .background(Brush.linearGradient(listOf(Color(0xFF1E3A5F), Color(0xFF3B6E8F), Color(0xFFE9A96E)))),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset((-90).dp, (-40).dp).size(110.dp).clip(CircleShape).background(Color(0xFFF2C14E).copy(alpha = 0.8f)))
        Text(
            "PREVIEW · sample numbers",
            color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Box(Modifier.offset(100.dp, 45.dp).size(130.dp).clip(CircleShape).background(Color(0xFF7DD3C0).copy(alpha = 0.7f)))
        Column(
            Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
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
