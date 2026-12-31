package com.notificationorganizer.data

import android.content.Context
import android.content.SharedPreferences
import com.notificationorganizer.domain.AppPref
import com.notificationorganizer.domain.Categorizer
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.FocusWindow
import com.notificationorganizer.domain.NotificationRecord
import com.notificationorganizer.domain.DateTimeExtractor
import com.notificationorganizer.domain.DetectedTime
import com.notificationorganizer.domain.Reminders
import com.notificationorganizer.domain.TaskItem
import com.notificationorganizer.domain.TaskLikelihood
import com.notificationorganizer.domain.TaskScore
import com.notificationorganizer.domain.TaskScorer
import com.notificationorganizer.domain.TaskSensitivity
import com.notificationorganizer.reminders.ReminderScheduler
import com.notificationorganizer.reminders.TaskNotifier
import com.notificationorganizer.widget.WidgetUpdater
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Single entry point to stored notifications and settings.
 * [version] ticks whenever data changes so screens can reload.
 */
class NotificationRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val db = NotificationDatabase(context.applicationContext)
    /** Last time a task suggestion was shown per notification key/title, to avoid repeats. */
    private val suggestedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    @Volatile private var overridesCache: Map<String, Category>? = null
    @Volatile private var ignoredCache: Set<String>? = null

    val zone: ZoneId get() = ZoneId.systemDefault()

    private fun bump() {
        _version.value = _version.value + 1
        WidgetUpdater.request(appContext)
    }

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
        val record = NotificationRecord(
            key = key, packageName = packageName, appLabel = appLabel, title = title, text = text,
            postedAt = postedAt, category = category, systemCategory = systemCategory,
        )
        val id = db.insert(record)
        bump()
        maybeSuggestTask(record.copy(id = id))
        return true
    }

    // ---- tasks ----

    private val suggestCategories = setOf(Category.MESSAGES, Category.WORK, Category.CALENDAR, Category.FINANCE, Category.TRAVEL)

    fun detect(r: NotificationRecord): DetectedTime? =
        DateTimeExtractor.extract("${r.title.orEmpty()} ${r.text.orEmpty()}", LocalDateTime.now(zone))

    data class Assessment(val detected: DetectedTime, val score: TaskScore)

    /** Does this notification look like it needs a task + reminder? Null when it mentions no future time. */
    fun assess(r: NotificationRecord): Assessment? {
        val d = detect(r) ?: return null
        val score = TaskScorer.score(
            r.title, r.text, r.category, d,
            appBias = appBias(r.packageName),
            sensitivity = TaskSensitivity.from(_settings.value.taskSensitivity),
        )
        return Assessment(d, score)
    }

    private fun maybeSuggestTask(r: NotificationRecord) {
        val s = _settings.value
        if (!s.suggestTasks) return
        val a = assess(r) ?: return
        if (a.score.likelihood == TaskLikelihood.LOW) return
        val (due, _) = Reminders.fromDetected(a.detected, zone)
        // Too soon for a useful reminder (e.g. "driver arriving in 5 mins").
        if (due - System.currentTimeMillis() < TimeUnit.MINUTES.toMillis(90)) return
        val now = System.currentTimeMillis()
        val dedupe = "${r.packageName}|${r.title}|${a.detected.at}"
        if ((suggestedAt[dedupe] ?: 0L) > now - TimeUnit.HOURS.toMillis(6)) return
        suggestedAt[dedupe] = now
        val why = a.score.reasons.firstOrNull { !it.startsWith("Mentions") } ?: a.score.reasons.firstOrNull()
        if (s.autoAddTasks && a.score.likelihood == TaskLikelihood.HIGH) {
            // Called on the capture service's worker thread, so blocking here is fine.
            val draft = draftFromRecord(r)
            if (db.findOpenTask(draft.title, draft.dueAt) != null) return
            val task = runBlocking { saveTask(draft) }
            TaskNotifier.showAutoAdded(appContext, task, why)
        } else {
            // Not sure enough to add by itself (or "Ask first" is chosen): ask.
            TaskNotifier.showSuggestion(appContext, r, a.detected, due, why)
        }
    }

    // ---- learning from your choices (per app) ----

    private fun appBias(pkg: String): Int =
        TaskScorer.appBias(prefs.getInt("fb_kept_$pkg", 0), prefs.getInt("fb_disc_$pkg", 0))

    private fun countFeedback(pkg: String?, kept: Boolean, delta: Int = 1) {
        if (pkg == null) return
        val key = if (kept) "fb_kept_$pkg" else "fb_disc_$pkg"
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + delta).coerceAtLeast(0)).apply()
    }

    fun forgetLearning() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("fb_") }.forEach { e.remove(it) }
        e.apply()
    }

    /** Why a task's source notification was (or would be) picked up. */
    suspend fun reasonsFor(t: TaskItem): TaskScore? {
        val id = t.sourceNotificationId ?: return null
        val r = withContext(Dispatchers.IO) { db.recordById(id) } ?: return null
        return assess(r)?.score
    }

    /** A pre-filled, unsaved task for a notification (title, notes, detected due time, default reminders). */
    fun draftFromRecord(r: NotificationRecord): TaskItem {
        val d = detect(r)
        val s = _settings.value
        return TaskItem(
            title = r.title?.takeIf { it.isNotBlank() } ?: r.appLabel,
            notes = r.text,
            dueAt = d?.let { Reminders.fromDetected(it, zone).first },
            hasTime = d?.hasTime ?: true,
            remindDayBefore = s.remindDayBefore,
            remindHourBefore = s.remindHourBefore,
            sourceNotificationId = r.id,
            sourcePackage = r.packageName,
            sourceAppLabel = r.appLabel,
        )
    }

    suspend fun task(id: Long): TaskItem? = withContext(Dispatchers.IO) { db.task(id) }
    suspend fun tasks(): List<TaskItem> = withContext(Dispatchers.IO) { db.tasks() }

    /** Inserts or updates, then (re)schedules its reminders. Returns the saved task. */
    suspend fun saveTask(t: TaskItem): TaskItem {
        val before = if (t.id == 0L) null else withContext(Dispatchers.IO) { db.task(t.id) }
        val saved = withContext(Dispatchers.IO) {
            if (t.id == 0L) t.copy(id = db.insertTask(t)) else t.also { db.updateTask(it) }
        }
        if (before != null && before.done != saved.done) countFeedback(saved.sourcePackage, kept = true, delta = if (saved.done) 1 else -1)
        if (saved.done) {
            ReminderScheduler.cancel(appContext, saved.id)
            TaskNotifier.cancel(appContext, TaskNotifier.reminderNotificationId(saved.id))
        } else ReminderScheduler.schedule(appContext, saved)
        bump()
        return saved
    }

    suspend fun deleteTask(t: TaskItem) {
        // Deleting an open task that came from a notification teaches the app that app's messages aren't tasks.
        if (!t.done) countFeedback(t.sourcePackage, kept = false)
        withContext(Dispatchers.IO) { db.deleteTask(t.id) }
        ReminderScheduler.cancel(appContext, t.id)
        TaskNotifier.cancel(appContext, TaskNotifier.reminderNotificationId(t.id))
        bump()
    }

    /** Undo of a delete: put the task back and take back the "discarded" lesson. */
    suspend fun restoreTask(t: TaskItem): TaskItem {
        if (!t.done) countFeedback(t.sourcePackage, kept = false, delta = -1)
        return saveTask(t.copy(id = 0))
    }

    suspend fun createTaskFromRecord(recordId: Long): TaskItem? {
        val r = withContext(Dispatchers.IO) { db.recordById(recordId) } ?: return null
        withContext(Dispatchers.IO) { db.taskForNotification(recordId) }?.let { return it }
        return saveTask(draftFromRecord(r))
    }

    suspend fun rescheduleAll() {
        tasks().filter { !it.done && it.dueAt != null }.forEach { ReminderScheduler.schedule(appContext, it) }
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
        /** Offer to create a task when a notification mentions a date/time. */
        val suggestTasks: Boolean = true,
        /** With suggestions on: true = add the task straight away (with Undo), false = ask first. */
        val autoAddTasks: Boolean = true,
        val remindDayBefore: Boolean = true,
        val remindHourBefore: Boolean = true,
        /** Seconds the app may stay in the background before it locks again. */
        val lockGraceSeconds: Int = 60,
        /** Home-screen widget look: theme name and background opacity (0 = see-through, 1 = solid). */
        val widgetTheme: String = "INDIGO",
        val widgetOpacity: Float = 1f,
        /** How sure the app must be before adding a task by itself. */
        val taskSensitivity: String = "BALANCED",
    )

    fun updateSettings(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putBoolean("capture", s.captureEnabled)
            .putInt("retention", s.retentionDays)
            .putInt("focus_start", s.focus.startHour)
            .putInt("focus_end", s.focus.endHour)
            .putBoolean("app_lock", s.appLock)
            .putBoolean("suggest_tasks", s.suggestTasks)
            .putBoolean("auto_add_tasks", s.autoAddTasks)
            .putBoolean("remind_day", s.remindDayBefore)
            .putBoolean("remind_hour", s.remindHourBefore)
            .putString("widget_theme", s.widgetTheme)
            .putFloat("widget_opacity", s.widgetOpacity)
            .putString("task_sensitivity", s.taskSensitivity)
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
        suggestTasks = prefs.getBoolean("suggest_tasks", true),
        autoAddTasks = prefs.getBoolean("auto_add_tasks", true),
        remindDayBefore = prefs.getBoolean("remind_day", true),
        remindHourBefore = prefs.getBoolean("remind_hour", true),
        widgetTheme = prefs.getString("widget_theme", "INDIGO") ?: "INDIGO",
        widgetOpacity = prefs.getFloat("widget_opacity", 1f),
        taskSensitivity = prefs.getString("task_sensitivity", "BALANCED") ?: "BALANCED",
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
