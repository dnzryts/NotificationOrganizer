package com.notificationorganizer.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.atan2
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.notificationorganizer.domain.Category
import com.notificationorganizer.ui.theme.color
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------- app icons

private object IconCache {
    private val cache = LruCache<String, ImageBitmap>(120)
    private val missing = mutableSetOf<String>()

    fun get(context: Context, pkg: String): ImageBitmap? {
        cache.get(pkg)?.let { return it }
        if (pkg in missing) return null
        return runCatching {
            context.packageManager.getApplicationIcon(pkg).toBitmap(128, 128).asImageBitmap()
        }.getOrNull()?.also { cache.put(pkg, it) } ?: run { missing += pkg; null }
    }
}

/** The real launcher icon of [packageName], with an optional category badge. */
@Composable
fun AppIcon(packageName: String, category: Category?, size: Dp = 42.dp, showBadge: Boolean = true) {
    val ctx = LocalContext.current
    val bmp = remember(packageName) { IconCache.get(ctx, packageName) }
    Box(Modifier.size(size + 4.dp)) {
        if (bmp != null) {
            Image(bmp, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)))
        } else {
            Box(
                Modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
                    .background((category?.color ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Text(category?.emoji ?: "🔔", fontSize = (size.value * 0.45f).sp) }
        }
        if (showBadge && category != null && bmp != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp)
                    .size(size * 0.42f).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(2.dp).clip(CircleShape).background(category.color.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) { Text(category.emoji, fontSize = (size.value * 0.2f).sp) }
        }
    }
}

// ---------------------------------------------------------------- headers & cards

@Composable
fun DayHeader(day: LocalDate, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit, title: String? = null) {
    val today = LocalDate.now()
    val label = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    }
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth()
            // Swipe the header left/right to move between days.
            .pointerInput(day) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onHorizontalDrag = { _, d -> dx += d },
                    onDragEnd = {
                        val limit = 64.dp.toPx()
                        if (dx > limit) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onPrev() }
                        else if (dx < -limit && day < today) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onNext() }
                    },
                )
            }
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(title ?: label, style = MaterialTheme.typography.headlineMedium)
        }
        if (day != today) {
            Surface(
                onClick = onToday, shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.padding(end = 4.dp),
            ) {
                Text(
                    "Today", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        val btn = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        IconButton(onClick = onPrev, colors = btn) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous day") }
        IconButton(onClick = onNext, enabled = day < today, colors = btn) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next day")
        }
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    contentPadding: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(contentPadding)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(
                    subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
            }
            content()
        }
    }
}

/** Big gradient card at the top of Today: total, focus score and a category strip. */
@Composable
fun HeroSummary(
    total: Int,
    pendingActions: Int,
    focusScore: Int?,
    focusLabel: String,
    segments: List<Pair<Category, Int>>,
    onPendingClick: () -> Unit = {},
    onCategoryClick: (Category) -> Unit = {},
) {
    val gradient = Brush.linearGradient(listOf(Color(0xFF4338CA), Color(0xFF6D28D9), Color(0xFF8B5CF6)))
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(MaterialTheme.shapes.extraLarge).background(gradient).padding(20.dp)
    ) {
        val shownTotal by animateIntAsState(total, tween(700), label = "total")
        val shownScore by animateIntAsState(focusScore ?: 0, tween(900), label = "score")
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$shownTotal", style = MaterialTheme.typography.displaySmall, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (total == 1) "notification" else "notifications",
                    style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                if (focusScore != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("$shownScore", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text("focus · $focusLabel", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            // Stacked strip: 2dp gaps between segments, 4dp rounded ends.
            val sum = segments.sumOf { it.second }.coerceAtLeast(1)
            val colors = segments.map { it.first.color }
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val gap = 2.dp.toPx()
                val usable = size.width - gap * (segments.size - 1).coerceAtLeast(0)
                var x = 0f
                if (segments.isEmpty()) {
                    drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = CornerRadius(size.height / 2))
                }
                segments.forEachIndexed { i, (_, n) ->
                    val w = usable * n / sum
                    drawRoundRect(colors[i], Offset(x, 0f), Size(w, size.height), CornerRadius(4.dp.toPx()))
                    x += w + gap
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                segments.take(3).forEach { (c, n) ->
                    Row(
                        Modifier.clip(CircleShape).clickable { onCategoryClick(c) }.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c.color).border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text("${c.label} $n", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
                    }
                }
            }
            if (pendingActions > 0) {
                Spacer(Modifier.height(12.dp))
                Surface(onClick = onPendingClick, shape = CircleShape, color = Color.White.copy(alpha = 0.16f)) {
                    Text(
                        "📌  $pendingActions need${if (pendingActions == 1) "s" else ""} your attention  →",
                        style = MaterialTheme.typography.labelLarge, color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun StatTile(value: String, label: String, icon: ImageVector, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier, shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp)) }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ColorDot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

// ---------------------------------------------------------------- charts

/** Donut with a 2dp surface gap between slices; tap a slice to select it. Caller renders the legend. */
@Composable
fun DonutChart(
    slices: List<Pair<Color, Float>>,
    centerText: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    onSliceClick: ((Int) -> Unit)? = null,
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val haptics = LocalHapticFeedback.current
    val grow = remember(slices.size) { Animatable(0f) }
    LaunchedEffect(slices.size) { grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    Box(modifier.size(148.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(148.dp).pointerInput(slices) {
                if (onSliceClick == null) return@pointerInput
                detectTapGestures { p ->
                    val total = slices.sumOf { it.second.toDouble() }.toFloat()
                    if (total <= 0f) return@detectTapGestures
                    val deg = Math.toDegrees(atan2((p.y - size.height / 2f).toDouble(), (p.x - size.width / 2f).toDouble())).toFloat()
                    val fromTop = (deg + 90f + 360f) % 360f
                    var acc = 0f
                    slices.forEachIndexed { i, (_, v) ->
                        acc += v / total * 360f
                        if (fromTop <= acc) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSliceClick(i)
                            return@detectTapGestures
                        }
                    }
                }
            }
        ) {
            val stroke = 18.dp.toPx()
            val inset = stroke / 2 + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val total = slices.sumOf { it.second.toDouble() }.toFloat()
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (total <= 0f) return@Canvas
            val radius = arcSize.width / 2
            val gapDeg = if (slices.size > 1) Math.toDegrees((2.dp.toPx() / radius).toDouble()).toFloat() else 0f
            var start = -90f
            slices.forEachIndexed { i, (color, value) ->
                val sweep = value / total * 360f * grow.value
                val isSel = selectedIndex == i
                val dim = selectedIndex != null && !isSel
                drawArc(
                    if (dim) color.copy(alpha = 0.35f) else color,
                    start + gapDeg / 2, (sweep - gapDeg).coerceAtLeast(0.6f), false,
                    Offset(inset, inset), arcSize,
                    style = Stroke(if (isSel) stroke + 6.dp.toPx() else stroke),
                )
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerText, style = MaterialTheme.typography.headlineMedium)
            Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Vertical bars with 4dp rounded tops anchored to a recessive baseline.
 * Tap a bar to read its exact value.
 */
@Composable
fun BarChart(
    values: List<Int>,
    labels: List<String>,
    tooltip: (Int) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    highlightIndex: Int? = null,
    barColor: Color = MaterialTheme.colorScheme.primary,
    openLabel: String = "Show",
    onOpen: ((Int) -> Unit)? = null,
) {
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val haptics = LocalHapticFeedback.current
    val grow = remember(values) { Animatable(0f) }
    LaunchedEffect(values) { grow.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    val focus = selected ?: highlightIndex
    val dim = barColor.copy(alpha = 0.32f)
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                focus?.let { tooltip(it) } ?: " ",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            val sel = selected
            if (onOpen != null && sel != null && values.getOrElse(sel) { 0 } > 0) {
                TextButton(onClick = { onOpen(sel) }) { Text("$openLabel →") }
            }
        }
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(values) {
                detectTapGestures { pos ->
                    val slot = size.width.toFloat() / values.size.coerceAtLeast(1)
                    val i = (pos.x / slot).toInt().coerceIn(0, values.lastIndex)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selected = if (selected == i) null else i
                }
            }
        ) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val gap = 2.dp.toPx()
            val barW = (slot - gap).coerceAtLeast(1f).coerceAtMost(22.dp.toPx())
            val r = 4.dp.toPx().coerceAtMost(barW / 2)
            values.forEachIndexed { i, v ->
                if (v == 0) return@forEachIndexed
                val h = (v.toFloat() / max * size.height * grow.value).coerceAtLeast(r * 2)
                val left = i * slot + (slot - barW) / 2
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = left, top = size.height - h, right = left + barW, bottom = size.height,
                            topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
                            bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                        )
                    )
                }
                drawPath(path, if (focus == null || i == focus) barColor else dim)
            }
            drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach {
                Text(
                    it, Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Status colour + label for a 0–100 focus score (never colour alone). */
@Composable
fun scoreColor(score: Int): Color = when {
    score >= 80 -> Color(0xFF16A34A)
    score >= 60 -> Color(0xFF65A30D)
    score >= 40 -> Color(0xFFEA8A00)
    else -> Color(0xFFDC2626)
}

@Composable
fun ScoreGauge(score: Int, label: String, modifier: Modifier = Modifier) {
    val color = scoreColor(score)
    val anim by animateFloatAsState(score.toFloat(), tween(1000, easing = FastOutSlowInEasing), label = "gauge")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.size(184.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(184.dp)) {
            val stroke = 14.dp.toPx()
            val tl = Offset(stroke / 2, stroke / 2)
            val s = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 135f, 270f, false, tl, s, style = Stroke(stroke, cap = StrokeCap.Round))
            if (anim > 0f) drawArc(
                Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color)),
                135f, 270f * anim / 100f, false, tl, s, style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${anim.toInt()}", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
                Text(
                    label, style = MaterialTheme.typography.labelMedium, color = color,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** App row with icon and a proportional bar. */
@Composable
fun AppBarRow(packageName: String, label: String, category: Category, count: Int, max: Int, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName, category, size = 34.dp, showBadge = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                Text("$count", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    Modifier.fillMaxWidth(if (max == 0) 0f else count.toFloat() / max).height(6.dp)
                        .clip(RoundedCornerShape(3.dp)).background(category.color)
                )
            }
        }
    }
}

@Composable
fun LegendRow(color: Color, label: String, value: String, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (selected) color.copy(alpha = 0.14f) else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 5.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EmptyState(emoji: String, title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) { Text(emoji, fontSize = 40.sp) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
