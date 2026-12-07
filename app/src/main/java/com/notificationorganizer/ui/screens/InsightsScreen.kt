package com.notificationorganizer.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
        DayHeader(state.day, vm::previousDay, vm::nextDay, vm::today, title = "Insights")

        if (s == null || s.total == 0) {
            EmptyState("💡", "No insights yet", "Suggestions appear once a few notifications have been recorded.")
            return@Column
        }

        SectionCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("FOCUS SCORE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                ScoreGauge(s.focusScore, s.focusLabel)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Interruptions between ${InsightEngine.formatHour(focus.startHour)} and ${InsightEngine.formatHour(focus.endHour % 24)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric(if (s.longestQuietMinutes < 0) "—" else formatMinutes(s.longestQuietMinutes), "Longest quiet", Modifier.weight(1f))
                Metric("${s.interruptionsPerFocusHour}", "Per focus hour", Modifier.weight(1f))
                Metric("${s.lateNightCount}", "After 10 PM", Modifier.weight(1f))
            }
        }

        if (s.actionableTotal > 0) SectionCard("To-dos", subtitle = "${s.actionableDone} of ${s.actionableTotal} handled") {
            val progress = s.actionableDone.toFloat() / s.actionableTotal
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )
        }

        Text(
            "Suggestions",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp),
        )
        if (state.suggestions.isEmpty()) {
            EmptyState("✅", "All good", "Nothing stands out today. Check back later.")
        }
        state.suggestions.forEach { SuggestionCard(it) }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

private fun formatMinutes(m: Int) = if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"

private data class KindStyle(val icon: ImageVector, val tint: Color)

@Composable
private fun styleFor(kind: SuggestionKind): KindStyle = when (kind) {
    SuggestionKind.MUTE -> KindStyle(Icons.Rounded.NotificationsOff, Color(0xFFEC4647))
    SuggestionKind.BATCH -> KindStyle(Icons.Rounded.ViewAgenda, Color(0xFFF47230))
    SuggestionKind.FOCUS -> KindStyle(Icons.Rounded.CenterFocusStrong, MaterialTheme.colorScheme.primary)
    SuggestionKind.SLEEP -> KindStyle(Icons.Rounded.Bedtime, Color(0xFF6A4CE2))
    SuggestionKind.TREND -> KindStyle(Icons.AutoMirrored.Rounded.TrendingUp, Color(0xFF257DE0))
    SuggestionKind.POSITIVE -> KindStyle(Icons.Rounded.EmojiEvents, Color(0xFF16A34A))
    SuggestionKind.ACTION -> KindStyle(Icons.Rounded.PushPin, MaterialTheme.colorScheme.tertiary)
}

@Composable
private fun SuggestionCard(s: Suggestion) {
    val ctx = LocalContext.current
    val style = styleFor(s.kind)
    SectionCard(contentPadding = 16.dp) {
        Row {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(style.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(style.icon, null, tint = style.tint) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(3.dp))
                Text(s.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val action = actionFor(s)
                if (action != null) {
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = { action.second(ctx) }) { Text(action.first) }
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
