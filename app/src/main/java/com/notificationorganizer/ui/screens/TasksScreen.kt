package com.notificationorganizer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.ReminderKind
import com.notificationorganizer.domain.Reminders
import com.notificationorganizer.domain.TaskItem
import com.notificationorganizer.reminders.TaskNotifier
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.AppIcon
import com.notificationorganizer.ui.components.EmptyState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class Bucket(val label: String) { OVERDUE("Overdue"), TODAY("Today"), TOMORROW("Tomorrow"), UPCOMING("Upcoming"), SOMEDAY("No date"), DONE("Done") }

private fun bucketOf(t: TaskItem, now: Long, today: LocalDate, zone: ZoneId): Bucket {
    if (t.done) return Bucket.DONE
    val due = t.dueAt ?: return Bucket.SOMEDAY
    val d = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
    return when {
        d.isBefore(today) || (t.hasTime && due < now) -> Bucket.OVERDUE
        d == today -> Bucket.TODAY
        d == today.plusDays(1) -> Bucket.TOMORROW
        else -> Bucket.UPCOMING
    }
}

@Composable
fun TasksScreen(state: UiState, vm: MainViewModel) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val today = LocalDate.now(zone)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showDone by remember { mutableStateOf(false) }

    fun undoable(message: String, undo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) undo()
        }
    }
    val toggleDone: (TaskItem) -> Unit = { t ->
        vm.setTaskDone(t, !t.done)
        undoable(if (t.done) "Moved back to open" else "Done: ${t.title}") { vm.setTaskDone(t.copy(done = !t.done), t.done) }
    }
    val delete: (TaskItem) -> Unit = { t ->
        vm.deleteTask(t)
        undoable("Task deleted") { vm.restoreTask(t) }
    }

    val grouped = state.tasks.groupBy { bucketOf(it, now, today, zone) }
    val open = state.tasks.count { !it.done }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.padding(start = 20.dp, top = 28.dp, bottom = 8.dp, end = 20.dp)) {
                    Text("Tasks", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        when (open) {
                            0 -> "Nothing open"
                            1 -> "1 open task"
                            else -> "$open open tasks"
                        } + (grouped[Bucket.OVERDUE]?.size?.let { " · $it overdue" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.tasks.isEmpty()) item {
                EmptyState(
                    "🗓️", "No tasks yet",
                    "Tap + to add one, long-press a notification and choose Create task, or tap the 📅 chip on a notification that mentions a date.",
                )
            }

            Bucket.entries.filter { it != Bucket.DONE }.forEach { b ->
                val list = grouped[b].orEmpty()
                if (list.isNotEmpty()) item(key = "bucket-${b.name}") {
                    TaskGroup(b.label, list, if (b == Bucket.OVERDUE) MaterialTheme.colorScheme.error else null, now, toggleDone, delete) {
                        vm.editTask(it)
                    }
                }
            }
            val done = grouped[Bucket.DONE].orEmpty()
            if (done.isNotEmpty()) {
                item(key = "done-toggle") {
                    Text(
                        if (showDone) "Hide ${done.size} done" else "Show ${done.size} done",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
                if (showDone) item(key = "bucket-done") {
                    TaskGroup("Done", done, null, now, toggleDone, delete) { vm.editTask(it) }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { vm.newTask() },
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text("New task") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 84.dp))
    }
}

@Composable
private fun TaskGroup(
    label: String,
    tasks: List<TaskItem>,
    accent: Color?,
    now: Long,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onOpen: (TaskItem) -> Unit,
) = Column {
    Text(
        "$label  ·  ${tasks.size}",
        style = MaterialTheme.typography.titleSmall,
        color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
    )
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column {
            tasks.forEachIndexed { i, t ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                key(t.id) { SwipeTaskRow(t, now, accent, onToggle, onDelete, onOpen) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTaskRow(
    t: TaskItem,
    now: Long,
    accent: Color?,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onOpen: (TaskItem) -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> { onToggle(t); false }
                SwipeToDismissBoxValue.EndToStart -> { onDelete(t); true }
                else -> false
            }
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val dir = state.dismissDirection
            val bg by animateColorAsState(
                when (dir) {
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.tertiary
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.error
                    else -> Color.Transparent
                }, label = "task-swipe",
            )
            Box(
                Modifier.fillMaxSize().background(bg).padding(horizontal = 22.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) Icon(Icons.Rounded.CheckCircle, null, tint = Color.White)
                if (dir == SwipeToDismissBoxValue.EndToStart) Icon(Icons.Rounded.Delete, null, tint = Color.White)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable { onOpen(t) }.alpha(if (t.done) 0.55f else 1f)
                .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onToggle(t) }) {
                Icon(
                    if (t.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (t.done) "Mark not done" else "Mark done",
                    tint = if (t.done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                )
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                    t.dueAt?.let { due ->
                        Surface(shape = CircleShape, color = (accent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.12f)) {
                            Text(
                                TaskNotifier.describe(due, t.hasTime),
                                style = MaterialTheme.typography.labelMedium,
                                color = accent ?: MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        val pending = Reminders.forTask(t, now)
                        if (pending.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Notifications, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                pending.joinToString(" · ") { if (it.kind == ReminderKind.DAY_BEFORE) "1d" else if (t.hasTime) "1h" else "AM" },
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (t.sourcePackage != null) {
                        Spacer(Modifier.width(8.dp))
                        AppIcon(t.sourcePackage, null, size = 16.dp, showBadge = false)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            t.sourceAppLabel.orEmpty(), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!t.notes.isNullOrBlank()) Text(
                    t.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
