package com.lagradost.cloudstream4.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.data.DesktopSubtitleSearch
import com.lagradost.cloudstream4.data.DetailPlaybackUtils
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.data.OnlineSubtitleResult
import com.lagradost.cloudstream4.data.StreamMetadata
import com.lagradost.cloudstream4.data.StreamMetadataParser
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_aspect_ratio
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_close
import com.lagradost.cloudstream4.desktop.generated.resources.ic_forward_10
import com.lagradost.cloudstream4.desktop.generated.resources.ic_fullscreen
import com.lagradost.cloudstream4.desktop.generated.resources.ic_fullscreen_exit
import com.lagradost.cloudstream4.desktop.generated.resources.ic_help
import com.lagradost.cloudstream4.desktop.generated.resources.ic_language
import com.lagradost.cloudstream4.desktop.generated.resources.ic_lock
import com.lagradost.cloudstream4.desktop.generated.resources.ic_lock_open
import com.lagradost.cloudstream4.desktop.generated.resources.ic_open_in_new
import com.lagradost.cloudstream4.desktop.generated.resources.ic_pause
import com.lagradost.cloudstream4.desktop.generated.resources.ic_pin
import com.lagradost.cloudstream4.desktop.generated.resources.ic_pip
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.desktop.generated.resources.ic_replay_10
import com.lagradost.cloudstream4.desktop.generated.resources.ic_skip_next
import com.lagradost.cloudstream4.desktop.generated.resources.ic_skip_previous
import com.lagradost.cloudstream4.desktop.generated.resources.ic_sources
import com.lagradost.cloudstream4.desktop.generated.resources.ic_speed
import com.lagradost.cloudstream4.desktop.generated.resources.ic_subtitles
import com.lagradost.cloudstream4.desktop.generated.resources.ic_volume_off
import com.lagradost.cloudstream4.desktop.generated.resources.ic_volume_up
import com.lagradost.cloudstream4.desktop.generated.resources.ic_warning
import com.lagradost.cloudstream4.player.InbuiltPlaybackSession
import com.lagradost.cloudstream4.player.InbuiltPlayerBackend
import com.lagradost.cloudstream4.player.InbuiltPlayerFactory
import com.lagradost.cloudstream4.player.InbuiltPlayerHelpers
import com.lagradost.cloudstream4.player.InbuiltPlayerState
import com.lagradost.cloudstream4.player.PlaybackRequest
import com.lagradost.cloudstream4.player.PlayerAspectMode
import com.lagradost.cloudstream4.player.PlayerTrack
import com.lagradost.cloudstream4.player.VlcEngineDownloader
import com.lagradost.cloudstream4.player.pollUiSafeFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.roundToInt

// Consistent dark frosted-glass palette that remains legible regardless of light/dark app theme
private object PlayerHudPalette {
    val GlassSurface = Color(0xD90B0D12)
    val GlassSurfaceStrong = Color(0xF00E1117)
    val GlassItem = Color(0xFF1A1F2A)
    val GlassBorder = Color.White.copy(alpha = 0.14f)
    val ControlFill = Color.White.copy(alpha = 0.10f)
    val ControlHover = Color.White.copy(alpha = 0.22f)
    val TextPrimary = Color.White
    val TextSecondary = Color.White.copy(alpha = 0.72f)
    val TextMuted = Color.White.copy(alpha = 0.54f)
    val TrackInactive = Color.White.copy(alpha = 0.22f)
    val TrackBuffered = Color.White.copy(alpha = 0.42f)
    val ReadyGreen = Color(0xFF4ADE80)
    val ErrorRed = Color(0xFFF87171)
}

private enum class PlayerSidePanel {
    None,
    Sources,
    Subtitles,
    Audio,
    Speed,
    Shortcuts,
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun InbuiltPlayerScreen(
    initialSession: InbuiltPlaybackSession,
    desktopPrefs: DesktopPreferences,
    libraryStore: LibraryStore,
    tasteStore: LocalTasteStore?,
    windowController: DesktopWindowController,
    isInAppPip: Boolean = false,
    onToggleInAppPip: () -> Unit = {},
    onExitInAppPip: () -> Unit = {},
    onRegisterCloseHook: ((() -> Unit)?) -> Unit = {},
    onOpenExternalFallback: (PlaybackRequest) -> Unit,
    onClose: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var session by remember(initialSession) { mutableStateOf(initialSession) }
    var activeLinkIndex by remember(initialSession) {
        mutableStateOf(initialSession.initialLinkIndex.coerceIn(0, (initialSession.links.size - 1).coerceAtLeast(0)))
    }
    var activeSubtitlePath by remember(initialSession) { mutableStateOf(initialSession.initialOnlineSubtitlePath) }
    var activeSubtitleLabel by remember(initialSession) { mutableStateOf(initialSession.initialOnlineSubtitleLabel) }
    var lastOpenedEpisodeKey by remember(initialSession) { mutableStateOf<String?>(null) }

    var engineReloadKey by remember { mutableStateOf(0) }
    var installingEngine by remember { mutableStateOf(false) }
    var installProgressPct by remember { mutableStateOf(0) }
    var installStatusText by remember { mutableStateOf<String?>(null) }

    val backend: InbuiltPlayerBackend = remember(engineReloadKey) {
        InbuiltPlayerFactory.create(
            initialVolume = desktopPrefs.playerVolumePercent.get(),
            initialSpeed = desktopPrefs.playerDefaultSpeed.get().toFloatOrNull() ?: 1.0f,
        )
    }

    val state by backend.state.collectAsState()
    val frameTick by backend.frameTick.collectAsState()

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var miniHovered by remember { mutableStateOf(false) }
    var pipOffsetX by remember { mutableStateOf(0f) }
    var pipOffsetY by remember { mutableStateOf(0f) }
    var pipSizeTier by remember { mutableStateOf(1) } // 0 = compact, 1 = medium, 2 = large
    var activePanel by remember { mutableStateOf(PlayerSidePanel.None) }
    var quickSeekFeedback by remember { mutableStateOf<String?>(null) }
    var interactionTick by remember { mutableStateOf(0L) }
    var preloadedNextEp by remember {
        mutableStateOf<Triple<Episode, List<ExtractorLink>, List<SubtitleFile>>?>(null)
    }
    var preloadingNext by remember { mutableStateOf(false) }

    val isMiniMode = isInAppPip
    val isFullscreen = windowController.isFullscreen
    val isAlwaysOnTop = windowController.isAlwaysOnTop
    val currentLink = session.links.getOrNull(activeLinkIndex)
    val preloadSeconds = remember { desktopPrefs.playerPreloadSeconds.get().coerceIn(5, 60) }

    fun currentEpisodeKey(s: InbuiltPlaybackSession): String {
        val ep = s.episodes.getOrNull(s.currentEpisodeIndex)
        val epPart = ep?.let(DetailPlaybackUtils::episodeKey) ?: s.currentEpisodeIndex.toString()
        return "${s.itemId}::$epPart"
    }

    fun saveProgressNow(pos: Long, dur: Long) {
        if (desktopPrefs.privateMode.get()) return
        if (pos <= 0L && dur <= 0L) return
        val epKey = session.episodes.getOrNull(session.currentEpisodeIndex)?.let(DetailPlaybackUtils::episodeKey)
        libraryStore.updatePlaybackProgress(
            itemId = session.itemId,
            episodeKey = epKey,
            positionSeconds = pos,
            durationSeconds = dur,
        )
        if (!desktopPrefs.pauseTasteLearning.get() && dur > 0L) {
            tasteStore?.recordPlaybackEngagement(
                itemId = session.itemId,
                title = session.title,
                url = session.detailUrl,
                apiName = session.apiName,
                type = session.typeName,
                language = session.language,
                posterUrl = session.posterUrl,
                positionSeconds = pos,
                durationSeconds = dur,
                paused = false,
            )
        }
    }

    fun persistAndRelease() {
        com.lagradost.cloudstream4.WindowsNativeBridge.setPlaybackActive(false)
        val s = backend.state.value
        if (s.nativeAvailable) {
            saveProgressNow(s.positionSeconds, s.durationSeconds)
            desktopPrefs.playerVolumePercent.set(s.volume)
            desktopPrefs.playerDefaultSpeed.set(s.speed.toString())
        }
        backend.release()
    }

    LaunchedEffect(state.isPlaying) {
        com.lagradost.cloudstream4.WindowsNativeBridge.setPlaybackActive(state.isPlaying)
    }

    fun closePlayer() {
        if (windowController.isMiniMode) {
            windowController.exitMiniMode()
        }
        onClose()
    }

    // Open initial, episode-switched, or quality-switched stream (preserving timestamp on quality switch for ANY episode)
    LaunchedEffect(session, activeLinkIndex, engineReloadKey) {
        val link = session.links.getOrNull(activeLinkIndex) ?: return@LaunchedEffect
        val epKey = currentEpisodeKey(session)
        val resumePos = if (lastOpenedEpisodeKey == epKey && state.positionSeconds > 2L) {
            state.positionSeconds
        } else {
            session.startPositionSeconds
        }
        lastOpenedEpisodeKey = epKey
        backend.open(
            url = link.url,
            headers = link.headers,
            referer = link.referer.takeIf { it.isNotBlank() },
            startPositionSeconds = resumePos,
            subtitlePath = activeSubtitlePath,
            preloadSeconds = preloadSeconds,
        )
    }

    // Periodic progress persistence
    LaunchedEffect(session) {
        while (true) {
            delay(5000L)
            val s = backend.state.value
            if (s.isPlaying && s.positionSeconds > 0L) {
                saveProgressNow(s.positionSeconds, s.durationSeconds)
            }
        }
    }

    // Background preloading of next episode links
    LaunchedEffect(session, state.positionSeconds, state.durationSeconds) {
        if (!desktopPrefs.playerPreloadNextEpisode.get()) return@LaunchedEffect
        if (!session.isSeries || preloadedNextEp != null || preloadingNext) return@LaunchedEffect
        val nextIdx = session.currentEpisodeIndex + 1
        val nextEp = session.episodes.getOrNull(nextIdx) ?: return@LaunchedEffect
        val extractor = session.onExtractEpisodeLinks ?: return@LaunchedEffect
        val shouldPreload = (state.durationSeconds > 60L && state.positionSeconds >= (state.durationSeconds * 0.65).toLong()) ||
            (state.durationSeconds <= 0L && state.positionSeconds >= 25L)
        if (shouldPreload) {
            preloadingNext = true
            try {
                val (links, subs) = extractor(nextEp)
                if (links.isNotEmpty()) {
                    preloadedNextEp = Triple(nextEp, links, subs)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal preload failure
            } finally {
                preloadingNext = false
            }
        }
    }

    // Auto-hide controls after inactivity
    LaunchedEffect(interactionTick, state.isPlaying, activePanel, controlsLocked, isMiniMode) {
        if (!isMiniMode && controlsVisible && state.isPlaying && activePanel == PlayerSidePanel.None && !controlsLocked) {
            delay(3200L)
            controlsVisible = false
        }
    }

    // Auto-clear quick seek badge
    LaunchedEffect(quickSeekFeedback) {
        if (quickSeekFeedback != null) {
            delay(850L)
            quickSeekFeedback = null
        }
    }

    // Close side panels automatically when shrinking to Mini PiP mode
    LaunchedEffect(isMiniMode) {
        if (isMiniMode) {
            activePanel = PlayerSidePanel.None
            controlsLocked = false
        }
    }

    // Focus for keyboard shortcuts + graceful close hook + cleanup on dispose
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    DisposableEffect(backend) {
        onRegisterCloseHook { persistAndRelease() }
        onDispose {
            onRegisterCloseHook(null)
            persistAndRelease()
        }
    }

    fun bumpInteraction() {
        interactionTick++
        controlsVisible = true
    }

    fun switchToEpisode(targetIndex: Int) {
        val ep = session.episodes.getOrNull(targetIndex) ?: return
        saveProgressNow(backend.state.value.positionSeconds, backend.state.value.durationSeconds)
        scope.launch {
            val cached = preloadedNextEp?.takeIf { it.first === ep || it.first.data == ep.data }
            val (nextLinks, nextSubs) = if (cached != null) {
                cached.second to cached.third
            } else {
                session.onExtractEpisodeLinks?.invoke(ep) ?: (emptyList<ExtractorLink>() to emptyList())
            }
            if (nextLinks.isEmpty()) {
                onNotify("No streams found for ${DetailPlaybackUtils.episodeKey(ep)}")
                return@launch
            }
            preloadedNextEp = null
            activeLinkIndex = 0
            activeSubtitlePath = null
            activeSubtitleLabel = null
            session = session.copy(
                subtitle = "${DetailPlaybackUtils.episodeKey(ep)}${ep.name?.let { " · $it" }.orEmpty()}",
                links = nextLinks,
                initialLinkIndex = 0,
                providerSubtitles = nextSubs,
                startPositionSeconds = 0L,
                currentEpisodeIndex = targetIndex,
            )
            onNotify("Playing ${DetailPlaybackUtils.episodeKey(ep)}")
        }
    }

    fun launchExternalFallback() {
        val link = currentLink ?: return
        val s = backend.state.value
        saveProgressNow(s.positionSeconds, s.durationSeconds)
        if (windowController.isMiniMode) {
            windowController.exitMiniMode()
        }
        val req = PlaybackRequest(
            url = link.url,
            title = listOfNotNull(session.title, session.subtitle).joinToString(" - "),
            referer = link.referer.takeIf { it.isNotBlank() },
            headers = link.headers,
            subtitleUrl = activeSubtitlePath,
            startPositionSeconds = s.positionSeconds.coerceAtLeast(session.startPositionSeconds),
            fullscreen = isFullscreen,
        )
        onOpenExternalFallback(req)
    }

    val contentScale = when (state.aspectMode) {
        PlayerAspectMode.Fit, PlayerAspectMode.Ratio16x9, PlayerAspectMode.Ratio4x3 -> ContentScale.Fit
        PlayerAspectMode.Fill -> ContentScale.FillBounds
        PlayerAspectMode.Zoom -> ContentScale.Crop
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val pipWidthDp = when (pipSizeTier) {
            0 -> 320.dp
            2 -> 560.dp
            else -> 440.dp
        }.coerceAtMost((maxWidth - 32.dp).coerceAtLeast(240.dp))
        val pipHeightDp = (pipWidthDp * 9f / 16f)
        val pipMarginDp = 20.dp
        val maxDragX = with(density) { (maxWidth - pipWidthDp - pipMarginDp * 2).coerceAtLeast(0.dp).toPx() }
        val maxDragY = with(density) { (maxHeight - pipHeightDp - pipMarginDp * 2).coerceAtLeast(0.dp).toPx() }

        val containerModifier = if (isMiniMode) {
            Modifier
                .align(Alignment.BottomEnd)
                .padding(pipMarginDp)
                .offset {
                    IntOffset(
                        pipOffsetX.coerceIn(-maxDragX, 0f).roundToInt(),
                        pipOffsetY.coerceIn(-maxDragY, 0f).roundToInt(),
                    )
                }
                .size(width = pipWidthDp, height = pipHeightDp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .onPointerEvent(PointerEventType.Enter) { miniHovered = true }
                .onPointerEvent(PointerEventType.Exit) { miniHovered = false }
                .onPointerEvent(PointerEventType.Move) { miniHovered = true }
        } else {
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPointerEvent(PointerEventType.Move) { bumpInteraction() }
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    if (!controlsLocked) {
                        val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                        if (dy != 0f) {
                            val delta = if (dy < 0f) 5 else -5
                            backend.setVolume(state.volume + delta)
                            bumpInteraction()
                        }
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (activePanel == PlayerSidePanel.Subtitles || activePanel == PlayerSidePanel.Audio) {
                        if (keyEvent.key == Key.Escape) {
                            activePanel = PlayerSidePanel.None
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent false
                    }
                    bumpInteraction()
                    when (keyEvent.key) {
                        Key.Spacebar, Key.K -> {
                            if (!controlsLocked) backend.playPause()
                            true
                        }
                        Key.DirectionLeft, Key.J -> {
                            if (!controlsLocked) {
                                backend.seekBy(-10L)
                                quickSeekFeedback = "−10s"
                            }
                            true
                        }
                        Key.DirectionRight, Key.L -> {
                            if (!controlsLocked) {
                                backend.seekBy(10L)
                                quickSeekFeedback = "+10s"
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (!controlsLocked) backend.setVolume(state.volume + 5)
                            true
                        }
                        Key.DirectionDown -> {
                            if (!controlsLocked) backend.setVolume(state.volume - 5)
                            true
                        }
                        Key.M -> {
                            if (!controlsLocked) backend.toggleMute()
                            true
                        }
                        Key.P -> {
                            onToggleInAppPip()
                            true
                        }
                        Key.F, Key.F11 -> {
                            windowController.toggleFullscreen()
                            true
                        }
                        Key.Escape -> {
                            when {
                                activePanel != PlayerSidePanel.None -> activePanel = PlayerSidePanel.None
                                isMiniMode -> onExitInAppPip()
                                windowController.isFullscreen -> windowController.toggleFullscreen()
                                else -> closePlayer()
                            }
                            true
                        }
                        else -> false
                    }
                }
        }

        Surface(
            shape = if (isMiniMode) RoundedCornerShape(14.dp) else RoundedCornerShape(0.dp),
            color = Color.Black,
            shadowElevation = if (isMiniMode) 18.dp else 0.dp,
            border = if (isMiniMode) BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)) else null,
            modifier = containerModifier,
        ) {
        Box(modifier = Modifier.fillMaxSize()) {
        // Video frame canvas (UI-thread-safe double-buffered snapshot)
        val frame = remember(frameTick) { backend.pollUiSafeFrame() }
        if (frame != null) {
            Image(
                bitmap = frame,
                contentDescription = session.title,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isMiniMode) {
            // Dedicated compact in-app floating PiP overlay (browsing stays interactive underneath)
            MiniPipOverlay(
                title = session.title,
                state = state,
                showControls = miniHovered || !state.isPlaying || state.isBuffering || state.errorMessage != null,
                isAlwaysOnTop = isAlwaysOnTop,
                onDragWindow = { dx, dy ->
                    pipOffsetX = (pipOffsetX + dx).coerceIn(-maxDragX, 0f)
                    pipOffsetY = (pipOffsetY + dy).coerceIn(-maxDragY, 0f)
                },
                onPlayPause = { backend.playPause() },
                onSeekBy = { delta ->
                    backend.seekBy(delta)
                    quickSeekFeedback = if (delta >= 0) "+${delta}s" else "−${abs(delta)}s"
                },
                onTogglePin = {
                    pipSizeTier = (pipSizeTier + 1) % 3
                },
                onExpand = onExitInAppPip,
                onClose = ::closePlayer,
            )
        } else {
            // Full player gesture layer
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(controlsLocked) {
                            detectTapGestures(
                                onTap = { bumpInteraction() },
                                onDoubleTap = {
                                    if (!controlsLocked) {
                                        backend.seekBy(-10L)
                                        quickSeekFeedback = "−10s"
                                        bumpInteraction()
                                    }
                                },
                            )
                        },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(controlsLocked) {
                            detectTapGestures(
                                onTap = {
                                    if (!controlsLocked) {
                                        controlsVisible = !controlsVisible
                                        if (controlsVisible) interactionTick++
                                    } else {
                                        bumpInteraction()
                                    }
                                },
                                onDoubleTap = {
                                    if (!controlsLocked) {
                                        backend.playPause()
                                        bumpInteraction()
                                    }
                                },
                            )
                        },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(controlsLocked) {
                            detectTapGestures(
                                onTap = { bumpInteraction() },
                                onDoubleTap = {
                                    if (!controlsLocked) {
                                        backend.seekBy(10L)
                                        quickSeekFeedback = "+10s"
                                        bumpInteraction()
                                    }
                                },
                            )
                        },
                )
            }
        }

        // Engine missing / Error state or Buffering pill
        if (!state.nativeAvailable || state.errorMessage != null) {
            if (isMiniMode) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PlayerHudPalette.GlassSurfaceStrong,
                    border = BorderStroke(1.dp, PlayerHudPalette.ErrorRed.copy(alpha = 0.5f)),
                    modifier = Modifier.align(Alignment.Center).padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_warning),
                            contentDescription = null,
                            tint = PlayerHudPalette.ErrorRed,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Playback error — expand for details",
                            color = PlayerHudPalette.TextPrimary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            } else {
                PlayerErrorCard(
                    message = state.errorMessage ?: "Inbuilt media engine unavailable.",
                    showDownloadEngine = !state.nativeAvailable && DesktopPaths.isWindows,
                    installingEngine = installingEngine,
                    installProgressPct = installProgressPct,
                    installStatusText = installStatusText,
                    onDownloadEngine = {
                        if (!installingEngine) {
                            installingEngine = true
                            installProgressPct = 0
                            installStatusText = "Preparing download..."
                            scope.launch {
                                val res = VlcEngineDownloader.downloadAndInstallWindows { pct, status ->
                                    installProgressPct = pct
                                    installStatusText = status
                                }
                                installingEngine = false
                                res.onSuccess {
                                    installStatusText = null
                                    onNotify("Built-in codec engine installed! Starting playback...")
                                    engineReloadKey++
                                }.onFailure { err ->
                                    installStatusText = err.message ?: "Download failed"
                                    onNotify("Codec engine download failed: ${err.message}")
                                }
                            }
                        }
                    },
                    onOpenExternal = ::launchExternalFallback,
                    onSwitchSource = { activePanel = PlayerSidePanel.Sources },
                    onClose = ::closePlayer,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        } else if (state.isBuffering && !state.isPlaying) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PlayerHudPalette.GlassSurface,
                border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = PlayerHudPalette.TextPrimary,
                    )
                    Text(
                        text = if (state.bufferPercent > 0f && !isMiniMode) {
                            "Buffering ${state.bufferPercent.toInt()}%"
                        } else {
                            "Buffering..."
                        },
                        color = PlayerHudPalette.TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Quick-seek toast badge
        AnimatedVisibility(
            visible = quickSeekFeedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PlayerHudPalette.GlassSurfaceStrong,
                border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
            ) {
                Text(
                    text = quickSeekFeedback.orEmpty(),
                    color = PlayerHudPalette.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }

        // Locked Controls pill (normal/fullscreen only)
        if (!isMiniMode && controlsLocked && controlsVisible) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PlayerHudPalette.GlassSurfaceStrong,
                border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        controlsLocked = false
                        bumpInteraction()
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lock_open),
                        contentDescription = null,
                        tint = PlayerHudPalette.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Controls locked — Click to unlock",
                        color = PlayerHudPalette.TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Main HUD Controls (normal/fullscreen only)
        AnimatedVisibility(
            visible = !isMiniMode && controlsVisible && !controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PlayerTopBar(
                    title = session.title,
                    subtitle = session.subtitle,
                    currentMeta = currentLink?.let(StreamMetadataParser::parse),
                    aspectMode = state.aspectMode,
                    isAlwaysOnTop = isAlwaysOnTop,
                    nextEpisodeReady = preloadedNextEp != null,
                    onBack = ::closePlayer,
                    onToggleAspect = {
                        val next = InbuiltPlayerHelpers.nextAspectMode(state.aspectMode)
                        backend.setAspectMode(next)
                        onNotify("Aspect: ${next.label}")
                    },
                    onToggleMiniMode = onToggleInAppPip,
                    onTogglePin = {
                        windowController.toggleAlwaysOnTop()
                        onNotify(if (!isAlwaysOnTop) "Window pinned on top" else "Window unpinned")
                    },
                    onLock = { controlsLocked = true },
                    onOpenExternal = ::launchExternalFallback,
                    onToggleShortcuts = {
                        activePanel = if (activePanel == PlayerSidePanel.Shortcuts) PlayerSidePanel.None else PlayerSidePanel.Shortcuts
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                PlayerBottomControls(
                    state = state,
                    hasPrevEpisode = session.isSeries && session.currentEpisodeIndex > 0,
                    hasNextEpisode = session.isSeries && session.currentEpisodeIndex in 0 until (session.episodes.size - 1),
                    activeSubtitleLabel = activeSubtitleLabel,
                    sourceCount = session.links.size,
                    activePanel = activePanel,
                    isFullscreen = isFullscreen,
                    onPlayPause = { backend.playPause(); bumpInteraction() },
                    onSeekTo = { sec -> backend.seekTo(sec); bumpInteraction() },
                    onSeekBy = { delta ->
                        backend.seekBy(delta)
                        quickSeekFeedback = if (delta >= 0) "+${delta}s" else "−${abs(delta)}s"
                        bumpInteraction()
                    },
                    onPrevEpisode = { switchToEpisode(session.currentEpisodeIndex - 1) },
                    onNextEpisode = { switchToEpisode(session.currentEpisodeIndex + 1) },
                    onVolumeChange = { v -> backend.setVolume(v); bumpInteraction() },
                    onToggleMute = { backend.toggleMute(); bumpInteraction() },
                    onToggleFullscreen = { windowController.toggleFullscreen() },
                    onOpenPanel = { panel ->
                        activePanel = if (activePanel == panel) PlayerSidePanel.None else panel
                        bumpInteraction()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        // Dark Frosted Side / Overlay Panels (Sources, Subtitles, Audio, Speed, Shortcuts)
        AnimatedVisibility(
            visible = !isMiniMode && activePanel != PlayerSidePanel.None,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 20.dp, top = 74.dp, bottom = 114.dp),
        ) {
            PlayerOverlayPanel(
                panel = activePanel,
                session = session,
                state = state,
                activeLinkIndex = activeLinkIndex,
                activeSubtitlePath = activeSubtitlePath,
                onDismiss = { activePanel = PlayerSidePanel.None },
                onSelectSource = { idx ->
                    activeLinkIndex = idx
                    activePanel = PlayerSidePanel.None
                },
                onSelectAudio = { id -> backend.selectAudioTrack(id) },
                onSelectEmbeddedSub = { id ->
                    activeSubtitlePath = null
                    activeSubtitleLabel = null
                    backend.selectSubtitleTrack(id)
                },
                onSelectProviderSub = { sub ->
                    scope.launch {
                        activeSubtitleLabel = sub.lang
                        backend.addExternalSubtitle(sub.url)
                        onNotify("Loaded subtitle: ${sub.lang}")
                    }
                },
                onLoadOnlineSub = { path, label ->
                    activeSubtitlePath = path
                    activeSubtitleLabel = label
                    backend.addExternalSubtitle(path)
                    onNotify("Loaded subtitle: $label")
                },
                onSelectSpeed = { rate ->
                    backend.setSpeed(rate)
                    activePanel = PlayerSidePanel.None
                },
            )
        }
        }
        }
    }
}

@Composable
private fun MiniPipOverlay(
    title: String,
    state: InbuiltPlayerState,
    showControls: Boolean,
    isAlwaysOnTop: Boolean,
    onDragWindow: (dxPx: Int, dyPx: Int) -> Unit,
    onPlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onTogglePin: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragWindow(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onExpand() },
                )
            },
    ) {
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f)),
            ) {
                // Mini top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        color = PlayerHudPalette.TextPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_aspect_ratio,
                        contentDescription = "Resize mini player",
                        onClick = onTogglePin,
                        active = false,
                        size = 28.dp,
                        iconSize = 15.dp,
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_fullscreen_exit,
                        contentDescription = "Expand player",
                        onClick = onExpand,
                        size = 28.dp,
                        iconSize = 15.dp,
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_close,
                        contentDescription = "Close mini player",
                        onClick = onClose,
                        size = 28.dp,
                        iconSize = 15.dp,
                    )
                }

                // Mini center transport controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlayerIconButton(
                        icon = Res.drawable.ic_replay_10,
                        contentDescription = "Rewind 10 seconds",
                        onClick = { onSeekBy(-10L) },
                        size = 34.dp,
                        iconSize = 18.dp,
                        backgroundColor = PlayerHudPalette.GlassSurface,
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onPlayPause)
                            .semantics { contentDescription = if (state.isPlaying) "Pause" else "Play" },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(if (state.isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    PlayerIconButton(
                        icon = Res.drawable.ic_forward_10,
                        contentDescription = "Forward 10 seconds",
                        onClick = { onSeekBy(10L) },
                        size = 34.dp,
                        iconSize = 18.dp,
                        backgroundColor = PlayerHudPalette.GlassSurface,
                    )
                }
            }
        }

        // Always-visible razor-thin progress line along the bottom edge
        val progress = if (state.durationSeconds > 0L) {
            (state.positionSeconds.toFloat() / state.durationSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .align(Alignment.BottomCenter)
                .background(Color.White.copy(alpha = 0.22f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    subtitle: String?,
    currentMeta: StreamMetadata?,
    aspectMode: PlayerAspectMode,
    isAlwaysOnTop: Boolean,
    nextEpisodeReady: Boolean,
    onBack: () -> Unit,
    onToggleAspect: () -> Unit,
    onToggleMiniMode: () -> Unit,
    onTogglePin: () -> Unit,
    onLock: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleShortcuts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xE606080C), Color(0x8806080C), Color.Transparent),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlayerIconButton(
                icon = Res.drawable.ic_chevron_left,
                contentDescription = "Back",
                onClick = onBack,
                size = 38.dp,
                iconSize = 22.dp,
                backgroundColor = PlayerHudPalette.GlassSurface,
                border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = PlayerHudPalette.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = PlayerHudPalette.TextSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (currentMeta != null) {
                        PlayerMetaBadge(
                            text = buildString {
                                append(currentMeta.qualityLabel)
                                if (currentMeta.languages.isNotEmpty()) append(" · ${currentMeta.languages.joinToString("/")}")
                            },
                            accentColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (nextEpisodeReady) {
                        PlayerMetaBadge(
                            text = "Next Ep Ready",
                            accentColor = PlayerHudPalette.ReadyGreen,
                        )
                    }
                }
            }

            // Right window & utility icon group
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PlayerHudPalette.GlassSurface,
                border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PlayerIconTextButton(
                        icon = Res.drawable.ic_aspect_ratio,
                        label = aspectMode.label,
                        onClick = onToggleAspect,
                        contentDescription = "Aspect ratio: ${aspectMode.label}",
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_pip,
                        contentDescription = "On-Screen Mini Player (P)",
                        onClick = onToggleMiniMode,
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_pin,
                        contentDescription = if (isAlwaysOnTop) "Unpin window" else "Keep window on top",
                        onClick = onTogglePin,
                        active = isAlwaysOnTop,
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_lock,
                        contentDescription = "Lock controls",
                        onClick = onLock,
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_open_in_new,
                        contentDescription = "Open in external player",
                        onClick = onOpenExternal,
                    )
                    PlayerIconButton(
                        icon = Res.drawable.ic_help,
                        contentDescription = "Keyboard shortcuts",
                        onClick = onToggleShortcuts,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerBottomControls(
    state: InbuiltPlayerState,
    hasPrevEpisode: Boolean,
    hasNextEpisode: Boolean,
    activeSubtitleLabel: String?,
    sourceCount: Int,
    activePanel: PlayerSidePanel,
    isFullscreen: Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenPanel: (PlayerSidePanel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val speedLabel = remember(state.speed) {
        if (abs(state.speed - 1.0f) < 0.01f) "1x" else "${"%.2f".format(state.speed).trimEnd('0').trimEnd('.')}x"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xAA06080C), Color(0xF206080C)),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        val showLabels = maxWidth >= 880.dp
        val showVolumeSlider = maxWidth >= 700.dp

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Slim scrubbable timeline with hover preview tooltip
            PlayerTimelineBar(
                positionSeconds = state.positionSeconds,
                durationSeconds = state.durationSeconds,
                bufferPercent = state.bufferPercent,
                onSeekTo = onSeekTo,
            )

            // Main control deck
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left: Playback transport + Volume
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hasPrevEpisode) {
                        PlayerIconButton(
                            icon = Res.drawable.ic_skip_previous,
                            contentDescription = "Previous episode",
                            onClick = onPrevEpisode,
                        )
                    }
                    PlayerIconButton(
                        icon = Res.drawable.ic_replay_10,
                        contentDescription = "Rewind 10 seconds",
                        onClick = { onSeekBy(-10L) },
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onPlayPause)
                            .semantics { contentDescription = if (state.isPlaying) "Pause" else "Play" },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(if (state.isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    PlayerIconButton(
                        icon = Res.drawable.ic_forward_10,
                        contentDescription = "Forward 10 seconds",
                        onClick = { onSeekBy(10L) },
                    )
                    if (hasNextEpisode) {
                        PlayerIconButton(
                            icon = Res.drawable.ic_skip_next,
                            contentDescription = "Next episode",
                            onClick = onNextEpisode,
                        )
                    }
                    PlayerTextPill(
                        label = "+85s",
                        onClick = { onSeekBy(85L) },
                        active = false,
                        contentDescription = "Skip intro (+85 seconds)",
                    )

                    Spacer(Modifier.width(6.dp))

                    PlayerIconButton(
                        icon = if (state.isMuted || state.volume == 0) Res.drawable.ic_volume_off else Res.drawable.ic_volume_up,
                        contentDescription = if (state.isMuted || state.volume == 0) "Unmute" else "Mute",
                        onClick = onToggleMute,
                    )
                    if (showVolumeSlider) {
                        Slider(
                            value = if (state.isMuted) 0f else state.volume.toFloat(),
                            onValueChange = { onVolumeChange(it.toInt()) },
                            valueRange = 0f..150f,
                            modifier = Modifier.width(88.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = PlayerHudPalette.TrackInactive,
                            ),
                        )
                        Text(
                            text = if (state.isMuted || state.volume == 0) "0%" else "${state.volume}%",
                            color = PlayerHudPalette.TextSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                            modifier = Modifier.width(34.dp),
                        )
                    }
                }

                // Right: Speed, Sources, Audio, Subtitles, Fullscreen
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerIconTextButton(
                        icon = Res.drawable.ic_speed,
                        label = speedLabel,
                        active = activePanel == PlayerSidePanel.Speed || abs(state.speed - 1.0f) >= 0.01f,
                        onClick = { onOpenPanel(PlayerSidePanel.Speed) },
                        contentDescription = "Playback speed: $speedLabel",
                    )
                    PlayerIconTextButton(
                        icon = Res.drawable.ic_sources,
                        label = if (showLabels) "Sources ($sourceCount)" else "$sourceCount",
                        active = activePanel == PlayerSidePanel.Sources,
                        onClick = { onOpenPanel(PlayerSidePanel.Sources) },
                        contentDescription = "Sources ($sourceCount)",
                    )
                    PlayerIconTextButton(
                        icon = Res.drawable.ic_language,
                        label = if (showLabels) "Audio" else null,
                        active = activePanel == PlayerSidePanel.Audio,
                        onClick = { onOpenPanel(PlayerSidePanel.Audio) },
                        contentDescription = "Audio tracks (${state.audioTracks.size})",
                    )
                    PlayerIconTextButton(
                        icon = Res.drawable.ic_subtitles,
                        label = if (showLabels) (activeSubtitleLabel?.take(12) ?: "Subs") else null,
                        active = activePanel == PlayerSidePanel.Subtitles || !activeSubtitleLabel.isNullOrBlank(),
                        onClick = { onOpenPanel(PlayerSidePanel.Subtitles) },
                        contentDescription = "Subtitles",
                    )
                    Spacer(Modifier.width(2.dp))
                    PlayerIconButton(
                        icon = if (isFullscreen) Res.drawable.ic_fullscreen_exit else Res.drawable.ic_fullscreen,
                        contentDescription = if (isFullscreen) "Exit fullscreen (F)" else "Fullscreen (F)",
                        onClick = onToggleFullscreen,
                        active = isFullscreen,
                        backgroundColor = PlayerHudPalette.ControlFill,
                        border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerTimelineBar(
    positionSeconds: Long,
    durationSeconds: Long,
    bufferPercent: Float,
    onSeekTo: (Long) -> Unit,
) {
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableStateOf(1) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    val safeDuration = durationSeconds.coerceAtLeast(0L)
    val playedFraction = dragFraction ?: if (safeDuration > 0L) {
        (positionSeconds.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displaySec = if (dragFraction != null && safeDuration > 0L) {
        (dragFraction!! * safeDuration).toLong()
    } else {
        positionSeconds
    }
    val bufferedFraction = (bufferPercent / 100f).coerceIn(0f, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = DetailPlaybackUtils.formatDurationHms(displaySec),
            color = PlayerHudPalette.TextPrimary,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
            modifier = Modifier.widthIn(min = 52.dp),
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerHoverIcon(PointerIcon.Hand)
                .onPointerEvent(PointerEventType.Move) { ev ->
                    val x = ev.changes.firstOrNull()?.position?.x ?: return@onPointerEvent
                    hoverFraction = (x / trackWidthPx).coerceIn(0f, 1f)
                }
                .onPointerEvent(PointerEventType.Exit) {
                    hoverFraction = null
                }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        if (safeDuration > 0L) {
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSeekTo((frac * safeDuration).toLong())
                        }
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (safeDuration > 0L) {
                                dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            if (safeDuration > 0L) {
                                change.consume()
                                dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = {
                            dragFraction?.let { frac ->
                                if (safeDuration > 0L) onSeekTo((frac * safeDuration).toLong())
                            }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val isInteracting = hoverFraction != null || dragFraction != null
            val barHeight = if (isInteracting) 6.dp else 4.dp
            val thumbSize = if (isInteracting) 14.dp else 10.dp

            // Hover time preview tooltip
            val tooltipFrac = dragFraction ?: hoverFraction
            if (tooltipFrac != null && safeDuration > 0L) {
                val previewText = DetailPlaybackUtils.formatDurationHms((tooltipFrac * safeDuration).toLong())
                val offsetX = (tooltipFrac * trackWidthPx).roundToInt()
                val halfTooltipPx = with(density) { 28.dp.roundToPx() }
                val clampedX = (offsetX - halfTooltipPx).coerceIn(0, (trackWidthPx - halfTooltipPx * 2).coerceAtLeast(0))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = PlayerHudPalette.GlassSurfaceStrong,
                    border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(clampedX, with(density) { (-26).dp.roundToPx() }) },
                ) {
                    Text(
                        text = previewText,
                        color = PlayerHudPalette.TextPrimary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            // Track background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PlayerHudPalette.TrackInactive),
            )
            // Buffered segment
            if (bufferedFraction > playedFraction) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferedFraction)
                        .height(barHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(PlayerHudPalette.TrackBuffered),
                )
            }
            // Played segment
            Box(
                modifier = Modifier
                    .fillMaxWidth(playedFraction)
                    .height(barHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
            // Thumb
            val thumbOffsetX = ((playedFraction * trackWidthPx).roundToInt() - with(density) { (thumbSize / 2).roundToPx() })
                .coerceIn(0, (trackWidthPx - with(density) { thumbSize.roundToPx() }).coerceAtLeast(0))
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffsetX, 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }

        Text(
            text = if (safeDuration > 0L) DetailPlaybackUtils.formatDurationHms(safeDuration) else "--:--",
            color = PlayerHudPalette.TextSecondary,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
            modifier = Modifier.widthIn(min = 52.dp),
        )
    }
}

@Composable
private fun PlayerOverlayPanel(
    panel: PlayerSidePanel,
    session: InbuiltPlaybackSession,
    state: InbuiltPlayerState,
    activeLinkIndex: Int,
    activeSubtitlePath: String?,
    onDismiss: () -> Unit,
    onSelectSource: (Int) -> Unit,
    onSelectAudio: (Int) -> Unit,
    onSelectEmbeddedSub: (Int) -> Unit,
    onSelectProviderSub: (SubtitleFile) -> Unit,
    onLoadOnlineSub: (path: String, label: String) -> Unit,
    onSelectSpeed: (Float) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PlayerHudPalette.GlassSurfaceStrong,
        border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
        modifier = Modifier.widthIn(min = 340.dp, max = 460.dp).heightIn(max = 520.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (panel) {
                        PlayerSidePanel.Sources -> "Sources & Quality"
                        PlayerSidePanel.Subtitles -> "Subtitles"
                        PlayerSidePanel.Audio -> "Audio Tracks"
                        PlayerSidePanel.Speed -> "Playback Speed"
                        PlayerSidePanel.Shortcuts -> "Keyboard Shortcuts"
                        PlayerSidePanel.None -> ""
                    },
                    color = PlayerHudPalette.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                PlayerIconButton(
                    icon = Res.drawable.ic_close,
                    contentDescription = "Close panel",
                    onClick = onDismiss,
                    size = 30.dp,
                    iconSize = 16.dp,
                )
            }
            HorizontalDivider(color = PlayerHudPalette.GlassBorder)

            when (panel) {
                PlayerSidePanel.Sources -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(session.links, key = { idx, l -> "${idx}_${l.url}" }) { idx, link ->
                            val meta = StreamMetadataParser.parse(link)
                            val selected = idx == activeLinkIndex
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else PlayerHudPalette.GlassItem,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else PlayerHudPalette.GlassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onSelectSource(idx) },
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = link.name.ifBlank { link.source },
                                        color = PlayerHudPalette.TextPrimary,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 3,
                                    )
                                    Text(
                                        text = buildString {
                                            append(meta.qualityLabel)
                                            if (link.source.isNotBlank()) append(" · ${link.source}")
                                            if (meta.languages.isNotEmpty()) append(" · ${meta.languages.joinToString(", ")}")
                                            if (meta.codecs.isNotEmpty()) append(" · ${meta.codecs.joinToString(" ")}")
                                            append(" · ${meta.container}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PlayerHudPalette.TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
                PlayerSidePanel.Audio -> {
                    TrackSearchList(
                        tracks = state.audioTracks,
                        emptyMessage = "No selectable audio tracks exposed for this stream yet.",
                        onSelect = onSelectAudio,
                    )
                }
                PlayerSidePanel.Subtitles -> {
                    SubtitleSearchPanel(
                        session = session,
                        embeddedTracks = state.subtitleTracks,
                        activeSubtitlePath = activeSubtitlePath,
                        onSelectEmbedded = onSelectEmbeddedSub,
                        onSelectProviderSub = onSelectProviderSub,
                        onLoadOnlineSub = onLoadOnlineSub,
                    )
                }
                PlayerSidePanel.Speed -> {
                    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        speeds.forEach { rate ->
                            val selected = abs(state.speed - rate) < 0.02f
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f) else PlayerHudPalette.GlassItem,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onSelectSpeed(rate) },
                            ) {
                                Text(
                                    text = if (rate == 1.0f) "1.0× (Normal)" else "${rate}×",
                                    color = PlayerHudPalette.TextPrimary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
                PlayerSidePanel.Shortcuts -> {
                    val shortcuts = listOf(
                        "Space / K" to "Play / Pause",
                        "← / → (or J / L)" to "Seek −10s / +10s",
                        "Double-Click Side" to "Quick Seek −10s / +10s",
                        "↑ / ↓ or Scroll" to "Volume +5% / −5%",
                        "M" to "Mute / Unmute",
                        "P" to "On-Screen Mini Player (PiP)",
                        "F / F11" to "Toggle Fullscreen",
                        "Esc" to "Exit panel / PiP / fullscreen",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shortcuts.forEach { (k, desc) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = PlayerHudPalette.GlassItem,
                                    border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
                                ) {
                                    Text(
                                        text = k,
                                        color = PlayerHudPalette.TextPrimary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = PlayerHudPalette.TextSecondary)
                            }
                        }
                    }
                }
                PlayerSidePanel.None -> Unit
            }
        }
    }
}

@Composable
private fun TrackSearchList(
    tracks: List<PlayerTrack>,
    emptyMessage: String,
    onSelect: (Int) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(tracks, query) { InbuiltPlayerHelpers.filterTracks(tracks, query) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Search tracks...", color = PlayerHudPalette.TextMuted) },
            colors = darkPlayerTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (filtered.isEmpty()) {
            Text(emptyMessage, style = MaterialTheme.typography.bodySmall, color = PlayerHudPalette.TextSecondary)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(filtered, key = { idx, track -> "${idx}_${track.id}_${track.label}" }) { _, track ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (track.isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f) else PlayerHudPalette.GlassItem,
                        border = BorderStroke(1.dp, if (track.isSelected) MaterialTheme.colorScheme.primary else PlayerHudPalette.GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelect(track.id) },
                    ) {
                        Text(
                            text = track.label,
                            color = PlayerHudPalette.TextPrimary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (track.isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleSearchPanel(
    session: InbuiltPlaybackSession,
    embeddedTracks: List<PlayerTrack>,
    activeSubtitlePath: String?,
    onSelectEmbedded: (Int) -> Unit,
    onSelectProviderSub: (SubtitleFile) -> Unit,
    onLoadOnlineSub: (path: String, label: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(session.title) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var onlineResults by remember { mutableStateOf<List<OnlineSubtitleResult>>(emptyList()) }
    var downloadingId by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (embeddedTracks.isNotEmpty()) {
            Text("Embedded Tracks", color = PlayerHudPalette.TextPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                embeddedTracks.forEach { t ->
                    PlayerTextPill(
                        label = t.label,
                        active = t.isSelected && activeSubtitlePath == null,
                        onClick = { onSelectEmbedded(t.id) },
                    )
                }
            }
        }

        if (session.providerSubtitles.isNotEmpty()) {
            Text("Provider Subtitles", color = PlayerHudPalette.TextPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                session.providerSubtitles.forEach { sub ->
                    PlayerTextPill(
                        label = sub.lang,
                        active = false,
                        onClick = { onSelectProviderSub(sub) },
                    )
                }
            }
        }

        Text("Search Online Subtitles", color = PlayerHudPalette.TextPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Movie / Show title...", color = PlayerHudPalette.TextMuted) },
                colors = darkPlayerTextFieldColors(),
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        if (searching || query.isBlank()) return@clickable
                        searching = true
                        searchError = null
                        scope.launch {
                            val ep = session.episodes.getOrNull(session.currentEpisodeIndex)
                            val res = DesktopSubtitleSearch.searchSubtitles(
                                query = query,
                                isSeries = session.isSeries,
                                season = ep?.season,
                                episode = ep?.episode,
                                year = session.year,
                                imdbIdHint = session.detailUrl,
                            )
                            res.onSuccess { onlineResults = it }
                                .onFailure { searchError = it.message ?: "Subtitle search failed" }
                            searching = false
                        }
                    },
            ) {
                Text(
                    text = if (searching) "..." else "Search",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        if (searchError != null) {
            Text(searchError.orEmpty(), color = PlayerHudPalette.ErrorRed, style = MaterialTheme.typography.labelSmall)
        }
        if (onlineResults.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(onlineResults, key = { idx, sub -> "${idx}_${sub.source}_${sub.id}_${sub.downloadUrl}" }) { _, sub ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PlayerHudPalette.GlassItem,
                        border = BorderStroke(1.dp, PlayerHudPalette.GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                if (downloadingId != null) return@clickable
                                downloadingId = sub.id
                                scope.launch {
                                    val dl = DesktopSubtitleSearch.downloadToCache(sub)
                                    dl.onSuccess { file ->
                                        onLoadOnlineSub(file.absolutePath, "${sub.language} (${sub.source})")
                                    }
                                    downloadingId = null
                                }
                            },
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = sub.releaseName.ifBlank { sub.language },
                                color = PlayerHudPalette.TextPrimary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${sub.language} · ${sub.source}${if (downloadingId == sub.id) " (Loading...)" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PlayerHudPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerErrorCard(
    message: String,
    showDownloadEngine: Boolean,
    installingEngine: Boolean,
    installProgressPct: Int,
    installStatusText: String?,
    onDownloadEngine: () -> Unit,
    onOpenExternal: () -> Unit,
    onSwitchSource: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PlayerHudPalette.GlassSurfaceStrong,
        border = BorderStroke(1.dp, PlayerHudPalette.ErrorRed.copy(alpha = 0.55f)),
        modifier = modifier.widthIn(max = 580.dp).padding(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    painter = painterResource(Res.drawable.ic_warning),
                    contentDescription = null,
                    tint = PlayerHudPalette.ErrorRed,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Inbuilt Player Notice",
                    color = PlayerHudPalette.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(message, style = MaterialTheme.typography.bodyMedium, color = PlayerHudPalette.TextSecondary)
            if (installingEngine) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { (installProgressPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = installStatusText ?: "Downloading codec engine...",
                        style = MaterialTheme.typography.labelSmall,
                        color = PlayerHudPalette.TextSecondary,
                    )
                }
            } else if (!installStatusText.isNullOrBlank()) {
                Text(
                    text = installStatusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = PlayerHudPalette.ErrorRed,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showDownloadEngine) {
                    PlayerTextPill(
                        label = if (installingEngine) "Installing..." else "Download Built-in Codec Engine",
                        active = true,
                        onClick = onDownloadEngine,
                    )
                }
                PlayerTextPill(
                    label = "Open in External Player",
                    active = !showDownloadEngine,
                    onClick = onOpenExternal,
                )
                PlayerTextPill(label = "Switch Source", active = false, onClick = onSwitchSource)
                PlayerTextPill(label = "Back", active = false, onClick = onClose)
            }
        }
    }
}

@Composable
private fun darkPlayerTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PlayerHudPalette.TextPrimary,
    unfocusedTextColor = PlayerHudPalette.TextPrimary,
    focusedContainerColor = PlayerHudPalette.GlassItem,
    unfocusedContainerColor = PlayerHudPalette.GlassItem,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = PlayerHudPalette.GlassBorder,
    cursorColor = MaterialTheme.colorScheme.primary,
)

@Composable
private fun PlayerMetaBadge(
    text: String,
    accentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = accentColor.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
    ) {
        Text(
            text = text,
            color = PlayerHudPalette.TextPrimary,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun PlayerIconButton(
    icon: DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 34.dp,
    iconSize: androidx.compose.ui.unit.Dp = 19.dp,
    backgroundColor: Color = Color.Transparent,
    border: BorderStroke? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val bg = when {
        active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        hovered -> PlayerHudPalette.ControlHover
        else -> backgroundColor
    }
    val effectiveBorder = when {
        active -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        else -> border
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = effectiveBorder,
        modifier = Modifier
            .size(size)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = PlayerHudPalette.TextPrimary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun PlayerIconTextButton(
    icon: DrawableResource,
    label: String?,
    onClick: () -> Unit,
    active: Boolean = false,
    contentDescription: String = label.orEmpty(),
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val bg = when {
        active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        hovered -> PlayerHudPalette.ControlHover
        else -> PlayerHudPalette.ControlFill
    }
    val border = if (active) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
    } else {
        BorderStroke(1.dp, PlayerHudPalette.GlassBorder)
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = border,
        modifier = Modifier
            .height(34.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = PlayerHudPalette.TextPrimary,
                modifier = Modifier.size(16.dp),
            )
            if (label != null) {
                Text(
                    text = label,
                    color = PlayerHudPalette.TextPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayerTextPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    contentDescription: String = label,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val bg = when {
        active -> MaterialTheme.colorScheme.primary
        hovered -> PlayerHudPalette.ControlHover
        else -> PlayerHudPalette.ControlFill
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else PlayerHudPalette.GlassBorder),
        modifier = Modifier
            .height(32.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Text(
                text = label,
                color = if (active) MaterialTheme.colorScheme.onPrimary else PlayerHudPalette.TextPrimary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
