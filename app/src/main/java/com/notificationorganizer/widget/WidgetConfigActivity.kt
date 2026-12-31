package com.notificationorganizer.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notificationorganizer.data.NotificationRepository
import com.notificationorganizer.ui.components.WidgetStyleEditor
import com.notificationorganizer.ui.theme.NotificationOrganizerTheme

/**
 * Opened when a widget is placed (Android 11 and older) or from the widget's
 * Customize/pencil button (Android 12+). Style applies to all copies of the widget.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Accept by default, so backing out still keeps the widget on the home screen.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val repo = NotificationRepository.get(this)
        setContent {
            NotificationOrganizerTheme {
                val settings by repo.settings.collectAsState()
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)
                    ) {
                        Text("Widget style", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Changes apply to every Notification Organizer widget. Resize it by long-pressing it on your home screen.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(20.dp))
                        WidgetStyleEditor(
                            theme = WidgetTheme.from(settings.widgetTheme),
                            opacity = settings.widgetOpacity,
                        ) { theme, opacity ->
                            repo.updateSettings { it.copy(widgetTheme = theme.name, widgetOpacity = opacity) }
                        }
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = { done() }, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                    }
                }
            }
        }
    }

    private fun done() {
        WidgetUpdater.request(this, delayMs = 0)
        finish()
    }
}
