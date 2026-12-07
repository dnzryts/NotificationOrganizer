package com.notificationorganizer.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.NotificationRecord
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.UiState
import com.notificationorganizer.ui.components.DayHeader
import com.notificationorganizer.ui.components.EmptyState
import com.notificationorganizer.ui.theme.color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class ViewMode(val label: String) { CATEGORIES("By category"), TIMELINE("Timeline"), ACTION("Needs action") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(state: UiState, vm: MainViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableStateOf(ViewMode.CATEGORIES) }
    val expanded = remember { mutableStateOf(setOf<Category>()) }

    val filtered = state.records.filter { r ->
        (selected == null || r.category.name == selected) &&
            (mode != ViewMode.ACTION || r.isActionable) &&
            (query.isBlank() || listOf(r.appLabel, r.title, r.text).any { it?.contains(query, ignoreCase = true) == true })
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { DayHeader(state.day, vm::previousDay, vm::nextDay, vm::today) }

        if (!state.accessGranted) item { AccessBanner() }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text("Search notifications") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ViewMode.entries) { m ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                }
            }
        }
        item {
            val counts = state.records.groupingBy { it.category }.eachCount()
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Category.entries.filter { (counts[it] ?: 0) > 0 }) { c ->
                    FilterChip(
                        selected = selected == c.name,
                        onClick = { selected = if (selected == c.name) null else c.name },
                        label = { Text("${c.emoji} ${c.label} · ${counts[c]}") },
                    )
                }
            }
        }

        if (state.loading) return@LazyColumn

        if (filtered.isEmpty()) {
            item {
                if (state.records.isEmpty()) EmptyState(
                    "📭", "Nothing recorded for this day",
                    if (state.accessGranted) "New notifications will appear here as they arrive." else "Grant notification access so the app can start organizing.",
                ) else EmptyState("🔍", "No matches", "Try a different filter or search.")
            }
            return@LazyColumn
        }

        when (mode) {
            ViewMode.CATEGORIES -> {
                filtered.groupBy { it.category }.toList().sortedByDescending { it.second.size }.forEach { (cat, list) ->
                    val open = cat in expanded.value || selected != null || list.size <= 3
                    stickyHeader(key = "h-${cat.name}") {
                        CategoryHeader(cat, list.size, open) {
                            expanded.value = if (cat in expanded.value) expanded.value - cat else expanded.value + cat
                        }
                    }
                    val shown = if (open) list else list.take(3)
                    items(shown, key = { it.id }) { r -> NotificationRow(r, vm) }
                    if (!open && list.size > 3) item(key = "more-${cat.name}") {
                        Text(
                            "Show ${list.size - 3} more",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { expanded.value = expanded.value + cat }
                                .padding(horizontal = 72.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            ViewMode.TIMELINE, ViewMode.ACTION -> {
                items(filtered, key = { it.id }) { r -> NotificationRow(r, vm, showCategory = true) }
            }
        }
    }
}

@Composable
private fun CategoryHeader(cat: Category, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(cat.color))
        Spacer(Modifier.width(10.dp))
        Text("${cat.emoji}  ${cat.label}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text("$count", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(if (open) "▴" else "▾", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")

@Composable
private fun NotificationRow(r: NotificationRecord, vm: MainViewModel, showCategory: Boolean = false) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(r.category.color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Text(r.category.emoji, fontSize = 18.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        r.appLabel, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        " · " + Instant.ofEpochMilli(r.postedAt).atZone(ZoneId.systemDefault()).format(timeFmt) +
                            if (showCategory) " · ${r.category.label}" else "",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                }
                if (!r.title.isNullOrBlank()) Text(
                    r.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    maxLines = if (expanded) 5 else 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (r.isDone) TextDecoration.LineThrough else null,
                )
                if (!r.text.isNullOrBlank()) Text(
                    r.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 20 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { vm.toggleStar(r) }) {
                Icon(
                    if (r.isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (r.isStarred) "Unstar" else "Star",
                    tint = if (r.isStarred) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (r.isActionable) IconButton(onClick = { vm.toggleDone(r) }) {
                Icon(
                    if (r.isDone) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    contentDescription = if (r.isDone) "Mark not done" else "Mark done",
                    tint = if (r.isDone) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
fun AccessBanner() {
    val ctx = LocalContext.current
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Turn on notification access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Notification Organizer needs Android's Notification Access to record and sort the notifications you receive. " +
                    "Everything stays on this phone.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Open settings") }
        }
    }
}
