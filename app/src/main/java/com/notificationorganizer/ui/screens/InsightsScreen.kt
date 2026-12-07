package com.notificationorganizer.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.domain.Suggestion
import com.notificationorganizer.domain.SuggestionKind
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.DayHeader
import com.notificationorganizer.ui.components.EmptyState
import com.notificationorganizer.ui.components.ScoreGauge
import com.notificationorganizer.ui.components.SectionCard

@Composable
fun InsightsScreen(state: UiState, vm: MainViewModel) {
    val s = state.summary
    val focus = vm.repo.settings.value.focus
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        DayHeader(state.day, vm::previousDay, vm::nextDay, vm::today)

        if (s == null || s.total == 0) {
            EmptyState("💡", "No insights yet", "Suggestions appear once a few notifications have been recorded.")
            return@Column
        }

        SectionCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Focus score", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                ScoreGauge(s.focusScore, s.focusLabel)
                Text(
                    "Based on interruptions between ${InsightEngine.formatHour(focus.startHour)} and ${InsightEngine.formatHour(focus.endHour)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Metric(if (s.longestQuietMinutes < 0) "—" else formatMinutes(s.longestQuietMinutes), "Longest quiet\nstretch")
                Metric("${s.interruptionsPerFocusHour}", "Interruptions\nper focus hour")
                Metric("${s.lateNightCount}", "After\n10 PM")
            }
        }

        if (s.actionableTotal > 0) SectionCard("Action items") {
            val progress = s.actionableDone.toFloat() / s.actionableTotal
            Text("${s.actionableDone} of ${s.actionableTotal} handled", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp))
        }

        Text(
            "Suggestions",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
        )
        if (state.suggestions.isEmpty()) {
            EmptyState("✅", "All good", "Nothing stands out today. Check back later.")
        }
        state.suggestions.forEach { SuggestionCard(it) }
    }
}

@Composable
private fun Metric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

private fun formatMinutes(m: Int) = if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"

@Composable
private fun SuggestionCard(s: Suggestion) {
    val ctx = LocalContext.current
    val (emoji, container) = when (s.kind) {
        SuggestionKind.MUTE -> "🔕" to MaterialTheme.colorScheme.errorContainer
        SuggestionKind.BATCH -> "🗂️" to MaterialTheme.colorScheme.secondaryContainer
        SuggestionKind.FOCUS -> "🎯" to MaterialTheme.colorScheme.primaryContainer
        SuggestionKind.SLEEP -> "🌙" to MaterialTheme.colorScheme.primaryContainer
        SuggestionKind.TREND -> "📈" to MaterialTheme.colorScheme.secondaryContainer
        SuggestionKind.POSITIVE -> "🌟" to MaterialTheme.colorScheme.tertiaryContainer
        SuggestionKind.ACTION -> "📌" to MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(Modifier.padding(16.dp)) {
            Text(emoji, fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(s.detail, style = MaterialTheme.typography.bodyMedium)
                val action = actionFor(s)
                if (action != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { action.second(ctx) }) { Text(action.first) }
                }
            }
        }
    }
}

private fun actionFor(s: Suggestion): Pair<String, (Context) -> Unit>? = when {
    s.packageName != null && (s.kind == SuggestionKind.MUTE || s.kind == SuggestionKind.BATCH) ->
        "App notification settings" to { ctx: Context ->
            open(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, s.packageName))
        }
    s.kind == SuggestionKind.FOCUS || s.kind == SuggestionKind.SLEEP ->
        "Do Not Disturb settings" to { ctx: Context -> open(ctx, Intent("android.settings.ZEN_MODE_SETTINGS")) }
    else -> null
}

private fun open(ctx: Context, intent: Intent) {
    runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
