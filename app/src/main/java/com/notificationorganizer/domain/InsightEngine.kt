package com.notificationorganizer.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Turns a day's notifications into a dashboard summary, a focus score and suggestions.
 * Pure JVM code (java.time only) so it is fully unit-testable.
 */
class InsightEngine(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val focus: FocusWindow = FocusWindow(),
) {

    fun summarize(day: LocalDate, records: List<NotificationRecord>, now: Long = System.currentTimeMillis()): DaySummary {
        val hourly = IntArray(24)
        records.forEach { hourly[hourOf(it.postedAt)]++ }

        val byCategory = records.groupingBy { it.category }.eachCount()
            .toList().sortedByDescending { it.second }

        val topApps = records.groupBy { it.packageName }.map { (pkg, list) ->
            AppCount(
                packageName = pkg,
                appLabel = list.first().appLabel,
                count = list.size,
                topCategory = list.groupingBy { it.category }.eachCount().maxBy { it.value }.key,
            )
        }.sortedByDescending { it.count }

        val distraction = records.count { it.category.isDistraction }
        val focusRecords = records.filter { hourOf(it.postedAt) in focus && it.category != Category.SYSTEM }

        val weighted = focusRecords.sumOf { if (it.category.isDistraction) 1.5 else 0.6 }
        val perHour = weighted / focus.hours
        val quiet = longestQuietMinutes(day, focusRecords, now)

        var score = 100.0 - perHour * 9.0
        if (quiet >= 90) score += 8 else if (quiet < 30) score -= 8
        val lateNight = records.count { val h = hourOf(it.postedAt); h >= 22 || h < 6 }
        score -= (lateNight * 1.0).coerceAtMost(10.0)
        val focusScore = score.roundToInt().coerceIn(0, 100)

        val actionable = records.filter { it.isActionable }

        return DaySummary(
            total = records.size,
            byCategory = byCategory,
            topApps = topApps,
            hourly = hourly,
            distractionCount = distraction,
            focusScore = focusScore,
            focusLabel = when {
                records.isEmpty() -> "No data yet"
                focusScore >= 80 -> "Deep focus"
                focusScore >= 60 -> "Mostly focused"
                focusScore >= 40 -> "Frequently interrupted"
                else -> "Highly fragmented"
            },
            longestQuietMinutes = quiet,
            interruptionsPerFocusHour = (focusRecords.size.toDouble() / focus.hours * 10).roundToInt() / 10.0,
            actionableTotal = actionable.size,
            actionableDone = actionable.count { it.isDone },
            lateNightCount = lateNight,
        )
    }

    /**
     * @param previousDayTotals totals of the preceding days (most recent first), used for trends.
     */
    fun suggestions(summary: DaySummary, records: List<NotificationRecord>, previousDayTotals: List<Int>): List<Suggestion> {
        if (records.isEmpty()) return emptyList()
        val out = mutableListOf<Suggestion>()

        // 1. Apps that mostly send marketing.
        records.groupBy { it.packageName }.forEach { (pkg, list) ->
            val promo = list.count { it.category == Category.PROMOTIONS }
            if (list.size >= 4 && promo.toDouble() / list.size >= 0.6) {
                out += Suggestion(
                    SuggestionKind.MUTE,
                    "Mute promotions from ${list.first().appLabel}",
                    "$promo of its ${list.size} notifications today were marketing. Turn off its promotional channel in system settings.",
                    pkg,
                )
            }
        }

        // 2. Most distracting app.
        summary.topApps.firstOrNull { it.topCategory.isDistraction && it.count >= 8 }?.let { app ->
            if (out.none { it.packageName == app.packageName }) {
                out += Suggestion(
                    SuggestionKind.BATCH,
                    "Batch ${app.appLabel}",
                    "${app.appLabel} interrupted you ${app.count} times. Check it at set times (e.g. 12:00 and 18:00) instead of on every alert.",
                    app.packageName,
                )
            }
        }

        // 3. Peak hour.
        val peakHour = summary.hourly.indices.maxBy { summary.hourly[it] }
        val peakCount = summary.hourly[peakHour]
        if (peakCount >= 8) {
            out += Suggestion(
                SuggestionKind.FOCUS,
                "Busiest hour: ${formatHour(peakHour)}–${formatHour((peakHour + 1) % 24)}",
                "$peakCount notifications arrived in that hour. Avoid scheduling deep work then, or turn on Do Not Disturb.",
            )
        }

        // 4. No long quiet stretch during focus hours.
        if (summary.longestQuietMinutes in 0 until 45 && summary.total >= 15) {
            out += Suggestion(
                SuggestionKind.FOCUS,
                "No 45-minute quiet block today",
                "Your longest uninterrupted stretch between ${formatHour(focus.startHour)} and ${formatHour(focus.endHour)} " +
                    "was ${summary.longestQuietMinutes} min. Try a 50-minute focus session with notifications paused.",
            )
        }

        // 5. Late-night notifications.
        if (summary.lateNightCount >= 5) {
            out += Suggestion(
                SuggestionKind.SLEEP,
                "${summary.lateNightCount} notifications after 10 PM",
                "Turn on Bedtime mode or a Do Not Disturb schedule from 22:00 to 07:00 to protect your sleep.",
            )
        }

        // 6. Social share.
        val social = summary.byCategory.firstOrNull { it.first == Category.SOCIAL }?.second ?: 0
        if (summary.total >= 10 && social.toDouble() / summary.total >= 0.3) {
            out += Suggestion(
                SuggestionKind.BATCH,
                "Social apps are ${(social * 100.0 / summary.total).roundToInt()}% of your notifications",
                "Consider switching likes/follows alerts off and keeping only direct messages.",
            )
        }

        // 7. Trend against recent days.
        val history = previousDayTotals.filter { it > 0 }
        if (history.size >= 3) {
            val avg = history.average()
            val change = (summary.total - avg) / avg
            if (change >= 0.3) {
                out += Suggestion(
                    SuggestionKind.TREND,
                    "${(change * 100).roundToInt()}% more notifications than usual",
                    "Today: ${summary.total} vs a recent average of ${avg.roundToInt()}. Check the top apps list for what changed.",
                )
            } else if (change <= -0.3) {
                out += Suggestion(
                    SuggestionKind.POSITIVE,
                    "${(-change * 100).roundToInt()}% quieter than usual",
                    "Today: ${summary.total} vs a recent average of ${avg.roundToInt()}. Whatever you changed is working.",
                )
            }
        }

        // 8. Open action items.
        val pending = summary.actionableTotal - summary.actionableDone
        if (pending > 0) {
            out += Suggestion(
                SuggestionKind.ACTION,
                "$pending item${if (pending == 1) "" else "s"} may need a reply or action",
                "Messages, work, finance and calendar notifications are collected in the Today tab. Tick them off as you handle them.",
            )
        }

        if (summary.focusScore >= 80 && summary.total >= 5) {
            out += Suggestion(
                SuggestionKind.POSITIVE,
                "Great focus day — score ${summary.focusScore}",
                "Few interruptions during your focus hours. Keep the same notification setup.",
            )
        }
        return out
    }

    fun hourOf(epochMillis: Long): Int = Instant.ofEpochMilli(epochMillis).atZone(zone).hour

    private fun longestQuietMinutes(day: LocalDate, focusRecords: List<NotificationRecord>, now: Long): Int {
        val midnight = day.atStartOfDay(zone)
        val start = midnight.plusHours(focus.startHour.toLong()).toInstant().toEpochMilli()
        val windowEnd = midnight.plusHours(focus.endHour.toLong()).toInstant().toEpochMilli()
        val end = minOf(windowEnd, now)
        if (end <= start) return -1 // focus window hasn't started yet
        val times = focusRecords.map { it.postedAt }.filter { it in start..end }.sorted()
        var prev = start
        var longest = 0L
        for (t in times) {
            longest = maxOf(longest, t - prev)
            prev = t
        }
        longest = maxOf(longest, end - prev)
        return (longest / 60_000).toInt()
    }

    companion object {
        fun formatHour(h: Int): String = when {
            h == 0 -> "12 AM"
            h < 12 -> "$h AM"
            h == 12 -> "12 PM"
            else -> "${h - 12} PM"
        }
    }
}
