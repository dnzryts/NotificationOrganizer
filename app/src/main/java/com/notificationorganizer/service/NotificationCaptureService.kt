package com.notificationorganizer.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.notificationorganizer.data.NotificationRepository
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Receives every notification posted on the device (once the user grants
 * Notification Access) and stores a categorized copy.
 */
class NotificationCaptureService : NotificationListenerService() {

    private val worker = Executors.newSingleThreadExecutor()
    private val labelCache = ConcurrentHashMap<String, String>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName) return
        // Skip noise: ongoing (music, downloads, navigation), group summaries, and silent progress updates.
        if (sbn.isOngoing) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.lastOrNull()?.toString()

        val pkg = sbn.packageName
        val postedAt = sbn.postTime
        val key = sbn.key
        val sysCategory = n.category

        worker.execute {
            runCatching {
                NotificationRepository.get(applicationContext).record(
                    key = key,
                    packageName = pkg,
                    appLabel = appLabel(pkg),
                    title = title?.take(300),
                    text = text?.take(2000),
                    systemCategory = sysCategory,
                    postedAt = postedAt,
                )
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun appLabel(pkg: String): String = labelCache.getOrPut(pkg) {
        try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkg.substringAfterLast('.')
        }
    }

    companion object {
        fun isAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, NotificationCaptureService::class.java)
            return flat.split(":").mapNotNull { ComponentName.unflattenFromString(it) }.any { it == me }
        }
    }
}
