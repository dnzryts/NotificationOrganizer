package com.notificationorganizer.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CategorizerTest {

    private fun cat(pkg: String, title: String? = null, text: String? = null, sys: String? = null, overrides: Map<String, Category> = emptyMap()) =
        Categorizer.categorize(pkg, title, text, sys, overrides)

    @Test fun chatAppsAreMessages() {
        assertEquals(Category.MESSAGES, cat("com.whatsapp", "Mum", "Dinner at 7? Big sale at the mall btw"))
        assertEquals(Category.MESSAGES, cat("org.telegram.messenger", "Alex", "hi"))
    }

    @Test fun smsOtpIsFinance() {
        assertEquals(Category.FINANCE, cat("com.google.android.apps.messaging", "DBS", "Your OTP is 123456. Do not share."))
    }

    @Test fun smsPromoIsPromotion() {
        assertEquals(Category.PROMOTIONS, cat("com.google.android.apps.messaging", "Brand", "12.12 flash sale! 50% off everything"))
    }

    @Test fun plainSmsIsMessage() {
        assertEquals(Category.MESSAGES, cat("com.google.android.apps.messaging", "+65 9123 4567", "Running late, see you soon"))
    }

    @Test fun shoppingAppSplitsPromoAndDelivery() {
        assertEquals(Category.PROMOTIONS, cat("com.shopee.sg", "Shopee", "Vouchers dropping now — 12.12 sale"))
        assertEquals(Category.TRAVEL, cat("com.shopee.sg", "Shopee", "Your parcel is out for delivery"))
        assertEquals(Category.SHOPPING, cat("com.shopee.sg", "Shopee", "Seller replied to your chat"))
    }

    @Test fun knownAppDeclaringPromoIsPromotion() {
        assertEquals(Category.PROMOTIONS, cat("com.grabtaxi.passenger", "Grab", "Try GrabFood", sys = "promo"))
        assertEquals(Category.TRAVEL, cat("com.grabtaxi.passenger", "Grab", "Your driver is arriving"))
    }

    @Test fun workApps() {
        assertEquals(Category.WORK, cat("com.Slack", "#eng", "Deploy finished"))
        assertEquals(Category.WORK, cat("com.google.android.gm", "Boss", "Q4 plan"))
    }

    @Test fun systemCategoryFallback() {
        assertEquals(Category.MESSAGES, cat("com.unknown.app", "x", "y", sys = "msg"))
        assertEquals(Category.CALENDAR, cat("com.unknown.app", "x", "y", sys = "reminder"))
    }

    @Test fun keywordFallback() {
        assertEquals(Category.FINANCE, cat("com.unknown.app", "Alert", "SGD 25.00 debited from your account"))
        assertEquals(Category.PROMOTIONS, cat("com.unknown.app", "Hey", "Use this coupon for 20% off"))
    }

    @Test fun packageHeuristics() {
        assertEquals(Category.FINANCE, cat("com.somebank.mobile", "Hello", "Welcome"))
        assertEquals(Category.SYSTEM, cat("com.android.bluetooth", "Bluetooth", "Connected"))
        assertEquals(Category.OTHER, cat("io.example.thing", "Hello", "World"))
    }

    @Test fun overrideWins() {
        assertEquals(Category.WORK, cat("com.whatsapp", "Team", "hi", overrides = mapOf("com.whatsapp" to Category.WORK)))
    }
}
