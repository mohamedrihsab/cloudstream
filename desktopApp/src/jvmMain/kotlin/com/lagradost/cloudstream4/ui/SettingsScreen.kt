package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopAppInfo
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.DesktopPlayerKind
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.data.DesktopAutoUpdater
import com.lagradost.cloudstream4.data.DesktopBackup
import com.lagradost.cloudstream4.data.DesktopRepositoryManager
import com.lagradost.cloudstream4.data.DesktopStorage
import com.lagradost.cloudstream4.data.DesktopUpdateInfo
import com.lagradost.cloudstream4.data.DirectStreamStore
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.UpdateCheckResult
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_folder_open
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_downloads
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_extensions
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_settings_outline
import com.lagradost.cloudstream4.desktop.generated.resources.ic_open_in_new
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.desktop.generated.resources.ic_update
import com.lagradost.cloudstream4.desktop.generated.resources.ic_warning
import com.lagradost.cloudstream4.player.ExternalPlayerLauncher
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode
import com.mihon.presentation.settings.widget.EditTextPreferenceWidget
import com.mihon.presentation.settings.widget.ListPreferenceWidget
import com.mihon.presentation.settings.widget.PreferenceGroupHeader
import com.mihon.presentation.settings.widget.SwitchPreferenceWidget
import com.mihon.presentation.settings.widget.TextPreferenceWidget
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@Composable
fun SettingsScreen(
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    libraryStore: LibraryStore,
    repoManager: DesktopRepositoryManager,
    streamStore: DirectStreamStore,
    currentThemeMode: CloudStreamThemeMode,
    currentPrimaryColor: CloudStreamPrimaryColor,
    onThemeModeChange: (CloudStreamThemeMode) -> Unit,
    onPrimaryColorChange: (CloudStreamPrimaryColor) -> Unit,
    onReloadRepositories: () -> Unit,
    onOpenSetup: () -> Unit,
    onNotify: (String) -> Unit,
    tasteStore: com.lagradost.cloudstream4.data.LocalTasteStore? = null,
) {
    val scope = rememberCoroutineScope()
    var detectedPlayersText by remember {
        mutableStateOf(
            ExternalPlayerLauncher.detectInstalledPlayers()
                .joinToString(", ") { it.displayName }
                .ifBlank { "None detected (install MPV or VLC for best playback)" }
        )
    }
    var playerKind by remember { mutableStateOf(desktopPrefs.resolvedPlayerKind()) }
    var customPlayerPath by remember { mutableStateOf(desktopPrefs.customPlayerPath.get()) }
    var customPlayerArgs by remember { mutableStateOf(desktopPrefs.customPlayerArgs.get()) }
    var preferFullscreen by remember { mutableStateOf(desktopPrefs.preferFullscreen.get()) }
    var playerPreloadSeconds by remember { mutableStateOf(desktopPrefs.playerPreloadSeconds.get().coerceIn(5, 60)) }
    var playerPreloadNext by remember { mutableStateOf(desktopPrefs.playerPreloadNextEpisode.get()) }
    var showHeroBanner by remember { mutableStateOf(desktopPrefs.showHeroBanner.get()) }
    var showTitle by remember { mutableStateOf(settings.ui.posterShowTitle.get()) }
    var showRating by remember { mutableStateOf(settings.ui.posterShowRating.get()) }
    var rememberWindow by remember { mutableStateOf(desktopPrefs.rememberWindowBounds.get()) }
    var downloadPath by remember { mutableStateOf(DesktopPaths.resolveDownloadsDir(settings.general.downloadPath.get()).absolutePath) }
    var parallelDownloads by remember { mutableStateOf(settings.general.parallelDownloads.get().coerceIn(1, 6)) }
    var jsdelivrProxy by remember { mutableStateOf(settings.general.jsdelivrProxy.get()) }
    var autoUpdatePlugins by remember { mutableStateOf(settings.plugins.autoUpdate.get()) }
    var posterSize by remember { mutableStateOf(desktopPrefs.gridPosterSizeDp.get()) }
    var searchTimeoutSec by remember { mutableStateOf(desktopPrefs.searchTimeoutSeconds.get().coerceIn(3, 60)) }
    var searchGrouped by remember { mutableStateOf(desktopPrefs.searchGroupedByProvider.get()) }
    var reduceMotion by remember { mutableStateOf(desktopPrefs.reduceMotion.get()) }
    var pauseLearning by remember { mutableStateOf(desktopPrefs.pauseTasteLearning.get()) }
    var incognitoSearch by remember { mutableStateOf(desktopPrefs.incognitoSearch.get()) }
    var privateMode by remember { mutableStateOf(desktopPrefs.privateMode.get()) }
    var autoCheckUpdates by remember { mutableStateOf(desktopPrefs.autoCheckUpdates.get()) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("Installed version: v${DesktopAppInfo.VERSION}") }
    var pendingUpdate by remember { mutableStateOf<DesktopUpdateInfo?>(null) }
    val listState = rememberLazyListState()

    val preferredMedia by settings.provider.preferredMedia.changes()
        .collectAsState(initial = settings.provider.preferredMedia.get())
    val nsfwEnabled = remember(preferredMedia) {
        ContentFilters.nsfwOrdinalKey in preferredMedia
    }
    var showNsfwDialog by remember { mutableStateOf(false) }
    var showMediaTypesDialog by remember { mutableStateOf(false) }

    val playerEntries = remember {
        DesktopPlayerKind.entries.associateWith { it.displayName }
    }
    val parallelEntries = remember {
        (1..6).associateWith { "$it concurrent download(s)" }
    }
    val posterSizeEntries = remember {
        linkedMapOf(140 to "Compact (140dp)", 168 to "Normal (168dp)", 200 to "Large (200dp)", 230 to "Extra Large (230dp)")
    }
    val timeoutEntries = remember {
        linkedMapOf(5 to "5 seconds (Fastest)", 8 to "8 seconds (Default)", 12 to "12 seconds", 20 to "20 seconds", 30 to "30 seconds")
    }

    if (showNsfwDialog) {
        NsfwConfirmDialog(
            onConfirm = {
                ContentFilters.setNsfwEnabled(settings, true)
                onReloadRepositories()
                showNsfwDialog = false
                onNotify("NSFW extensions and results enabled. Reloading repositories...")
            },
            onDismiss = { showNsfwDialog = false },
        )
    }

    if (showMediaTypesDialog) {
        PreferredMediaTypesDialog(
            selectedTypes = ContentFilters.getSelectedMediaTypes(settings),
            onDismiss = { showMediaTypesDialog = false },
            onSave = { updated ->
                val wasNsfw = nsfwEnabled
                ContentFilters.setSelectedMediaTypes(settings, updated)
                if (wasNsfw != (TvType.NSFW in updated)) {
                    onReloadRepositories()
                }
                showMediaTypesDialog = false
                onNotify("Updated preferred media types")
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = "Settings",
            subtitle = "Customize appearance, content filters, search, video player, and extensions",
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item { PreferenceGroupHeader("Appearance") }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        ThemeModePreviewGrid(
                            selectedMode = currentThemeMode,
                            accentColor = currentPrimaryColor.color,
                            onSelectMode = { mode ->
                                settings.ui.theme.set(mode.name)
                                onThemeModeChange(mode)
                            },
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Accent Color",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        AccentColorSwatchRow(
                            selectedColor = currentPrimaryColor,
                            onSelectColor = { key, color ->
                                settings.ui.primaryColor.set(key)
                                onPrimaryColorChange(color)
                            },
                        )
                    }
                }
                item {
                    ListPreferenceWidget(
                        value = posterSize,
                        title = "Poster Card Size",
                        subtitle = posterSizeEntries[posterSize] ?: "${posterSize}dp",
                        icon = null,
                        entries = posterSizeEntries,
                        onValueChange = {
                            posterSize = it
                            desktopPrefs.gridPosterSizeDp.set(it)
                        },
                    )
                }
                item {
                    SwitchPreferenceWidget(
                        title = "Show Featured Hero Banner",
                        subtitle = "Display the highlighted title card at the top of Home",
                        checked = showHeroBanner,
                        onCheckedChanged = {
                            showHeroBanner = it
                            desktopPrefs.showHeroBanner.set(it)
                        },
                    )
                }
                item {
                    SwitchPreferenceWidget(
                        title = "Show Poster Titles",
                        subtitle = "Display title labels below poster cards",
                        checked = showTitle,
                        onCheckedChanged = {
                            showTitle = it
                            settings.ui.posterShowTitle.set(it)
                        },
                    )
                }
                item {
                    SwitchPreferenceWidget(
                        title = "Show Poster Ratings",
                        subtitle = "Show score badge in the corner of poster cards",
                        checked = showRating,
                        onCheckedChanged = {
                            showRating = it
                            settings.ui.posterShowRating.set(it)
                        },
                    )
                }
                item {
                    SwitchPreferenceWidget(
                        title = "Reduce Motion",
                        subtitle = "Disable hover scaling and slide transitions for faster static navigation",
                        checked = reduceMotion,
                        onCheckedChanged = {
                            reduceMotion = it
                            desktopPrefs.reduceMotion.set(it)
                        },
                    )
                }
                item {
                    SwitchPreferenceWidget(
                        title = "Remember Window Size & Position",
                        subtitle = "Restore window layout on startup",
                        checked = rememberWindow,
                        onCheckedChanged = {
                            rememberWindow = it
                            desktopPrefs.rememberWindowBounds.set(it)
                        },
                    )
                }

            item { PreferenceGroupHeader("Content & NSFW Filters") }
            item {
                SwitchPreferenceWidget(
                    title = "Show NSFW Extensions & Results (18+)",
                    subtitle = if (nsfwEnabled) {
                        "Adult (18+) extensions and results are visible. Toggle off to hide them."
                    } else {
                        "Hidden by default. Enable to show 18+ extensions in repositories and Search."
                    },
                    icon = painterResource(Res.drawable.ic_warning),
                    checked = nsfwEnabled,
                    onCheckedChanged = { enabled ->
                        if (enabled) {
                            showNsfwDialog = true
                        } else {
                            ContentFilters.setNsfwEnabled(settings, false)
                            onReloadRepositories()
                            onNotify("NSFW extensions and results hidden. Reloading repositories...")
                        }
                    },
                )
            }
            item {
                val activeCount = ContentFilters.getSelectedMediaTypes(settings).size
                TextPreferenceWidget(
                    title = "Preferred Media Types",
                    subtitle = "$activeCount content type(s) enabled for repositories",
                    icon = null,
                    onPreferenceClick = { showMediaTypesDialog = true },
                )
            }

            item { PreferenceGroupHeader("Search") }
            item {
                ListPreferenceWidget(
                    value = searchTimeoutSec,
                    title = "Search Timeout per Provider",
                    subtitle = timeoutEntries[searchTimeoutSec] ?: "${searchTimeoutSec} seconds",
                    icon = null,
                    entries = timeoutEntries,
                    onValueChange = {
                        searchTimeoutSec = it
                        desktopPrefs.searchTimeoutSeconds.set(it)
                    },
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = "Group Results by Provider",
                    subtitle = "Show search results in collapsible sections per source by default",
                    checked = searchGrouped,
                    onCheckedChanged = {
                        searchGrouped = it
                        desktopPrefs.searchGroupedByProvider.set(it)
                    },
                )
            }

            item { PreferenceGroupHeader("On-Device Recommendations & Privacy") }
            item {
                SwitchPreferenceWidget(
                    title = "Pause Local Taste Learning",
                    subtitle = "Recommendations run 100% locally on this PC. Pause to stop recording new genre/actor/watch signals.",
                    checked = pauseLearning,
                    onCheckedChanged = {
                        pauseLearning = it
                        desktopPrefs.pauseTasteLearning.set(it)
                    },
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = "Private Search by Default",
                    subtitle = "Do not save search queries to recent history or local recommendations",
                    checked = incognitoSearch,
                    onCheckedChanged = {
                        incognitoSearch = it
                        desktopPrefs.incognitoSearch.set(it)
                    },
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = "App-Wide Private Mode",
                    subtitle = "Pause saving watch history, playback progress, searches & local taste learning everywhere",
                    checked = privateMode,
                    onCheckedChanged = {
                        privateMode = it
                        desktopPrefs.privateMode.set(it)
                        onNotify(if (it) "Private Mode ON" else "Private Mode OFF")
                    },
                )
            }
            if (tasteStore != null) {
                item {
                    val sigCount = tasteStore.snapshot.collectAsState().value.signals.size
                    TextPreferenceWidget(
                        title = "Reset Local Taste Profile",
                        subtitle = "$sigCount title signal(s) stored locally in taste_profile.json. Click to wipe.",
                        icon = null,
                        onPreferenceClick = {
                            tasteStore.clearAll()
                            onNotify("Cleared local taste profile")
                        },
                    )
                }
            }

            item { PreferenceGroupHeader("Playback (Inbuilt & External Player)") }
            item {
                SwitchPreferenceWidget(
                    title = "Use Inbuilt Media Player",
                    subtitle = if (playerKind == DesktopPlayerKind.Inbuilt) {
                        "Playing inside CloudStream with built-in subtitle, audio, quality & On-Screen Mini (PiP) controls"
                    } else {
                        "Currently using external player (${playerKind.displayName})"
                    },
                    checked = playerKind == DesktopPlayerKind.Inbuilt,
                    onCheckedChanged = { enabled ->
                        val next = if (enabled) DesktopPlayerKind.Inbuilt else DesktopPlayerKind.Auto
                        playerKind = next
                        desktopPrefs.playerKind.set(next.name)
                    },
                )
            }
            item {
                EditTextPreferenceWidget(
                    title = "Preload Buffer Ahead (seconds)",
                    subtitle = "Read-ahead network cache to reduce buffering: ${playerPreloadSeconds}s (5-60s)",
                    icon = painterResource(Res.drawable.ic_play),
                    value = playerPreloadSeconds.toString(),
                    onConfirm = { newVal ->
                        val parsed = newVal.trim().toIntOrNull()?.coerceIn(5, 60)
                        if (parsed != null) {
                            playerPreloadSeconds = parsed
                            desktopPrefs.playerPreloadSeconds.set(parsed)
                            true
                        } else {
                            onNotify("Enter a number between 5 and 60")
                            false
                        }
                    },
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = "Preload Next Episode",
                    subtitle = "Pre-extract next episode stream links in the background during playback",
                    checked = playerPreloadNext,
                    onCheckedChanged = {
                        playerPreloadNext = it
                        desktopPrefs.playerPreloadNextEpisode.set(it)
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Detected Players",
                    subtitle = "$detectedPlayersText. Click to re-scan.",
                    icon = painterResource(Res.drawable.ic_play),
                    onPreferenceClick = {
                        val found = ExternalPlayerLauncher.detectInstalledPlayers()
                        detectedPlayersText = found.joinToString(", ") { it.displayName }
                            .ifBlank { "None detected (install MPV or VLC for best playback)" }
                        onNotify("Detected ${found.size} player(s)")
                    },
                )
            }
            item {
                ListPreferenceWidget(
                    value = playerKind,
                    title = "Preferred Video Player",
                    subtitle = playerKind.displayName,
                    icon = painterResource(Res.drawable.ic_play),
                    entries = playerEntries,
                    onValueChange = {
                        playerKind = it
                        desktopPrefs.playerKind.set(it.name)
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Custom Player Executable",
                    subtitle = customPlayerPath.ifBlank { "Click to browse for mpv.exe / vlc.exe / custom player" },
                    icon = painterResource(Res.drawable.ic_folder_open),
                    onPreferenceClick = {
                        val picked = DesktopPaths.pickFile(
                            title = "Select Video Player Executable",
                            extensions = if (DesktopPaths.isWindows) listOf("exe", "bat", "cmd") else emptyList(),
                            description = "Executables",
                        )
                        if (picked != null) {
                            customPlayerPath = picked.absolutePath
                            desktopPrefs.customPlayerPath.set(picked.absolutePath)
                            playerKind = DesktopPlayerKind.Custom
                            desktopPrefs.playerKind.set(DesktopPlayerKind.Custom.name)
                            onNotify("Selected ${picked.name}")
                        }
                    },
                )
            }
            item {
                EditTextPreferenceWidget(
                    title = "Custom Player Arguments",
                    subtitle = "Template: %s  (placeholders: {url}, {title}, {referer}, {user_agent}, {sub}, {start})",
                    icon = null,
                    value = customPlayerArgs,
                    onConfirm = { newVal ->
                        customPlayerArgs = newVal
                        desktopPrefs.customPlayerArgs.set(newVal)
                        true
                    },
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = "Launch in Fullscreen",
                    subtitle = "Pass fullscreen flag when starting external players",
                    checked = preferFullscreen,
                    onCheckedChanged = {
                        preferFullscreen = it
                        desktopPrefs.preferFullscreen.set(it)
                    },
                )
            }

            item { PreferenceGroupHeader("Downloads") }
            item {
                TextPreferenceWidget(
                    title = "Download Folder",
                    subtitle = downloadPath,
                    icon = painterResource(Res.drawable.ic_nav_downloads),
                    onPreferenceClick = {
                        val picked = DesktopPaths.pickFolder("Select Downloads Folder")
                        if (picked != null) {
                            downloadPath = picked.absolutePath
                            settings.general.downloadPath.set(picked.absolutePath)
                            onNotify("Downloads folder updated")
                        }
                    },
                )
            }
            item {
                ListPreferenceWidget(
                    value = parallelDownloads,
                    title = "Parallel Downloads",
                    subtitle = parallelEntries[parallelDownloads] ?: "$parallelDownloads",
                    icon = null,
                    entries = parallelEntries,
                    onValueChange = {
                        parallelDownloads = it
                        settings.general.parallelDownloads.set(it)
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Open Downloads Folder",
                    subtitle = "Reveal saved videos in your file manager",
                    icon = painterResource(Res.drawable.ic_folder_open),
                    onPreferenceClick = {
                        DesktopPaths.revealInFileManager(DesktopPaths.resolveDownloadsDir(downloadPath))
                    },
                )
            }

            item { PreferenceGroupHeader("Extensions & Network") }
            item {
                SwitchPreferenceWidget(
                    title = "Use jsDelivr Proxy for GitHub",
                    subtitle = "Rewrite raw.githubusercontent.com plugin/repo URLs via cdn.jsdelivr.net",
                    checked = jsdelivrProxy,
                    onCheckedChanged = {
                        jsdelivrProxy = it
                        settings.general.jsdelivrProxy.set(it)
                    },
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = "Auto-update Plugins",
                    subtitle = "Automatically check for plugin updates when initializing repositories",
                    checked = autoUpdatePlugins,
                    onCheckedChanged = {
                        autoUpdatePlugins = it
                        settings.plugins.autoUpdate.set(it)
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Open Plugins Folder",
                    subtitle = DesktopPaths.pluginsDir.absolutePath,
                    icon = painterResource(Res.drawable.ic_nav_extensions),
                    onPreferenceClick = { DesktopPaths.revealInFileManager(DesktopPaths.pluginsDir) },
                )
            }

            item { PreferenceGroupHeader("Data & Backup") }
            item {
                TextPreferenceWidget(
                    title = "Export Full Backup (JSON)",
                    subtitle = "Save library, watch history, repositories, playlists, and preferences",
                    icon = painterResource(Res.drawable.ic_folder_open),
                    onPreferenceClick = {
                        val dest = DesktopPaths.pickSaveFile(
                            title = "Export CloudStream Backup",
                            suggestedName = "cloudstream-desktop-backup.json",
                            extension = "json",
                        )
                        if (dest != null) {
                            runCatching {
                                val backup = DesktopBackup(
                                    library = libraryStore.snapshot.value,
                                    repositories = repoManager.savedRepositories.value,
                                    playlists = streamStore.playlists.value,
                                    preferences = desktopPrefs.exportAll(),
                                )
                                DesktopStorage.writeJsonAtomic(dest, backup)
                            }.onSuccess {
                                onNotify("Exported backup to ${dest.name}")
                            }.onFailure {
                                onNotify("Export failed: ${it.message}")
                            }
                        }
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Import Backup (JSON)",
                    subtitle = "Restore library, history, repositories, and playlists from a backup file",
                    icon = painterResource(Res.drawable.ic_folder_open),
                    onPreferenceClick = {
                        val src = DesktopPaths.pickFile(
                            title = "Import CloudStream Backup",
                            extensions = listOf("json"),
                            description = "JSON Backup",
                        )
                        if (src != null) {
                            runCatching {
                                val backup = DesktopStorage.json.decodeFromString<DesktopBackup>(src.readText(Charsets.UTF_8))
                                libraryStore.replaceSnapshot(backup.library)
                                repoManager.replaceRepositories(backup.repositories)
                                streamStore.replaceAll(backup.playlists)
                                desktopPrefs.importAll(backup.preferences)
                            }.onSuccess {
                                onNotify("Restored backup from ${src.name}")
                            }.onFailure {
                                onNotify("Import failed: ${it.message}")
                            }
                        }
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Open App Data Folder",
                    subtitle = DesktopPaths.configDir.absolutePath,
                    icon = painterResource(Res.drawable.ic_nav_settings_outline),
                    onPreferenceClick = { DesktopPaths.revealInFileManager(DesktopPaths.configDir) },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "Clear Image Cache",
                    subtitle = DesktopPaths.imageCacheDir.absolutePath,
                    icon = null,
                    onPreferenceClick = {
                        runCatching {
                            DesktopPaths.imageCacheDir.deleteRecursively()
                            DesktopPaths.imageCacheDir.mkdirs()
                        }
                        onNotify("Cleared image cache")
                    },
                )
            }

            item { PreferenceGroupHeader("Updates") }
            item {
                SwitchPreferenceWidget(
                    title = "Auto-check Updates on Startup",
                    subtitle = "Automatically check GitHub releases for new CloudStream Desktop versions",
                    checked = autoCheckUpdates,
                    onCheckedChanged = { enabled ->
                        autoCheckUpdates = enabled
                        desktopPrefs.autoCheckUpdates.set(enabled)
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = if (checkingUpdates) "Checking for Updates..." else "Check for Updates",
                    subtitle = updateStatusText,
                    icon = painterResource(Res.drawable.ic_update),
                    onPreferenceClick = {
                        if (checkingUpdates) return@TextPreferenceWidget
                        checkingUpdates = true
                        updateStatusText = "Checking GitHub releases..."
                        scope.launch {
                            when (val result = DesktopAutoUpdater.checkForUpdates()) {
                                is UpdateCheckResult.UpdateAvailable -> {
                                    updateStatusText = "Update available: v${result.info.version}"
                                    pendingUpdate = result.info
                                }
                                is UpdateCheckResult.UpToDate -> {
                                    updateStatusText = "You're up to date (v${DesktopAppInfo.VERSION})"
                                    onNotify("CloudStream Desktop is up to date (v${DesktopAppInfo.VERSION})")
                                }
                                is UpdateCheckResult.Failed -> {
                                    updateStatusText = result.message
                                    onNotify("Update check failed: ${result.message}")
                                }
                            }
                            checkingUpdates = false
                        }
                    },
                )
            }

            item { PreferenceGroupHeader("About") }
            item {
                TextPreferenceWidget(
                    title = "Re-run Initial Setup Wizard",
                    subtitle = "Review theme, content/NSFW filters, player, and download folder",
                    icon = painterResource(Res.drawable.ic_nav_settings_outline),
                    onPreferenceClick = onOpenSetup,
                )
            }
            item {
                val mem = remember { com.lagradost.cloudstream4.WindowsNativeBridge.memoryPressureSnapshot() }
                val sysText = if (mem.systemTotalMb != null && mem.systemFreeMb != null) {
                    " · System free ${mem.systemFreeMb} / ${mem.systemTotalMb} MB"
                } else {
                    ""
                }
                TextPreferenceWidget(
                    title = "Optimize Memory (Trim RAM)",
                    subtitle = "App heap ${mem.jvmUsedMb} / ${mem.jvmMaxMb} MB (${mem.jvmUsagePercent}%)$sysText",
                    icon = null,
                    onPreferenceClick = {
                        System.gc()
                        com.lagradost.cloudstream4.WindowsNativeBridge.trimWorkingSet()
                        onNotify("Requested memory optimization & working-set trim")
                    },
                )
            }
            item {
                TextPreferenceWidget(
                    title = "CloudStream Desktop",
                    subtitle = "Version ${DesktopAppInfo.VERSION}, ${System.getProperty("os.name")} (${System.getProperty("os.arch")}), Java ${System.getProperty("java.version")}",
                    icon = painterResource(Res.drawable.ic_open_in_new),
                    onPreferenceClick = {
                        DesktopPaths.openUrl("https://github.com/mohamedrihsab/cloudstream")
                    },
                )
            }
        }
            DesktopVerticalScrollbar(
                listState = listState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }

    pendingUpdate?.let { update ->
        DesktopUpdateDialog(
            update = update,
            onSkipVersion = { tag ->
                desktopPrefs.skippedUpdateTag.set(tag)
                onNotify("Skipped $tag")
            },
            onDismiss = { pendingUpdate = null },
            onNotify = onNotify,
        )
    }
}

@Composable
private fun PreferredMediaTypesDialog(
    selectedTypes: Set<TvType>,
    onDismiss: () -> Unit,
    onSave: (Set<TvType>) -> Unit,
) {
    var working by remember(selectedTypes) { mutableStateOf(selectedTypes) }
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Preferred Media Types",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space1),
            ) {
                items(ContentFilters.selectableMediaTypes, key = { it.name }) { type ->
                    val checked = type in working
                    val label = if (type == TvType.NSFW) "NSFW / Adult (18+)" else formatTvTypeBadge(type) ?: type.name
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                working = if (checked) working - type else working + type
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                working = if (isChecked) working + type else working - type
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (type == TvType.NSFW) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        },
        confirmButton = {
            WhiteButton(text = "Save", onClick = { onSave(working) })
        },
        dismissButton = {
            BlackButton(text = "Cancel", onClick = onDismiss)
        },
    )
}
