package com.notificationorganizer.domain

data class NotificationRecord(
    val id: Long = 0,
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val text: String?,
    val postedAt: Long,
    val category: Category,
    val systemCategory: String? = null,
    val isDone: Boolean = false,
    val isStarred: Boolean = false,
) {
    /** Messages, work, finance and calendar items are the ones worth acting on. */
    val isActionable: Boolean
        get() = category == Category.MESSAGES || category == Category.WORK ||
            category == Category.FINANCE || category == Category.CALENDAR || isStarred
}

data class AppPref(
    val packageName: String,
    val appLabel: String,
    val categoryOverride: Category?,
    val ignored: Boolean,
)

data class AppCount(val packageName: String, val appLabel: String, val count: Int, val topCategory: Category)

data class DaySummary(
    val total: Int,
    val byCategory: List<Pair<Category, Int>>,
    val topApps: List<AppCount>,
    val hourly: IntArray,
    val distractionCount: Int,
    val focusScore: Int,
    val focusLabel: String,
    val longestQuietMinutes: Int,
    val interruptionsPerFocusHour: Double,
    val actionableTotal: Int,
    val actionableDone: Int,
    val lateNightCount: Int,
)

enum class SuggestionKind { MUTE, BATCH, FOCUS, SLEEP, TREND, POSITIVE, ACTION }

data class Suggestion(
    val kind: SuggestionKind,
    val title: String,
    val detail: String,
    val packageName: String? = null,
)

data class FocusWindow(val startHour: Int = 9, val endHour: Int = 18) {
    val hours: Int get() = (endHour - startHour).coerceAtLeast(1)
    operator fun contains(hour: Int) = hour in startHour until endHour
}
