package com.notificationorganizer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.BarChart
import com.notificationorganizer.ui.components.ColorDot
import com.notificationorganizer.ui.components.DayHeader
import com.notificationorganizer.ui.components.DonutChart
import com.notificationorganizer.ui.components.EmptyState
import com.notificationorganizer.ui.components.ProportionRow
import com.notificationorganizer.ui.components.SectionCard
import com.notificationorganizer.ui.components.StatTile
import com.notificationorganizer.ui.theme.color
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(state: UiState, vm: MainViewModel) {
    val s = state.summary
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        DayHeader(state.day, vm::previousDay, vm::nextDay, vm::today)
        if (!state.accessGranted) AccessBanner()

        if (s == null || s.total == 0) {
            EmptyState("📊", "No data for this day", "Your dashboard fills in as notifications arrive.")
            if (state.week.any { it.second > 0 }) WeekCard(state)
            return@Column
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${s.total}", "Notifications", Modifier.weight(1f))
            StatTile("${s.distractionCount}", "Distractions", Modifier.weight(1f), accent = Color(0xFFE53935))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${s.focusScore}", "Focus score", Modifier.weight(1f), accent = Color(0xFF2E7D32))
            StatTile("${s.actionableDone}/${s.actionableTotal}", "Action items done", Modifier.weight(1f), accent = MaterialTheme.colorScheme.tertiary)
        }

        SectionCard("By category") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(
                    slices = s.byCategory.map { it.first.color to it.second.toFloat() },
                    centerText = "${s.total}", centerLabel = "total",
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    s.byCategory.forEach { (c, n) ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(c.color)
                            Spacer(Modifier.width(8.dp))
                            Text(c.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("$n", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        SectionCard("By hour") {
            val peak = s.hourly.indices.maxBy { s.hourly[it] }
            Text(
                "Peak: ${InsightEngine.formatHour(peak)} (${s.hourly[peak]})",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            BarChart(
                values = s.hourly.toList(),
                labels = (0 until 24).map { if (it % 6 == 0) InsightEngine.formatHour(it).replace(" ", "") else "" },
                highlightIndex = peak,
            )
        }

        SectionCard("Top apps") {
            val max = s.topApps.firstOrNull()?.count ?: 0
            s.topApps.take(8).forEach { app ->
                ProportionRow("${app.topCategory.emoji}  ${app.appLabel}", app.count, max, app.topCategory.color)
            }
        }

        WeekCard(state)
    }
}

@Composable
private fun WeekCard(state: UiState) {
    if (state.week.isEmpty()) return
    SectionCard("Last 7 days") {
        val avg = state.week.dropLast(1).map { it.second }.filter { it > 0 }.average().takeIf { !it.isNaN() }
        if (avg != null) Text(
            "Daily average: ${avg.toInt()}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        BarChart(
            values = state.week.map { it.second },
            labels = state.week.map { it.first.format(DateTimeFormatter.ofPattern("EEE")) },
            highlightIndex = state.week.lastIndex,
            barColor = MaterialTheme.colorScheme.tertiary,
        )
    }
}
