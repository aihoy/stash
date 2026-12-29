package com.stash.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.stash.app.MainActivity
import com.stash.app.R

/** Posts a notification when a shared item finishes AI analysis. */
object AnalysisNotifier {
    const val EXTRA_OPEN_SAVE = "open_save_id"
    private const val CHANNEL_ID = "analysis_finished"
    private const val PREFS = "stash_analysis_notify"
    private const val KEY_PENDING = "pending_save_ids"
    private const val KEY_ASKED = "notification_permission_asked"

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

    fun notifyIfPending(context: Context, saveId: String, title: String, entityName: String?) {
        if (!consumePending(context, saveId)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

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

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SAVE, saveId)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            saveId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_analysis)
            .setContentTitle("Analysis finished")
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(saveId.hashCode(), notification)
        } catch (e: SecurityException) {
            // Permission was revoked between the check and notify.
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Analysis finished",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifies you when Stash finishes analyzing a shared item."
        }
        manager.createNotificationChannel(channel)
    }
}
