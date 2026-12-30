package com.lagradost.cloudstream3.ui.navigation

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.kyant.backdrop.backdrops.layerBackdrop
import com.lagradost.cloudstream3.CommonActivity.activity
import com.lagradost.cloudstream3.MainActivityScreen
import com.lagradost.cloudstream3.ui.account.AccountSelectActivity2
import com.lagradost.cloudstream3.ui.designsystem.components.AmbientWash
import com.lagradost.cloudstream3.ui.designsystem.components.GlassDockWithSearchOrb
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassThemeStore
import com.lagradost.cloudstream3.ui.designsystem.theme.LiquidGlassTheme
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalAppBackdrop
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalInBackdropScope
import com.lagradost.cloudstream3.ui.feature.detail.DetailMviViewModel
import com.lagradost.cloudstream3.ui.feature.detail.DetailScreen
import com.lagradost.cloudstream3.ui.feature.downloads.DownloadsMviViewModel
import com.lagradost.cloudstream3.ui.feature.downloads.DownloadsScreen
import com.lagradost.cloudstream3.ui.feature.home.HomeEffect
import com.lagradost.cloudstream3.ui.feature.home.HomeMviViewModel
import com.lagradost.cloudstream3.ui.feature.home.HomeScreen
import com.lagradost.cloudstream3.ui.feature.library.LibraryMviViewModel
import com.lagradost.cloudstream3.ui.feature.library.LibraryScreen
import com.lagradost.cloudstream3.ui.feature.search.SearchMviViewModel
import com.lagradost.cloudstream3.ui.feature.search.SearchOverlay
import com.lagradost.cloudstream3.ui.feature.settings.SettingsHubScreen
import com.lagradost.cloudstream3.ui.feature.settings.ThemeStudioScreen
import com.lagradost.cloudstream3.ui.settings.SettingsAccountScreen
import com.lagradost.cloudstream3.ui.settings.SettingsGeneralScreen
import com.lagradost.cloudstream3.ui.settings.SettingsPlayerScreen
import com.lagradost.cloudstream3.ui.settings.SettingsUIScreen
import com.lagradost.cloudstream3.ui.settings.SettingsUpdatesScreen
import com.lagradost.cloudstream3.ui.settings.extensions.ExtensionsScreen
import com.lagradost.cloudstream3.utils.ProviderPopupBlocker
import com.mihon.presentation.LocalBackPress

/**
 * Single cohesive Jetpack Compose root for the CloudStream phone experience.
 * Zero XML/Compose visual clash: records pure atmospheric background in a sibling [layerBackdrop]
 * so floating Liquid Glass controls refract real color with zero cyclic RenderNode recursion.
 */
@Composable
fun CloudStreamPhoneApp() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    remember(appContext) {
        GlassThemeStore.init(appContext)
        ProviderPopupBlocker.init(appContext)
        true
    }

    LiquidGlassTheme {
        val tokens = LocalGlassTokens.current
        val backdrop = LocalAppBackdrop.current
        val navController = rememberNavController()
        var searchOpen by remember { mutableStateOf(false) }

        val searchVm: SearchMviViewModel = viewModel(
            factory = remember(appContext) {
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        SearchMviViewModel(appContext) as T
                }
            },
        )
        val searchState by searchVm.state.collectAsStateWithLifecycle()

        val backStackEntry by navController.currentBackStackEntryAsState()
        val destName = backStackEntry?.destination?.route.orEmpty()
        val activeTab = when {
            destName.contains("Library") -> DockTab.Library
            destName.contains("Downloads") -> DockTab.Downloads
            destName.contains("Settings") || destName.contains("ThemeStudio") || destName.contains("Extensions") -> DockTab.Settings
            else -> DockTab.Home
        }
        val showDock = !searchOpen && (
            destName.contains("Home") ||
                destName.contains("Library") ||
                destName.contains("Downloads") ||
                destName.endsWith("Settings")
            )

        Box(modifier = Modifier.fillMaxSize()) {
            // Pure background layer sampled by Liquid Glass controls (strictly NO drawBackdrop inside!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            ) {
                CompositionLocalProvider(LocalInBackdropScope provides true) {
                    AmbientWash(
                        primaryGlow = tokens.accent.copy(alpha = 0.85f),
                        secondaryGlow = Color(0xFF8A5CF6),
                    )
                }
            }

            // All interactive Compose screens & glass controls live strictly OUTSIDE layerBackdrop
            NavHost(
                navController = navController,
                startDestination = AppRoute.Home,
                enterTransition = {
                    fadeIn(tween(GlassMotion.ScreenEnterMs, easing = GlassMotion.SmoothEase)) +
                        slideInHorizontally(tween(GlassMotion.ScreenEnterMs, easing = GlassMotion.SmoothEase)) { it / 8 }
                },
                exitTransition = {
                    fadeOut(tween(GlassMotion.ScreenExitMs)) +
                        scaleOut(tween(GlassMotion.ScreenExitMs), targetScale = 0.97f)
                },
                popEnterTransition = {
                    fadeIn(tween(GlassMotion.ScreenEnterMs, easing = GlassMotion.SmoothEase)) +
                        scaleIn(tween(GlassMotion.ScreenEnterMs, easing = GlassMotion.SmoothEase), initialScale = 0.97f)
                },
                popExitTransition = {
                    fadeOut(tween(GlassMotion.ScreenExitMs)) +
                        slideOutHorizontally(tween(GlassMotion.ScreenExitMs)) { it / 6 }
                },
            ) {
                        composable<AppRoute.Home> {
                            val vm: HomeMviViewModel = viewModel(
                                factory = remember(appContext) {
                                    object : ViewModelProvider.Factory {
                                        @Suppress("UNCHECKED_CAST")
                                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                            HomeMviViewModel(appContext) as T
                                    }
                                },
                            )
                            val state by vm.state.collectAsStateWithLifecycle()
                            LaunchedEffect(vm) {
                                vm.refreshIfEmpty()
                                vm.effects.collect { effect ->
                                    when (effect) {
                                        is HomeEffect.NavigateToDetail -> {
                                            navController.navigate(
                                                AppRoute.Detail(
                                                    apiName = effect.apiName,
                                                    url = effect.url,
                                                    title = effect.title,
                                                    posterUrl = effect.posterUrl,
                                                ),
                                            )
                                        }
                                        is HomeEffect.OpenSearchWithQuery -> {
                                            searchVm.openWithQuery(effect.query)
                                            searchOpen = true
                                        }
                                        is HomeEffect.OpenToast -> Unit
                                    }
                                }
                            }
                            HomeScreen(
                                state = state,
                                onEvent = vm::onEvent,
                                onOpenAccount = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(context, AccountSelectActivity2::class.java).apply {
                                                putExtra(AccountSelectActivity2.IS_FROM_MAIN_ACTIVITY, true)
                                            },
                                        )
                                    }
                                },
                                onManageExtensions = { navController.navigate(AppRoute.Extensions) },
                            )
                        }

                        composable<AppRoute.Library> {
                            val vm: LibraryMviViewModel = viewModel()
                            val state by vm.state.collectAsStateWithLifecycle()
                            LaunchedEffect(Unit) { vm.refresh() }
                            LibraryScreen(
                                state = state,
                                filters = vm.filters,
                                onSelectFilter = vm::selectFilter,
                                onOpenDetail = { card ->
                                    navController.navigate(
                                        AppRoute.Detail(card.apiName, card.url, card.title, card.posterUrl),
                                    )
                                },
                            )
                        }

                        composable<AppRoute.Downloads> {
                            val vm: DownloadsMviViewModel = viewModel(
                                factory = remember(appContext) {
                                    object : ViewModelProvider.Factory {
                                        @Suppress("UNCHECKED_CAST")
                                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                            DownloadsMviViewModel(appContext) as T
                                    }
                                },
                            )
                            val state by vm.state.collectAsStateWithLifecycle()
                            LaunchedEffect(Unit) { vm.refresh() }
                            DownloadsScreen(
                                state = state,
                                onPlay = vm::playItem,
                                onTogglePauseResume = vm::togglePauseResume,
                                onDeleteOrCancel = vm::deleteOrCancel,
                                onOpenDetail = { item ->
                                    navController.navigate(
                                        AppRoute.Detail(item.apiName, item.url, item.title, item.posterUrl),
                                    )
                                },
                            )
                        }

                        composable<AppRoute.Settings> {
                            SettingsHubScreen(
                                onOpenExtensions = { navController.navigate(AppRoute.Extensions) },
                                onOpenThemeStudio = { navController.navigate(AppRoute.ThemeStudio) },
                                onOpenSection = { sectionId ->
                                    navController.navigate(AppRoute.SettingsSub(sectionId))
                                },
                            )
                        }

                        composable<AppRoute.ThemeStudio> {
                            ThemeStudioScreen(onBack = { navController.popBackStack() })
                        }

                        composable<AppRoute.Extensions> {
                            GlassSubScreenContainer(onBack = { navController.popBackStack() }) {
                                ExtensionsScreen.Content()
                            }
                        }

                        composable<AppRoute.SettingsSub> { entry ->
                            val args = entry.toRoute<AppRoute.SettingsSub>()
                            GlassSubScreenContainer(onBack = { navController.popBackStack() }) {
                                when (args.sectionId) {
                                    SettingsSectionIds.GENERAL -> SettingsGeneralScreen.Content()
                                    SettingsSectionIds.PLAYER -> SettingsPlayerScreen.Content()
                                    SettingsSectionIds.UI -> SettingsUIScreen.Content()
                                    SettingsSectionIds.UPDATES -> SettingsUpdatesScreen.Content()
                                    SettingsSectionIds.ACCOUNT -> SettingsAccountScreen.Content()
                                    else -> SettingsGeneralScreen.Content()
                                }
                            }
                        }

                        composable<AppRoute.Detail> { entry ->
                            val args = entry.toRoute<AppRoute.Detail>()
                            val vm: DetailMviViewModel = viewModel(
                                key = "detail_${args.apiName}_${args.url}",
                                factory = remember(args) {
                                    object : ViewModelProvider.Factory {
                                        @Suppress("UNCHECKED_CAST")
                                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                            DetailMviViewModel(
                                                apiName = args.apiName,
                                                url = args.url,
                                                initialTitle = args.title,
                                                initialPosterUrl = args.posterUrl,
                                            ) as T
                                    }
                                },
                            )
                            val state by vm.state.collectAsStateWithLifecycle()
                            DetailScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onToggleBookmark = vm::toggleBookmark,
                                onSetWatchState = vm::setWatchState,
                                onPlay = vm::playDirectly,
                                onDownload = vm::requestDownloadStreams,
                                onConfirmDownloadStream = vm::confirmDownloadStream,
                                onDismissDownloadPicker = vm::dismissDownloadPicker,
                                onDismissDownloadConfirmation = vm::dismissDownloadConfirmation,
                                onOpenDownloads = {
                                    navController.navigate(AppRoute.Downloads) {
                                        popUpTo(AppRoute.Home) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onSelectSeason = vm::selectSeason,
                                onOpenSearch = { searchOpen = true },
                                onOpenRecommendation = { card ->
                                    navController.navigate(
                                        AppRoute.Detail(card.apiName, card.url, card.title, card.posterUrl),
                                    )
                                },
                            )
                        }
                    }

            val isShellVisible by com.lagradost.cloudstream3.MainActivity.isComposeShellVisible.collectAsStateWithLifecycle()
            val themeConfig = com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassThemeConfig.current
            var lastHomeBackMs by remember { mutableLongStateOf(0L) }

            val isHomeDest = destName.endsWith(".Home") || destName == "Home"
            val isSecondaryTabDest = destName.endsWith(".Library") ||
                destName.endsWith(".Downloads") ||
                destName.endsWith(".Settings")

            // Prevent Back from popping the hidden legacy XML NavHost back to initial Setup screens
            // or closing the app unexpectedly, while NEVER intercepting Back when a legacy Fragment
            // such as GeneratorPlayer is on top.
            androidx.activity.compose.BackHandler(
                enabled = isShellVisible && !searchOpen && (isHomeDest || isSecondaryTabDest),
            ) {
                if (isSecondaryTabDest) {
                    navController.navigate(AppRoute.Home) {
                        popUpTo(AppRoute.Home) { inclusive = false }
                        launchSingleTop = true
                    }
                } else {
                    val now = System.currentTimeMillis()
                    if (now - lastHomeBackMs < 2_000L) {
                        activity?.finish()
                    } else {
                        lastHomeBackMs = now
                        Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            // Floating iOS 26 Capsule Dock + Detached Search Orb
            AnimatedVisibility(
                visible = showDock,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            ) {
                GlassDockWithSearchOrb(
                    activeTab = activeTab,
                    onSelectTab = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(AppRoute.Home) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSearch = { searchOpen = true },
                )
            }

            // Search Overlay with keyboard dismiss + top-anchored capsule
            SearchOverlay(
                visible = searchOpen,
                state = searchState,
                onQueryChange = searchVm::onQueryChange,
                onSubmit = searchVm::submitNow,
                onFilterSelect = searchVm::onFilterSelect,
                onTogglePrivate = searchVm::togglePrivate,
                onSelectResult = { card ->
                    searchOpen = false
                    navController.navigate(
                        AppRoute.Detail(card.apiName, card.url, card.title, card.posterUrl),
                    )
                },
                onDismiss = { searchOpen = false },
                backHandlerEnabled = isShellVisible,
            )

            // Optional winter snowflakes overlay (strictly Dec 20 – Jan 15 inclusive)
            com.lagradost.cloudstream3.ui.designsystem.components.SnowfallOverlay(
                enabled = themeConfig.snowflakesEnabled,
                reducedMotion = themeConfig.reducedMotionOverride,
            )

            // Preserved App Update dialog overlay
            MainActivityScreen.GithubView()
        }
    }
}

/**
 * Wraps legacy PreferenceScaffold / ExtensionsScreen destinations so they inherit the
 * active Liquid Glass ambient backdrop, safe system bar insets, synced translucent
 * MaterialTheme colors, and a working top-bar back button.
 */
@Composable
private fun GlassSubScreenContainer(
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    val baseScheme = MaterialTheme.colorScheme
    val glassScheme = remember(baseScheme, tokens) {
        baseScheme.copy(
            background = Color.Transparent,
            surface = tokens.glassHeavy.copy(alpha = 0.55f),
            surfaceContainerLowest = tokens.background.copy(alpha = 0.45f),
            surfaceContainerLow = tokens.backgroundElevated.copy(alpha = 0.55f),
            surfaceContainer = tokens.backgroundElevated.copy(alpha = 0.72f),
            surfaceContainerHigh = tokens.backgroundElevated.copy(alpha = 0.86f),
            surfaceContainerHighest = tokens.backgroundElevated.copy(alpha = 0.94f),
            surfaceVariant = tokens.glassFillTop.copy(alpha = 0.65f),
            onBackground = tokens.foreground,
            onSurface = tokens.foreground,
            onSurfaceVariant = tokens.foregroundMuted,
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            outlineVariant = tokens.rimMid,
        )
    }
    CompositionLocalProvider(LocalBackPress provides onBack) {
        MaterialTheme(colorScheme = glassScheme) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.background.copy(alpha = if (tokens.isLight) 0.35f else 0.42f))
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                content()
            }
        }
    }
}
