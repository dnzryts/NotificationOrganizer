package com.notificationorganizer.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.notificationorganizer.domain.ReminderKind
import com.notificationorganizer.domain.Reminders
import com.notificationorganizer.domain.TaskItem

/** Schedules the "1 day before" / "1 hour before" alarms for a task. */
object ReminderScheduler {

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun schedule(context: Context, task: TaskItem) {
        cancel(context, task.id)
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = canScheduleExact(context)
        Reminders.forTask(task, System.currentTimeMillis()).forEach { r ->
            val pi = pendingIntent(context, task.id, r.kind)
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pi) // may arrive a few minutes late
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pi)
            }
        }
    }

    /** Re-fire one reminder later (the "Snooze 15 min" button). */
    fun snooze(context: Context, taskId: Long, kind: ReminderKind, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context, taskId, kind)
        try {
            if (canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(context: Context, taskId: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        ReminderKind.entries.forEach { am.cancel(pendingIntent(context, taskId, it)) }
    }

    private fun pendingIntent(context: Context, taskId: Long, kind: ReminderKind): PendingIntent {
        val intent = Intent(context, TaskReceiver::class.java)
            .setAction(TaskReceiver.ACTION_REMIND)
            .putExtra(TaskReceiver.EXTRA_TASK_ID, taskId)
            .putExtra(TaskReceiver.EXTRA_KIND, kind.code)
        return PendingIntent.getBroadcast(
            context, (taskId * 2 + kind.code).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
