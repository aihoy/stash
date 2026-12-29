package com.stash.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.stash.app.MainActivity
import com.stash.app.R
import com.stash.app.data.settings.AppPreferences

/** Posts notifications for analysis results and failures. */
object AnalysisNotifier {
    const val EXTRA_OPEN_SAVE = "open_save_id"
    const val ACTION_RETRY_ANALYSIS = "com.stash.app.action.RETRY_ANALYSIS"
    const val EXTRA_SAVE_ID = "retry_save_id"
    private const val PREFS = "stash_analysis_notify"
    private const val KEY_PENDING = "pending_save_ids"
    private const val KEY_ASKED = "notification_permission_asked"
    private const val GROUP_KEY = "com.stash.app.ANALYSIS"
    private const val SUMMARY_ID = 1_900_001

    fun requestPermissionIfNeeded(activity: ComponentActivity, launcher: ActivityResultLauncher<String>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return
        }
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED, false)) return
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Remember that these newly shared saves should notify when their analysis finishes. */
    fun markPending(context: Context, saveIds: List<String>) {
        if (saveIds.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pending = prefs.getStringSet(KEY_PENDING, emptySet()).orEmpty().toMutableSet()
        pending.addAll(saveIds)
        prefs.edit().putStringSet(KEY_PENDING, pending).apply()
    }

    private fun consumePending(context: Context, saveId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pending = prefs.getStringSet(KEY_PENDING, emptySet()).orEmpty().toMutableSet()
        if (!pending.remove(saveId)) return false
        prefs.edit().putStringSet(KEY_PENDING, pending).apply()
        return true
    }

    private fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun channelId(sound: Boolean, vibrate: Boolean): String =
        "analysis_finished_${if (sound) "s" else "n"}_${if (vibrate) "v" else "n"}"

    private fun ensureChannel(context: Context, sound: Boolean, vibrate: Boolean): String {
        val id = channelId(sound, vibrate)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return id
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(id) != null) return id
        val channel = NotificationChannel(
            id,
            "Analysis finished",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifies you when Stash finishes analyzing a shared item or fails to analyze it."
            enableVibration(vibrate)
            if (sound) {
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            } else {
                setSound(null, null)
            }
        }
        manager.createNotificationChannel(channel)
        return id
    }

    private fun openSaveIntent(context: Context, saveId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SAVE, saveId)
        }
        return PendingIntent.getActivity(
            context,
            saveId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun notifyIfPending(context: Context, saveId: String, title: String, entityName: String?) {
        if (!consumePending(context, saveId)) return
        val prefs = AppPreferences(context).state.value
        if (!prefs.notificationEnabled) return
        if (prefs.notificationBackgroundOnly && AppVisibility.isForeground) return
        if (!hasPermission(context)) return

        val channelId = ensureChannel(context, prefs.notificationSound, prefs.notificationVibrate)
        val cleanTitle = title.trim().ifBlank { "Your saved item" }
        val found = entityName?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("unknown", ignoreCase = true)
        }
        val hasDistinctFound = found != null && !found.equals(cleanTitle, ignoreCase = true)
        val shortText = if (hasDistinctFound) {
            "$cleanTitle — Found: $found"
        } else {
            "Finished analyzing \"$cleanTitle\""
        }
        val bigText = if (hasDistinctFound) {
            "\"$cleanTitle\"\nFound: $found"
        } else {
            "Finished analyzing \"$cleanTitle\""
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_analysis)
            .setContentTitle("Analysis finished")
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(openSaveIntent(context, saveId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
        try {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(saveId.hashCode(), notification)
            updateGroupSummary(context, channelId)
        } catch (e: SecurityException) {
            // Permission was revoked between the check and notify.
        }
    }

    private fun updateGroupSummary(context: Context, channelId: String) {
        val manager = NotificationManagerCompat.from(context)
        val active = manager.activeNotifications.orEmpty()
            .count { it.notification.group == GROUP_KEY && it.id != SUMMARY_ID }
        if (active <= 1) {
            manager.cancel(SUMMARY_ID)
            return
        }
        val summary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_analysis)
            .setContentTitle("Stash")
            .setContentText("$active items analyzed")
            .setStyle(NotificationCompat.InboxStyle().setSummaryText("$active items analyzed"))
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    SUMMARY_ID,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setAutoCancel(true)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .build()
        try {
            manager.notify(SUMMARY_ID, summary)
        } catch (e: SecurityException) {
            // ignore
        }
    }

    fun notifyFailure(context: Context, saveId: String, title: String, reason: String) {
        val prefs = AppPreferences(context).state.value
        if (!prefs.notificationEnabled || !prefs.notificationFailures) return
        if (prefs.notificationBackgroundOnly && AppVisibility.isForeground) return
        if (!hasPermission(context)) return
        val channelId = ensureChannel(context, prefs.notificationSound, prefs.notificationVibrate)
        val cleanTitle = title.trim().ifBlank { "Saved item" }
        val cleanReason = reason.trim().ifBlank { "AI could not analyze this save." }
        val retryIntent = PendingIntent.getBroadcast(
            context,
            saveId.hashCode() + 17,
            Intent(context, RetryAnalysisReceiver::class.java).apply {
                action = ACTION_RETRY_ANALYSIS
                putExtra(EXTRA_SAVE_ID, saveId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_analysis)
            .setContentTitle("Analysis failed")
            .setContentText(cleanTitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$cleanTitle\n$cleanReason"))
            .setContentIntent(openSaveIntent(context, saveId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Retry", retryIntent)
            .setGroup(GROUP_KEY)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
        try {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(saveId.hashCode() + 100_000, notification)
            updateGroupSummary(context, channelId)
        } catch (e: SecurityException) {
            // ignore
        }
    }
}
