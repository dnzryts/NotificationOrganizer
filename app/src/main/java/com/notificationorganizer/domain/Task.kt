package com.notificationorganizer.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class TaskItem(
    val id: Long = 0,
    val title: String,
    val notes: String? = null,
    /** Epoch millis; null for tasks without a date. */
    val dueAt: Long? = null,
    /** False when only a day was given (due time is then 9:00 AM). */
    val hasTime: Boolean = true,
    val remindDayBefore: Boolean = true,
    val remindHourBefore: Boolean = true,
    val sourceNotificationId: Long? = null,
    val sourcePackage: String? = null,
    val sourceAppLabel: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val done: Boolean = false,
)

enum class ReminderKind(val code: Int) { DAY_BEFORE(0), HOUR_BEFORE(1) }

data class Reminder(val kind: ReminderKind, val at: Long)

object Reminders {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    /**
     * When to remind for a task. Timed tasks: 1 day and 1 hour before.
     * Day-only tasks (due 9:00 AM): the morning before, and the morning of (at the due time).
     * Reminders already in the past are dropped.
     */
    fun forTask(task: TaskItem, now: Long): List<Reminder> {
        val due = task.dueAt ?: return emptyList()
        if (task.done) return emptyList()
        val list = mutableListOf<Reminder>()
        if (task.remindDayBefore) list += Reminder(ReminderKind.DAY_BEFORE, due - DAY)
        if (task.remindHourBefore) list += Reminder(ReminderKind.HOUR_BEFORE, if (task.hasTime) due - HOUR else due)
        return list.filter { it.at > now }
    }

    fun label(kind: ReminderKind, hasTime: Boolean): String = when (kind) {
        ReminderKind.DAY_BEFORE -> "1 day before"
        ReminderKind.HOUR_BEFORE -> if (hasTime) "1 hour before" else "Morning of"
    }

    fun fromDetected(d: DetectedTime, zone: ZoneId): Pair<Long, Boolean> =
        d.at.atZone(zone).toInstant().toEpochMilli() to d.hasTime

    fun toLocal(epoch: Long, zone: ZoneId): LocalDateTime = Instant.ofEpochMilli(epoch).atZone(zone).toLocalDateTime()
}
