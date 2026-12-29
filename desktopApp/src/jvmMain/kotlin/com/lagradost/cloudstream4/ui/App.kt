package com.lagradost.cloudstream4.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.data.DesktopDownloadManager
import com.lagradost.cloudstream4.data.DesktopRepositoryManager
import com.lagradost.cloudstream4.data.DirectStreamStore
import com.lagradost.cloudstream4.data.DownloadStatus
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_cs_logo
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_downloads
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_extensions
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_foryou
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_home
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_home_outline
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_library
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_search
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_settings
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_settings_outline
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_streams
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

sealed interface DesktopRoute {
    enum class TopLevel(
        val label: String,
        val iconSelected: DrawableResource,
        val iconUnselected: DrawableResource,
    ) : DesktopRoute {
        Home("Home", Res.drawable.ic_nav_home, Res.drawable.ic_nav_home_outline),
        Search("Search", Res.drawable.ic_nav_search, Res.drawable.ic_nav_search),
        ForYou("For You", Res.drawable.ic_nav_foryou, Res.drawable.ic_nav_foryou),
        Library("Library", Res.drawable.ic_nav_library, Res.drawable.ic_nav_library),
        Downloads("Downloads", Res.drawable.ic_nav_downloads, Res.drawable.ic_nav_downloads),
        Streams("Streams", Res.drawable.ic_nav_streams, Res.drawable.ic_nav_streams),
        Extensions("Extensions", Res.drawable.ic_nav_extensions, Res.drawable.ic_nav_extensions),
        Settings("Settings", Res.drawable.ic_nav_settings, Res.drawable.ic_nav_settings_outline),
    }

    data class Detail(
        val apiName: String,
        val url: String,
        val title: String,
        val posterUrl: String?,
    ) : DesktopRoute
}

private sealed interface DesktopTransitionState {
    data class Tab(val tab: DesktopRoute.TopLevel) : DesktopTransitionState
    data class Detail(val depth: Int, val route: DesktopRoute.Detail) : DesktopTransitionState
}

@Composable
fun CloudStreamDesktopApp(
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    tasteStore: LocalTasteStore = remember { LocalTasteStore() },
    downloadManager: DesktopDownloadManager,
    streamStore: DirectStreamStore,
    repoManager: DesktopRepositoryManager,
    extensionsViewModel: ExtensionsViewModel2,
    themeMode: CloudStreamThemeMode,
    primaryColor: CloudStreamPrimaryColor,
    onThemeModeChange: (CloudStreamThemeMode) -> Unit,
    onPrimaryColorChange: (CloudStreamPrimaryColor) -> Unit,
    windowController: DesktopWindowController = remember { DesktopWindowController() },
    onRegisterCloseHook: ((() -> Unit)?) -> Unit = {},
    initialTab: DesktopRoute.TopLevel = DesktopRoute.TopLevel.Home,
    onOpenSetup: () -> Unit = {},
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val detailStack = remember { mutableStateListOf<DesktopRoute.Detail>() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saveableStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val homeUiState = remember {
        HomeUiStateHolder(desktopPrefs.defaultProviderName.get().ifBlank { "TMDB Discovery" })
    }
    val searchUiState = remember {
        SearchUiStateHolder(desktopPrefs.searchGroupedByProvider.get())
    }
    val forYouUiState = remember { ForYouUiStateHolder() }
    var searchFocusSignal by remember { mutableStateOf(0) }
    var homeRefreshSignal by remember { mutableStateOf(0) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var activePlayerSession by remember { mutableStateOf<com.lagradost.cloudstream4.player.InbuiltPlaybackSession?>(null) }
    var playerInAppPip by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<com.lagradost.cloudstream4.data.DesktopUpdateInfo?>(null) }

    val reduceMotion = LocalReduceMotion.current
    val compactSidebar by desktopPrefs.compactSidebar.changes()
        .collectAsState(initial = desktopPrefs.compactSidebar.get())
    val privateMode by desktopPrefs.privateMode.changes()
        .collectAsState(initial = desktopPrefs.privateMode.get())
    val downloadTasks by downloadManager.tasks.collectAsState()
    val activeDownloadCount = remember(downloadTasks) {
        downloadTasks.count { it.status == DownloadStatus.Downloading || it.status == DownloadStatus.Queued }
    }

    // Automatic GitHub release update check on startup
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!desktopPrefs.autoCheckUpdates.get()) return@LaunchedEffect
        val skipped = desktopPrefs.skippedUpdateTag.get().trim()
        when (val result = com.lagradost.cloudstream4.data.DesktopAutoUpdater.checkForUpdates()) {
            is com.lagradost.cloudstream4.data.UpdateCheckResult.UpdateAvailable -> {
                if (!result.info.tagName.equals(skipped, ignoreCase = true)) {
                    availableUpdate = result.info
                }
            }
            else -> Unit
        }
    }

    fun notify(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun openDetail(apiName: String, url: String, title: String, posterUrl: String?) {
        detailStack.add(DesktopRoute.Detail(apiName, url, title, posterUrl))
    }

    fun selectTab(tab: DesktopRoute.TopLevel) {
        activeTab = tab
        detailStack.clear()
        if (tab == DesktopRoute.TopLevel.Search) {
            searchFocusSignal++
        }
    }

    fun toggleCompactSidebar() {
        desktopPrefs.compactSidebar.set(!compactSidebar)
    }

    fun togglePrivateMode() {
        val next = !privateMode
        desktopPrefs.privateMode.set(next)
        notify(
            if (next) "Private Mode ON — searches, history & taste learning paused"
            else "Private Mode OFF — normal tracking resumed"
        )
    }

    if (showCommandPalette) {
        val actions = remember(
            compactSidebar,
            reduceMotion,
            privateMode,
            themeMode,
        ) {
            buildCommandPaletteActions(
                compactSidebar = compactSidebar,
                reduceMotion = reduceMotion,
                privateMode = privateMode,
                onSelectTab = ::selectTab,
                onRefreshHome = {
                    homeRefreshSignal++
                    selectTab(DesktopRoute.TopLevel.Home)
                },
                onToggleCompactSidebar = ::toggleCompactSidebar,
                onTogglePrivateMode = ::togglePrivateMode,
                onToggleReduceMotion = {
                    desktopPrefs.reduceMotion.set(!reduceMotion)
                    notify(if (!reduceMotion) "Reduce motion enabled" else "Animations enabled")
                },
                onSelectTheme = { nextMode ->
                    onThemeModeChange(nextMode)
                    val label = DesktopThemeUtils.simplifiedThemes.firstOrNull { it.mode == nextMode }?.label ?: nextMode.name
                    notify("Theme: $label")
                },
                onOpenSetup = onOpenSetup,
            )
        }
        CommandPaletteDialog(
            actions = actions,
            onSearchQuery = { query ->
                searchUiState.query = query
                searchUiState.pendingAutoSearchQuery = query
                selectTab(DesktopRoute.TopLevel.Search)
                showCommandPalette = false
            },
            onDismiss = { showCommandPalette = false },
        )
    }

    availableUpdate?.let { update ->
        DesktopUpdateDialog(
            update = update,
            onSkipVersion = { tag ->
                desktopPrefs.skippedUpdateTag.set(tag)
                notify("Skipped $tag")
            },
            onDismiss = { availableUpdate = null },
            onNotify = ::notify,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                handleDesktopShortcut(
                    event = event,
                    hasDetailOpen = detailStack.isNotEmpty(),
                    hasPaletteOpen = showCommandPalette,
                    onSelectTab = ::selectTab,
                    onRefresh = { homeRefreshSignal++ },
                    onPopDetail = { detailStack.removeAt(detailStack.lastIndex) },
                    onToggleCommandPalette = { showCommandPalette = !showCommandPalette },
                    onToggleCompactSidebar = ::toggleCompactSidebar,
                )
            },
    ) { innerPadding ->
        Row(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
            SidebarNav(
                activeTab = activeTab,
                hasDetailOpen = detailStack.isNotEmpty(),
                compact = compactSidebar,
                privateMode = privateMode,
                reduceMotion = reduceMotion,
                activeDownloadCount = activeDownloadCount,
                onSelectTab = ::selectTab,
                onToggleCompact = ::toggleCompactSidebar,
                onTogglePrivateMode = ::togglePrivateMode,
                onOpenCommandPalette = { showCommandPalette = true },
            )

            VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val topDetail = detailStack.lastOrNull()
                val transitionTarget: DesktopTransitionState = if (topDetail != null) {
                    DesktopTransitionState.Detail(detailStack.size, topDetail)
                } else {
                    DesktopTransitionState.Tab(activeTab)
                }
                AnimatedContent(
                    targetState = transitionTarget,
                    transitionSpec = { desktopTransitionSpec(initialState, targetState, reduceMotion) },
                    contentKey = { state ->
                        when (state) {
                            is DesktopTransitionState.Detail -> "detail::${state.depth}::${state.route.apiName}::${state.route.url}"
                            is DesktopTransitionState.Tab -> "tab::${state.tab.name}"
                        }
                    },
                ) { target ->
                    when (target) {
                        is DesktopTransitionState.Detail -> {
                            DetailScreen(
                                apiName = target.route.apiName,
                                url = target.route.url,
                                initialTitle = target.route.title,
                                initialPosterUrl = target.route.posterUrl,
                                registry = registry,
                                libraryStore = libraryStore,
                                tasteStore = tasteStore,
                                downloadManager = downloadManager,
                                desktopPrefs = desktopPrefs,
                                onBack = { if (detailStack.isNotEmpty()) detailStack.removeAt(detailStack.lastIndex) },
                                onOpenDetail = ::openDetail,
                                onLaunchInbuiltPlayer = { session ->
                                    playerInAppPip = false
                                    activePlayerSession = session
                                },
                                onNotify = ::notify,
                            )
                        }
                        is DesktopTransitionState.Tab -> {
                            saveableStateHolder.SaveableStateProvider(target.tab.name) {
                                RenderTopLevelTab(
                                    tab = target.tab,
                                    settings = settings,
                                    desktopPrefs = desktopPrefs,
                                    registry = registry,
                                    libraryStore = libraryStore,
                                    tasteStore = tasteStore,
                                    downloadManager = downloadManager,
                                    streamStore = streamStore,
                                    repoManager = repoManager,
                                    extensionsViewModel = extensionsViewModel,
                                    themeMode = themeMode,
                                    primaryColor = primaryColor,
                                    homeUiState = homeUiState,
                                    searchUiState = searchUiState,
                                    forYouUiState = forYouUiState,
                                    homeRefreshSignal = homeRefreshSignal,
                                    searchFocusSignal = searchFocusSignal,
                                    scope = scope,
                                    onThemeModeChange = onThemeModeChange,
                                    onPrimaryColorChange = onPrimaryColorChange,
                                    onSelectTab = ::selectTab,
                                    onOpenDetail = ::openDetail,
                                    onLaunchInbuiltPlayer = { session ->
                                        playerInAppPip = false
                                        activePlayerSession = session
                                    },
                                    onOpenSetup = onOpenSetup,
                                    onNotify = ::notify,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activePlayerSession?.let { playerSession ->
        InbuiltPlayerScreen(
            initialSession = playerSession,
            desktopPrefs = desktopPrefs,
            libraryStore = libraryStore,
            tasteStore = tasteStore,
            windowController = windowController,
            isInAppPip = playerInAppPip,
            onToggleInAppPip = {
                if (!playerInAppPip && windowController.isFullscreen) {
                    windowController.toggleFullscreen()
                }
                playerInAppPip = !playerInAppPip
            },
            onExitInAppPip = { playerInAppPip = false },
            onRegisterCloseHook = onRegisterCloseHook,
            onOpenExternalFallback = { req ->
                val result = launchDesktopPlayerWithTracking(
                    request = req,
                    desktopPrefs = desktopPrefs,
                    libraryStore = libraryStore,
                    tasteStore = tasteStore,
                    itemId = playerSession.itemId,
                    episodeKey = playerSession.episodes.getOrNull(playerSession.currentEpisodeIndex)
                        ?.let(com.lagradost.cloudstream4.data.DetailPlaybackUtils::episodeKey),
                    title = playerSession.title,
                    url = playerSession.detailUrl,
                    apiName = playerSession.apiName,
                    typeName = playerSession.typeName,
                    language = playerSession.language,
                    posterUrl = playerSession.posterUrl,
                    onNotify = ::notify,
                )
                if (result.isSuccess) {
                    playerInAppPip = false
                    activePlayerSession = null
                }
            },
            onClose = {
                playerInAppPip = false
                activePlayerSession = null
            },
            onNotify = ::notify,
        )
    }
}

@Composable
private fun RenderTopLevelTab(
    tab: DesktopRoute.TopLevel,
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    tasteStore: LocalTasteStore,
    downloadManager: DesktopDownloadManager,
    streamStore: DirectStreamStore,
    repoManager: DesktopRepositoryManager,
    extensionsViewModel: ExtensionsViewModel2,
    themeMode: CloudStreamThemeMode,
    primaryColor: CloudStreamPrimaryColor,
    homeUiState: HomeUiStateHolder,
    searchUiState: SearchUiStateHolder,
    forYouUiState: ForYouUiStateHolder,
    homeRefreshSignal: Int,
    searchFocusSignal: Int,
    scope: kotlinx.coroutines.CoroutineScope,
    onThemeModeChange: (CloudStreamThemeMode) -> Unit,
    onPrimaryColorChange: (CloudStreamPrimaryColor) -> Unit,
    onSelectTab: (DesktopRoute.TopLevel) -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    onLaunchInbuiltPlayer: (com.lagradost.cloudstream4.player.InbuiltPlaybackSession) -> Unit,
    onOpenSetup: () -> Unit,
    onNotify: (String) -> Unit,
) {
    when (tab) {
        DesktopRoute.TopLevel.Home -> HomeScreen(
            registry = registry,
            libraryStore = libraryStore,
            settings = settings,
            desktopPrefs = desktopPrefs,
            refreshSignal = homeRefreshSignal,
            uiState = homeUiState,
            onOpenDetail = onOpenDetail,
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.Search -> SearchScreen(
            registry = registry,
            libraryStore = libraryStore,
            tasteStore = tasteStore,
            settings = settings,
            desktopPrefs = desktopPrefs,
            focusSignal = searchFocusSignal,
            uiState = searchUiState,
            searchScope = scope,
            onOpenDetail = onOpenDetail,
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.ForYou -> ForYouScreen(
            registry = registry,
            libraryStore = libraryStore,
            tasteStore = tasteStore,
            settings = settings,
            desktopPrefs = desktopPrefs,
            uiState = forYouUiState,
            onOpenDetail = onOpenDetail,
            onDiscoverCategory = { category ->
                searchUiState.selectedCategory = category
                onSelectTab(DesktopRoute.TopLevel.Search)
            },
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.Library -> LibraryScreen(
            libraryStore = libraryStore,
            desktopPrefs = desktopPrefs,
            onOpenDetail = onOpenDetail,
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.Downloads -> DownloadsScreen(
            downloadManager = downloadManager,
            settings = settings,
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.Streams -> StreamsScreen(
            streamStore = streamStore,
            downloadManager = downloadManager,
            desktopPrefs = desktopPrefs,
            onLaunchInbuiltPlayer = onLaunchInbuiltPlayer,
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.Extensions -> ExtensionsScreen(
            viewModel = extensionsViewModel,
            repoManager = repoManager,
            settings = settings,
            onOpenSettings = { onSelectTab(DesktopRoute.TopLevel.Settings) },
            onNotify = onNotify,
        )
        DesktopRoute.TopLevel.Settings -> SettingsScreen(
            settings = settings,
            desktopPrefs = desktopPrefs,
            libraryStore = libraryStore,
            tasteStore = tasteStore,
            repoManager = repoManager,
            streamStore = streamStore,
            currentThemeMode = themeMode,
            currentPrimaryColor = primaryColor,
            onThemeModeChange = onThemeModeChange,
            onPrimaryColorChange = onPrimaryColorChange,
            onReloadRepositories = {
                extensionsViewModel.onAction(com.lagradost.cloudstream4.viewmodels.ExtensionsAction.Init)
            },
            onOpenSetup = onOpenSetup,
            onNotify = onNotify,
        )
    }
}

private fun desktopTransitionSpec(
    initial: DesktopTransitionState,
    target: DesktopTransitionState,
    reduceMotion: Boolean,
) = when {
    reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
    target is DesktopTransitionState.Detail &&
        (initial !is DesktopTransitionState.Detail || target.depth > initial.depth) -> {
        (slideInHorizontally(tween(180)) { it / 14 } + fadeIn(tween(180))) togetherWith
            (slideOutHorizontally(tween(140)) { -it / 24 } + fadeOut(tween(140)))
    }
    initial is DesktopTransitionState.Detail &&
        (target !is DesktopTransitionState.Detail || target.depth < initial.depth) -> {
        (slideInHorizontally(tween(180)) { -it / 18 } + fadeIn(tween(180))) togetherWith
            (slideOutHorizontally(tween(140)) { it / 16 } + fadeOut(tween(140)))
    }
    else -> {
        (slideInVertically(tween(150)) { 10 } + fadeIn(tween(150))) togetherWith fadeOut(tween(110))
    }
}

private fun buildCommandPaletteActions(
    compactSidebar: Boolean,
    reduceMotion: Boolean,
    privateMode: Boolean,
    onSelectTab: (DesktopRoute.TopLevel) -> Unit,
    onRefreshHome: () -> Unit,
    onToggleCompactSidebar: () -> Unit,
    onTogglePrivateMode: () -> Unit,
    onToggleReduceMotion: () -> Unit,
    onSelectTheme: (CloudStreamThemeMode) -> Unit,
    onOpenSetup: () -> Unit,
): List<CommandAction> {
    val navActions = listOf(
        DesktopRoute.TopLevel.Home to "Ctrl+1",
        DesktopRoute.TopLevel.Search to "Ctrl+2",
        DesktopRoute.TopLevel.ForYou to "Ctrl+3",
        DesktopRoute.TopLevel.Library to "Ctrl+4",
        DesktopRoute.TopLevel.Downloads to "Ctrl+5",
        DesktopRoute.TopLevel.Streams to "Ctrl+6",
        DesktopRoute.TopLevel.Extensions to "Ctrl+7",
        DesktopRoute.TopLevel.Settings to null,
    ).map { (tab, shortcut) ->
        CommandAction(
            id = "nav-${tab.name}",
            title = "Go to ${tab.label}",
            subtitle = "Switch main view to ${tab.label}",
            shortcut = shortcut,
            onExecute = { onSelectTab(tab) },
        )
    }

    val utilityActions = listOf(
        CommandAction(
            id = "refresh-home",
            title = "Refresh Home Feed",
            subtitle = "Reload active provider feed sections",
            shortcut = "Ctrl+R",
            onExecute = onRefreshHome,
        ),
        CommandAction(
            id = "toggle-private-mode",
            title = if (privateMode) "Disable Private Mode" else "Enable Private Mode",
            subtitle = "Pause saving searches, watch history & local taste learning",
            onExecute = onTogglePrivateMode,
        ),
        CommandAction(
            id = "toggle-sidebar",
            title = if (compactSidebar) "Expand Sidebar" else "Collapse Sidebar to Icons",
            subtitle = "Toggle compact navigation rail",
            shortcut = "Ctrl+B",
            onExecute = onToggleCompactSidebar,
        ),
        CommandAction(
            id = "toggle-motion",
            title = if (reduceMotion) "Enable Full Animations" else "Enable Reduce Motion",
            subtitle = "Toggle instant screen transitions and disable hover springs",
            onExecute = onToggleReduceMotion,
        ),
        CommandAction(
            id = "open-setup",
            title = "Open First-Run Setup Wizard",
            subtitle = "Review theme, content rating, and default provider settings",
            onExecute = onOpenSetup,
        ),
    )

    val themeActions = DesktopThemeUtils.simplifiedThemes.map { option ->
        CommandAction(
            id = "theme-${option.mode.name}",
            title = "Theme: ${option.label}",
            subtitle = option.subtitle,
            onExecute = { onSelectTheme(option.mode) },
        )
    }

    return navActions + utilityActions + themeActions
}

@Composable
private fun SidebarNav(
    activeTab: DesktopRoute.TopLevel,
    hasDetailOpen: Boolean,
    compact: Boolean,
    privateMode: Boolean,
    reduceMotion: Boolean,
    activeDownloadCount: Int,
    onSelectTab: (DesktopRoute.TopLevel) -> Unit,
    onToggleCompact: () -> Unit,
    onTogglePrivateMode: () -> Unit,
    onOpenCommandPalette: () -> Unit,
) {
    val sidebarWidth by animateDpAsState(
        targetValue = if (compact) DesktopTokens.CompactSidebarWidth else DesktopTokens.SidebarWidth,
        animationSpec = tween(if (reduceMotion) 0 else DesktopTokens.HoverTransitionMs),
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(sidebarWidth).fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) DesktopTokens.Space2 else DesktopTokens.Space3, vertical = DesktopTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space1),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (compact) Arrangement.Center else Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesktopTokens.Space1, vertical = DesktopTokens.Space2),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                            .background(MaterialTheme.colorScheme.primary)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (compact) "Expand sidebar" else "Collapse sidebar",
                                onClick = onToggleCompact,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_cs_logo),
                            contentDescription = "CloudStream",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (!compact) {
                        Column {
                            Text(
                                text = "CloudStream",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                            Text(
                                text = "Desktop",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (!compact) {
                    SmallIconActionButton(
                        icon = Res.drawable.ic_chevron_left,
                        contentDescription = "Collapse sidebar (Ctrl+B)",
                        onClick = onToggleCompact,
                    )
                }
            }

            if (compact) {
                SmallIconActionButton(
                    icon = Res.drawable.ic_chevron_right,
                    contentDescription = "Expand sidebar (Ctrl+B)",
                    onClick = onToggleCompact,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            Spacer(Modifier.height(DesktopTokens.Space2))

            val mainTabs = listOf(
                DesktopRoute.TopLevel.Home,
                DesktopRoute.TopLevel.Search,
                DesktopRoute.TopLevel.ForYou,
                DesktopRoute.TopLevel.Library,
                DesktopRoute.TopLevel.Downloads,
                DesktopRoute.TopLevel.Streams,
                DesktopRoute.TopLevel.Extensions,
            )

            mainTabs.forEachIndexed { index, tab ->
                val badge = if (tab == DesktopRoute.TopLevel.Downloads && activeDownloadCount > 0) {
                    activeDownloadCount.toString()
                } else {
                    null
                }
                SidebarItem(
                    tab = tab,
                    selected = !hasDetailOpen && activeTab == tab,
                    compact = compact,
                    badge = badge,
                    shortcutHint = "Ctrl+${index + 1}",
                    onClick = { onSelectTab(tab) },
                )
            }

            Spacer(Modifier.weight(1f))

            if (!compact) {
                Surface(
                    color = if (privateMode) Color(0xFF7C3AED).copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                    border = BorderStroke(
                        1.dp,
                        if (privateMode) Color(0xFFA78BFA).copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onTogglePrivateMode),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (privateMode) "Private Mode: ON" else "Private Mode",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (privateMode) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (privateMode) Color(0xFFDDD6FE) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (privateMode) "Pause" else "Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (privateMode) Color(0xFFC4B5FD) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(DesktopTokens.Space1))
            }

            if (!compact) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onOpenCommandPalette),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Commands...",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Ctrl+Shift+P",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = DesktopTokens.TabularNumerals,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(DesktopTokens.Space1))
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = DesktopTokens.Space1),
            )

            SidebarItem(
                tab = DesktopRoute.TopLevel.Settings,
                selected = !hasDetailOpen && activeTab == DesktopRoute.TopLevel.Settings,
                compact = compact,
                badge = null,
                shortcutHint = null,
                onClick = { onSelectTab(DesktopRoute.TopLevel.Settings) },
            )
        }
    }
}

@Composable
private fun SidebarItem(
    tab: DesktopRoute.TopLevel,
    selected: Boolean,
    compact: Boolean,
    badge: String?,
    shortcutHint: String?,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered = interactionSource.collectIsHoveredAsState().value
    val reduceMotion = LocalReduceMotion.current
    val animMs = if (reduceMotion) 0 else DesktopTokens.HoverTransitionMs
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            isHovered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            else -> Color.Transparent
        },
        animationSpec = tween(animMs),
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            isHovered -> MaterialTheme.colorScheme.onBackground
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(animMs),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
            .background(bgColor)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = if (badge != null) "${tab.label} ($badge active)" else tab.label
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(
                horizontal = if (compact) DesktopTokens.Space2 else DesktopTokens.Space3,
                vertical = 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (compact) Arrangement.Center else Arrangement.spacedBy(DesktopTokens.Space3),
    ) {
        Box {
            Icon(
                painter = painterResource(if (selected) tab.iconSelected else tab.iconUnselected),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            if (compact && badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        if (!compact) {
            Text(
                text = tab.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (badge != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = DesktopTokens.TabularNumerals,
                        ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            } else if (shortcutHint != null && isHovered) {
                Text(
                    text = shortcutHint,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = DesktopTokens.TabularNumerals,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val ctrlTabShortcuts = mapOf(
    Key.K to DesktopRoute.TopLevel.Search,
    Key.F to DesktopRoute.TopLevel.Search,
    Key.One to DesktopRoute.TopLevel.Home,
    Key.Two to DesktopRoute.TopLevel.Search,
    Key.Three to DesktopRoute.TopLevel.ForYou,
    Key.Four to DesktopRoute.TopLevel.Library,
    Key.Five to DesktopRoute.TopLevel.Downloads,
    Key.Six to DesktopRoute.TopLevel.Streams,
    Key.Seven to DesktopRoute.TopLevel.Extensions,
)

private fun handleDesktopShortcut(
    event: androidx.compose.ui.input.key.KeyEvent,
    hasDetailOpen: Boolean,
    hasPaletteOpen: Boolean,
    onSelectTab: (DesktopRoute.TopLevel) -> Unit,
    onRefresh: () -> Unit,
    onPopDetail: () -> Unit,
    onToggleCommandPalette: () -> Unit,
    onToggleCompactSidebar: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.key == Key.Escape) {
        if (hasPaletteOpen) {
            onToggleCommandPalette()
            return true
        }
        if (hasDetailOpen) {
            onPopDetail()
            return true
        }
    }
    if (!event.isCtrlPressed) return false
    if (event.isShiftPressed && event.key == Key.P) {
        onToggleCommandPalette()
        return true
    }
    if (event.key == Key.B) {
        onToggleCompactSidebar()
        return true
    }
    if (event.key == Key.R) {
        onRefresh()
        return true
    }
    val targetTab = ctrlTabShortcuts[event.key] ?: return false
    onSelectTab(targetTab)
    return true
}
