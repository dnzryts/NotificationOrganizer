package com.notificationorganizer.data

import android.content.Context
import android.content.SharedPreferences
import com.notificationorganizer.domain.AppPref
import com.notificationorganizer.domain.Categorizer
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.FocusWindow
import com.notificationorganizer.domain.NotificationRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Single entry point to stored notifications and settings.
 * [version] ticks whenever data changes so screens can reload.
 */
class NotificationRepository private constructor(context: Context) {

    private val db = NotificationDatabase(context.applicationContext)
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    @Volatile private var overridesCache: Map<String, Category>? = null
    @Volatile private var ignoredCache: Set<String>? = null

    val zone: ZoneId get() = ZoneId.systemDefault()

    private fun bump() { _version.value = _version.value + 1 }

    // ---- capture ----

    /** Called from the listener service (background thread). Returns false when skipped. */
    fun record(
        key: String,
        packageName: String,
        appLabel: String,
        title: String?,
        text: String?,
        systemCategory: String?,
        postedAt: Long,
    ): Boolean {
        if (!_settings.value.captureEnabled) return false
        loadPrefCaches()
        if (packageName in ignoredCache.orEmpty()) return false
        if (title.isNullOrBlank() && text.isNullOrBlank()) return false
        if (db.isDuplicate(key, title, text, postedAt - TimeUnit.MINUTES.toMillis(10))) return false

        val category = Categorizer.categorize(packageName, title, text, systemCategory, overridesCache.orEmpty())
        db.insert(
            NotificationRecord(
                key = key, packageName = packageName, appLabel = appLabel, title = title, text = text,
                postedAt = postedAt, category = category, systemCategory = systemCategory,
            )
        )
        bump()
        return true
    }

    // ---- queries ----

    suspend fun forDay(day: LocalDate): List<NotificationRecord> = withContext(Dispatchers.IO) {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        db.between(start, end)
    }

    /** Totals per day for the [days] days before [day] (most recent first). */
    suspend fun previousDayTotals(day: LocalDate, days: Int = 7): List<Pair<LocalDate, Int>> = withContext(Dispatchers.IO) {
        val start = day.minusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val counts = db.between(start, end)
            .groupingBy { java.time.Instant.ofEpochMilli(it.postedAt).atZone(zone).toLocalDate() }
            .eachCount()
        (1..days).map { offset -> day.minusDays(offset.toLong()).let { it to (counts[it] ?: 0) } }
    }

    suspend fun setDone(id: Long, done: Boolean) = io { db.setDone(id, done) }
    suspend fun setStarred(id: Long, starred: Boolean) = io { db.setStarred(id, starred) }

    suspend fun delete(id: Long) = io { db.deleteById(id) }

    /** Puts a deleted record back (used by Undo). */
    suspend fun restore(r: NotificationRecord) = io { db.insert(r) }

    suspend fun appPrefs(): List<AppPref> = withContext(Dispatchers.IO) { db.appPrefs() }

    suspend fun setAppCategory(pref: AppPref, category: Category?) = io {
        db.upsertAppPref(pref.copy(categoryOverride = category))
        if (category != null) db.recategorizeApp(pref.packageName, category)
        invalidatePrefCaches()
    }

    suspend fun setAppIgnored(pref: AppPref, ignored: Boolean, deleteExisting: Boolean) = io {
        db.upsertAppPref(pref.copy(ignored = ignored))
        if (ignored && deleteExisting) db.deleteApp(pref.packageName)
        invalidatePrefCaches()
    }

    suspend fun purgeOld() = io {
        val days = _settings.value.retentionDays
        db.deleteOlderThan(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong()))
    }

    suspend fun clearAll() = io { db.deleteAll() }

    // ---- settings ----

    data class Settings(
        val captureEnabled: Boolean = true,
        val retentionDays: Int = 30,
        val focus: FocusWindow = FocusWindow(),
        val appLock: Boolean = false,
        /** Seconds the app may stay in the background before it locks again. */
        val lockGraceSeconds: Int = 60,
    )

    fun updateSettings(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putBoolean("capture", s.captureEnabled)
            .putInt("retention", s.retentionDays)
            .putInt("focus_start", s.focus.startHour)
            .putInt("focus_end", s.focus.endHour)
            .putBoolean("app_lock", s.appLock)
            .putInt("lock_grace", s.lockGraceSeconds)
            .apply()
        _settings.value = s
        bump()
    }

    private fun readSettings() = Settings(
        captureEnabled = prefs.getBoolean("capture", true),
        retentionDays = prefs.getInt("retention", 30),
        focus = FocusWindow(prefs.getInt("focus_start", 9), prefs.getInt("focus_end", 18)),
        appLock = prefs.getBoolean("app_lock", false),
        lockGraceSeconds = prefs.getInt("lock_grace", 60),
    )

    private suspend fun io(block: () -> Unit) {
        withContext(Dispatchers.IO) { block() }
        bump()
    }

    private fun loadPrefCaches() {
        if (overridesCache != null && ignoredCache != null) return
        val all = db.appPrefs()
        overridesCache = all.mapNotNull { p -> p.categoryOverride?.let { p.packageName to it } }.toMap()
        ignoredCache = all.filter { it.ignored }.map { it.packageName }.toSet()
    }

    private fun invalidatePrefCaches() {
        overridesCache = null
        ignoredCache = null
    }

    companion object {
        @Volatile private var instance: NotificationRepository? = null

        fun get(context: Context): NotificationRepository =
            instance ?: synchronized(this) {
                instance ?: NotificationRepository(context).also { instance = it }
            }
    }
}
