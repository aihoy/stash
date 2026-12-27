package com.stash.app.data.share

import android.content.Context

/** Small store for warnings found in the background, shown the next time Stash opens. */
object PendingNotices {
    private const val PREFS = "stash_notices"
    private const val KEY_MESSAGES = "pending_messages"

    fun add(context: Context, message: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val messages = prefs.getStringSet(KEY_MESSAGES, emptySet()).orEmpty().toMutableSet()
        messages += message
        prefs.edit().putStringSet(KEY_MESSAGES, messages).apply()
    }

    fun drain(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val messages = prefs.getStringSet(KEY_MESSAGES, emptySet()).orEmpty().toList()
        if (messages.isNotEmpty()) {
            prefs.edit().remove(KEY_MESSAGES).apply()
        }
        return messages
    }
}
