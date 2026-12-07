package com.notificationorganizer.domain

/**
 * Buckets every captured notification falls into.
 * [isDistraction] marks categories that usually pull attention away from focused work;
 * the insight engine weighs these more heavily when computing the focus score.
 */
enum class Category(
    val label: String,
    val emoji: String,
    val colorHex: Long,
    val darkColorHex: Long,
    val isDistraction: Boolean,
) {
    // Colours: validated categorical palette (light / dark steps) for the main eight,
    // muted tones for the low-signal buckets.
    MESSAGES("Messages", "💬", 0xFF257DE0, 0xFF338CED, false),
    WORK("Work", "💼", 0xFF6A4CE2, 0xFF9887EF, false),
    SOCIAL("Social", "👥", 0xFFEE7FAC, 0xFFE24D8B, true),
    FINANCE("Finance", "💳", 0xFF008A17, 0xFF0AAC23, false),
    SHOPPING("Shopping", "🛍️", 0xFFF47230, 0xFFE76624, true),
    PROMOTIONS("Promotions", "🏷️", 0xFFF2A600, 0xFFD28E05, true),
    NEWS("News", "📰", 0xFFEC4647, 0xFFEB6263, true),
    ENTERTAINMENT("Entertainment", "🎬", 0xFF00B894, 0xFF00A888, true),
    TRAVEL("Travel & Delivery", "🚚", 0xFF00838F, 0xFF26A6B5, false),
    CALENDAR("Calendar", "📅", 0xFF8D6E63, 0xFFA1887F, false),
    SYSTEM("System", "⚙️", 0xFF8A8A8A, 0xFF9C9C9C, false),
    OTHER("Other", "🔔", 0xFFB0B0B0, 0xFF7A7A7A, false);

    companion object {
        fun fromName(name: String?): Category =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}
