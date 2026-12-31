package com.notificationorganizer.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.notificationorganizer.MainActivity
import com.notificationorganizer.R
import com.notificationorganizer.data.NotificationRepository
import com.notificationorganizer.domain.TaskItem
import com.notificationorganizer.domain.WidgetSummary
import com.notificationorganizer.reminders.TaskNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Home-screen widget: overdue / due-today / this-week task counts, the next tasks and today's
 * notification count. Resizes from a 1×1 counter and a 1-row strip up to 4×4; theme and
 * background opacity come from Settings (or the widget's Customize button).
 */
class SummaryWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(ICON, STRIP, STRIP_WIDE, SMALL, WIDE, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = NotificationRepository.get(context)
        val zone = repo.zone
        val summary = WidgetSummary.compute(
            repo.tasks(), repo.forDay(LocalDate.now(zone)), System.currentTimeMillis(), zone,
        )
        val settings = repo.settings.value
        val style = WidgetStyle(WidgetTheme.from(settings.widgetTheme), settings.widgetOpacity)
        // With app lock on, keep task titles off the home screen.
        val hideTitles = settings.appLock
        provideContent { WidgetContent(context, summary, hideTitles, style) }
    }

    companion object {
        val ICON = DpSize(57.dp, 57.dp)
        val STRIP = DpSize(130.dp, 57.dp)
        val STRIP_WIDE = DpSize(250.dp, 57.dp)
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)
    }
}

class SummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

/** Refreshes the widget shortly after data changes, coalescing bursts. */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var pending: Job? = null

    fun request(context: Context, delayMs: Long = 1_500) {
        if (pending?.isActive == true) return
        val app = context.applicationContext
        pending = scope.launch {
            delay(delayMs)
            runCatching { SummaryWidget().updateAll(app) }
        }
    }
}

// ---------------------------------------------------------------- palette

private class Palette(style: WidgetStyle) {
    private val dark = style.darkText
    val text = ColorProvider(if (dark) Color(0xFF191919) else Color.White)
    val soft = ColorProvider(if (dark) Color(0xFF4A4A55) else Color.White.copy(alpha = 0.85f))
    val faint = ColorProvider(if (dark) Color(0xFF6B6B78) else Color.White.copy(alpha = 0.65f))
    val alert = ColorProvider(if (dark) Color(0xFFD32F2F) else Color(0xFFFFC2C2))
    val onAlert = ColorProvider(Color.White)
    val accentOnAdd = ColorProvider(if (dark) Color.White else Color(0xFF4338CA))
    val tile = if (dark) R.drawable.widget_tile_dark else R.drawable.widget_tile
    val row = if (dark) R.drawable.widget_row_dark else R.drawable.widget_row
    val add = if (dark) R.drawable.widget_add_dark else R.drawable.widget_add

    fun style(size: Int, color: ColorProvider = text, bold: Boolean = false) =
        TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
}

// ---------------------------------------------------------------- tap targets

private fun appIntent(context: Context, path: String, extras: Intent.() -> Unit): Intent =
    Intent(context, MainActivity::class.java)
        .setData(Uri.parse("notificationorganizer://$path")) // distinct data keeps each tap's PendingIntent separate
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .apply(extras)

private fun openTasks(c: Context) = appIntent(c, "tasks") { putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TASKS) }
private fun openToday(c: Context) = appIntent(c, "today") { putExtra(MainActivity.EXTRA_OPEN_TAB, 0) }
private fun newTask(c: Context) = appIntent(c, "new") {
    putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TASKS)
    putExtra(MainActivity.EXTRA_NEW_TASK, true)
}
private fun editTask(c: Context, id: Long) = appIntent(c, "task/$id") {
    putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TASKS)
    putExtra(MainActivity.EXTRA_EDIT_TASK, id)
}

// ---------------------------------------------------------------- layouts

@Composable
private fun WidgetContent(context: Context, s: WidgetSummary, hideTitles: Boolean, style: WidgetStyle) {
    val size = LocalSize.current
    val p = Palette(style)
    val rounded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // Android 12+ clips the corners itself, so the bitmap can be a plain (stretch-safe) gradient.
    val bg = widgetBackground(context, size.width.value, size.height.value, style, roundCorners = !rounded)
    val tiny = size.height < 100.dp
    var modifier = GlanceModifier.fillMaxSize()
    if (rounded) modifier = modifier.cornerRadius(22.dp)
    if (bg != null) modifier = modifier.background(ImageProvider(bg))
    Box(modifier.padding(if (tiny) 8.dp else 14.dp)) {
        when {
            tiny && size.width < 100.dp -> IconLayout(context, s, p)
            tiny -> Strip(context, s, p, showExtras = size.width >= 200.dp)
            size.width >= 200.dp && size.height >= 200.dp -> Large(context, s, hideTitles, p)
            size.width >= 200.dp -> Wide(context, s, p)
            else -> Small(context, s, p)
        }
    }
}

private fun headlineLabel(s: WidgetSummary) = when {
    s.critical == 0 -> "All clear today"
    s.overdue > 0 && s.dueToday == 0 -> "overdue"
    else -> "due today"
}

@Composable
private fun IconLayout(context: Context, s: WidgetSummary, p: Palette) {
    Column(
        GlanceModifier.fillMaxSize().clickable(actionStartActivity(openTasks(context))),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (s.critical == 0) "✓" else "${s.critical}", style = p.style(24, bold = true))
        Text(
            if (s.overdue > 0) "⚠ ${s.overdue}" else "tasks",
            style = p.style(10, if (s.overdue > 0) p.alert else p.soft, bold = s.overdue > 0),
        )
    }
}

@Composable
private fun Strip(context: Context, s: WidgetSummary, p: Palette, showExtras: Boolean) {
    Row(
        GlanceModifier.fillMaxSize().padding(horizontal = 6.dp).clickable(actionStartActivity(openTasks(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⏰", style = p.style(16))
        Spacer(GlanceModifier.width(8.dp))
        Text(if (s.critical == 0) "✓" else "${s.critical}", style = p.style(22, bold = true))
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(headlineLabel(s), style = p.style(12, p.soft), maxLines = 1)
            if (s.overdue > 0) Text("${s.overdue} overdue", style = p.style(11, p.alert, bold = true), maxLines = 1)
        }
        if (showExtras) {
            Text(
                "🔔 ${s.notificationsToday}", style = p.style(12, p.soft),
                modifier = GlanceModifier.clickable(actionStartActivity(openToday(context))),
            )
            Spacer(GlanceModifier.width(10.dp))
            AddButton(context, p, 26)
        }
    }
}

@Composable
private fun Small(context: Context, s: WidgetSummary, p: Palette) {
    Column(GlanceModifier.fillMaxSize().clickable(actionStartActivity(openTasks(context)))) {
        Text("⏰  Tasks", style = p.style(12, p.soft, bold = true))
        Spacer(GlanceModifier.defaultWeight())
        Text("${s.critical}", style = p.style(40, bold = true))
        Text(headlineLabel(s), style = p.style(12, p.soft))
        Spacer(GlanceModifier.height(6.dp))
        if (s.overdue > 0) {
            Box(GlanceModifier.background(ImageProvider(R.drawable.widget_tile_alert)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text("${s.overdue} overdue", style = p.style(11, p.onAlert, bold = true))
            }
        } else {
            Text("🔔 ${s.notificationsToday} today", style = p.style(11, p.faint))
        }
    }
}

@Composable
private fun StatTile(value: Int, label: String, alert: Boolean, p: Palette, modifier: GlanceModifier) {
    Column(
        modifier.background(ImageProvider(if (alert) R.drawable.widget_tile_alert else p.tile))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text("$value", style = p.style(22, if (alert) p.onAlert else p.text, bold = true))
        Text(label, style = p.style(11, if (alert) p.onAlert else p.soft), maxLines = 1)
    }
}

@Composable
private fun StatsRow(context: Context, s: WidgetSummary, p: Palette) {
    Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openTasks(context)))) {
        StatTile(s.overdue, "Overdue", s.overdue > 0, p, GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(8.dp))
        StatTile(s.dueToday, "Today", false, p, GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(8.dp))
        StatTile(s.dueThisWeek, "Next 7 days", false, p, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun Wide(context: Context, s: WidgetSummary, p: Palette) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("⏰  Tasks", style = p.style(13, bold = true), modifier = GlanceModifier.defaultWeight())
            Text(
                "🔔 ${s.notificationsToday}" + if (s.needAttention > 0) " · ${s.needAttention} to act on" else "",
                style = p.style(11, p.soft),
                modifier = GlanceModifier.clickable(actionStartActivity(openToday(context))),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        StatsRow(context, s, p)
    }
}

@Composable
private fun AddButton(context: Context, p: Palette, sizeDp: Int = 30) {
    Box(
        GlanceModifier.size(sizeDp.dp).background(ImageProvider(p.add))
            .clickable(actionStartActivity(newTask(context))),
        contentAlignment = Alignment.Center,
    ) { Text("+", style = p.style(if (sizeDp < 30) 16 else 18, p.accentOnAdd, bold = true)) }
}

private fun startOfToday(now: Long): Long {
    val zone = java.time.ZoneId.systemDefault()
    return java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
}

@Composable
private fun TaskRow(context: Context, t: TaskItem, now: Long, hideTitles: Boolean, p: Palette) {
    val due = t.dueAt
    val overdue = due != null && (due < now && t.hasTime || due < startOfToday(now))
    Row(
        GlanceModifier.fillMaxWidth().background(ImageProvider(p.row))
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .clickable(actionStartActivity(editTask(context, t.id))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (hideTitles) "🔒 Task" else t.title,
            style = p.style(13, bold = true), maxLines = 1, modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            due?.let { (if (overdue) "⚠ " else "") + TaskNotifier.describe(it, t.hasTime) } ?: "No date",
            style = p.style(11, if (overdue) p.alert else p.soft), maxLines = 1,
        )
    }
}

@Composable
private fun Large(context: Context, s: WidgetSummary, hideTitles: Boolean, p: Palette) {
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    // Roughly one row per 38dp left after the header, stats and footer.
    val rows = ((size.height.value - 190f) / 38f).toInt().coerceIn(1, 5)
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(actionStartActivity(openTasks(context)))) {
                Text("NOTIFICATION ORGANIZER", style = p.style(10, p.faint, bold = true))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${s.critical}", style = p.style(30, bold = true))
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        if (s.critical == 0) "all clear today" else "need attention today",
                        style = p.style(12, p.soft), modifier = GlanceModifier.padding(bottom = 5.dp),
                    )
                }
            }
            AddButton(context, p)
        }
        Spacer(GlanceModifier.height(10.dp))
        StatsRow(context, s, p)
        Spacer(GlanceModifier.height(10.dp))
        Text("UP NEXT", style = p.style(10, p.faint, bold = true))
        Spacer(GlanceModifier.height(4.dp))
        if (s.nextTasks.isEmpty()) {
            Text("No open tasks. Tap + to add one.", style = p.style(12, p.soft))
        } else {
            s.nextTasks.take(rows).forEach { t ->
                TaskRow(context, t, now, hideTitles, p)
                Spacer(GlanceModifier.height(4.dp))
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            "🔔 ${s.notificationsToday} notifications today" +
                if (s.needAttention > 0) " · ${s.needAttention} to act on" else "",
            style = p.style(11, p.soft), maxLines = 1,
            modifier = GlanceModifier.clickable(actionStartActivity(openToday(context))),
        )
    }
}
