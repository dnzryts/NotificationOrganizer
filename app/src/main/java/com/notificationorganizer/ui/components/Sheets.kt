package com.notificationorganizer.ui.components

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notificationorganizer.domain.AppPref
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.InsightEngine
import com.notificationorganizer.domain.NotificationRecord
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.TodayFilter
import com.notificationorganizer.ui.theme.color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fullTime = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a")

fun openApp(ctx: Context, pkg: String): Boolean {
    val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
    ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}

fun openAppNotificationSettings(ctx: Context, pkg: String) {
    runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun CategoryPicker(current: Category?, onPick: (Category?) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(selected = current == null, onClick = { onPick(null) }, label = { Text("✨ Auto") }, shape = CircleShape)
        }
        items(Category.entries) { c ->
            FilterChip(
                selected = current == c,
                onClick = { onPick(c) },
                label = { Text("${c.emoji} ${c.label}") },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.color.copy(alpha = 0.2f)),
            )
        }
    }
}

/** Long-press menu for one notification. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSheet(
    r: NotificationRecord,
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onDelete: (NotificationRecord) -> Unit,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val pref = vm.appPrefFor(r.packageName, r.appLabel)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(r.packageName, r.category, size = 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.appLabel, style = MaterialTheme.typography.titleMedium)
                    Text(
                        Instant.ofEpochMilli(r.postedAt).atZone(ZoneId.systemDefault()).format(fullTime),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(shape = CircleShape, color = r.category.color.copy(alpha = 0.16f)) {
                    Text(
                        "${r.category.emoji} ${r.category.label}", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Surface(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                SelectionContainer {
                    Column(Modifier.padding(16.dp)) {
                        if (!r.title.isNullOrBlank()) Text(r.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        if (!r.text.isNullOrBlank()) Text(r.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            ActionRow(Icons.Rounded.AddTask, "Create task") {
                vm.taskFromNotification(r); onDismiss()
            }
            ActionRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open ${r.appLabel}") {
                if (!openApp(ctx, r.packageName)) Toast.makeText(ctx, "Can't open this app", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            ActionRow(Icons.Rounded.ContentCopy, "Copy text") {
                clipboard.setText(AnnotatedString(listOfNotNull(r.title, r.text).joinToString("\n")))
                Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            ActionRow(if (r.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (r.isStarred) "Remove star" else "Star") {
                vm.toggleStar(r); onDismiss()
            }
            if (r.isActionable) ActionRow(
                if (r.isDone) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle,
                if (r.isDone) "Mark as not done" else "Mark as done",
            ) { vm.toggleDone(r); onDismiss() }
            ActionRow(Icons.Rounded.FilterList, "Show only ${r.appLabel}") {
                vm.setFilter(TodayFilter(packageName = r.packageName, appLabel = r.appLabel)); onDismiss()
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "Always file ${r.appLabel} under",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
            )
            CategoryPicker(pref.categoryOverride) { c -> vm.setAppCategory(pref, c) }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            ActionRow(Icons.Rounded.Block, "Stop recording ${r.appLabel}", MaterialTheme.colorScheme.error) {
                vm.setAppIgnored(pref, true); onDismiss()
            }
            ActionRow(Icons.Rounded.Delete, "Delete this notification", MaterialTheme.colorScheme.error) {
                onDelete(r); onDismiss()
            }
        }
    }
}

/** Detail sheet for one app: today's count, when it pinged you, and controls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    packageName: String,
    appLabel: String,
    records: List<NotificationRecord>,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val pref: AppPref = vm.appPrefFor(packageName, appLabel)
    val mine = records.filter { it.packageName == packageName }
    val top = mine.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key ?: Category.OTHER
    val zone = ZoneId.systemDefault()
    val hourly = IntArray(24).also { h -> mine.forEach { h[Instant.ofEpochMilli(it.postedAt).atZone(zone).hour]++ } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(packageName, top, size = 64.dp, showBadge = false)
                Spacer(Modifier.height(10.dp))
                Text(appLabel, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${mine.size} notification${if (mine.size == 1) "" else "s"} · mostly ${top.label}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            SectionCard("When it notified you") {
                BarChart(
                    values = hourly.toList(),
                    labels = (0 until 24).map { if (it % 6 == 0) InsightEngine.formatHour(it) else "" },
                    tooltip = { h -> "${InsightEngine.formatHour(h)}:  ${hourly[h]}" },
                    height = 80.dp,
                    barColor = top.color,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Category",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 8.dp),
            )
            CategoryPicker(pref.categoryOverride) { c -> vm.setAppCategory(pref, c) }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { vm.openToday(TodayFilter(packageName = packageName, appLabel = appLabel)); onDismiss() },
                    modifier = Modifier.weight(1f),
                ) { Text("See notifications") }
                OutlinedButton(onClick = { openAppNotificationSettings(ctx, packageName) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.NotificationsActive, null, Modifier.padding(end = 6.dp))
                    Text("Settings")
                }
            }
            Spacer(Modifier.height(4.dp))
            ActionRow(Icons.Rounded.Block, "Stop recording $appLabel", MaterialTheme.colorScheme.error) {
                vm.setAppIgnored(pref, true); onDismiss()
            }
        }
    }
}
