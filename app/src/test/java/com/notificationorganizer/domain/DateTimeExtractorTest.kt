package com.notificationorganizer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DateTimeExtractorTest {

    // Thursday 31 Dec 2026, 10:00
    private val now = LocalDateTime.of(2026, 12, 31, 10, 0)
    private fun x(s: String?) = DateTimeExtractor.extract(s, now)
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) = LocalDateTime.of(y, mo, d, h, mi)

    @Test fun tomorrowWithTime() {
        val r = x("Your appointment is tomorrow at 3pm")!!
        assertEquals(at(2027, 1, 1, 15), r.at)
        assertTrue(r.hasTime)
    }

    @Test fun weekdayWithTime() {
        assertEquals(at(2027, 1, 4, 10, 30), x("Team meeting on Monday 10:30am")!!.at)
        // "next" = the soonest one after today (never today itself).
        assertEquals(at(2027, 1, 5, 9), x("Interview next Tuesday 9 AM")!!.at)
        assertEquals(at(2027, 1, 1, 18), x("Drinks on fri 6pm?")!!.at)
    }

    @Test fun dayMonthWithoutTime() {
        val r = x("Credit card payment due 5 Jan")!!
        assertEquals(at(2027, 1, 5, 9), r.at)
        assertFalse(r.hasTime)
    }

    @Test fun numericDatesAreDayFirst() {
        assertEquals(at(2027, 1, 15, 9), x("Renewal due on 15/01/2027")!!.at)
        assertEquals(at(2027, 2, 3, 9), x("Parcel arrives 3/2")!!.at)
    }

    @Test fun monthDayWithOrdinalAndTime() {
        assertEquals(at(2027, 1, 3, 14, 45), x("Reminder: dentist Jan 3rd, 2:45 PM")!!.at)
    }

    @Test fun militaryTimeWithDate() {
        assertEquals(at(2027, 1, 2, 15, 30), x("Flight SQ321 departs 1530hrs on 2 Jan")!!.at)
    }

    @Test fun relativeDurations() {
        assertEquals(at(2026, 12, 31, 12), x("Call me back in 2 hours")!!.at)
        assertEquals(at(2026, 12, 31, 10, 30), x("Your driver arrives in 30 mins")!!.at)
        val d = x("Offer expires in 3 days")!!
        assertEquals(at(2027, 1, 3, 9), d.at)
        assertFalse(d.hasTime)
    }

    @Test fun tonightDefaultsToEvening() {
        assertEquals(at(2026, 12, 31, 20), x("Dinner tonight?")!!.at)
    }

    @Test fun timeOnly() {
        assertEquals(at(2026, 12, 31, 19), x("See you at 7")!!.at)
        // 9am has already passed today, so it means tomorrow.
        assertEquals(at(2027, 1, 1, 9), x("Webinar starts 9am")!!.at)
        assertEquals(at(2026, 12, 31, 16), x("Meeting moved to 16:00")!!.at)
    }

    @Test fun noFalsePositives() {
        assertNull(x("Your OTP is 482913. Do not share it."))
        assertNull(x("Get 50% off at our 12.12 sale"))
        assertNull(x("S$5.30 paid to Kopitiam"))
        assertNull(x("Hello, how are you?"))
        assertNull(x(null))
    }

    @Test fun timestampsOfPastEventsIgnored() {
        // From a real notification: a time that is "now"-ish or past, with no future wording.
        assertNull(x("Recent WhatsApp login. You logged in to WhatsApp on Windows at 10:06 am. Tap to view."))
        assertNull(x("Payment received at 9:15 am"))
        // ...but a past time with future wording means tomorrow.
        assertEquals(at(2027, 1, 1, 9, 15), x("Reminder: standup will start at 9:15 am")!!.at)
    }

    @Test fun pastDatesIgnored() {
        assertNull(x("Event on 2026-12-01 at 3pm"))
        // A recent date without a year is in the past, not next year.
        assertNull(x("Your parcel was delivered on 30 Dec"))
    }

    @Test fun dateWithoutYearRollsToNextYear() {
        assertEquals(at(2027, 12, 25, 9), x("Christmas party 25 Dec 2027")!!.at)
        assertEquals(at(2027, 3, 10, 9), x("Tax filing by March 10")!!.at)
    }
}
