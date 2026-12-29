package com.stash.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.data.settings.AccentColor
import com.stash.app.data.settings.AiSettingsStore
import com.stash.app.data.settings.FontSizeOption
import com.stash.app.data.settings.PromptDetailLevel
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.settings.ThemeSettings
import com.stash.app.data.settings.normalizeHexColor
import com.stash.app.ui.AiSettingsViewModel
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.components.PillSegmentedControl
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.colorFor
import com.stash.app.ui.theme.subtleBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(
    theme: ThemeSettings,
    onBackgroundSelected: (ThemeBackground) -> Unit,
    onAccentSelected: (AccentColor) -> Unit,
    onCustomAccentSelected: (String?) -> Unit,
    onFontSizeSelected: (FontSizeOption) -> Unit,
    aiViewModel: AiSettingsViewModel,
    viewModel: StashViewModel,
    archivedCount: Int,
    onOpenArchive: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val aiState by aiViewModel.state.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val types by viewModel.types.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val trashedSaves by viewModel.trashedSaves.collectAsStateWithLifecycle()
    var showDeleteVideosDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportIncludeVideos by remember { mutableStateOf(true) }
    var customHex by remember(theme.customAccentHex) { mutableStateOf(theme.customAccentHex.orEmpty()) }
    var hexError by remember { mutableStateOf(false) }
    var renameTypeOld by remember { mutableStateOf<String?>(null) }
    var renameTypeNew by remember { mutableStateOf("") }
    var showAddTypeDialog by remember { mutableStateOf(false) }
    var newTypeName by remember { mutableStateOf("") }
    var addTypeError by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) aiViewModel.exportBackup(uri, exportIncludeVideos)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) aiViewModel.importBackup(uri)
    }
    val alboLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) aiViewModel.importAlbo(uri)
    }
    LaunchedEffect(Unit) {
        aiViewModel.refreshVideoStorage()
        viewModel.refreshStorage()
        viewModel.refreshQueue()
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 112.dp),
        ) {
        Text(
            text = "APPEARANCE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Text(
                    text = "Background",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                PillSegmentedControl(
                    options = ThemeBackground.entries,
                    selected = theme.background,
                    label = { it.label },
                    onSelect = onBackgroundSelected,
                    fillWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(26.dp))
                Text(
                    text = "Accent",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = 4,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccentColor.entries.forEach { accent ->
                        AccentSwatch(
                            accent = accent,
                            selected = theme.customAccentHex == null && accent == theme.accent,
                            light = theme.background == ThemeBackground.Light,
                            onClick = { onAccentSelected(accent) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "Custom accent (hex)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StashTextField(
                        value = customHex,
                        onValueChange = {
                            customHex = it
                            hexError = false
                        },
                        placeholder = "#C2AEFF",
                        label = "Hex color",
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val clean = normalizeHexColor(customHex)
                            if (clean == null) {
                                hexError = true
                            } else {
                                hexError = false
                                onCustomAccentSelected(clean)
                            }
                        },
                        shape = RoundedCornerShape(StashRadius.pill),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text("Apply", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (hexError) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Enter a 6-digit hex color like #C2AEFF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (theme.customAccentHex != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Using custom accent ${theme.customAccentHex}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "Font size",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                PillSegmentedControl(
                    options = FontSizeOption.entries,
                    selected = theme.fontSize,
                    label = { it.label },
                    onSelect = onFontSizeSelected,
                    fillWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "AI",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Text(
                    text = "Gemini API key",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                StashTextField(
                    value = aiState.apiKey,
                    onValueChange = aiViewModel::onKeyChange,
                    placeholder = "Paste your API key",
                    label = "API key",
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Encrypted with Android Keystore on this device. Never logged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Backup API keys",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                StashTextField(
                    value = aiState.additionalKeys,
                    onValueChange = aiViewModel::onAdditionalKeysChange,
                    placeholder = "One key per line",
                    label = "More keys (optional)",
                    singleLine = false,
                    minLines = 2,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Optional extra Gemini keys (for example from another Google account). Stash rotates to the next key when one hits its quota.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "Model",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                StashTextField(
                    value = aiState.model,
                    onValueChange = aiViewModel::onModelChange,
                    placeholder = AiSettingsStore.DEFAULT_MODEL,
                    label = "Model name",
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                ) {
                    MODEL_PRESETS.forEach { preset ->
                        PresetChip(
                            label = preset.label,
                            selected = aiState.model.trim().equals(preset.id, ignoreCase = true),
                            onClick = { aiViewModel.onModelChange(preset.id) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Quick presets. Free-tier quotas: Flash-Lite ~15 RPM / 500 per day; Flash models are smarter but usually much tighter. Gemma models are free/high-limit but weaker for video and JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "Fallback model",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                StashTextField(
                    value = aiState.fallbackModel,
                    onValueChange = aiViewModel::onFallbackModelChange,
                    placeholder = "Leave empty to disable",
                    label = "Fallback model name",
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tried automatically when the main model is rate-limited or unavailable. Leave empty to disable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "AI detail level",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                PillSegmentedControl(
                    options = PromptDetailLevel.entries,
                    selected = preferences.promptDetail,
                    label = { it.label },
                    onSelect = viewModel::setPromptDetail,
                    fillWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = aiViewModel::testKey,
                    enabled = aiState.apiKey.isNotBlank() && !aiState.testing,
                    shape = RoundedCornerShape(StashRadius.pill),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (aiState.testing) "Testing…" else "Test key",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val message = aiState.testMessage
                if (message != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (aiState.testOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "OFFICIAL COVERS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Anime, manga and manhwa use AniList; films/series use TMDB; games use RAWG; software uses Gemini official-site lookup. Except software, those need no Gemini key.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                ProviderKeyFields(
                    title = "TMDB API key",
                    note = "For films and series. Free key from themoviedb.org. Encrypted with Android Keystore on this device. Never logged.",
                    value = aiState.tmdbKey,
                    testing = aiState.tmdbTesting,
                    message = aiState.tmdbMessage,
                    messageOk = aiState.tmdbOk,
                    onValueChange = aiViewModel::onTmdbKeyChange,
                    onTest = aiViewModel::testTmdbKey,
                )
                Spacer(Modifier.height(24.dp))
                ProviderKeyFields(
                    title = "RAWG API key",
                    note = "For games. Free key from rawg.io. Encrypted with Android Keystore on this device. Never logged.",
                    value = aiState.rawgKey,
                    testing = aiState.rawgTesting,
                    message = aiState.rawgMessage,
                    messageOk = aiState.rawgOk,
                    onValueChange = aiViewModel::onRawgKeyChange,
                    onTest = aiViewModel::testRawgKey,
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "VIDEO STORAGE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved videos",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                !aiState.videosLoaded -> "Checking video storage…"
                                aiState.videoCount == 0 -> "No videos saved"
                                else -> {
                                    val count = if (aiState.videoCount == 1) "1 video" else "${aiState.videoCount} videos"
                                    "${formatBytes(aiState.videoBytes)} used by $count"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { showDeleteVideosDialog = true },
                    enabled = aiState.videoCount > 0 && !aiState.deletingVideos,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (aiState.deletingVideos) "Deleting…" else "Delete videos",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Storage breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                val stats = storage
                if (stats == null) {
                    Text(
                        text = "Calculating storage…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    StorageLine("Videos", "${formatBytes(stats.videoBytes)} · ${stats.videoCount}")
                    StorageLine("Images", "${formatBytes(stats.imageBytes)} · ${stats.imageCount}")
                    StorageLine("Thumbnails", "${formatBytes(stats.thumbnailBytes)} · ${stats.thumbnailCount}")
                    StorageLine("Collection covers", "${formatBytes(stats.coverBytes)} · ${stats.coverCount}")
                    StorageLine("Database", formatBytes(stats.databaseBytes))
                    StorageLine("Unused files", formatBytes(stats.orphanBytes))
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { viewModel.clearOrphanedFiles() },
                    shape = RoundedCornerShape(StashRadius.pill),
                    border = MaterialTheme.colorScheme.subtleBorder,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Clean unused files", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(22.dp))
                SettingSwitchRow(
                    title = "Download videos only on Wi-Fi",
                    subtitle = "Avoid mobile data for Instagram/TikTok videos",
                    checked = preferences.wifiOnlyVideos,
                    onCheckedChange = viewModel::setWifiOnlyVideos,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Auto-delete downloaded videos",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Older downloaded video files are removed automatically. Saves stay.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                SettingsOptionRow(
                    options = listOf("Off" to 0, "7 days" to 7, "30 days" to 30, "90 days" to 90),
                    selected = preferences.autoDeleteVideosDays,
                    onSelect = viewModel::setAutoDeleteVideosDays,
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "ARCHIVE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            onClick = onOpenArchive,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Archived saves",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (archivedCount == 1) "1 archived save" else "$archivedCount archived saves",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "TRASH",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Surface(
                    onClick = onOpenTrash,
                    shape = RoundedCornerShape(StashRadius.media),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = MaterialTheme.colorScheme.subtleBorder,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Trash",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = when (trashedSaves.size) {
                                    0 -> "No deleted saves"
                                    1 -> "1 save can be restored"
                                    else -> "${trashedSaves.size} saves can be restored"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Permanently delete after",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Deleted saves and their videos stay in Trash until this time passes, so you can restore them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                SettingsOptionRow(
                    options = listOf("7 days" to 7, "30 days" to 30, "90 days" to 90, "Never" to 0),
                    selected = preferences.trashRetentionDays,
                    onSelect = viewModel::setTrashRetentionDays,
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "QUEUE & JOBS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            onClick = onOpenQueue,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Queue & failed jobs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val q = queue
                    Text(
                        text = if (q == null) {
                            "Pending fetches, analyses, entities and retries"
                        } else {
                            "${q.totalPending} pending · ${q.totalFailed} failed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "NOTIFICATIONS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SettingSwitchRow(
                    title = "Analysis notifications",
                    subtitle = "Notify when a shared item finishes analyzing",
                    checked = preferences.notificationEnabled,
                    onCheckedChange = viewModel::setNotificationEnabled,
                )
                SettingSwitchRow(
                    title = "Only when app is in background",
                    subtitle = "Skip banners while you are already using Stash",
                    checked = preferences.notificationBackgroundOnly,
                    onCheckedChange = viewModel::setNotificationBackgroundOnly,
                )
                SettingSwitchRow(
                    title = "Sound",
                    subtitle = "Play a notification sound",
                    checked = preferences.notificationSound,
                    onCheckedChange = viewModel::setNotificationSound,
                )
                SettingSwitchRow(
                    title = "Vibration",
                    subtitle = "Vibrate for notifications",
                    checked = preferences.notificationVibrate,
                    onCheckedChange = viewModel::setNotificationVibrate,
                )
                SettingSwitchRow(
                    title = "Failure notifications",
                    subtitle = "Tell me when analysis fails, with a Retry button",
                    checked = preferences.notificationFailures,
                    onCheckedChange = viewModel::setNotificationFailures,
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "TAGS & TYPES",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Text(
                    text = "Type tags",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Rename a type across every save, or add a tag you want the AI to use for matching saves.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                val customTags = preferences.customTypeTags
                if (types.isEmpty()) {
                    Text(
                        text = "No types yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                ) {
                    types.forEach { type ->
                        val isSuggestion = customTags.any { it.equals(type, ignoreCase = true) }
                        Surface(
                            onClick = {
                                renameTypeOld = type
                                renameTypeNew = type
                            },
                            shape = RoundedCornerShape(StashRadius.pill),
                            color = if (isSuggestion) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (isSuggestion) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            border = MaterialTheme.colorScheme.subtleBorder,
                        ) {
                            Text(
                                text = type,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            newTypeName = ""
                            addTypeError = false
                            showAddTypeDialog = true
                        },
                        shape = RoundedCornerShape(StashRadius.pill),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Add tag",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "BACKUP & IMPORT",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Text(
                    text = "Backup zip",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Saves, collections, covers, images and optional videos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { showExportDialog = true },
                        enabled = !aiState.dataBusy,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "Export backup",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Surface(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                        },
                        enabled = !aiState.dataBusy,
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            text = "Import backup",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                Text(
                    text = "From Albo",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Choose albo-export.json, or a zip containing albo-export.json and albo-media/files. Covers and thumbnails are kept when included.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        alboLauncher.launch(arrayOf("application/json", "application/zip", "application/octet-stream"))
                    },
                    enabled = !aiState.dataBusy,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (aiState.dataBusy) "Working…" else "Import from Albo",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val message = aiState.dataMessage
                if (message != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (aiState.dataOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            shape = RoundedCornerShape(StashRadius.sheet),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Export backup",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "Include downloaded videos in the zip? Videos make the backup much larger.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        exportIncludeVideos = true
                        exportLauncher.launch(backupFileName())
                    },
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Include videos", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            showExportDialog = false
                            exportIncludeVideos = false
                            exportLauncher.launch(backupFileName())
                        },
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("Without videos")
                    }
                    TextButton(
                        onClick = { showExportDialog = false },
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
        )
    }

    if (showDeleteVideosDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteVideosDialog = false },
            shape = RoundedCornerShape(StashRadius.sheet),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Delete all videos?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "This frees ${formatBytes(aiState.videoBytes)}. Instagram and TikTok videos download again when you open their saves.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteVideosDialog = false
                        aiViewModel.deleteAllVideos()
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteVideosDialog = false },
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    val renameOld = renameTypeOld
    if (renameOld != null) {
        val isSuggestion = preferences.customTypeTags.any { it.equals(renameOld, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { renameTypeOld = null },
            shape = RoundedCornerShape(StashRadius.sheet),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Rename \"$renameOld\"",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column {
                    StashTextField(
                        value = renameTypeNew,
                        onValueChange = { renameTypeNew = it },
                        placeholder = "New type name",
                        label = "Type name",
                    )
                    if (isSuggestion) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                renameTypeOld = null
                                viewModel.removeTypeTagSuggestion(renameOld)
                            },
                            shape = RoundedCornerShape(StashRadius.pill),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Remove suggestion",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val old = renameOld
                        val next = renameTypeNew.trim()
                        renameTypeOld = null
                        if (next.isNotEmpty()) {
                            viewModel.renameTypeTag(old, next)
                        }
                    },
                    enabled = renameTypeNew.isNotBlank() && !renameTypeNew.trim().equals(renameOld, true),
                    shape = RoundedCornerShape(StashRadius.pill),
                ) {
                    Text("Rename", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { renameTypeOld = null },
                    shape = RoundedCornerShape(StashRadius.pill),
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (showAddTypeDialog) {
        AlertDialog(
            onDismissRequest = { showAddTypeDialog = false },
            shape = RoundedCornerShape(StashRadius.sheet),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Add a type tag",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column {
                    Text(
                        text = "This tag is suggested to the AI as an existing type, so it reuses it for matching saves.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(StashSpacing.sm))
                    StashTextField(
                        value = newTypeName,
                        onValueChange = {
                            newTypeName = it
                            addTypeError = false
                        },
                        placeholder = "For example Manhua or Coding",
                        label = "Tag name",
                    )
                    if (addTypeError) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "That tag is empty or already exists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val label = newTypeName.trim()
                        if (label.isEmpty()) {
                            addTypeError = true
                        } else {
                            viewModel.addTypeTag(label) { ok ->
                                if (ok) {
                                    showAddTypeDialog = false
                                    newTypeName = ""
                                    addTypeError = false
                                } else {
                                    addTypeError = true
                                }
                            }
                        }
                    },
                    enabled = newTypeName.isNotBlank(),
                    shape = RoundedCornerShape(StashRadius.pill),
                ) {
                    Text("Add", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddTypeDialog = false },
                    shape = RoundedCornerShape(StashRadius.pill),
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

private data class ModelPreset(val id: String, val label: String)

private val MODEL_PRESETS = listOf(
    ModelPreset("gemini-3.5-flash-lite", "3.5 Flash-Lite"),
    ModelPreset("gemini-3.1-flash-lite", "3.1 Flash-Lite"),
    ModelPreset("gemini-3.8-flash", "3.8 Flash"),
    ModelPreset("gemini-3.6-flash", "3.6 Flash"),
    ModelPreset("gemini-3.1-pro-preview", "3.1 Pro Preview"),
    ModelPreset("gemma-4-26b-a4b-it", "Gemma 4 26B"),
    ModelPreset("gemma-4-31b-it", "Gemma 4 31B"),
)

@Composable
private fun PresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(StashRadius.pill),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else MaterialTheme.colorScheme.subtleBorder,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun SettingsOptionRow(
    options: List<Pair<String, Int>>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
    ) {
        options.forEach { (label, value) ->
            val isSelected = value == selected
            Surface(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(StashRadius.pill),
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                border = if (isSelected) null else MaterialTheme.colorScheme.subtleBorder,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(StashSpacing.sm))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StorageLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun ProviderKeyFields(
    title: String,
    note: String,
    value: String,
    testing: Boolean,
    message: String?,
    messageOk: Boolean,
    onValueChange: (String) -> Unit,
    onTest: () -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(10.dp))
    StashTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = "Paste your API key",
        label = title,
        visualTransformation = PasswordVisualTransformation(),
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = onTest,
        enabled = value.isNotBlank() && !testing,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
    ) {
        Text(
            text = if (testing) "Testing…" else "Test key",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
    if (message != null) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (messageOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun AccentSwatch(
    accent: AccentColor,
    selected: Boolean,
    light: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ringColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        animationSpec = StashMotion.standardSpec(),
        label = "accentRing",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(StashRadius.media))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .border(BorderStroke(2.dp, ringColor), CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(accent.colorFor(light)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = accent.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private fun backupFileName(): String =
    "stash-backup-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.zip"

private fun formatBytes(bytes: Long): String {
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / kb)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%.2f GB", bytes / gb)
    }
}
