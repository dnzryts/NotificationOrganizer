package com.notificationorganizer.domain

/**
 * Rule-based categorizer. Pure Kotlin (no Android types) so it can be unit tested.
 *
 * Order of precedence:
 *  1. A category the user pinned for that app.
 *  2. Content signals for "mixed" apps (SMS inboxes, shopping apps) — e.g. an OTP SMS is Finance.
 *  3. A known-package table.
 *  4. The category the posting app declared on the notification (Notification.category).
 *  5. Keywords in title/text.
 *  6. Package-name heuristics ("bank", "wallet", "news", ...).
 */
object Categorizer {

    /** Values of android.app.Notification.CATEGORY_* (kept as literals for testability). */
    private val systemCategoryMap = mapOf(
        "msg" to Category.MESSAGES,
        "call" to Category.MESSAGES,
        "email" to Category.WORK,
        "social" to Category.SOCIAL,
        "promo" to Category.PROMOTIONS,
        "recommendation" to Category.PROMOTIONS,
        "event" to Category.CALENDAR,
        "reminder" to Category.CALENDAR,
        "alarm" to Category.CALENDAR,
        "transport" to Category.ENTERTAINMENT, // media playback controls
        "navigation" to Category.TRAVEL,
        "sys" to Category.SYSTEM,
        "service" to Category.SYSTEM,
        "status" to Category.SYSTEM,
        "err" to Category.SYSTEM,
        "progress" to Category.SYSTEM,
    )

    /** SMS / carrier inboxes: content decides the category. */
    private val smsPackages = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.oneplus.mms",
        "com.miui.mms",
    )

    private val knownPackages: Map<String, Category> = buildMap {
        // Chat
        listOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.facebook.orca", "jp.naver.line.android", "com.tencent.mm", "com.viber.voip",
            "com.discord", "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.android.mms", "com.google.android.dialer", "com.samsung.android.dialer",
        ).forEach { put(it, Category.MESSAGES) }
        // Work & productivity
        listOf(
            "com.Slack", "com.microsoft.teams", "com.google.android.gm", "com.microsoft.office.outlook",
            "us.zoom.videomeetings", "com.atlassian.android.jira.core", "com.asana.app",
            "com.notion.id", "com.trello", "com.github.android", "com.linkedin.android",
            "com.google.android.apps.docs", "com.microsoft.office.officehubrow", "com.lark",
        ).forEach { put(it, Category.WORK) }
        // Social
        listOf(
            "com.instagram.android", "com.facebook.katana", "com.twitter.android", "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill", "com.snapchat.android", "com.reddit.frontpage", "com.pinterest",
            "com.instagram.barcelona", "com.bereal.ft", "com.threads",
        ).forEach { put(it, Category.SOCIAL) }
        // Finance
        listOf(
            "com.dbs.sg.dbsmbanking", "com.dbs.dbspaylah", "com.ocbc.mobile", "com.uob.mighty.app",
            "com.paypal.android.p2pmobile", "com.google.android.apps.walletnfcrel", "com.revolut.revolut",
            "com.wise.android", "com.youtrip.android", "sg.com.trustbank", "com.gxs.bank",
        ).forEach { put(it, Category.FINANCE) }
        // Shopping
        listOf(
            "com.shopee.sg", "com.lazada.android", "com.amazon.mShop.android.shopping", "com.thecarousell.Carousell",
            "com.einnovation.temu", "com.zzkko", "com.alibaba.aliexpresshd", "com.ebay.mobile",
        ).forEach { put(it, Category.SHOPPING) }
        // Travel, rides & delivery
        listOf(
            "com.grabtaxi.passenger", "com.gojek.app", "com.ubercab", "com.global.foodpanda.android",
            "com.deliveroo.orderapp", "com.google.android.apps.maps", "com.booking", "com.airbnb.android",
            "com.agoda.mobile.consumer", "com.singaporeair.krisflyer", "com.tada.passenger",
        ).forEach { put(it, Category.TRAVEL) }
        // News
        listOf(
            "com.google.android.apps.magazines", "com.sph.straitstimes", "com.mediacorp.cnasg",
            "com.nytimes.android", "bbc.mobile.news.ww", "com.cnn.mobile.android.phone", "flipboard.app",
        ).forEach { put(it, Category.NEWS) }
        // Entertainment
        listOf(
            "com.google.android.youtube", "com.netflix.mediaclient", "com.spotify.music",
            "com.disney.disneyplus", "tv.twitch.android.app", "com.amazon.avod.thirdpartyclient",
        ).forEach { put(it, Category.ENTERTAINMENT) }
        // Calendar
        listOf(
            "com.google.android.calendar", "com.samsung.android.calendar", "com.google.android.deskclock",
            "com.google.android.keep", "com.todoist", "com.microsoft.todos", "com.ticktick.task",
        ).forEach { put(it, Category.CALENDAR) }
        // System
        listOf(
            "android", "com.android.systemui", "com.android.vending", "com.google.android.gms",
            "com.android.settings", "com.samsung.android.lool", "com.android.providers.downloads",
            "sg.ndi.sp",
        ).forEach { put(it, Category.SYSTEM) }
    }

    private val financeWords = listOf(
        "otp", "one-time password", "verification code", "debited", "credited", "transaction",
        "a/c", "account balance", "payment of", "paid to", "received sgd", "sgd ", "s$", "paynow",
        "card ending", "bill is due", "statement",
    )
    private val promoWords = listOf(
        "% off", "sale", "discount", "voucher", "coupon", "promo", "deal", "limited time",
        "flash sale", "free shipping", "cashback", "exclusive offer", "don't miss", "last chance",
        "unsubscribe", "shop now", "11.11", "12.12",
    )
    private val deliveryWords = listOf(
        "delivered", "out for delivery", "your order", "shipped", "parcel", "driver is",
        "arriving", "tracking", "pick up", "pickup", "flight", "boarding", "check-in",
    )
    private val calendarWords = listOf(
        "meeting", "reminder", "starts in", "event", "appointment", "due today", "due tomorrow",
    )
    private val workWords = listOf("pull request", "merged", "assigned to you", "mentioned you in", "standup")
    private val newsWords = listOf("breaking", "headlines", "news")

    fun categorize(
        packageName: String,
        title: String?,
        text: String?,
        systemCategory: String?,
        overrides: Map<String, Category> = emptyMap(),
    ): Category {
        overrides[packageName]?.let { return it }

        val content = "${title.orEmpty()} ${text.orEmpty()}".lowercase()
        val known = knownPackages[packageName]

        // Mixed-purpose apps: let content decide first.
        if (packageName in smsPackages) {
            contentCategory(content, allowPromo = true)?.let { return it }
            return Category.MESSAGES
        }
        if (known == Category.SHOPPING) {
            if (deliveryWords.any { it in content }) return Category.TRAVEL
            if (promoWords.any { it in content }) return Category.PROMOTIONS
            return Category.SHOPPING
        }
        if (known == Category.FINANCE) return Category.FINANCE
        if (known != null) {
            // Even trusted apps send marketing; but never reclassify chat apps by content.
            if (known != Category.MESSAGES && systemCategory == "promo") return Category.PROMOTIONS
            return known
        }

        systemCategory?.let { systemCategoryMap[it] }?.let { return it }

        contentCategory(content, allowPromo = true)?.let { return it }

        return heuristicFromPackage(packageName) ?: Category.OTHER
    }

    private fun contentCategory(content: String, allowPromo: Boolean): Category? = when {
        financeWords.any { it in content } -> Category.FINANCE
        deliveryWords.any { it in content } -> Category.TRAVEL
        allowPromo && promoWords.any { it in content } -> Category.PROMOTIONS
        calendarWords.any { it in content } -> Category.CALENDAR
        workWords.any { it in content } -> Category.WORK
        newsWords.any { it in content } -> Category.NEWS
        else -> null
    }

    private fun heuristicFromPackage(pkg: String): Category? {
        val p = pkg.lowercase()
        return when {
            listOf("bank", "pay", "wallet", "finance", "invest", "trade", "crypto").any { it in p } -> Category.FINANCE
            listOf("shop", "store", "mall", "market").any { it in p } -> Category.SHOPPING
            listOf("news", "times", "post").any { it in p } -> Category.NEWS
            listOf("game", "music", "video", "tv", "stream").any { it in p } -> Category.ENTERTAINMENT
            listOf("mail", "office", "work", "teams").any { it in p } -> Category.WORK
            listOf("chat", "messag", "sms").any { it in p } -> Category.MESSAGES
            listOf("taxi", "ride", "food", "deliver", "travel", "air", "maps").any { it in p } -> Category.TRAVEL
            listOf("calendar", "todo", "task", "remind", "clock").any { it in p } -> Category.CALENDAR
            p.startsWith("com.android.") || p.startsWith("com.google.android.") ||
                p.startsWith("com.samsung.android.") -> Category.SYSTEM
            else -> null
        }
    }
}
