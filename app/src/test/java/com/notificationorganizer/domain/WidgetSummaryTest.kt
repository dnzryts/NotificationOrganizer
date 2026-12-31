package com.notificationorganizer.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WidgetSummaryTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private fun ms(y: Int, mo: Int, d: Int, h: Int) = LocalDateTime.of(y, mo, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private val now = ms(2026, 12, 31, 12)

    @Test fun countsBuckets() {
        val tasks = listOf(
            TaskItem(id = 1, title = "late yesterday", dueAt = ms(2026, 12, 30, 15)),
            TaskItem(id = 2, title = "earlier today", dueAt = ms(2026, 12, 31, 8)),          // timed + past = overdue
            TaskItem(id = 3, title = "later today", dueAt = ms(2026, 12, 31, 18)),
            TaskItem(id = 4, title = "today, day only", dueAt = ms(2026, 12, 31, 9), hasTime = false), // not overdue
            TaskItem(id = 5, title = "tomorrow", dueAt = ms(2027, 1, 1, 10)),
            TaskItem(id = 6, title = "in 10 days", dueAt = ms(2027, 1, 10, 10)),
            TaskItem(id = 7, title = "someday"),
            TaskItem(id = 8, title = "done", dueAt = ms(2026, 12, 31, 18), done = true),
        )
        val records = listOf(
            NotificationRecord(id = 1, key = "a", packageName = "p", appLabel = "A", title = "t", text = null, postedAt = now, category = Category.MESSAGES),
            NotificationRecord(id = 2, key = "b", packageName = "p", appLabel = "A", title = "t", text = null, postedAt = now, category = Category.MESSAGES, isDone = true),
            NotificationRecord(id = 3, key = "c", packageName = "p", appLabel = "A", title = "t", text = null, postedAt = now, category = Category.PROMOTIONS),
        )
        val s = WidgetSummary.compute(tasks, records, now, zone)
        assertEquals(2, s.overdue)
        assertEquals(2, s.dueToday)
        assertEquals(4, s.critical)
        assertEquals(1, s.dueThisWeek)
        assertEquals(listOf(1L, 2L, 4L, 3L, 5L), s.nextTasks.map { it.id })
        assertEquals(3, s.notificationsToday)
        assertEquals(1, s.needAttention)
    }
}
