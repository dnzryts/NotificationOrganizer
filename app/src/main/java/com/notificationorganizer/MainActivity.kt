package com.notificationorganizer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.foundation.layout.Box

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Notifications),
    DASHBOARD("Dashboard", Icons.Filled.Dashboard),
    INSIGHTS("Insights", Icons.Filled.Lightbulb),
    SETTINGS("Settings", Icons.Filled.Settings),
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
                        NavigationBar {
                            Tab.entries.forEachIndexed { i, t ->
                                NavigationBarItem(
                                    selected = tab == i,
                                    onClick = { tab = i },
                                    icon = { Icon(t.icon, contentDescription = null) },
                                    label = { Text(t.label) },
                                )
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.padding(padding)) {
                        when (Tab.entries[tab]) {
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
