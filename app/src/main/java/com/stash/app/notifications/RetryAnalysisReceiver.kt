package com.stash.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stash.app.StashApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles the Retry action on an analysis-failure notification. */
class RetryAnalysisReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AnalysisNotifier.ACTION_RETRY_ANALYSIS) return
        val saveId = intent.getStringExtra(AnalysisNotifier.EXTRA_SAVE_ID) ?: return
        val app = context.applicationContext as? StashApplication ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.reanalyzeSave(saveId)
            } finally {
                pending.finish()
            }
        }
    }
}
