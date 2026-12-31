package com.notificationorganizer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private val h = 3_600_000L
    private val now = 1_000_000_000_000L

    @Test fun timedTaskGetsDayAndHourBefore() {
        val due = now + 48 * h
        val r = Reminders.forTask(TaskItem(title = "x", dueAt = due), now)
        assertEquals(listOf(Reminder(ReminderKind.DAY_BEFORE, due - 24 * h), Reminder(ReminderKind.HOUR_BEFORE, due - h)), r)
    }

    @Test fun pastRemindersDropped() {
        val due = now + 5 * h // day-before already passed
        val r = Reminders.forTask(TaskItem(title = "x", dueAt = due), now)
        assertEquals(listOf(Reminder(ReminderKind.HOUR_BEFORE, due - h)), r)
    }

    @Test fun dayOnlyTaskRemindsMorningOf() {
        val due = now + 30 * h
        val r = Reminders.forTask(TaskItem(title = "x", dueAt = due, hasTime = false), now)
        assertEquals(due, r.last().at)
    }

    @Test fun respectsToggles_doneAndUndated() {
        val due = now + 48 * h
        assertEquals(1, Reminders.forTask(TaskItem(title = "x", dueAt = due, remindDayBefore = false), now).size)
        assertTrue(Reminders.forTask(TaskItem(title = "x", dueAt = due, done = true), now).isEmpty())
        assertTrue(Reminders.forTask(TaskItem(title = "x"), now).isEmpty())
    }
}
