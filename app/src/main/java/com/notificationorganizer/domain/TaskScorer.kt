package com.notificationorganizer.domain

enum class TaskLikelihood { HIGH, MEDIUM, LOW }

/** How strict auto-tasking is. Thresholds: score ≥ high → add automatically; ≥ medium → ask. */
enum class TaskSensitivity(val label: String, val high: Int, val medium: Int) {
    STRICT("Strict", 60, 40),
    BALANCED("Balanced", 45, 25),
    RELAXED("Relaxed", 30, 15);

    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

data class TaskScore(val score: Int, val likelihood: TaskLikelihood, val reasons: List<String>)

/**
 * Decides whether a notification really needs a task + reminder.
 * Looks for a future date, action words ("appointment", "due", "meet"), requests ("can you…"),
 * the kind of app, and how you've treated tasks from that app before. Past events, receipts,
 * logins/security alerts and promotions score low. Pure Kotlin, unit tested.
 */
object TaskScorer {

    private fun words(vararg w: String) = Regex("""\b(${w.joinToString("|")})\b""")

    private val action = words(
        "appointment", "appt", "meeting", "meet", "interview", "deadline", "due", "submit", "submission",
        "renew", "renewal", "expires?", "expiry", "flight", "boarding", "check-?in", "reservation", "booking",
        "webinar", "class", "exam", "event", "rsvp", "remind(er)?", "don'?t forget", "pick ?up", "collect",
        "out for delivery", "delivery (on|by|scheduled|between)", "arriving (on|tomorrow)", "dinner", "lunch",
        "call me", "standup", "stand-up", "review", "presentation", "bill", "pay by", "payment due", "follow up",
        "party", "birthday", "doctor", "dentist", "clinic", "vaccination", "test", "workshop", "training",
    )
    private val request = words(
        "can you", "could you", "can we", "please", "pls", "plz", "need you to", "let'?s", "shall we",
        "will you", "are you free", "let me know", "confirm", "rsvp",
    )
    private val pastOrReceipt = words(
        "logged in", "log ?in", "signed in", "sign-?in", "new device", "password", "verification code", "otp",
        "one-time", "security alert", "was delivered", "has been delivered", "delivered", "completed", "successful(ly)?",
        "received", "paid", "transferred", "debited", "credited", "refund(ed)?", "has been sent", "you sent",
        "was sent", "cancell?ed", "missed call", "screenshot", "backed up", "updated", "installed", "downloaded",
    )

    private val categoryWeight = mapOf(
        Category.CALENDAR to 20, Category.WORK to 10, Category.MESSAGES to 5, Category.TRAVEL to 5,
        Category.FINANCE to 0, Category.OTHER to -5,
        Category.SOCIAL to -30, Category.PROMOTIONS to -40, Category.SHOPPING to -25, Category.NEWS to -40,
        Category.ENTERTAINMENT to -40, Category.SYSTEM to -40,
    )

    /**
     * @param appBias learned adjustment for the source app, from your past keep/discard choices (−30…+20).
     */
    fun score(
        title: String?,
        text: String?,
        category: Category,
        detected: DetectedTime?,
        appBias: Int = 0,
        sensitivity: TaskSensitivity = TaskSensitivity.BALANCED,
    ): TaskScore {
        if (detected == null) return TaskScore(0, TaskLikelihood.LOW, listOf("No future date or time"))
        val t = "${title.orEmpty()} ${text.orEmpty()}".lowercase()
        var score = 0
        val reasons = mutableListOf<String>()

        if (detected.hasDate) { score += 25; reasons += "Mentions a date (“${detected.matched.trim()}”)" }
        else { score += 5; reasons += "Mentions a time (“${detected.matched.trim()}”)" }
        if (detected.hasTime) score += 5

        action.find(t)?.let { score += 30; reasons += "Sounds like something to do (“${it.value}”)" }
        request.find(t)?.let { score += 15; reasons += "Asks you for something (“${it.value}”)" }
        pastOrReceipt.find(t)?.let { score -= 50; reasons += "Reports something that already happened (“${it.value}”)" }

        val cw = categoryWeight[category] ?: 0
        score += cw
        when {
            cw >= 10 -> reasons += "${category.label} notifications are often actionable"
            cw <= -25 -> reasons += "${category.label} notifications are rarely tasks"
        }
        if (appBias != 0) {
            score += appBias
            reasons += if (appBias > 0) "You usually keep tasks from this app" else "You often discard tasks from this app"
        }

        val likelihood = when {
            score >= sensitivity.high -> TaskLikelihood.HIGH
            score >= sensitivity.medium -> TaskLikelihood.MEDIUM
            else -> TaskLikelihood.LOW
        }
        return TaskScore(score.coerceIn(0, 100), likelihood, reasons)
    }

    /** Learned bias from how many tasks from an app you kept (completed) vs discarded. */
    fun appBias(kept: Int, discarded: Int): Int = when {
        discarded >= 2 && discarded > kept * 2 -> -30
        discarded >= 1 && discarded > kept -> -15
        kept >= 2 && kept > discarded * 2 -> 20
        kept >= 1 && kept > discarded -> 10
        else -> 0
    }
}
