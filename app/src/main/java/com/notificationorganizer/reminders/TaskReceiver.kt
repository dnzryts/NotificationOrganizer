package com.notificationorganizer.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notificationorganizer.data.NotificationRepository
import com.notificationorganizer.domain.ReminderKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles reminder alarms, the buttons on the app's own notifications,
 * and re-scheduling reminders after a reboot, app update or clock change.
 */
class TaskReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val repo = NotificationRepository.get(app)
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_REMIND -> {
                        val task = repo.task(intent.getLongExtra(EXTRA_TASK_ID, -1))
                        val kind = ReminderKind.entries.firstOrNull { it.code == intent.getIntExtra(EXTRA_KIND, -1) }
                        if (task != null && !task.done && kind != null) TaskNotifier.showReminder(app, task, kind)
                    }
                    ACTION_DONE -> {
                        val id = intent.getLongExtra(EXTRA_TASK_ID, -1)
                        repo.task(id)?.let { repo.saveTask(it.copy(done = true)) }
                        TaskNotifier.cancel(app, TaskNotifier.reminderNotificationId(id))
                    }
                    ACTION_SNOOZE -> {
                        val id = intent.getLongExtra(EXTRA_TASK_ID, -1)
                        val kind = ReminderKind.entries.firstOrNull { it.code == intent.getIntExtra(EXTRA_KIND, -1) } ?: ReminderKind.HOUR_BEFORE
                        ReminderScheduler.snooze(app, id, kind, System.currentTimeMillis() + 15 * 60_000L)
                        TaskNotifier.cancel(app, TaskNotifier.reminderNotificationId(id))
                    }
                    ACTION_ADD_FROM_NOTIFICATION -> {
                        val recordId = intent.getLongExtra(EXTRA_RECORD_ID, -1)
                        val notifId = TaskNotifier.suggestionNotificationId(recordId)
                        val task = repo.createTaskFromRecord(recordId)
                        if (task != null) TaskNotifier.showConfirmation(app, notifId, task) else TaskNotifier.cancel(app, notifId)
                    }
                    ACTION_UNDO_AUTO -> {
                        val id = intent.getLongExtra(EXTRA_TASK_ID, -1)
                        repo.task(id)?.let { repo.deleteTask(it) }
                        TaskNotifier.cancel(app, TaskNotifier.autoAddedNotificationId(id))
                    }
                    ACTION_DISMISS -> TaskNotifier.cancel(app, intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> repo.rescheduleAll()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        const val ACTION_REMIND = "com.notificationorganizer.REMIND"
        const val ACTION_DONE = "com.notificationorganizer.TASK_DONE"
        const val ACTION_SNOOZE = "com.notificationorganizer.TASK_SNOOZE"
        const val ACTION_ADD_FROM_NOTIFICATION = "com.notificationorganizer.ADD_TASK"
        const val ACTION_DISMISS = "com.notificationorganizer.DISMISS"
        const val ACTION_UNDO_AUTO = "com.notificationorganizer.UNDO_AUTO_TASK"

        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_KIND = "kind"
        const val EXTRA_RECORD_ID = "record_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }
}
