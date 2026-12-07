package com.notificationorganizer.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.domain.NotificationRecord
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.AppIcon
import com.notificationorganizer.ui.components.DayHeader
import com.notificationorganizer.ui.components.EmptyState
import com.notificationorganizer.ui.components.HeroSummary
import com.notificationorganizer.ui.theme.color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class ViewMode(val label: String) { CATEGORIES("Categories"), TIMELINE("Timeline"), ACTION("To do") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(state: UiState, vm: MainViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableStateOf(ViewMode.CATEGORIES) }
    val expanded = remember { mutableStateOf(setOf<Category>()) }

    val filtered = state.records.filter { r ->
        (selected == null || r.category.name == selected) &&
            (mode != ViewMode.ACTION || r.isActionable) &&
            (query.isBlank() || listOf(r.appLabel, r.title, r.text).any { it?.contains(query, ignoreCase = true) == true })
    }
    val s = state.summary

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item { DayHeader(state.day, vm::previousDay, vm::nextDay, vm::today) }

        if (!state.accessGranted) item { AccessBanner() }

        item {
            HeroSummary(
                total = state.records.size,
                pendingActions = s?.let { it.actionableTotal - it.actionableDone } ?: 0,
                focusScore = s?.takeIf { it.total > 0 }?.focusScore,
                focusLabel = s?.focusLabel?.lowercase() ?: "",
                segments = s?.byCategory ?: emptyList(),
            )
        }

        item {
            TextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") }
                },
                placeholder = { Text("Search apps, titles, messages") },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                ViewMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = { mode = m },
                        shape = SegmentedButtonDefaults.itemShape(i, ViewMode.entries.size),
                    ) { Text(m.label) }
                }
            }
        }
        item {
            val counts = state.records.groupingBy { it.category }.eachCount()
            val cats = Category.entries.filter { (counts[it] ?: 0) > 0 }
            if (cats.isNotEmpty()) LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cats) { c ->
                    val on = selected == c.name
                    FilterChip(
                        selected = on,
                        onClick = { selected = if (on) null else c.name },
                        leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(c.color)) },
                        label = { Text("${c.label}  ${counts[c]}") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.color.copy(alpha = 0.18f),
                        ),
                    )
                }
            }
        }

        if (state.loading) return@LazyColumn

        if (filtered.isEmpty()) {
            item {
                when {
                    state.records.isEmpty() -> EmptyState(
                        "📭", "All quiet so far",
                        if (state.accessGranted) "New notifications will land here, sorted and ready." else "Grant notification access so the app can start organising.",
                    )
                    mode == ViewMode.ACTION -> EmptyState("🎉", "Nothing to do", "No messages, work, finance or calendar items match.")
                    else -> EmptyState("🔍", "No matches", "Try a different filter or search.")
                }
            }
            return@LazyColumn
        }

        when (mode) {
            ViewMode.CATEGORIES -> {
                filtered.groupBy { it.category }.toList().sortedByDescending { it.second.size }.forEach { (cat, list) ->
                    item(key = "cat-${cat.name}") {
                        val open = cat in expanded.value || selected != null || list.size <= 4
                        GroupCard(
                            header = { CategoryHeader(cat, list.size) },
                            records = if (open) list else list.take(4),
                            more = if (open) 0 else list.size - 4,
                            onMore = { expanded.value = expanded.value + cat },
                            vm = vm, showCategory = false,
                        )
                    }
                }
            }
            ViewMode.TIMELINE, ViewMode.ACTION -> {
                val zone = ZoneId.systemDefault()
                filtered.groupBy { Instant.ofEpochMilli(it.postedAt).atZone(zone).hour }.toList().forEach { (hour, list) ->
                    item(key = "hour-$hour") {
                        GroupCard(
                            header = {
                                Text(
                                    "${InsightEngine.formatHour(hour)}  ·  ${list.size}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                                )
                            },
                            records = list, more = 0, onMore = {}, vm = vm, showCategory = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    header: @Composable () -> Unit,
    records: List<NotificationRecord>,
    more: Int,
    onMore: () -> Unit,
    vm: MainViewModel,
    showCategory: Boolean,
) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).animateContentSize(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column {
            header()
            records.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(
                    Modifier.padding(start = 74.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                NotificationRow(r, vm, showCategory)
            }
            if (more > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    "Show $more more",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onMore).padding(14.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            } else Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun CategoryHeader(cat: Category, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(cat.color))
        Spacer(Modifier.width(10.dp))
        Text(cat.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Surface(shape = CircleShape, color = cat.color.copy(alpha = 0.15f)) {
            Text(
                "$count", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")

private fun relativeTime(t: Long): String {
    val diff = System.currentTimeMillis() - t
    return when {
        diff < 60_000 -> "now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        diff < 6 * 3_600_000 -> "${diff / 3_600_000}h ago"
        else -> Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(timeFmt)
    }
}

@Composable
private fun NotificationRow(r: NotificationRecord, vm: MainViewModel, showCategory: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { expanded = !expanded }
            .alpha(if (r.isDone) 0.5f else 1f)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AppIcon(r.packageName, r.category)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.appLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "  ·  " + relativeTime(r.postedAt),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
                if (showCategory) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(r.category.color))
                }
            }
            if (!r.title.isNullOrBlank()) Text(
                r.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                maxLines = if (expanded) 5 else 1, overflow = TextOverflow.Ellipsis,
                textDecoration = if (r.isDone) TextDecoration.LineThrough else null,
            )
            if (!r.text.isNullOrBlank()) Text(
                r.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) 20 else 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = { vm.toggleStar(r) }) {
                Icon(
                    if (r.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (r.isStarred) "Unstar" else "Star",
                    tint = if (r.isStarred) Color(0xFFF2A600) else MaterialTheme.colorScheme.outline,
                )
            }
            if (r.isActionable) IconButton(onClick = { vm.toggleDone(r) }) {
                Icon(
                    if (r.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (r.isDone) "Mark not done" else "Mark done",
                    tint = if (r.isDone) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
fun AccessBanner() {
    val ctx = LocalContext.current
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Turn on notification access", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Needed to record and sort the notifications you receive. Everything stays on this phone.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Open settings") }
            }
        }
    }
}
