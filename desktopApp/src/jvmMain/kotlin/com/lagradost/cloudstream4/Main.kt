package com.lagradost.cloudstream4

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.lagradost.cloudstream4.compose.LocalFocusOutlineDefault
import com.lagradost.cloudstream4.data.DesktopDownloadManager
import com.lagradost.cloudstream4.data.DesktopRepositoryManager
import com.lagradost.cloudstream4.data.DesktopStorage
import com.lagradost.cloudstream4.data.DirectStreamStore
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.WindowStateData
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.app_name
import com.lagradost.cloudstream4.generated.resources.default_icon
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.ui.CloudStreamDesktopApp
import com.lagradost.cloudstream4.ui.DesktopThemeUtils
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.Dimension

fun main() {
    val crashFile = java.io.File(DesktopPaths.configDir, "crash.log")
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        DesktopStorage.appendCrashLog(crashFile, thread.name, throwable)
    }

    if (!WindowsNativeBridge.tryAcquireSingleInstanceLock()) {
        // Another instance is already running on Windows; avoid spawning a duplicate RAM-heavy process
        return
    }

    val appSettings = AppSettings()
    val desktopPrefs = DesktopPreferences()
    val savedWindow = if (desktopPrefs.rememberWindowBounds.get()) {
        DesktopStorage.readJson(DesktopPaths.windowStateFile, WindowStateData())
    } else {
        WindowStateData()
    }

    val libraryStore = LibraryStore()
    val tasteStore = com.lagradost.cloudstream4.data.LocalTasteStore()
    val downloadManager = DesktopDownloadManager(appSettings)
    val streamStore = DirectStreamStore()
    val registry = DesktopProviderRegistry()
    val repoManager = DesktopRepositoryManager(
        settings = appSettings,
        onProvidersChanged = { registry.refresh() },
    )
    val extensionsViewModel = ExtensionsViewModel2(
        settings = appSettings,
        manager = repoManager,
    )

    Runtime.getRuntime().addShutdownHook(Thread({
        runCatching { downloadManager.shutdown() }
        runCatching { libraryStore.flush() }
        runCatching { tasteStore.flush() }
        runCatching { DesktopStorage.flushAsyncWrites() }
        runCatching { WindowsNativeBridge.shutdown() }
    }, "cloudstream-shutdown"))

    application {
        LaunchedEffect(Unit) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { repoManager.loadAllJvmPlugins() }
            }
        }
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .components { add(KtorNetworkFetcherFactory()) }
                .memoryCache {
                    // Cap decoded poster RAM at 12% of JVM heap (halved from 25% for lean Windows footprint)
                    MemoryCache.Builder()
                        .maxSizePercent(context, 0.12)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(DesktopPaths.imageCacheDir)
                        .maxSizeBytes(128L * 1024 * 1024)
                        .build()
                }
                .crossfade(true)
                .build()
        }

        val initialPosition = if (savedWindow.posX != null && savedWindow.posY != null) {
            WindowPosition.Absolute(savedWindow.posX.dp, savedWindow.posY.dp)
        } else {
            WindowPosition.Aligned(androidx.compose.ui.Alignment.Center)
        }
        val windowState = rememberWindowState(
            size = DpSize(
                savedWindow.widthDp.coerceAtLeast(900f).dp,
                savedWindow.heightDp.coerceAtLeast(600f).dp,
            ),
            position = initialPosition,
            placement = if (savedWindow.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        )

        var themeMode by remember {
            val saved = if (appSettings.ui.theme.isSet()) {
                DesktopThemeUtils.parseThemeMode(appSettings.ui.theme.get())
            } else {
                com.lagradost.cloudstream4.theme.CloudStreamThemeMode.Dark
            }
            mutableStateOf(saved)
        }
        var primaryColor by remember {
            mutableStateOf(DesktopThemeUtils.parsePrimaryColor(appSettings.ui.primaryColor.get()))
        }

        var isAlwaysOnTop by remember { mutableStateOf(false) }
        var isMiniModeState by remember { mutableStateOf(false) }
        var isFullscreenState by remember { mutableStateOf(false) }
        var onAppClosingHook by remember { mutableStateOf<(() -> Unit)?>(null) }

        fun persistWindowBounds() {
            if (!desktopPrefs.rememberWindowBounds.get()) return
            if (isMiniModeState || isFullscreenState) return
            runCatching {
                val data = WindowStateData(
                    widthDp = windowState.size.width.value,
                    heightDp = windowState.size.height.value,
                    posX = (windowState.position as? WindowPosition.Absolute)?.x?.value,
                    posY = (windowState.position as? WindowPosition.Absolute)?.y?.value,
                    maximized = windowState.placement == WindowPlacement.Maximized,
                )
                DesktopStorage.writeJsonAtomic(DesktopPaths.windowStateFile, data, compact = true)
            }
        }

        Window(
            onCloseRequest = {
                runCatching { onAppClosingHook?.invoke() }
                runCatching { downloadManager.shutdown() }
                runCatching { libraryStore.flush() }
                runCatching { tasteStore.flush() }
                runCatching { DesktopStorage.flushAsyncWrites() }
                persistWindowBounds()
                runCatching { WindowsNativeBridge.shutdown() }
                exitApplication()
            },
            state = windowState,
            alwaysOnTop = isAlwaysOnTop,
            title = stringResource(Res.string.app_name),
            icon = painterResource(Res.drawable.default_icon),
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(900, 600)
            }
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            LaunchedEffect(themeMode, systemDark) {
                val effectiveMode = if (themeMode == com.lagradost.cloudstream4.theme.CloudStreamThemeMode.FollowSystem) {
                    if (systemDark) com.lagradost.cloudstream4.theme.CloudStreamThemeMode.Dark
                    else com.lagradost.cloudstream4.theme.CloudStreamThemeMode.Light
                } else themeMode
                when (effectiveMode) {
                    com.lagradost.cloudstream4.theme.CloudStreamThemeMode.Light -> WindowsNativeBridge.applyWindowTheme(
                        window = window,
                        useDarkTitleBar = false,
                        captionRgb = 0xF8F9FB,
                        borderRgb = 0xDCDFE6,
                        textRgb = 0x17181C,
                    )
                    com.lagradost.cloudstream4.theme.CloudStreamThemeMode.Amoled,
                    com.lagradost.cloudstream4.theme.CloudStreamThemeMode.AmoledLight -> WindowsNativeBridge.applyWindowTheme(
                        window = window,
                        useDarkTitleBar = true,
                        captionRgb = 0x000000,
                        borderRgb = 0x292B33,
                        textRgb = 0xF3F4F7,
                    )
                    else -> WindowsNativeBridge.applyWindowTheme(
                        window = window,
                        useDarkTitleBar = true,
                        captionRgb = 0x111114,
                        borderRgb = 0x292B33,
                        textRgb = 0xF1F2F6,
                    )
                }
            }

            var showSetup by remember { mutableStateOf(!desktopPrefs.hasCompletedSetup.get()) }
            var launchTab by remember { mutableStateOf(com.lagradost.cloudstream4.ui.DesktopRoute.TopLevel.Home) }
            val reduceMotion by desktopPrefs.reduceMotion.changes()
                .collectAsState(initial = desktopPrefs.reduceMotion.get())

            var prevPlacement by remember { mutableStateOf(windowState.placement) }
            var savedSizeBeforeMini by remember { mutableStateOf(windowState.size) }
            var savedPosBeforeMini by remember { mutableStateOf(windowState.position) }
            var savedPlacementBeforeMini by remember { mutableStateOf(windowState.placement) }
            var savedOnTopBeforeMini by remember { mutableStateOf(false) }

            lateinit var windowController: com.lagradost.cloudstream4.ui.DesktopWindowController

            fun exitFullscreenIfActive() {
                if (!isFullscreenState) return
                val gd = window.graphicsConfiguration?.device
                    ?: java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
                isFullscreenState = false
                windowController.isFullscreen = false
                runCatching {
                    if (gd.fullScreenWindow === window) {
                        gd.fullScreenWindow = null
                    }
                }
                windowState.placement = prevPlacement
                window.toFront()
            }

            fun exitMiniModeIfActive() {
                if (!isMiniModeState) return
                isMiniModeState = false
                isAlwaysOnTop = savedOnTopBeforeMini
                windowController.isMiniMode = false
                windowController.isAlwaysOnTop = savedOnTopBeforeMini
                window.minimumSize = Dimension(900, 600)
                windowState.size = savedSizeBeforeMini
                windowState.position = savedPosBeforeMini
                windowState.placement = savedPlacementBeforeMini
                window.toFront()
            }

            fun enterMiniMode() {
                if (isMiniModeState) return
                if (isFullscreenState) {
                    exitFullscreenIfActive()
                }
                savedSizeBeforeMini = windowState.size
                savedPosBeforeMini = windowState.position
                savedPlacementBeforeMini = if (windowState.placement == WindowPlacement.Fullscreen) {
                    WindowPlacement.Floating
                } else {
                    windowState.placement
                }
                savedOnTopBeforeMini = isAlwaysOnTop

                val gc = window.graphicsConfiguration
                    ?: java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
                val bounds = gc.bounds
                val insets = runCatching { java.awt.Toolkit.getDefaultToolkit().getScreenInsets(gc) }
                    .getOrDefault(java.awt.Insets(0, 0, 0, 0))
                val scaleX = runCatching { gc.defaultTransform.scaleX }.getOrDefault(1.0).coerceAtLeast(1.0)
                val scaleY = runCatching { gc.defaultTransform.scaleY }.getOrDefault(1.0).coerceAtLeast(1.0)

                val miniWdp = 480f
                val miniHdp = 270f
                val marginDp = 24f

                val rightDp = ((bounds.x + bounds.width - insets.right) / scaleX).toFloat()
                val bottomDp = ((bounds.y + bounds.height - insets.bottom) / scaleY).toFloat()
                val targetXdp = (rightDp - miniWdp - marginDp).coerceAtLeast((bounds.x / scaleX).toFloat() + 12f)
                val targetYdp = (bottomDp - miniHdp - marginDp).coerceAtLeast((bounds.y / scaleY).toFloat() + 12f)

                window.minimumSize = Dimension(320, 180)
                windowState.placement = WindowPlacement.Floating
                windowState.size = DpSize(miniWdp.dp, miniHdp.dp)
                windowState.position = WindowPosition.Absolute(targetXdp.dp, targetYdp.dp)
                isMiniModeState = true
                isAlwaysOnTop = true
                windowController.isMiniMode = true
                windowController.isAlwaysOnTop = true
                window.toFront()
            }

            fun toggleFullscreen() {
                if (isMiniModeState) {
                    exitMiniModeIfActive()
                }
                val gd = window.graphicsConfiguration?.device
                    ?: java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
                if (!isFullscreenState) {
                    prevPlacement = if (windowState.placement == WindowPlacement.Fullscreen) {
                        WindowPlacement.Floating
                    } else {
                        windowState.placement
                    }
                    isFullscreenState = true
                    windowController.isFullscreen = true
                    windowState.placement = WindowPlacement.Fullscreen
                    runCatching {
                        if (gd.isFullScreenSupported) {
                            gd.fullScreenWindow = window
                        }
                    }
                    window.toFront()
                    window.requestFocus()
                } else {
                    exitFullscreenIfActive()
                }
            }

            windowController = remember {
                com.lagradost.cloudstream4.ui.DesktopWindowController(
                    onToggleFullscreenImpl = { toggleFullscreen() },
                    onToggleMiniModeImpl = {
                        if (isMiniModeState) exitMiniModeIfActive() else enterMiniMode()
                    },
                    onExitMiniModeImpl = { exitMiniModeIfActive() },
                    onToggleAlwaysOnTopImpl = {
                        val next = !isAlwaysOnTop
                        isAlwaysOnTop = next
                        windowController.isAlwaysOnTop = next
                        window.isAlwaysOnTop = next
                    },
                    onMoveWindowByImpl = { dx, dy ->
                        runCatching {
                            window.setLocation(window.x + dx, window.y + dy)
                        }
                    },
                )
            }

            CloudStreamTheme(mode = themeMode, primaryColor = primaryColor) {
                com.lagradost.cloudstream4.ui.DesktopThemeEnhancer(mode = themeMode) {
                    CompositionLocalProvider(
                        LocalFocusOutlineDefault provides false,
                        com.lagradost.cloudstream4.ui.LocalReduceMotion provides reduceMotion,
                    ) {
                        if (showSetup) {
                            com.lagradost.cloudstream4.ui.SetupScreen(
                                settings = appSettings,
                                desktopPrefs = desktopPrefs,
                                currentThemeMode = themeMode,
                                currentPrimaryColor = primaryColor,
                                onThemeModeChange = { themeMode = it },
                                onPrimaryColorChange = { primaryColor = it },
                                onComplete = { openExtensions ->
                                    launchTab = if (openExtensions) {
                                        com.lagradost.cloudstream4.ui.DesktopRoute.TopLevel.Extensions
                                    } else {
                                        com.lagradost.cloudstream4.ui.DesktopRoute.TopLevel.Home
                                    }
                                    showSetup = false
                                },
                            )
                        } else {
                            CloudStreamDesktopApp(
                                settings = appSettings,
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
                                onThemeModeChange = { themeMode = it },
                                onPrimaryColorChange = { primaryColor = it },
                                windowController = windowController,
                                onRegisterCloseHook = { hook -> onAppClosingHook = hook },
                                initialTab = launchTab,
                                onOpenSetup = { showSetup = true },
                            )
                        }
                    }
                }
            }
        }
    }
}