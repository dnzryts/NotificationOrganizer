package com.notificationorganizer

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NotificationOrganizerTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableIntStateOf(0) }
                Scaffold(
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                            Tab.entries.forEachIndexed { i, t ->
                                NavigationBarItem(
                                    selected = tab == i,
                                    onClick = { tab = i },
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
                            Tab.SETTINGS -> SettingsScreen(state, vm)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may have just granted access in system settings.
        vm.refreshAccess()
    }
}
