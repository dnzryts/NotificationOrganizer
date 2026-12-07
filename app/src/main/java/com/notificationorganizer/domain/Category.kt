package com.notificationorganizer.domain

/**
 * Buckets every captured notification falls into.
 * [isDistraction] marks categories that usually pull attention away from focused work;
 * the insight engine weighs these more heavily when computing the focus score.
 */
enum class Category(val label: String, val emoji: String, val colorHex: Long, val isDistraction: Boolean) {
    MESSAGES("Messages", "💬", 0xFF1E88E5, false),
    WORK("Work", "💼", 0xFF3949AB, false),
    SOCIAL("Social", "👥", 0xFFD81B60, true),
    FINANCE("Finance", "💳", 0xFF2E7D32, false),
    SHOPPING("Shopping", "🛍️", 0xFFF4511E, true),
    PROMOTIONS("Promotions", "🏷️", 0xFFFB8C00, true),
    NEWS("News", "📰", 0xFF6D4C41, true),
    ENTERTAINMENT("Entertainment", "🎬", 0xFF8E24AA, true),
    TRAVEL("Travel & Delivery", "🚚", 0xFF00897B, false),
    CALENDAR("Calendar & Reminders", "📅", 0xFF5E35B1, false),
    SYSTEM("System", "⚙️", 0xFF546E7A, false),
    OTHER("Other", "🔔", 0xFF757575, false);

    companion object {
        fun fromName(name: String?): Category =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}
