package com.stash.app.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HomeLayoutOption(val key: String, val label: String) {
    Grid2("grid2", "Grid 2"),
    Grid3("grid3", "Grid 3"),
    List("list", "List"),
}

enum class HomeSortOption(val key: String, val label: String) {
    Newest("newest", "Newest"),
    Oldest("oldest", "Oldest"),
    Title("title", "Title A–Z"),
    Source("source", "Source"),
    Type("type", "Type"),
    Entity("entity", "Entity"),
}

enum class PromptDetailLevel(val key: String, val label: String, val instruction: String) {
    Concise(
        "concise",
        "Concise",
        "Keep the description to 1–2 short sentences and key_takeaways to at most 3 short items.",
    ),
    Balanced(
        "balanced",
        "Balanced",
        "Use 1–3 clear sentences for the description and a normal set of useful key_takeaways.",
    ),
    Detailed(
        "detailed",
        "Detailed",
        "Write 3–4 richer sentences for the description and up to 6 useful key_takeaways.",
    ),
}

data class AppPreferencesState(
    val homeLayout: HomeLayoutOption = HomeLayoutOption.Grid2,
    val homeSort: HomeSortOption = HomeSortOption.Newest,
    val wifiOnlyVideos: Boolean = false,
    val notificationEnabled: Boolean = true,
    val notificationBackgroundOnly: Boolean = false,
    val notificationSound: Boolean = true,
    val notificationVibrate: Boolean = true,
    val notificationFailures: Boolean = true,
    val autoDeleteVideosDays: Int = 0,
    val trashRetentionDays: Int = 30,
    val promptDetail: PromptDetailLevel = PromptDetailLevel.Balanced,
    val customTypeTags: List<String> = emptyList(),
    val recentCollectionIds: List<String> = emptyList(),
)

/** Normalizes a type tag to the same Title Case, single-line label used by AI analysis. */
fun normalizeTypeLabel(input: String): String {
    val clean = input.trim()
        .replace(Regex("""\s+"""), " ")
        .trim('.', ',', ';', ':', '#')
        .take(32)
    if (clean.isEmpty()) return ""
    return clean.split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}

/** Lightweight app preferences that don't belong in the Room database. */
class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppPreferencesState> = _state.asStateFlow()

    private fun load(): AppPreferencesState {
        val layout = HomeLayoutOption.entries.firstOrNull { it.key == prefs.getString(KEY_HOME_LAYOUT, null) }
            ?: HomeLayoutOption.Grid2
        val sort = HomeSortOption.entries.firstOrNull { it.key == prefs.getString(KEY_HOME_SORT, null) }
            ?: HomeSortOption.Newest
        val prompt = PromptDetailLevel.entries.firstOrNull { it.key == prefs.getString(KEY_PROMPT_DETAIL, null) }
            ?: PromptDetailLevel.Balanced
        val recent = prefs.getString(KEY_RECENT_COLLECTIONS, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.take(8)
            .orEmpty()
        val customTypeTags = prefs.getString(KEY_CUSTOM_TYPE_TAGS, null)
            ?.split('\n')
            ?.map(::normalizeTypeLabel)
            ?.filter { it.isNotEmpty() }
            ?.distinctBy { it.lowercase() }
            ?.take(40)
            .orEmpty()
        return AppPreferencesState(
            homeLayout = layout,
            homeSort = sort,
            wifiOnlyVideos = prefs.getBoolean(KEY_WIFI_ONLY, false),
            notificationEnabled = prefs.getBoolean(KEY_NOTIFY_ENABLED, true),
            notificationBackgroundOnly = prefs.getBoolean(KEY_NOTIFY_BACKGROUND_ONLY, false),
            notificationSound = prefs.getBoolean(KEY_NOTIFY_SOUND, true),
            notificationVibrate = prefs.getBoolean(KEY_NOTIFY_VIBRATE, true),
            notificationFailures = prefs.getBoolean(KEY_NOTIFY_FAILURES, true),
            autoDeleteVideosDays = prefs.getInt(KEY_AUTO_DELETE_VIDEOS_DAYS, 0).coerceAtLeast(0),
            trashRetentionDays = prefs.getInt(KEY_TRASH_RETENTION_DAYS, 30).coerceAtLeast(0),
            promptDetail = prompt,
            customTypeTags = customTypeTags,
            recentCollectionIds = recent,
        )
    }

    private fun update(transform: (AppPreferencesState) -> AppPreferencesState) {
        _state.value = transform(_state.value)
    }

    fun refresh() {
        _state.value = load()
    }

    fun setHomeLayout(value: HomeLayoutOption) {
        prefs.edit().putString(KEY_HOME_LAYOUT, value.key).apply()
        update { it.copy(homeLayout = value) }
    }

    fun setHomeSort(value: HomeSortOption) {
        prefs.edit().putString(KEY_HOME_SORT, value.key).apply()
        update { it.copy(homeSort = value) }
    }

    fun setWifiOnlyVideos(value: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()
        update { it.copy(wifiOnlyVideos = value) }
    }

    fun setNotificationEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_ENABLED, value).apply()
        update { it.copy(notificationEnabled = value) }
    }

    fun setNotificationBackgroundOnly(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_BACKGROUND_ONLY, value).apply()
        update { it.copy(notificationBackgroundOnly = value) }
    }

    fun setNotificationSound(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_SOUND, value).apply()
        update { it.copy(notificationSound = value) }
    }

    fun setNotificationVibrate(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_VIBRATE, value).apply()
        update { it.copy(notificationVibrate = value) }
    }

    fun setNotificationFailures(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_FAILURES, value).apply()
        update { it.copy(notificationFailures = value) }
    }

    fun setAutoDeleteVideosDays(days: Int) {
        val clean = days.coerceAtLeast(0)
        prefs.edit().putInt(KEY_AUTO_DELETE_VIDEOS_DAYS, clean).apply()
        update { it.copy(autoDeleteVideosDays = clean) }
    }

    fun setTrashRetentionDays(days: Int) {
        val clean = days.coerceAtLeast(0)
        prefs.edit().putInt(KEY_TRASH_RETENTION_DAYS, clean).apply()
        update { it.copy(trashRetentionDays = clean) }
    }

    fun setPromptDetail(value: PromptDetailLevel) {
        prefs.edit().putString(KEY_PROMPT_DETAIL, value.key).apply()
        update { it.copy(promptDetail = value) }
    }

    fun recordRecentCollection(id: String?) {
        val clean = id?.trim().orEmpty()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + _state.value.recentCollectionIds.filterNot { it == clean }).take(8)
        prefs.edit().putString(KEY_RECENT_COLLECTIONS, next.joinToString("\n")).apply()
        update { it.copy(recentCollectionIds = next) }
    }

    private fun updateCustomTypeTags(tags: List<String>) {
        val clean = tags
            .map(::normalizeTypeLabel)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(40)
        prefs.edit().putString(KEY_CUSTOM_TYPE_TAGS, clean.joinToString("\n")).apply()
        update { it.copy(customTypeTags = clean) }
    }

    fun addCustomTypeTag(raw: String): String? {
        val label = normalizeTypeLabel(raw)
        if (label.isEmpty()) return null
        val current = _state.value.customTypeTags
        if (current.any { it.equals(label, ignoreCase = true) }) return null
        updateCustomTypeTags(current + label)
        return label
    }

    fun removeCustomTypeTag(raw: String) {
        val label = raw.trim()
        if (label.isEmpty()) return
        updateCustomTypeTags(_state.value.customTypeTags.filterNot { it.equals(label, ignoreCase = true) })
    }

    fun renameCustomTypeTag(old: String, new: String) {
        val oldLabel = old.trim()
        val newLabel = normalizeTypeLabel(new)
        val current = _state.value.customTypeTags
        if (current.none { it.equals(oldLabel, ignoreCase = true) }) return
        updateCustomTypeTags(
            current.mapNotNull { tag ->
                when {
                    tag.equals(oldLabel, ignoreCase = true) -> newLabel.takeIf { it.isNotEmpty() }
                    else -> tag
                }
            },
        )
    }

    companion object {
        private const val PREFS = "stash_app_prefs"
        private const val KEY_HOME_LAYOUT = "home_layout"
        private const val KEY_HOME_SORT = "home_sort"
        private const val KEY_WIFI_ONLY = "wifi_only_videos"
        private const val KEY_NOTIFY_ENABLED = "notify_enabled"
        private const val KEY_NOTIFY_BACKGROUND_ONLY = "notify_background_only"
        private const val KEY_NOTIFY_SOUND = "notify_sound"
        private const val KEY_NOTIFY_VIBRATE = "notify_vibrate"
        private const val KEY_NOTIFY_FAILURES = "notify_failures"
        private const val KEY_AUTO_DELETE_VIDEOS_DAYS = "auto_delete_videos_days"
        private const val KEY_TRASH_RETENTION_DAYS = "trash_retention_days"
        private const val KEY_PROMPT_DETAIL = "prompt_detail"
        private const val KEY_CUSTOM_TYPE_TAGS = "custom_type_tags"
        private const val KEY_RECENT_COLLECTIONS = "recent_collections"
    }
}
