package com.notificationorganizer

import android.os.Bundle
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
        setContent {
            NotificationOrganizerTheme {
                if (locked) LockScreen(onUnlock = ::unlock)
                else MainContent()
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
                    Tab.DASHBOARD -> DashboardScreen(state, vm)
                    Tab.INSIGHTS -> InsightsScreen(state, vm)
                    Tab.SETTINGS -> SettingsScreen(state, vm, onAppLockChange = ::setAppLock)
                }
            }
        }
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
    }

    companion object {
        /** Survives activity re-creation; 0 means "not in background". */
        private var backgroundedAt = 0L
    }
}
