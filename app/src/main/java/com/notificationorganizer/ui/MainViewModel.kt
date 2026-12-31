package com.notificationorganizer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notificationorganizer.data.NotificationRepository
import com.notificationorganizer.domain.AppPref
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.DaySummary
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.domain.NotificationRecord
import com.notificationorganizer.domain.Suggestion
import com.notificationorganizer.domain.TaskItem
import com.notificationorganizer.service.NotificationCaptureService
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.time.LocalDate

data class UiState(
    val day: LocalDate = LocalDate.now(),
    val loading: Boolean = true,
    val records: List<NotificationRecord> = emptyList(),
    val summary: DaySummary? = null,
    val suggestions: List<Suggestion> = emptyList(),
    val week: List<Pair<LocalDate, Int>> = emptyList(),
    val appPrefs: List<AppPref> = emptyList(),
    val accessGranted: Boolean = false,
    val tasks: List<TaskItem> = emptyList(),
) {
    /** Notification ids that already have a task, so their "Add task" chip can be hidden. */
    val taskSourceIds: Set<Long> get() = tasks.mapNotNull { it.sourceNotificationId }.toSet()
}

/** Narrows the Today list; set from Today itself or by tapping charts elsewhere. */
data class TodayFilter(
    val category: Category? = null,
    val hour: Int? = null,
    val packageName: String? = null,
    val appLabel: String? = null,
) {
    val isActive get() = category != null || hour != null || packageName != null
}

@OptIn(FlowPreview::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {

    val repo = NotificationRepository.get(app)
    private val day = MutableStateFlow(LocalDate.now())
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Selected bottom tab (0 = Today). Lives here so other screens can jump to Today. */
    val tab = MutableStateFlow(0)
    val filter = MutableStateFlow(TodayFilter())
    /** Suggestions the user swiped away, keyed by day + title. */
    val dismissed = MutableStateFlow(setOf<String>())

    init {
        viewModelScope.launch { repo.purgeOld() }
        viewModelScope.launch {
            combine(day, repo.version.debounce(300), repo.settings) { d, _, s -> d to s }
                .collectLatest { (d, s) -> load(d, s) }
        }
        refreshAccess()
    }

    private suspend fun load(d: LocalDate, s: NotificationRepository.Settings) {
        val records = repo.forDay(d)
        val previous = repo.previousDayTotals(d, 7)
        val engine = InsightEngine(repo.zone, s.focus)
        val summary = engine.summarize(d, records)
        val suggestions = engine.suggestions(summary, records, previous.map { it.second })
        val week = (previous.reversed() + (d to records.size))
        _state.value = _state.value.copy(
            day = d,
            loading = false,
            records = records,
            summary = summary,
            suggestions = suggestions,
            week = week,
            appPrefs = repo.appPrefs(),
            tasks = repo.tasks(),
        )
    }

    fun refreshAccess() {
        _state.value = _state.value.copy(accessGranted = NotificationCaptureService.isAccessGranted(getApplication()))
    }

    fun previousDay() { day.value = day.value.minusDays(1) }
    fun nextDay() { if (day.value < LocalDate.now()) day.value = day.value.plusDays(1) }
    fun today() { day.value = LocalDate.now() }
    fun setDay(d: LocalDate) { if (d <= LocalDate.now()) day.value = d }

    fun setFilter(f: TodayFilter) { filter.value = f }
    fun openToday(f: TodayFilter = TodayFilter(), on: LocalDate? = null) {
        on?.let { setDay(it) }
        filter.value = f
        tab.value = 0
    }

    fun suggestionKey(s: Suggestion) = "${_state.value.day}|${s.title}"
    fun dismiss(s: Suggestion) { dismissed.value = dismissed.value + suggestionKey(s) }
    fun restoreSuggestions() { dismissed.value = dismissed.value.filterNot { it.startsWith("${_state.value.day}|") }.toSet() }

    // ---- tasks ----

    /** The task open in the editor sheet (new drafts have id 0); null when closed. */
    val editing = MutableStateFlow<TaskItem?>(null)

    fun newTask() {
        val s = repo.settings.value
        editing.value = TaskItem(title = "", dueAt = null, remindDayBefore = s.remindDayBefore, remindHourBefore = s.remindHourBefore)
    }
    fun taskFromNotification(r: NotificationRecord) {
        val existing = _state.value.tasks.firstOrNull { it.sourceNotificationId == r.id }
        editing.value = existing ?: repo.draftFromRecord(r)
    }
    fun editTask(t: TaskItem) { editing.value = t }
    fun editTaskById(id: Long) = viewModelScope.launch { repo.task(id)?.let { editing.value = it } }
    fun closeEditor() { editing.value = null }

    fun saveTask(t: TaskItem) = viewModelScope.launch { repo.saveTask(t); editing.value = null }
    fun setTaskDone(t: TaskItem, done: Boolean) = viewModelScope.launch { repo.saveTask(t.copy(done = done)) }
    fun deleteTask(t: TaskItem) = viewModelScope.launch { repo.deleteTask(t) }
    /** Undo for delete: saved again as a new row with the same content. */
    fun restoreTask(t: TaskItem) = viewModelScope.launch { repo.saveTask(t.copy(id = 0)) }

    fun delete(r: NotificationRecord) = viewModelScope.launch { repo.delete(r.id) }
    fun restore(r: NotificationRecord) = viewModelScope.launch { repo.restore(r) }

    fun appPrefFor(pkg: String, label: String): AppPref =
        _state.value.appPrefs.firstOrNull { it.packageName == pkg } ?: AppPref(pkg, label, null, false)

    fun toggleDone(r: NotificationRecord) = viewModelScope.launch { repo.setDone(r.id, !r.isDone) }
    fun toggleStar(r: NotificationRecord) = viewModelScope.launch { repo.setStarred(r.id, !r.isStarred) }

    fun setAppCategory(p: AppPref, c: Category?) = viewModelScope.launch { repo.setAppCategory(p, c) }
    fun setAppIgnored(p: AppPref, ignored: Boolean) = viewModelScope.launch { repo.setAppIgnored(p, ignored, deleteExisting = ignored) }

    fun clearAll() = viewModelScope.launch { repo.clearAll() }

    fun updateSettings(t: (NotificationRepository.Settings) -> NotificationRepository.Settings) = repo.updateSettings(t)
}
