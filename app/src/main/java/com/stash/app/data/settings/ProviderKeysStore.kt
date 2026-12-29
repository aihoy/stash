package com.stash.app.data.settings

import android.content.Context
import com.stash.app.data.db.EntityProvider

/** Encrypted API keys for the official cover sources (TMDB, RAWG). AniList and GitHub need none. */
class ProviderKeysStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var cachedTmdb: String? = prefs.getString(KEY_TMDB, null)?.let { ApiKeyCrypto.decrypt(it) }
    private var cachedRawg: String? = prefs.getString(KEY_RAWG, null)?.let { ApiKeyCrypto.decrypt(it) }

    @Synchronized
    fun tmdbKey(): String = cachedTmdb ?: ""

    @Synchronized
    fun setTmdbKey(key: String) {
        cachedTmdb = store(KEY_TMDB, key)
    }

    @Synchronized
    fun rawgKey(): String = cachedRawg ?: ""

    @Synchronized
    fun setRawgKey(key: String) {
        cachedRawg = store(KEY_RAWG, key)
    }

    @Synchronized
    fun keyFor(provider: String): String = when (provider) {
        EntityProvider.TMDB -> tmdbKey()
        EntityProvider.RAWG -> rawgKey()
        else -> ""
    }

    private fun store(prefKey: String, value: String): String {
        val clean = value.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(prefKey).apply()
        } else {
            try {
                prefs.edit().putString(prefKey, ApiKeyCrypto.encrypt(clean)).apply()
            } catch (e: Exception) {
                // Keystore unavailable: keep the key for this session only.
            }
        }
        return clean
    }

    private companion object {
        const val PREFS = "stash_providers"
        const val KEY_TMDB = "tmdb_api_key"
        const val KEY_RAWG = "rawg_api_key"
    }
}
