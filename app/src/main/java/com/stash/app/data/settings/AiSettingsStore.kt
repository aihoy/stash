package com.stash.app.data.settings

import android.content.Context

data class AiSettings(
    val geminiKey: String,
    val modelName: String,
    val geminiKeys: List<String> = emptyList(),
    val fallbackModel: String = "",
)

/**
 * Stores the Gemini API keys (encrypted with Android Keystore), the active model,
 * and an optional fallback model. Multiple keys can be rotated when one hits quota.
 */
class AiSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var cachedKeys: List<String>? = null

    @Synchronized
    fun geminiKeys(): List<String> {
        cachedKeys?.let { return it }
        val stored = prefs.getString(KEY_GEMINI_LIST, null)?.let { encrypted ->
            try {
                ApiKeyCrypto.decrypt(encrypted)
            } catch (e: Exception) {
                null
            }
        }
        val loaded = if (stored != null) {
            stored.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        } else {
            val legacy = prefs.getString(KEY_GEMINI, null)?.let { encrypted ->
                try {
                    ApiKeyCrypto.decrypt(encrypted)
                } catch (e: Exception) {
                    null
                }
            }.orEmpty().trim()
            if (legacy.isEmpty()) emptyList() else listOf(legacy)
        }
        cachedKeys = loaded
        return loaded
    }

    @Synchronized
    fun geminiKey(): String {
        val keys = geminiKeys()
        if (keys.isEmpty()) return ""
        val index = prefs.getInt(KEY_ACTIVE_KEY, 0).coerceIn(0, keys.lastIndex)
        return keys[index]
    }

    fun current(): AiSettings = AiSettings(
        geminiKey = geminiKey(),
        modelName = modelName(),
        geminiKeys = geminiKeys(),
        fallbackModel = fallbackModel(),
    )

    @Synchronized
    fun setGeminiKey(key: String) {
        setGeminiKeys(if (key.trim().isEmpty()) emptyList() else listOf(key))
    }

    @Synchronized
    fun setGeminiKeys(keys: List<String>) {
        val clean = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val changed = clean != geminiKeys()
        cachedKeys = clean
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_GEMINI).remove(KEY_GEMINI_LIST).putInt(KEY_ACTIVE_KEY, 0).apply()
            return
        }
        try {
            val encrypted = ApiKeyCrypto.encrypt(clean.joinToString("\n"))
            val index = if (changed) 0 else prefs.getInt(KEY_ACTIVE_KEY, 0).coerceIn(0, clean.lastIndex)
            prefs.edit()
                .putString(KEY_GEMINI_LIST, encrypted)
                .remove(KEY_GEMINI)
                .putInt(KEY_ACTIVE_KEY, index)
                .apply()
        } catch (e: Exception) {
            // Keystore unavailable: keep the keys only for this session.
        }
    }

    @Synchronized
    fun resetActiveGeminiKey() {
        prefs.edit().putInt(KEY_ACTIVE_KEY, 0).apply()
    }

    /** Move to the next saved key after a quota/rate-limit error. */
    @Synchronized
    fun rotateGeminiKey(): Boolean {
        val keys = geminiKeys()
        if (keys.size <= 1) return false
        val current = prefs.getInt(KEY_ACTIVE_KEY, 0).coerceIn(0, keys.lastIndex)
        val next = (current + 1) % keys.size
        prefs.edit().putInt(KEY_ACTIVE_KEY, next).apply()
        return true
    }

    fun modelName(): String = normalizeModel(prefs.getString(KEY_MODEL, null))

    fun setModelName(name: String) {
        prefs.edit().putString(KEY_MODEL, normalizeModel(name)).apply()
    }

    fun fallbackModel(): String {
        val raw = prefs.getString(KEY_FALLBACK_MODEL, null)
        return if (raw == null) DEFAULT_FALLBACK_MODEL else raw.trim().removePrefix("models/")
    }

    fun setFallbackModel(name: String) {
        val clean = name.trim().removePrefix("models/")
        prefs.edit().putString(KEY_FALLBACK_MODEL, clean).apply()
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_FALLBACK_MODEL = "gemini-3.1-flash-lite"
        private const val PREFS = "stash_ai"
        private const val KEY_GEMINI = "gemini_api_key"
        private const val KEY_GEMINI_LIST = "gemini_api_keys"
        private const val KEY_ACTIVE_KEY = "gemini_active_key"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_FALLBACK_MODEL = "gemini_fallback_model"

        fun normalizeModel(name: String?): String {
            val clean = name?.trim().orEmpty().removePrefix("models/")
            return clean.ifEmpty { DEFAULT_MODEL }
        }
    }
}
