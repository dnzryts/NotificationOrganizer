package com.notificationorganizer.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.notificationorganizer.MainActivity
import com.notificationorganizer.R
import com.notificationorganizer.domain.DetectedTime
import com.notificationorganizer.domain.NotificationRecord
import com.notificationorganizer.domain.ReminderKind
import com.notificationorganizer.domain.TaskItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Posts the app's own notifications: task reminders and "add this as a task?" suggestions. */
object TaskNotifier {
    private const val CH_REMINDERS = "task_reminders"
    private const val CH_SUGGESTIONS = "task_suggestions"
    private const val ACCENT = 0xFF4338CA.toInt()

    fun reminderNotificationId(taskId: Long) = (100_000 + taskId).toInt()
    fun suggestionNotificationId(recordId: Long) = (500_000 + recordId % 400_000).toInt()

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDERS, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders 1 day and 1 hour before a task is due"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SUGGESTIONS, "Task suggestions", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Offers to turn notifications that mention a date or time into tasks"
            }
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun openTasks(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TASKS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun action(context: Context, action: String, requestCode: Int, extras: Intent.() -> Unit): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, TaskReceiver::class.java).setAction(action).apply(extras),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun describe(epoch: Long, hasTime: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val dt = Instant.ofEpochMilli(epoch).atZone(zone)
        val today = LocalDate.now(zone)
        val day = when (dt.toLocalDate()) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            else -> if (dt.year == today.year) dt.format(DateTimeFormatter.ofPattern("EEE d MMM"))
            else dt.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy"))
        }
        return if (hasTime) "$day, ${dt.format(DateTimeFormatter.ofPattern("h:mm a"))}" else day
    }

    fun showReminder(context: Context, task: TaskItem, kind: ReminderKind) {
        if (!canPost(context)) return
        ensureChannels(context)
        val due = task.dueAt ?: return
        val whenText = when (kind) {
            ReminderKind.DAY_BEFORE -> "Due tomorrow"
            ReminderKind.HOUR_BEFORE -> if (task.hasTime) "Due in 1 hour" else "Due today"
        }
        val body = buildString {
            append(describe(due, task.hasTime))
            task.sourceAppLabel?.let { append(" · from $it") }
            task.notes?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
        }
        val id = reminderNotificationId(task.id)
        val n = NotificationCompat.Builder(context, CH_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ACCENT)
            .setContentTitle("⏰ $whenText: ${task.title}")
            .setContentText(describe(due, task.hasTime))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openTasks(context, id))
            .addAction(0, "Mark done", action(context, TaskReceiver.ACTION_DONE, id) { putExtra(TaskReceiver.EXTRA_TASK_ID, task.id) })
            .addAction(0, "Snooze 15 min", action(context, TaskReceiver.ACTION_SNOOZE, id + 1) {
                putExtra(TaskReceiver.EXTRA_TASK_ID, task.id)
                putExtra(TaskReceiver.EXTRA_KIND, kind.code)
            })
            .build()
        post(context, id, n)
    }

    fun showSuggestion(context: Context, record: NotificationRecord, detected: DetectedTime, dueAt: Long, why: String? = null) {
        if (!canPost(context)) return
        ensureChannels(context)
        val id = suggestionNotificationId(record.id)
        val title = record.title?.takeIf { it.isNotBlank() } ?: record.appLabel
        val n = NotificationCompat.Builder(context, CH_SUGGESTIONS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ACCENT)
            .setContentTitle("📅 Add to tasks? ${describe(dueAt, detected.hasTime)}")
            .setContentText("$title — ${record.appLabel}")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$title\n${record.text.orEmpty().take(200)}\n\n" + (why?.let { "Why: $it\n" } ?: "") +
                        "You'll be reminded 1 day and 1 hour before."
                )
            )
            .setAutoCancel(true)
            .setContentIntent(openTasks(context, id))
            .addAction(0, "Add task", action(context, TaskReceiver.ACTION_ADD_FROM_NOTIFICATION, id) {
                putExtra(TaskReceiver.EXTRA_RECORD_ID, record.id)
            })
            .addAction(0, "Not now", action(context, TaskReceiver.ACTION_DISMISS, id + 1) {
                putExtra(TaskReceiver.EXTRA_NOTIFICATION_ID, id)
            })
            .build()
        post(context, id, n)
    }

    fun autoAddedNotificationId(taskId: Long) = (900_000 + taskId % 90_000).toInt()

    /** "Task added automatically" with Undo and Edit. */
    fun showAutoAdded(context: Context, task: TaskItem, why: String? = null) {
        if (!canPost(context)) return
        ensureChannels(context)
        val id = autoAddedNotificationId(task.id)
        val whenText = task.dueAt?.let { describe(it, task.hasTime) } ?: "No date"
        val reminders = listOfNotNull(
            "1 day before".takeIf { task.remindDayBefore },
            (if (task.hasTime) "1 hour before" else "morning of").takeIf { task.remindHourBefore },
        ).joinToString(" & ")
        val edit = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TASKS)
                .putExtra(MainActivity.EXTRA_EDIT_TASK, task.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CH_SUGGESTIONS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ACCENT)
            .setContentTitle("✅ Task added: ${task.title}")
            .setContentText("$whenText${task.sourceAppLabel?.let { " · from $it" } ?: ""}")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$whenText${task.sourceAppLabel?.let { " · from $it" } ?: ""}" +
                        (if (reminders.isNotEmpty()) "\nReminders: $reminders" else "") +
                        (why?.let { "\nWhy: $it" } ?: "")
                )
            )
            .setAutoCancel(true)
            .setContentIntent(edit)
            .addAction(0, "Not a task", action(context, TaskReceiver.ACTION_UNDO_AUTO, id) {
                putExtra(TaskReceiver.EXTRA_TASK_ID, task.id)
            })
            .addAction(0, "Edit", edit)
            .build()
        post(context, id, n)
    }

    fun showConfirmation(context: Context, notificationId: Int, task: TaskItem) {
        if (!canPost(context)) return
        ensureChannels(context)
        val n = NotificationCompat.Builder(context, CH_SUGGESTIONS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ACCENT)
            .setContentTitle("✅ Task added: ${task.title}")
            .setContentText(task.dueAt?.let { describe(it, task.hasTime) + " · reminders set" } ?: "Saved to Tasks")
            .setContentIntent(openTasks(context, notificationId))
            .setAutoCancel(true)
            .setTimeoutAfter(5_000)
            .build()
        post(context, notificationId, n)
    }

    fun cancel(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)

    @SuppressLint("MissingPermission") // checked in canPost(); SecurityException caught below
    private fun post(context: Context, id: Int, n: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
            // Notification permission revoked; nothing to do.
        }
    }
}
