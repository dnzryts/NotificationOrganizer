package com.notificationorganizer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.notificationorganizer.ui.TodayFilter
import com.notificationorganizer.ui.components.AppSheet
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.AppBarRow
import com.notificationorganizer.ui.components.BarChart
import com.notificationorganizer.ui.components.DayHeader
import com.notificationorganizer.ui.components.DonutChart
import com.notificationorganizer.ui.components.EmptyState
import com.notificationorganizer.ui.components.LegendRow
import com.notificationorganizer.ui.components.SectionCard
import com.notificationorganizer.ui.components.StatTile
import com.notificationorganizer.ui.components.scoreColor
import com.notificationorganizer.ui.theme.color
import java.time.format.DateTimeFormatter

/** Donut shows the top slices; the rest fold into "Other" so colours never repeat. */
private const val MAX_SLICES = 6

@Composable
fun DashboardScreen(state: UiState, vm: MainViewModel) {
    val s = state.summary
    var selectedSlice by remember(state.day) { mutableStateOf<Int?>(null) }
    var showAllApps by remember { mutableStateOf(false) }
    var appSheet by remember { mutableStateOf<Pair<String, String>?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
        DayHeader(state.day, vm::previousDay, vm::nextDay, vm::today, title = "Dashboard")
        if (!state.accessGranted) AccessBanner()

        if (s == null || s.total == 0) {
            EmptyState("📊", "No data for this day", "Charts fill in as notifications arrive.")
            if (state.week.any { it.second > 0 }) WeekCard(state, vm)
            return@Column
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${s.total}", "Notifications", Icons.Rounded.Notifications, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            StatTile("${s.distractionCount}", "Distractions", Icons.Rounded.Bolt, Color(0xFFEA8A00), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${s.focusScore}", "Focus · ${s.focusLabel.lowercase()}", Icons.Rounded.SelfImprovement, scoreColor(s.focusScore), Modifier.weight(1f))
            StatTile("${s.actionableDone}/${s.actionableTotal}", "To-dos handled", Icons.Rounded.TaskAlt, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
        }

        SectionCard("By category", subtitle = "Tap a slice or row, then open its notifications") {
            val top = s.byCategory.take(MAX_SLICES)
            val rest = s.byCategory.drop(MAX_SLICES).sumOf { it.second }
            val otherColor = Category.OTHER.color
            val slices = top.map { it.first.color to it.second.toFloat() } +
                if (rest > 0) listOf(otherColor to rest.toFloat()) else emptyList()
            val sel = selectedSlice?.takeIf { it < slices.size }
            val selCat = sel?.let { top.getOrNull(it)?.first }
            val selCount = sel?.let { top.getOrNull(it)?.second ?: rest }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(
                    slices,
                    centerText = "${selCount ?: s.total}",
                    centerLabel = selCat?.label ?: if (sel != null) "other" else "total",
                    selectedIndex = sel,
                    onSliceClick = { i -> selectedSlice = if (selectedSlice == i) null else i },
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    top.forEachIndexed { i, (c, n) ->
                        LegendRow(c.color, c.label, "$n · ${pct(n, s.total)}", selected = sel == i) {
                            selectedSlice = if (selectedSlice == i) null else i
                        }
                    }
                    if (rest > 0) LegendRow(otherColor, "Everything else", "$rest · ${pct(rest, s.total)}", selected = sel == top.size) {
                        selectedSlice = if (selectedSlice == top.size) null else top.size
                    }
                }
            }
            AnimatedVisibility(selCat != null) {
                val c = selCat ?: Category.OTHER
                FilledTonalButton(
                    onClick = { vm.openToday(TodayFilter(category = c)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) { Text("Show ${selCount ?: 0} ${c.label} notifications →") }
            }
        }

        SectionCard("By hour", subtitle = "Tap a bar for its count") {
            val peak = s.hourly.indices.maxBy { s.hourly[it] }
            BarChart(
                values = s.hourly.toList(),
                labels = (0 until 24).map { if (it % 6 == 0) InsightEngine.formatHour(it) else "" },
                tooltip = { h ->
                    val n = s.hourly[h]
                    "${InsightEngine.formatHour(h)} – ${InsightEngine.formatHour((h + 1) % 24)}:  $n notification${if (n == 1) "" else "s"}" +
                        if (h == peak) "  (peak)" else ""
                },
                highlightIndex = peak,
                onOpen = { h -> vm.openToday(TodayFilter(hour = h)) },
            )
        }

        SectionCard("Top apps", subtitle = "Tap an app for details") {
            val max = s.topApps.firstOrNull()?.count ?: 0
            s.topApps.take(if (showAllApps) 30 else 6).forEach { app ->
                AppBarRow(app.packageName, app.appLabel, app.topCategory, app.count, max) {
                    appSheet = app.packageName to app.appLabel
                }
            }
            if (s.topApps.size > 6) TextButton(onClick = { showAllApps = !showAllApps }, modifier = Modifier.fillMaxWidth()) {
                Text(if (showAllApps) "Show fewer" else "Show all ${s.topApps.size} apps")
            }
        }

        WeekCard(state, vm)
    }

    appSheet?.let { (pkg, label) ->
        AppSheet(pkg, label, state.records, vm, onDismiss = { appSheet = null })
    }
}

private fun pct(n: Int, total: Int) = if (total == 0) "0%" else "${(n * 100f / total).toInt()}%"

@Composable
private fun WeekCard(state: UiState, vm: MainViewModel) {
    if (state.week.isEmpty()) return
    val avg = state.week.dropLast(1).map { it.second }.filter { it > 0 }.average().takeIf { !it.isNaN() }
    SectionCard("Last 7 days", subtitle = avg?.let { "Daily average ${it.toInt()}" }) {
        BarChart(
            values = state.week.map { it.second },
            labels = state.week.map { it.first.format(DateTimeFormatter.ofPattern("EEE")) },
            tooltip = { i -> "${state.week[i].first.format(DateTimeFormatter.ofPattern("EEE d MMM"))}:  ${state.week[i].second}" },
            highlightIndex = state.week.lastIndex,
            barColor = MaterialTheme.colorScheme.tertiary,
            openLabel = "Open day",
            onOpen = { i -> vm.openToday(on = state.week[i].first) },
        )
    }
}
