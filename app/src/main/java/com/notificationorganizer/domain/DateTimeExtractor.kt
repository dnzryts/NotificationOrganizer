package com.notificationorganizer.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** A date/time found in a notification. [hasTime] is false for day-only mentions ("tomorrow", "5 Jan"). */
data class DetectedTime(
    val at: LocalDateTime,
    val hasTime: Boolean,
    val matched: String,
    /** False for a bare time ("at 3pm") or "in N minutes/hours". */
    val hasDate: Boolean = true,
)

/**
 * Finds the first future date/time mentioned in free text, e.g.
 * "tomorrow at 3pm", "Mon 10:30am", "5 Jan", "15/01/2027", "1530hrs on 2 Jan", "in 2 hours".
 * Dates are read day-first (Singapore style). Pure JVM code, unit tested.
 */
object DateTimeExtractor {

    private const val MONTHS =
        "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private const val ORD = "(?:st|nd|rd|th)?"

    private val relDuration = Regex("""\bin\s+(\d{1,3}|an?|one|two|three|four|five|six|ten|fifteen|thirty)\s*(minutes?|mins?|hours?|hrs?|days?)\b""")
    private val isoDate = Regex("""\b(20\d{2})-(\d{1,2})-(\d{1,2})\b""")
    private val slashDate = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2}|\d{4}))?\b""")
    private val dotDate = Regex("""\b(\d{1,2})\.(\d{1,2})\.(\d{4})\b""")
    private val dayMonth = Regex("""\b(\d{1,2})$ORD\s+$MONTHS\b\.?(?:,?\s+(20\d{2}))?""")
    private val monthDay = Regex("""\b$MONTHS\.?\s+(\d{1,2})$ORD\b(?:,?\s+(20\d{2}))?""")
    private val relDay = Regex("""\b(day after tomorrow|today|tonight|tomorrow|tmrw|tmr|tomoro)\b""")
    private val weekdayFull = Regex("""\b(?:(next|this|coming)\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b""")
    private val weekdayShort = Regex("""\b(next|this|coming|on|by)\s+(mon|tues?|wed|thur?s?|fri|sat|sun)\b""")

    private val time12 = Regex("""\b(\d{1,2})(?:[:.](\d{2}))?\s*(a\.?m\.?|p\.?m\.?)(?![a-z])""")
    private val time24 = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val timeHrs = Regex("""\b([01]\d|2[0-3])([0-5]\d)\s*(?:hrs|hr|h)\b""")
    private val timeWord = Regex("""\b(noon|midday|midnight)\b""")
    private val atHour = Regex("""\bat\s+(\d{1,2})(?![\d%:./a-z])""")

    private val futureCue = Regex(
        """\b(tomorrow|tmrw?|next|will|starts?|starting|begins?|see you|meet|meeting|appointment|remind(er)?|due|by|until|later|scheduled|upcoming|let'?s|shall|can we|join|dinner|lunch|call)\b"""
    )

    private val numberWords = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "ten" to 10, "fifteen" to 15, "thirty" to 30,
    )

    private data class Hit<T>(val value: T, val start: Int, val text: String)

    fun extract(text: String?, now: LocalDateTime): DetectedTime? {
        if (text.isNullOrBlank()) return null
        val t = text.lowercase()

        relDuration.find(t)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: numberWords[m.groupValues[1]] ?: return@let
            val unit = m.groupValues[2]
            return when {
                unit.startsWith("day") -> DetectedTime(now.toLocalDate().plusDays(n.toLong()).atTime(9, 0), false, m.value)
                unit.startsWith("h") -> DetectedTime(now.plusHours(n.toLong()).withSecond(0).withNano(0), true, m.value, hasDate = false)
                else -> DetectedTime(now.plusMinutes(n.toLong()).withSecond(0).withNano(0), true, m.value, hasDate = false)
            }
        }

        val today = now.toLocalDate()
        val date = findDate(t, today)
        val time = findTime(t)

        val result = when {
            date != null && time != null -> DetectedTime(date.value.atTime(time.value), true, joined(date, time))
            date != null -> {
                val defaultTime = if (date.text.contains("tonight")) LocalTime.of(20, 0) else LocalTime.of(9, 0)
                DetectedTime(date.value.atTime(defaultTime), false, date.text)
            }
            time != null -> {
                // A bare time is often a timestamp of something that already happened
                // ("You logged in at 10:06 am"). Only treat it as a plan with future wording,
                // or when it is comfortably ahead (an hour+), e.g. "see you at 7".
                val future = futureCue.containsMatchIn(t)
                var at = today.atTime(time.value)
                if (at.isBefore(now)) {
                    if (!future) return null
                    at = at.plusDays(1)
                } else if (!future && at.isBefore(now.plusHours(1))) {
                    return null
                }
                DetectedTime(at, true, time.text, hasDate = false)
            }
            else -> return null
        }
        // Only the future is useful for tasks and reminders.
        if (result.hasTime && result.at.isBefore(now)) return null
        if (!result.hasTime && result.at.toLocalDate().isBefore(today)) return null
        return result
    }

    private fun joined(a: Hit<*>, b: Hit<*>) =
        if (a.start <= b.start) "${a.text} ${b.text}" else "${b.text} ${a.text}"

    // ---------------------------------------------------------------- dates

    private fun findDate(t: String, today: LocalDate): Hit<LocalDate>? {
        val hits = mutableListOf<Hit<LocalDate>>()

        isoDate.findAll(t).forEach { m ->
            safeDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
                ?.let { hits += Hit(it, m.range.first, m.value) }
        }
        (slashDate.findAll(t) + dotDate.findAll(t)).forEach { m ->
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
            dayMonthYear(d, mo, y, today)?.let { hits += Hit(it, m.range.first, m.value) }
        }
        dayMonth.findAll(t).forEach { m ->
            dayMonthYear(m.groupValues[1].toInt(), monthIndex(m.groupValues[2]), m.groupValues[3].toIntOrNull(), today)
                ?.let { hits += Hit(it, m.range.first, m.value) }
        }
        monthDay.findAll(t).forEach { m ->
            dayMonthYear(m.groupValues[2].toInt(), monthIndex(m.groupValues[1]), m.groupValues[3].toIntOrNull(), today)
                ?.let { hits += Hit(it, m.range.first, m.value) }
        }
        relDay.findAll(t).forEach { m ->
            val d = when (m.groupValues[1]) {
                "today", "tonight" -> today
                "day after tomorrow" -> today.plusDays(2)
                else -> today.plusDays(1)
            }
            hits += Hit(d, m.range.first, m.value)
        }
        weekdayFull.findAll(t).forEach { m ->
            hits += Hit(nextWeekday(today, weekday(m.groupValues[2]), m.groupValues[1]), m.range.first, m.value)
        }
        weekdayShort.findAll(t).forEach { m ->
            hits += Hit(nextWeekday(today, weekday(m.groupValues[2]), m.groupValues[1]), m.range.first, m.value)
        }
        return hits.minByOrNull { it.start }
    }

    private fun safeDate(y: Int, m: Int, d: Int): LocalDate? =
        runCatching { LocalDate.of(y, m, d) }.getOrNull()

    /**
     * Without a year: a date in the last ~2 months is a recent past date ("delivered on 30 Dec");
     * an earlier one means next year's ("due 5 Jan" said in December).
     */
    private fun dayMonthYear(d: Int, m: Int, y: Int?, today: LocalDate): LocalDate? {
        if (m !in 1..12 || d !in 1..31) return null
        if (y != null) return safeDate(y, m, d)
        val candidates = listOfNotNull(safeDate(today.year - 1, m, d), safeDate(today.year, m, d), safeDate(today.year + 1, m, d))
        val recentPast = candidates.firstOrNull { !it.isAfter(today) && !it.isBefore(today.minusDays(60)) }
        return recentPast ?: candidates.firstOrNull { !it.isBefore(today) }
    }

    private fun monthIndex(s: String): Int = when (s.take(3)) {
        "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
        "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; else -> 12
    }

    private fun weekday(s: String): DayOfWeek = when (s.take(3)) {
        "mon" -> DayOfWeek.MONDAY; "tue" -> DayOfWeek.TUESDAY; "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY; "fri" -> DayOfWeek.FRIDAY; "sat" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }

    /** "Friday"/"this Friday" = the coming Friday (today counts); "next Friday" = the one after today, never today. */
    private fun nextWeekday(today: LocalDate, dow: DayOfWeek, prefix: String): LocalDate =
        if (prefix == "next") today.with(TemporalAdjusters.next(dow))
        else today.with(TemporalAdjusters.nextOrSame(dow))

    // ---------------------------------------------------------------- times

    private fun findTime(t: String): Hit<LocalTime>? {
        val hits = mutableListOf<Hit<LocalTime>>()
        time12.findAll(t).forEach { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toIntOrNull() ?: 0
            if (h !in 1..12 || min !in 0..59) return@forEach
            val pm = m.groupValues[3].startsWith("p")
            val hour = when {
                h == 12 && !pm -> 0
                h == 12 -> 12
                pm -> h + 12
                else -> h
            }
            hits += Hit(LocalTime.of(hour, min), m.range.first, m.value)
        }
        time24.findAll(t).forEach { m ->
            // Skip "3:30" that is really "3:30pm" (already handled above).
            if (hits.any { it.start == m.range.first }) return@forEach
            hits += Hit(LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()), m.range.first, m.value)
        }
        timeHrs.findAll(t).forEach { m ->
            hits += Hit(LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()), m.range.first, m.value)
        }
        timeWord.findAll(t).forEach { m ->
            hits += Hit(if (m.value == "midnight") LocalTime.of(23, 59) else LocalTime.NOON, m.range.first, m.value)
        }
        if (hits.isEmpty()) {
            // "at 7" with no am/pm: 1–7 is read as evening, 8–12 as morning/noon.
            atHour.find(t)?.let { m ->
                val h = m.groupValues[1].toInt()
                if (h in 1..12) {
                    val hour = if (h <= 7) h + 12 else h
                    hits += Hit(LocalTime.of(hour, 0), m.range.first, m.value)
                }
            }
        }
        return hits.minByOrNull { it.start }
    }
}
