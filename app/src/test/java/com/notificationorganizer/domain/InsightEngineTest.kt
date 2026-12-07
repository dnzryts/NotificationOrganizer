package com.notificationorganizer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class InsightEngineTest {

    private val zone = ZoneId.of("Asia/Singapore")
    private val day = LocalDate.of(2026, 12, 7)
    private val engine = InsightEngine(zone, FocusWindow(9, 18))
    private val endOfDay = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    private var nextId = 1L
    private fun rec(hour: Int, minute: Int, cat: Category, pkg: String = "pkg.${cat.name.lowercase()}", label: String = cat.label) =
        NotificationRecord(
            id = nextId++, key = "k$nextId", packageName = pkg, appLabel = label,
            title = "t", text = "x",
            postedAt = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli(),
            category = cat,
        )

    @Test fun emptyDay() {
        val s = engine.summarize(day, emptyList(), endOfDay)
        assertEquals(0, s.total)
        assertEquals(540, s.longestQuietMinutes) // whole 9–18 window
        assertTrue(engine.suggestions(s, emptyList(), emptyList()).isEmpty())
    }

    @Test fun hourlyAndCategoryCounts() {
        val list = listOf(
            rec(9, 5, Category.MESSAGES), rec(9, 30, Category.SOCIAL), rec(14, 0, Category.SOCIAL), rec(23, 10, Category.NEWS),
        )
        val s = engine.summarize(day, list, endOfDay)
        assertEquals(4, s.total)
        assertEquals(2, s.hourly[9])
        assertEquals(Category.SOCIAL to 2, s.byCategory.first())
        assertEquals(3, s.distractionCount)
        assertEquals(1, s.lateNightCount)
        assertEquals(1, s.actionableTotal)
        // Quiet stretches: 9:00-9:05, 9:05-9:30, 9:30-14:00 (270 min), 14:00-18:00
        assertEquals(270, s.longestQuietMinutes)
    }

    @Test fun noisyDayScoresLowAndSuggestsMute() {
        val list = buildList {
            for (h in 9 until 18) for (m in listOf(0, 15, 30, 45)) add(rec(h, m, Category.PROMOTIONS, "com.shop", "ShopApp"))
        }
        val s = engine.summarize(day, list, endOfDay)
        assertTrue("score was ${s.focusScore}", s.focusScore < 40)
        val sug = engine.suggestions(s, list, listOf(5, 5, 5, 5))
        assertTrue(sug.any { it.kind == SuggestionKind.MUTE && it.packageName == "com.shop" })
        assertTrue(sug.any { it.kind == SuggestionKind.FOCUS })
        assertTrue(sug.any { it.kind == SuggestionKind.TREND })
    }

    @Test fun calmDayIsPositive() {
        val list = listOf(rec(8, 0, Category.MESSAGES), rec(12, 0, Category.WORK), rec(19, 0, Category.MESSAGES),
            rec(20, 0, Category.CALENDAR), rec(21, 0, Category.FINANCE))
        val s = engine.summarize(day, list, endOfDay)
        assertTrue("score was ${s.focusScore}", s.focusScore >= 80)
        val sug = engine.suggestions(s, list, emptyList())
        assertTrue(sug.any { it.kind == SuggestionKind.POSITIVE })
        assertTrue(sug.any { it.kind == SuggestionKind.ACTION })
    }

    @Test fun focusWindowNotStartedYet() {
        val now = day.atTime(7, 0).atZone(zone).toInstant().toEpochMilli()
        val s = engine.summarize(day, listOf(rec(6, 30, Category.MESSAGES)), now)
        assertEquals(-1, s.longestQuietMinutes)
    }

    @Test fun formatHour() {
        assertEquals("12 AM", InsightEngine.formatHour(0))
        assertEquals("9 AM", InsightEngine.formatHour(9))
        assertEquals("12 PM", InsightEngine.formatHour(12))
        assertEquals("6 PM", InsightEngine.formatHour(18))
    }
}
