package com.notificationorganizer.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the home-screen widget shows. Pure JVM so it is unit tested. */
data class WidgetSummary(
    val overdue: Int,
    val dueToday: Int,
    val dueThisWeek: Int,
    /** Open tasks soonest first: overdue, then by due time; undated last. */
    val nextTasks: List<TaskItem>,
    val notificationsToday: Int,
    /** Messages, work, finance and calendar notifications not yet ticked off today. */
    val needAttention: Int,
) {
    /** Overdue + due today: the headline number. */
    val critical: Int get() = overdue + dueToday

    companion object {
        fun compute(tasks: List<TaskItem>, todayRecords: List<NotificationRecord>, now: Long, zone: ZoneId): WidgetSummary {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            fun dayOf(t: TaskItem): LocalDate? = t.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            fun isOverdue(t: TaskItem): Boolean {
                val d = dayOf(t) ?: return false
                return d.isBefore(today) || (t.hasTime && t.dueAt!! < now)
            }
            val open = tasks.filter { !it.done }
            val overdue = open.count(::isOverdue)
            val dueToday = open.count { !isOverdue(it) && dayOf(it) == today }
            val week = open.count { t -> !isOverdue(t) && dayOf(t)?.let { it.isAfter(today) && !it.isAfter(today.plusDays(7)) } == true }
            val next = open.sortedWith(compareBy<TaskItem>({ it.dueAt == null }, { it.dueAt ?: Long.MAX_VALUE }, { -it.createdAt }))
            return WidgetSummary(
                overdue = overdue,
                dueToday = dueToday,
                dueThisWeek = week,
                nextTasks = next.take(5),
                notificationsToday = todayRecords.size,
                needAttention = todayRecords.count { it.isActionable && !it.isDone },
            )
        }
    }
}
