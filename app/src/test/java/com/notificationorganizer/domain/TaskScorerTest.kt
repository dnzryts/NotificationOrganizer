package com.notificationorganizer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TaskScorerTest {
    // Thursday 31 Dec 2026, 10:00
    private val now = LocalDateTime.of(2026, 12, 31, 10, 0)

    private fun likelihood(pkg: String, title: String, text: String, sys: String? = null, bias: Int = 0): TaskLikelihood {
        val cat = Categorizer.categorize(pkg, title, text, sys)
        val d = DateTimeExtractor.extract("$title $text", now)
        return TaskScorer.score(title, text, cat, d, bias).likelihood
    }

    @Test fun realTasksAreHigh() {
        assertEquals(TaskLikelihood.HIGH, likelihood("com.whatsapp", "Mei Ling", "Can we meet tomorrow at 7pm for dinner?"))
        assertEquals(TaskLikelihood.HIGH, likelihood("com.google.android.gm", "Dr Tan Clinic", "Reminder: your appointment is on Monday 10:30am"))
        assertEquals(TaskLikelihood.HIGH, likelihood("com.dbs.sg.dbsmbanking", "DBS", "Your credit card bill of S$520 is due on 15 Jan"))
        assertEquals(TaskLikelihood.HIGH, likelihood("com.microsoft.teams", "Project X", "Design review moved to Friday 3pm"))
    }

    @Test fun pastEventsAndReceiptsAreLow() {
        // The notification from the screenshot.
        assertEquals(TaskLikelihood.LOW, likelihood("com.whatsapp.w4b", "Recent WhatsApp login", "You logged in to WhatsApp on Windows at 10:06 am. Tap to view."))
        assertEquals(TaskLikelihood.LOW, likelihood("com.shopee.sg", "Shopee", "Your parcel was delivered on 30 Dec"))
        assertEquals(TaskLikelihood.LOW, likelihood("com.dbs.sg.dbsmbanking", "DBS", "S$25.00 paid to GRAB on 31 Dec"))
        assertEquals(TaskLikelihood.LOW, likelihood("com.android.mms", "Bank", "Your OTP for login tomorrow is 482913"))
    }

    @Test fun promotionsAreLow() {
        assertEquals(TaskLikelihood.LOW, likelihood("com.lazada.android", "Lazada", "Flash sale starts tomorrow 8pm! Vouchers up to 50% off"))
    }

    @Test fun vagueMentionsAreAskFirstOrLow() {
        val l = likelihood("com.whatsapp", "Jon", "I'll be home tomorrow")
        assertTrue(l == TaskLikelihood.MEDIUM || l == TaskLikelihood.LOW)
    }

    @Test fun learnedAppBiasMovesTheNeedle() {
        val text = "I'll be home tomorrow"
        assertEquals(TaskLikelihood.LOW, likelihood("com.whatsapp", "Jon", text, bias = -30))
        assertEquals(-30, TaskScorer.appBias(kept = 0, discarded = 3))
        assertEquals(20, TaskScorer.appBias(kept = 4, discarded = 1))
        assertEquals(0, TaskScorer.appBias(kept = 1, discarded = 1))
    }

    @Test fun noDateMeansNoTask() {
        assertEquals(TaskLikelihood.LOW, likelihood("com.whatsapp", "Jon", "Can you send me the report?"))
    }
}
