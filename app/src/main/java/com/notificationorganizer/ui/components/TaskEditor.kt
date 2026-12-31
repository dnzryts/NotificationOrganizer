package com.notificationorganizer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.ReminderKind
import com.notificationorganizer.domain.Reminders
import com.notificationorganizer.domain.TaskItem
import com.notificationorganizer.domain.TaskLikelihood
import com.notificationorganizer.domain.TaskScore
import com.notificationorganizer.reminders.TaskNotifier
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Create/edit a task. [onSave] receives the edited copy; [onDelete] is shown for saved tasks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    initial: TaskItem,
    onDismiss: () -> Unit,
    onSave: (TaskItem) -> Unit,
    onDelete: ((TaskItem) -> Unit)?,
    /** Why the source notification looked like a task, if it came from one. */
    why: TaskScore? = null,
) {
    val zone = ZoneId.systemDefault()
    var title by remember(initial) { mutableStateOf(initial.title) }
    var notes by remember(initial) { mutableStateOf(initial.notes.orEmpty()) }
    var date by remember(initial) { mutableStateOf(initial.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }) }
    var time by remember(initial) {
        mutableStateOf(initial.dueAt?.takeIf { initial.hasTime }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() })
    }
    var remindDay by remember(initial) { mutableStateOf(initial.remindDayBefore) }
    var remindHour by remember(initial) { mutableStateOf(initial.remindHourBefore) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    val today = LocalDate.now(zone)
    val hasTime = time != null
    val dueAt: Long? = date?.let { d -> d.atTime(time ?: LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(horizontal = 20.dp).padding(bottom = 16.dp)
        ) {
            Text(if (initial.id == 0L) "New task" else "Edit task", style = MaterialTheme.typography.headlineSmall)
            if (initial.sourcePackage != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(initial.sourcePackage, null, size = 20.dp, showBadge = false)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "From ${initial.sourceAppLabel ?: "a notification"}" +
                            if (initial.id == 0L && initial.dueAt != null) " · date found in the message" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (why != null) {
                Spacer(Modifier.height(10.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        val label = when (why.likelihood) {
                            TaskLikelihood.HIGH -> "Likely a task"
                            TaskLikelihood.MEDIUM -> "Maybe a task"
                            TaskLikelihood.LOW -> "Probably not a task"
                        }
                        Text("Why this task? · $label (${why.score}/100)", style = MaterialTheme.typography.labelLarge)
                        why.reasons.take(4).forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (initial.id != 0L && onDelete != null) Text(
                            "Not a task? Delete it, and the app will learn from it.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("What needs doing?") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = notes, onValueChange = { notes = it },
                label = { Text("Notes") }, minLines = 2, maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(18.dp))
            Text("Due", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        dueAt?.let { TaskNotifier.describe(it, hasTime) } ?: "No date",
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                    )
                    if (date != null) IconButton(onClick = { date = null; time = null }) { Icon(Icons.Rounded.Close, "Clear date") }
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                item { FilterChip(selected = date == today, onClick = { date = today }, label = { Text("Today") }, shape = CircleShape) }
                item { FilterChip(selected = date == today.plusDays(1), onClick = { date = today.plusDays(1) }, label = { Text("Tomorrow") }, shape = CircleShape) }
                item { FilterChip(selected = date == today.plusWeeks(1), onClick = { date = today.plusWeeks(1) }, label = { Text("In a week") }, shape = CircleShape) }
                item {
                    AssistChip(onClick = { pickDate = true }, label = { Text("Pick date") },
                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)) }, shape = CircleShape)
                }
                item {
                    AssistChip(
                        onClick = { if (date == null) date = today; pickTime = true },
                        label = { Text(time?.let { "Change time" } ?: "Add time") },
                        leadingIcon = { Icon(Icons.Rounded.AccessTime, null, Modifier.size(18.dp)) }, shape = CircleShape,
                    )
                }
                if (time != null) item {
                    FilterChip(selected = false, onClick = { time = null }, label = { Text("All day") }, shape = CircleShape)
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text("Remind me", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = remindDay && date != null, enabled = date != null,
                    onClick = { remindDay = !remindDay },
                    label = { Text(Reminders.label(ReminderKind.DAY_BEFORE, hasTime)) }, shape = CircleShape,
                )
                FilterChip(
                    selected = remindHour && date != null, enabled = date != null,
                    onClick = { remindHour = !remindHour },
                    label = { Text(Reminders.label(ReminderKind.HOUR_BEFORE, hasTime)) }, shape = CircleShape,
                )
            }
            if (date == null) Text(
                "Add a due date to get reminders.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            ) else if (dueAt != null) {
                val upcoming = Reminders.forTask(
                    TaskItem(title = "", dueAt = dueAt, hasTime = hasTime, remindDayBefore = remindDay, remindHourBefore = remindHour),
                    System.currentTimeMillis(),
                )
                Text(
                    if (upcoming.isEmpty()) "No reminders will fire (too close or turned off)."
                    else "Reminders: " + upcoming.joinToString(" and ") { TaskNotifier.describe(it.at, true) },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null && initial.id != 0L) {
                    OutlinedButton(onClick = { onDelete(initial) }, modifier = Modifier.weight(1f)) {
                        Text(if (initial.sourcePackage != null) "Not a task" else "Delete")
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            initial.copy(
                                title = title.trim(), notes = notes.trim().ifBlank { null },
                                dueAt = dueAt, hasTime = hasTime || dueAt == null,
                                remindDayBefore = remindDay, remindHourBefore = remindHour,
                            )
                        )
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (initial.id == 0L) "Add task" else "Save") }
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (pickTime) {
        val initialTime = time ?: LocalTime.now(zone).plusHours(1).withMinute(0)
        val state = rememberTimePickerState(initialHour = initialTime.hour, initialMinute = initialTime.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = { time = LocalTime.of(state.hour, state.minute); pickTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}
