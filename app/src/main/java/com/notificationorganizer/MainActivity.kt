package com.notificationorganizer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.TaskAlt
import com.notificationorganizer.ui.components.TaskEditorSheet
import com.notificationorganizer.ui.screens.TasksScreen
import android.os.SystemClock
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.animation.Crossfade
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notificationorganizer.ui.AppLock
import com.notificationorganizer.ui.LockScreen
import com.notificationorganizer.ui.MainViewModel
import com.notificationorganizer.ui.screens.DashboardScreen
import com.notificationorganizer.ui.screens.InsightsScreen
import com.notificationorganizer.ui.screens.SettingsScreen
import com.notificationorganizer.ui.screens.TodayScreen
import com.notificationorganizer.ui.theme.NotificationOrganizerTheme

private enum class Tab(val label: String, val selectedIcon: ImageVector, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.Notifications, Icons.Outlined.Notifications),
    TASKS("Tasks", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    DASHBOARD("Dashboard", Icons.Rounded.SpaceDashboard, Icons.Outlined.SpaceDashboard),
    INSIGHTS("Insights", Icons.Rounded.Lightbulb, Icons.Outlined.Lightbulb),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

class MainActivity : AppCompatActivity() {

    private val vm: MainViewModel by viewModels()

    /** True while the lock screen is showing. Compose state, so the UI swaps automatically. */
    private var locked by mutableStateOf(false)
    private var prompting = false

    private val lockSettings get() = vm.repo.settings.value

    private fun unlock() {
        if (prompting) return
        prompting = true
        AppLock.authenticate(
            this, "Unlock Notification Organizer", "Confirm it's you",
            onSuccess = { prompting = false; locked = false },
            onError = { prompting = false },
        )
    }

    /** Turning the lock on or off always requires proving it's you first. */
    private fun setAppLock(enable: Boolean) {
        if (enable && !AppLock.isAvailable(this)) {
            Toast.makeText(this, "Set up a fingerprint or screen lock in your phone settings first.", Toast.LENGTH_LONG).show()
            return
        }
        AppLock.authenticate(
            this,
            if (enable) "Turn on app lock" else "Turn off app lock",
            "Confirm with your fingerprint or screen lock",
            onSuccess = { vm.updateSettings { it.copy(appLock = enable) } },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked = savedInstanceState?.getBoolean("locked") ?: lockSettings.appLock
        handleIntent(intent)
        setContent {
            NotificationOrganizerTheme {
                if (locked) LockScreen(onUnlock = ::unlock)
                else {
                    MainContent()
                    TaskEditorHost()
                }
            }
        }
    }

    @Composable
    private fun MainContent() {
        val state by vm.state.collectAsStateWithLifecycle()
        val tab by vm.tab.collectAsStateWithLifecycle()
        val filter by vm.filter.collectAsStateWithLifecycle()
        // Back: first clear a Today filter, then return to Today, then leave the app.
        BackHandler(enabled = tab != 0 || filter.isActive) {
            if (tab != 0) vm.tab.value = 0 else vm.setFilter(com.notificationorganizer.ui.TodayFilter())
        }
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                    Tab.entries.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = {
                                if (tab == i && i == 0) vm.setFilter(com.notificationorganizer.ui.TodayFilter())
                                vm.tab.value = i
                            },
                            icon = { Icon(if (tab == i) t.selectedIcon else t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Crossfade(
                targetState = Tab.entries[tab],
                modifier = Modifier.padding(padding),
                label = "tab",
            ) { current ->
                when (current) {
                    Tab.TODAY -> TodayScreen(state, vm)
                    Tab.TASKS -> TasksScreen(state, vm)
                    Tab.DASHBOARD -> DashboardScreen(state, vm)
                    Tab.INSIGHTS -> InsightsScreen(state, vm)
                    Tab.SETTINGS -> SettingsScreen(
                        state, vm,
                        onAppLockChange = ::setAppLock,
                        onRequestNotifications = { ensureNotificationPermission(force = true) },
                    )
                }
            }
        }
    }

    @Composable
    private fun TaskEditorHost() {
        val editing by vm.editing.collectAsStateWithLifecycle()
        editing?.let { t ->
            val why by produceState<com.notificationorganizer.domain.TaskScore?>(null, t.id, t.sourceNotificationId) {
                value = vm.repo.reasonsFor(t)
            }
            TaskEditorSheet(
                initial = t,
                why = why,
                onDismiss = vm::closeEditor,
                onSave = { saved ->
                    if (saved.dueAt != null) ensureNotificationPermission(force = true)
                    vm.saveTask(saved)
                    Toast.makeText(this, if (t.id == 0L) "Task added" else "Task saved", Toast.LENGTH_SHORT).show()
                },
                onDelete = { del -> vm.deleteTask(del); vm.closeEditor() },
            )
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) Toast.makeText(this, "Reminders need notification permission (Settings → Apps → Notification Organizer).", Toast.LENGTH_LONG).show()
        }

    /** Android 13+: ask to post notifications (reminders, suggestions). Without [force] it asks only once. */
    fun ensureNotificationPermission(force: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (!force && prefs.getBoolean("asked_post_notifications", false)) return
        prefs.edit().putBoolean("asked_post_notifications", true).apply()
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun handleIntent(intent: Intent?) {
        val tab = intent?.getIntExtra(EXTRA_OPEN_TAB, -1) ?: -1
        if (tab >= 0) vm.tab.value = tab
        val editId = intent?.getLongExtra(EXTRA_EDIT_TASK, -1L) ?: -1L
        if (editId > 0) vm.editTaskById(editId)
        if (intent?.getBooleanExtra(EXTRA_NEW_TASK, false) == true) vm.newTask()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("locked", locked)
    }

    override fun onStop() {
        super.onStop()
        // Ignore stops caused by our own fingerprint dialog or a rotation.
        if (prompting || isChangingConfigurations) return
        backgroundedAt = SystemClock.elapsedRealtime()
        com.notificationorganizer.widget.WidgetUpdater.request(this)
        // "Immediately": lock now so the recent-apps preview shows the lock screen, not your notifications.
        if (lockSettings.appLock && lockSettings.lockGraceSeconds == 0) locked = true
    }

    override fun onStart() {
        super.onStart()
        val s = lockSettings
        if (s.appLock && backgroundedAt > 0 &&
            SystemClock.elapsedRealtime() - backgroundedAt >= s.lockGraceSeconds * 1000L
        ) locked = true
        backgroundedAt = 0
    }

    override fun onResume() {
        super.onResume()
        // The user may have just granted access in system settings.
        vm.refreshAccess()
        // Once notifications are being captured, ask (once) so task suggestions and reminders can be shown.
        if (vm.state.value.accessGranted && vm.repo.settings.value.suggestTasks) ensureNotificationPermission()
    }

    companion object {
        const val EXTRA_OPEN_TAB = "open_tab"
        const val TAB_TASKS = 1
        const val EXTRA_EDIT_TASK = "edit_task"
        const val EXTRA_NEW_TASK = "new_task"

        /** Survives activity re-creation; 0 means "not in background". */
        private var backgroundedAt = 0L
    }
}
