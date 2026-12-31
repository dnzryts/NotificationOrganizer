package com.notificationorganizer.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.InputChip
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.notificationorganizer.ui.TodayFilter
import com.notificationorganizer.domain.TaskLikelihood
import com.notificationorganizer.data.NotificationRepository
import com.notificationorganizer.domain.Reminders
import com.notificationorganizer.reminders.TaskNotifier
import java.time.LocalDate
import com.notificationorganizer.ui.components.NotificationSheet
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(state: UiState, vm: MainViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val filter by vm.filter.collectAsState()
    val selected = filter.category?.name
    var mode by rememberSaveable { mutableStateOf(ViewMode.CATEGORIES) }
    val expanded = remember { mutableStateOf(setOf<Category>()) }
    var sheetRecord by remember { mutableStateOf<NotificationRecord?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()

    val filtered = state.records.filter { r ->
        (filter.category == null || r.category == filter.category) &&
            (filter.packageName == null || r.packageName == filter.packageName) &&
            (filter.hour == null || Instant.ofEpochMilli(r.postedAt).atZone(zone).hour == filter.hour) &&
            (mode != ViewMode.ACTION || r.isActionable) &&
            (query.isBlank() || listOf(r.appLabel, r.title, r.text).any { it?.contains(query, ignoreCase = true) == true })
    }
    val s = state.summary

    fun undoable(message: String, undo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }
    val actions = RowActions(
        onSwipeRight = { r ->
            if (r.isActionable) {
                vm.toggleDone(r)
                undoable(if (r.isDone) "Marked as not done" else "Marked as done") { vm.toggleDone(r.copy(isDone = !r.isDone)) }
            } else {
                vm.toggleStar(r)
                undoable(if (r.isStarred) "Star removed" else "Starred") { vm.toggleStar(r.copy(isStarred = !r.isStarred)) }
            }
        },
        onSwipeLeft = { r ->
            vm.delete(r)
            undoable("Notification deleted") { vm.restore(r) }
        },
        onLongPress = { r -> sheetRecord = r },
        onCreateTask = { r -> vm.taskFromNotification(r) },
        taskIds = state.taskSourceIds,
        assess = { r -> vm.repo.assess(r) },
    )

    Box(Modifier.fillMaxSize()) {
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
                onPendingClick = { mode = ViewMode.ACTION },
                onCategoryClick = { c -> vm.setFilter(filter.copy(category = if (filter.category == c) null else c)) },
            )
        }

        val now = System.currentTimeMillis()
        val endOfToday = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val dueSoon = state.tasks.filter { !it.done && it.dueAt != null && it.dueAt < endOfToday }
        if (dueSoon.isNotEmpty() && state.day == LocalDate.now(zone)) item {
            val overdue = dueSoon.count { it.dueAt!! < now && it.hasTime }
            Surface(
                onClick = { vm.tab.value = 1 },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⏰", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${dueSoon.size} task${if (dueSoon.size == 1) "" else "s"} due today" + if (overdue > 0) " · $overdue overdue" else "",
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            dueSoon.take(2).joinToString(" · ") { it.title },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("View →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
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
                        onClick = { vm.setFilter(filter.copy(category = if (on) null else c)) },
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

        if (filter.hour != null || filter.packageName != null) item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                filter.hour?.let { h ->
                    InputChip(
                        selected = true, onClick = { vm.setFilter(filter.copy(hour = null)) },
                        label = { Text("${InsightEngine.formatHour(h)} – ${InsightEngine.formatHour((h + 1) % 24)}") },
                        trailingIcon = { Icon(Icons.Rounded.Close, "Remove filter", Modifier.size(16.dp)) },
                        shape = CircleShape,
                    )
                }
                filter.packageName?.let { pkg ->
                    InputChip(
                        selected = true, onClick = { vm.setFilter(filter.copy(packageName = null, appLabel = null)) },
                        label = { Text(filter.appLabel ?: pkg, maxLines = 1) },
                        avatar = { AppIcon(pkg, null, size = 18.dp, showBadge = false) },
                        trailingIcon = { Icon(Icons.Rounded.Close, "Remove filter", Modifier.size(16.dp)) },
                        shape = CircleShape,
                    )
                }
                TextButton(onClick = { vm.setFilter(TodayFilter()) }) { Text("Clear all") }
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
                            vm = vm, showCategory = false, actions = actions,
                        )
                    }
                }
            }
            ViewMode.TIMELINE, ViewMode.ACTION -> {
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
                            records = list, more = 0, onMore = {}, vm = vm, showCategory = true, actions = actions,
                        )
                    }
                }
            }
        }
    }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    sheetRecord?.let { r ->
        NotificationSheet(r, vm, onDismiss = { sheetRecord = null }, onDelete = actions.onSwipeLeft)
    }
}

/** What swiping or long-pressing a row does. */
private class RowActions(
    val onSwipeRight: (NotificationRecord) -> Unit,
    val onSwipeLeft: (NotificationRecord) -> Unit,
    val onLongPress: (NotificationRecord) -> Unit,
    val onCreateTask: (NotificationRecord) -> Unit,
    /** Notification ids that already became tasks. */
    val taskIds: Set<Long>,
    val assess: (NotificationRecord) -> NotificationRepository.Assessment?,
)

@Composable
private fun GroupCard(
    header: @Composable () -> Unit,
    records: List<NotificationRecord>,
    more: Int,
    onMore: () -> Unit,
    vm: MainViewModel,
    showCategory: Boolean,
    actions: RowActions,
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
                key(r.id) { SwipeableRow(r, actions) { NotificationRow(r, vm, showCategory, actions) } }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationRow(r: NotificationRecord, vm: MainViewModel, showCategory: Boolean, actions: RowActions) {
    var expanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(
                onClick = { expanded = !expanded },
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); actions.onLongPress(r) },
            )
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
            TaskChip(r, actions)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRow(r: NotificationRecord, actions: RowActions, content: @Composable () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> { actions.onSwipeRight(r); false } // snap back, row stays
                SwipeToDismissBoxValue.EndToStart -> { actions.onSwipeLeft(r); true }
                else -> false
            }
        },
        positionalThreshold = { it * 0.35f },
    )
    // A tick when the swipe crosses the point where letting go will act.
    LaunchedEffect(state.targetValue) {
        if (state.targetValue != SwipeToDismissBoxValue.Settled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val dir = state.dismissDirection
            val armed = state.targetValue != SwipeToDismissBoxValue.Settled
            val (bg, icon, label, align) = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> if (r.isActionable) {
                    Quad(MaterialTheme.colorScheme.tertiary, Icons.Rounded.CheckCircle, if (r.isDone) "Undo done" else "Done", Alignment.CenterStart)
                } else {
                    Quad(Color(0xFFF2A600), Icons.Rounded.Star, if (r.isStarred) "Unstar" else "Star", Alignment.CenterStart)
                }
                SwipeToDismissBoxValue.EndToStart -> Quad(MaterialTheme.colorScheme.error, Icons.Rounded.Delete, "Delete", Alignment.CenterEnd)
                else -> Quad(Color.Transparent, Icons.Rounded.Close, "", Alignment.Center)
            }
            val color by animateColorAsState(if (armed) bg else bg.copy(alpha = 0.45f), label = "swipe-bg")
            val scale by animateFloatAsState(if (armed) 1.15f else 0.9f, label = "swipe-icon")
            Box(Modifier.fillMaxSize().background(color).padding(horizontal = 24.dp), contentAlignment = align) {
                if (dir != SwipeToDismissBoxValue.Settled) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (align == Alignment.CenterEnd) Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
                    if (align == Alignment.CenterEnd) Spacer(Modifier.width(8.dp))
                    Icon(icon, null, tint = Color.White, modifier = Modifier.scale(scale))
                    if (align == Alignment.CenterStart) Spacer(Modifier.width(8.dp))
                    if (align == Alignment.CenterStart) Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) { content() }
}

private data class Quad(val bg: Color, val icon: ImageVector, val label: String, val align: Alignment)

/**
 * Under notifications that look like they need doing: "📅 Likely task · Tomorrow, 3 PM" (high)
 * or "📅 Tomorrow, 3 PM · Add task?" (maybe). Nothing for low-likelihood ones; "✅ In tasks" once added.
 */
@Composable
private fun TaskChip(r: NotificationRecord, actions: RowActions) {
    val hasTask = r.id in actions.taskIds
    val a = remember(r.id, r.title, r.text, r.category) { actions.assess(r) }
    val likely = a?.score?.likelihood
    if (!hasTask && (a == null || likely == TaskLikelihood.LOW)) return
    Spacer(Modifier.height(6.dp))
    val color = when {
        hasTask -> MaterialTheme.colorScheme.tertiary
        likely == TaskLikelihood.HIGH -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(onClick = { actions.onCreateTask(r) }, shape = CircleShape, color = color.copy(alpha = 0.13f)) {
        val whenText = a?.let { TaskNotifier.describe(Reminders.fromDetected(it.detected, ZoneId.systemDefault()).first, it.detected.hasTime) }
        Text(
            when {
                hasTask -> "✅ In tasks"
                likely == TaskLikelihood.HIGH -> "📅 Likely task · $whenText"
                else -> "📅 $whenText · Add task?"
            },
            style = MaterialTheme.typography.labelMedium, color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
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
