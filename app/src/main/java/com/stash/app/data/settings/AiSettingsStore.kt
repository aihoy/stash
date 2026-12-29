package com.stash.app.data.settings

import android.content.Context

data class AiSettings(val geminiKey: String, val modelName: String)

/** Stores the Gemini API key encrypted with an Android Keystore key, and the model name. */
class AiSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var cachedKey: String? = prefs.getString(KEY_GEMINI, null)?.let { ApiKeyCrypto.decrypt(it) }

    fun current(): AiSettings = AiSettings(geminiKey(), modelName())

    @Synchronized
    fun geminiKey(): String = cachedKey ?: ""

    @Synchronized
    fun setGeminiKey(key: String) {
        val clean = key.trim()
        cachedKey = clean
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_GEMINI).apply()
        } else {
            try {
                prefs.edit().putString(KEY_GEMINI, ApiKeyCrypto.encrypt(clean)).apply()
            } catch (e: Exception) {
                // Keystore unavailable: keep the key only for this session.
            }
        }
    }

    fun modelName(): String = normalizeModel(prefs.getString(KEY_MODEL, null))

    fun setModelName(name: String) {
        prefs.edit().putString(KEY_MODEL, normalizeModel(name)).apply()
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        private const val PREFS = "stash_ai"
        private const val KEY_GEMINI = "gemini_api_key"
        private const val KEY_MODEL = "gemini_model"

        fun normalizeModel(name: String?): String {
            val clean = name?.trim().orEmpty().removePrefix("models/")
            return clean.ifEmpty { DEFAULT_MODEL }
        }
    }
}
