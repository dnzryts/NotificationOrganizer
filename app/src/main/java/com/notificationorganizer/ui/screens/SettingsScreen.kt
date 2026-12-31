package com.notificationorganizer.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import com.notificationorganizer.reminders.ReminderScheduler
import com.notificationorganizer.reminders.TaskNotifier
import android.provider.Settings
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.AppPref
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.FocusWindow
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.AppIcon
import com.notificationorganizer.ui.components.WidgetStyleEditor
import com.notificationorganizer.widget.WidgetTheme
import com.notificationorganizer.domain.TaskSensitivity
import com.notificationorganizer.ui.components.SectionCard
import com.notificationorganizer.ui.theme.color

@Composable
fun SettingsScreen(
    state: UiState,
    vm: MainViewModel,
    onAppLockChange: (Boolean) -> Unit,
    onRequestNotifications: () -> Unit,
) {
    val ctx = LocalContext.current
    val settings by vm.repo.settings.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Text(
                "Settings", style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(start = 20.dp, top = 28.dp, bottom = 8.dp),
            )
        }
        item {
            SectionCard("Notification access") {
                Text(
                    if (state.accessGranted) "✅ Access granted — notifications are being recorded."
                    else "⚠️ Access not granted — nothing is being recorded.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(if (state.accessGranted) "Manage access" else "Grant access") }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Record notifications", "Pause to stop saving new notifications.", settings.captureEnabled) { on ->
                    vm.updateSettings { it.copy(captureEnabled = on) }
                }
            }
        }

        item {
            // Re-read permission state whenever this card is shown (the user may come back from system settings).
            val canNotify = TaskNotifier.canPost(ctx)
            val exact = ReminderScheduler.canScheduleExact(ctx)
            SectionCard("Tasks & reminders") {
                Text("📅  Tasks from notifications", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "When a message, email, bank alert or booking mentions a date or time.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val mode = when {
                        !settings.suggestTasks -> 0
                        settings.autoAddTasks -> 2
                        else -> 1
                    }
                    listOf("Off", "Ask first", "Automatic").forEachIndexed { i, label ->
                        FilterChip(
                            selected = mode == i,
                            onClick = {
                                vm.updateSettings { it.copy(suggestTasks = i != 0, autoAddTasks = i == 2 || (i == 0 && it.autoAddTasks)) }
                                if (i != 0) onRequestNotifications()
                            },
                            label = { Text(label) },
                        )
                    }
                }
                if (settings.suggestTasks) {
                    Text(
                        if (settings.autoAddTasks) "Only notifications that clearly need action are added by themselves (each with a \"Not a task\" button). Unclear ones ask first; past events, receipts, logins and promotions are skipped."
                        else "You'll get a notification with an Add task button for notifications that look actionable.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("How picky", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskSensitivity.entries.forEach { level ->
                            FilterChip(
                                selected = TaskSensitivity.from(settings.taskSensitivity) == level,
                                onClick = { vm.updateSettings { it.copy(taskSensitivity = level.name) } },
                                label = { Text(level.label) },
                            )
                        }
                    }
                    Text(
                        when (TaskSensitivity.from(settings.taskSensitivity)) {
                            TaskSensitivity.STRICT -> "Fewest tasks: only clear appointments, deadlines and requests with a date."
                            TaskSensitivity.BALANCED -> "Recommended: clear tasks are added; borderline ones ask first."
                            TaskSensitivity.RELAXED -> "More tasks: most notifications with a future date are picked up."
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    TextButton(onClick = {
                        vm.repo.forgetLearning()
                        android.widget.Toast.makeText(ctx, "Forgot what it learned from your choices", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text("Reset what it learned per app") }
                }
                Spacer(Modifier.height(12.dp))
                Text("Default reminders for new tasks", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.remindDayBefore,
                        onClick = { vm.updateSettings { it.copy(remindDayBefore = !it.remindDayBefore) } },
                        label = { Text("1 day before") },
                    )
                    FilterChip(
                        selected = settings.remindHourBefore,
                        onClick = { vm.updateSettings { it.copy(remindHourBefore = !it.remindHourBefore) } },
                        label = { Text("1 hour before") },
                    )
                }
                if (!canNotify) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "⚠️ Notifications are off for this app, so reminders can't be shown.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(onClick = {
                        onRequestNotifications()
                        ctx.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }) { Text("Allow notifications") }
                }
                if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Reminders may arrive a few minutes late. Allow \"Alarms & reminders\" for on-the-minute reminders.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) { Text("Allow precise reminders") }
                }
            }
        }

        item {
            SectionCard("Home-screen widget", subtitle = "Long-press your home screen → Widgets → Notification Organizer. Long-press the widget to resize it.") {
                WidgetStyleEditor(
                    theme = WidgetTheme.from(settings.widgetTheme),
                    opacity = settings.widgetOpacity,
                ) { theme, opacity ->
                    vm.updateSettings { it.copy(widgetTheme = theme.name, widgetOpacity = opacity) }
                }
            }
        }

        item {
            SectionCard("Privacy") {
                ToggleRow(
                    "🔒  App lock",
                    "Require your fingerprint (or screen lock) to open the app.",
                    settings.appLock,
                ) { on -> onAppLockChange(on) }
                if (settings.appLock) {
                    Spacer(Modifier.height(12.dp))
                    Text("Lock again", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Immediately", 60 to "After 1 min", 300 to "After 5 min").forEach { (sec, label) ->
                            FilterChip(
                                selected = settings.lockGraceSeconds == sec,
                                onClick = { vm.updateSettings { it.copy(lockGraceSeconds = sec) } },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard("Focus hours") {
                Text(
                    "Used for the focus score and quiet-stretch insight.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                HourStepper("Start", settings.focus.startHour, 0..(settings.focus.endHour - 1)) { h ->
                    vm.updateSettings { it.copy(focus = FocusWindow(h, it.focus.endHour)) }
                }
                HourStepper("End", settings.focus.endHour, (settings.focus.startHour + 1)..24) { h ->
                    vm.updateSettings { it.copy(focus = FocusWindow(it.focus.startHour, h)) }
                }
            }
        }

        item {
            SectionCard("Keep history for") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 14, 30, 90).forEach { d ->
                        FilterChip(
                            selected = settings.retentionDays == d,
                            onClick = { vm.updateSettings { it.copy(retentionDays = d) } },
                            label = { Text("$d days") },
                        )
                    }
                }
            }
        }

        if (state.appPrefs.isNotEmpty()) {
            item {
                SectionCard(contentPadding = 6.dp) {
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp)) {
                        Text("Apps", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Pin a category for an app, or stop recording it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.appPrefs.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(
                            Modifier.padding(start = 66.dp, end = 12.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        AppRow(p, vm)
                    }
                }
            }
        }

        item {
            SectionCard("Data") {
                Text(
                    "All data is stored only on this device and never uploaded.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmClear = true }) { Text("Delete all recorded notifications") }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Delete everything?") },
        text = { Text("This removes all recorded notifications. App settings are kept.") },
        confirmButton = { TextButton(onClick = { vm.clearAll(); confirmClear = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HourStepper(label: String, hour: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange(hour - 1) }, enabled = hour - 1 in range) { Icon(Icons.Default.Remove, "Earlier") }
        Text(if (hour == 24) "Midnight" else InsightEngine.formatHour(hour), modifier = Modifier.width(80.dp), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = { onChange(hour + 1) }, enabled = hour + 1 in range) { Icon(Icons.Default.Add, "Later") }
    }
}

@Composable
private fun AppRow(p: AppPref, vm: MainViewModel) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(p.packageName, p.categoryOverride, size = 38.dp, showBadge = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                p.appLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1,
                color = if (p.ignored) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Box {
                Surface(
                    onClick = { menu = true }, shape = CircleShape,
                    color = (p.categoryOverride?.color ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.12f),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        (p.categoryOverride?.let { "${it.emoji} ${it.label}" } ?: "✨ Auto category") + "  ▾",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("✨ Auto category") }, onClick = { vm.setAppCategory(p, null); menu = false })
                    Category.entries.forEach { c ->
                        DropdownMenuItem(text = { Text("${c.emoji} ${c.label}") }, onClick = { vm.setAppCategory(p, c); menu = false })
                    }
                }
            }
        }
        Switch(checked = !p.ignored, onCheckedChange = { vm.setAppIgnored(p, !it) })
    }
}
