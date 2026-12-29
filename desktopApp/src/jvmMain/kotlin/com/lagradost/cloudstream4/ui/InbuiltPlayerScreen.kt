package com.lagradost.cloudstream4.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.DesktopSubtitleSearch
import com.lagradost.cloudstream4.data.DetailPlaybackUtils
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.data.OnlineSubtitleResult
import com.lagradost.cloudstream4.data.StreamMetadataParser
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_language
import com.lagradost.cloudstream4.desktop.generated.resources.ic_open_in_new
import com.lagradost.cloudstream4.desktop.generated.resources.ic_pause
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.desktop.generated.resources.ic_replay
import com.lagradost.cloudstream4.desktop.generated.resources.ic_subtitles
import com.lagradost.cloudstream4.desktop.generated.resources.ic_warning
import com.lagradost.cloudstream4.player.InbuiltPlaybackSession
import com.lagradost.cloudstream4.player.InbuiltPlayerBackend
import com.lagradost.cloudstream4.player.InbuiltPlayerFactory
import com.lagradost.cloudstream4.player.InbuiltPlayerHelpers
import com.lagradost.cloudstream4.player.InbuiltPlayerState
import com.lagradost.cloudstream4.player.PlaybackRequest
import com.lagradost.cloudstream4.player.PlayerAspectMode
import com.lagradost.cloudstream4.player.PlayerTrack
import com.lagradost.cloudstream4.player.pollUiSafeFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import java.io.File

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
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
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

    var engineReloadKey by remember { mutableStateOf(0) }
    var installingEngine by remember { mutableStateOf(false) }
    var installProgressPct by remember { mutableStateOf(0) }
    var installStatusText by remember { mutableStateOf<String?>(null) }

    val backend: InbuiltPlayerBackend = remember(engineReloadKey) {
        InbuiltPlayerFactory.create(
            initialVolume = desktopPrefs.playerVolumePercent.get(),
            initialBrightness = desktopPrefs.playerBrightnessPercent.get(),
            initialSpeed = desktopPrefs.playerDefaultSpeed.get().toFloatOrNull() ?: 1.0f,
        )
    }

    val state by backend.state.collectAsState()
    val frameTick by backend.frameTick.collectAsState()

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var activePanel by remember { mutableStateOf(PlayerSidePanel.None) }
    var quickSeekFeedback by remember { mutableStateOf<String?>(null) }
    var interactionTick by remember { mutableStateOf(0L) }
    var preloadedNextEp by remember {
        mutableStateOf<Triple<Episode, List<ExtractorLink>, List<SubtitleFile>>?>(null)
    }
    var preloadingNext by remember { mutableStateOf(false) }

    val currentLink = session.links.getOrNull(activeLinkIndex)
    val preloadSeconds = remember { desktopPrefs.playerPreloadSeconds.get().coerceIn(5, 60) }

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

    // Open initial or switched stream
    LaunchedEffect(session, activeLinkIndex, engineReloadKey) {
        val link = session.links.getOrNull(activeLinkIndex) ?: return@LaunchedEffect
        val resumePos = if (state.positionSeconds > 2L && session === initialSession) {
            state.positionSeconds
        } else {
            session.startPositionSeconds
        }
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
    LaunchedEffect(interactionTick, state.isPlaying, activePanel, controlsLocked) {
        if (controlsVisible && state.isPlaying && activePanel == PlayerSidePanel.None && !controlsLocked) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Auto-clear quick seek badge
    LaunchedEffect(quickSeekFeedback) {
        if (quickSeekFeedback != null) {
            delay(900L)
            quickSeekFeedback = null
        }
    }

    // Focus for keyboard shortcuts + cleanup on dispose
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    DisposableEffect(backend) {
        onDispose {
            val s = backend.state.value
            if (s.nativeAvailable) {
                saveProgressNow(s.positionSeconds, s.durationSeconds)
                desktopPrefs.playerVolumePercent.set(s.volume)
                desktopPrefs.playerBrightnessPercent.set(s.brightnessPercent)
                desktopPrefs.playerDefaultSpeed.set(s.speed.toString())
            }
            backend.release()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPointerEvent(PointerEventType.Move) {
                bumpInteraction()
            }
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
                            quickSeekFeedback = "<< 10s"
                        }
                        true
                    }
                    Key.DirectionRight, Key.L -> {
                        if (!controlsLocked) {
                            backend.seekBy(10L)
                            quickSeekFeedback = "10s >>"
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
                    Key.F, Key.F11 -> {
                        onToggleFullscreen()
                        true
                    }
                    Key.Escape -> {
                        if (activePanel != PlayerSidePanel.None) {
                            activePanel = PlayerSidePanel.None
                        } else if (isFullscreen) {
                            onToggleFullscreen()
                        } else {
                            onClose()
                        }
                        true
                    }
                    else -> false
                }
            },
    ) {
        // Video frame canvas (UI-thread-safe snapshot copy, zero native close race)
        val frame = remember(frameTick) { backend.pollUiSafeFrame() }
        if (frame != null) {
            Image(
                bitmap = frame,
                contentDescription = session.title,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Software brightness overlay
        val b = state.brightnessPercent
        if (b < 100) {
            val darkAlpha = ((100 - b) / 80f * 0.72f).coerceIn(0f, 0.75f)
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = darkAlpha)))
        } else if (b > 100) {
            val liftAlpha = ((b - 100) / 50f * 0.22f).coerceIn(0f, 0.25f)
            Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = liftAlpha)))
        }

        // Double-tap / click gesture layer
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
                                    quickSeekFeedback = "<< 10s"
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
                                    quickSeekFeedback = "10s >>"
                                    bumpInteraction()
                                }
                            },
                        )
                    },
            )
        }

        // Buffering or Engine Missing / Error state
        if (!state.nativeAvailable || state.errorMessage != null) {
            PlayerErrorCard(
                message = state.errorMessage ?: "Inbuilt media engine unavailable.",
                showDownloadEngine = !state.nativeAvailable && com.lagradost.cloudstream4.DesktopPaths.isWindows,
                installingEngine = installingEngine,
                installProgressPct = installProgressPct,
                installStatusText = installStatusText,
                onDownloadEngine = {
                    if (!installingEngine) {
                        installingEngine = true
                        installProgressPct = 0
                        installStatusText = "Preparing download..."
                        scope.launch {
                            val res = com.lagradost.cloudstream4.player.VlcEngineDownloader.downloadAndInstallWindows { pct, status ->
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
                onClose = onClose,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (state.isBuffering && !state.isPlaying) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color.White)
                    Text(
                        text = if (state.bufferPercent > 0f) "Preloading ${state.bufferPercent.toInt()}%..." else "Buffering stream...",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        // Quick-seek toast badge
        quickSeekFeedback?.let { label ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = label,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }

        // Locked Controls pill
        if (controlsLocked && controlsVisible) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp)
                    .clickable(role = Role.Button) {
                        controlsLocked = false
                        bumpInteraction()
                    },
            ) {
                Text(
                    text = "Controls Locked — Click to Unlock",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // Main HUD Controls
        AnimatedVisibility(
            visible = controlsVisible && !controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                PlayerTopBar(
                    title = session.title,
                    subtitle = session.subtitle,
                    currentMeta = currentLink?.let(StreamMetadataParser::parse),
                    aspectMode = state.aspectMode,
                    isFullscreen = isFullscreen,
                    nextEpisodeReady = preloadedNextEp != null,
                    onBack = onClose,
                    onToggleAspect = {
                        val next = InbuiltPlayerHelpers.nextAspectMode(state.aspectMode)
                        backend.setAspectMode(next)
                        onNotify("Aspect: ${next.label}")
                    },
                    onLock = { controlsLocked = true },
                    onToggleFullscreen = onToggleFullscreen,
                    onOpenExternal = ::launchExternalFallback,
                    onToggleShortcuts = {
                        activePanel = if (activePanel == PlayerSidePanel.Shortcuts) PlayerSidePanel.None else PlayerSidePanel.Shortcuts
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                // Bottom Control Deck
                PlayerBottomControls(
                    state = state,
                    hasPrevEpisode = session.isSeries && session.currentEpisodeIndex > 0,
                    hasNextEpisode = session.isSeries && session.currentEpisodeIndex in 0 until (session.episodes.size - 1),
                    activeSubtitleLabel = activeSubtitleLabel,
                    sourceCount = session.links.size,
                    onPlayPause = { backend.playPause(); bumpInteraction() },
                    onSeekTo = { sec -> backend.seekTo(sec); bumpInteraction() },
                    onSeekBy = { delta ->
                        backend.seekBy(delta)
                        quickSeekFeedback = if (delta >= 0) "+${delta}s" else "${delta}s"
                        bumpInteraction()
                    },
                    onPrevEpisode = { switchToEpisode(session.currentEpisodeIndex - 1) },
                    onNextEpisode = { switchToEpisode(session.currentEpisodeIndex + 1) },
                    onVolumeChange = { v -> backend.setVolume(v); bumpInteraction() },
                    onToggleMute = { backend.toggleMute(); bumpInteraction() },
                    onBrightnessChange = { br -> backend.setBrightness(br); bumpInteraction() },
                    onOpenPanel = { panel ->
                        activePanel = if (activePanel == panel) PlayerSidePanel.None else panel
                        bumpInteraction()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        // Side / Overlay Panels (Sources, Subtitles, Audio, Speed, Shortcuts)
        if (activePanel != PlayerSidePanel.None) {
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
                onSelectAudio = { id ->
                    backend.selectAudioTrack(id)
                },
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
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 20.dp, top = 72.dp, bottom = 110.dp),
            )
        }
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    subtitle: String?,
    currentMeta: com.lagradost.cloudstream4.data.StreamMetadata?,
    aspectMode: PlayerAspectMode,
    isFullscreen: Boolean,
    nextEpisodeReady: Boolean,
    onBack: () -> Unit,
    onToggleAspect: () -> Unit,
    onLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleShortcuts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlayerHudButton(
                label = "Back",
                onClick = onBack,
                leadingIcon = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_chevron_left),
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (currentMeta != null) {
                        Text(
                            text = "${currentMeta.qualityLabel}${if (currentMeta.languages.isNotEmpty()) " · ${currentMeta.languages.joinToString(", ")}" else ""}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (nextEpisodeReady) {
                        Text(
                            text = "Next Ep Preloaded",
                            color = Color(0xFF4ADE80),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            PlayerHudButton(label = "Aspect: ${aspectMode.label}", onClick = onToggleAspect)
            PlayerHudButton(label = "Lock", onClick = onLock)
            PlayerHudButton(label = if (isFullscreen) "Exit Full" else "Fullscreen", onClick = onToggleFullscreen)
            PlayerHudButton(
                label = "External",
                onClick = onOpenExternal,
                leadingIcon = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_open_in_new),
                        contentDescription = "External Player",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                },
            )
            PlayerHudButton(label = "?", onClick = onToggleShortcuts)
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
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onOpenPanel: (PlayerSidePanel) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draggingValue by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationSeconds.coerceAtLeast(1L)
    val sliderPos = draggingValue ?: state.positionSeconds.coerceIn(0L, duration).toFloat()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Timeline Slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = DetailPlaybackUtils.formatDurationHms(sliderPos.toLong()),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
            )
            Slider(
                value = sliderPos,
                onValueChange = { draggingValue = it },
                onValueChangeFinished = {
                    draggingValue?.let { onSeekTo(it.toLong()) }
                    draggingValue = null
                },
                valueRange = 0f..duration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = DetailPlaybackUtils.formatDurationHms(state.durationSeconds),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
            )
        }

        // Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Play/Pause, Seek, Episode nav
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasPrevEpisode) {
                    PlayerHudButton(label = "Prev Ep", onClick = onPrevEpisode)
                }
                PlayerHudButton(label = "-10s", onClick = { onSeekBy(-10L) })
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .size(42.dp)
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
                PlayerHudButton(label = "+10s", onClick = { onSeekBy(10L) })
                PlayerHudButton(label = "+85s Skip", onClick = { onSeekBy(85L) })
                if (hasNextEpisode) {
                    PlayerHudButton(label = "Next Ep", onClick = onNextEpisode)
                }
            }

            // Center: Volume & Brightness
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlayerHudButton(
                        label = if (state.isMuted || state.volume == 0) "Muted" else "Vol ${state.volume}%",
                        onClick = onToggleMute,
                    )
                    Slider(
                        value = if (state.isMuted) 0f else state.volume.toFloat(),
                        onValueChange = { onVolumeChange(it.toInt()) },
                        valueRange = 0f..150f,
                        modifier = Modifier.width(96.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Bright ${state.brightnessPercent}%",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Slider(
                        value = state.brightnessPercent.toFloat(),
                        onValueChange = { onBrightnessChange(it.toInt()) },
                        valueRange = 20f..150f,
                        modifier = Modifier.width(88.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFFFACC15),
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                }
            }

            // Right: Speed, Quality/Source, Audio, Subtitles
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerHudButton(label = "${state.speed}x", onClick = { onOpenPanel(PlayerSidePanel.Speed) })
                PlayerHudButton(
                    label = "Sources ($sourceCount)",
                    onClick = { onOpenPanel(PlayerSidePanel.Sources) },
                )
                PlayerHudButton(
                    label = "Audio (${state.audioTracks.size})",
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_language),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = { onOpenPanel(PlayerSidePanel.Audio) },
                )
                PlayerHudButton(
                    label = activeSubtitleLabel?.let { "Sub: $it" } ?: "Subtitles",
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_subtitles),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = { onOpenPanel(PlayerSidePanel.Subtitles) },
                )
            }
        }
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
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.widthIn(min = 340.dp, max = 460.dp).heightIn(max = 520.dp),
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
                        PlayerSidePanel.Sources -> "Switch Stream Quality / Language"
                        PlayerSidePanel.Subtitles -> "Subtitles & Online Search"
                        PlayerSidePanel.Audio -> "Audio Tracks"
                        PlayerSidePanel.Speed -> "Playback Speed"
                        PlayerSidePanel.Shortcuts -> "Keyboard Shortcuts"
                        PlayerSidePanel.None -> ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                BlackButton(text = "Close", onClick = onDismiss)
            }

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
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth().clickable { onSelectSource(idx) },
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = link.name.ifBlank { link.source },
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            val selected = kotlin.math.abs(state.speed - rate) < 0.02f
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth().clickable { onSelectSpeed(rate) },
                            ) {
                                Text(
                                    text = if (rate == 1.0f) "1.0x (Normal)" else "${rate}x",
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
                        "Left / Right (or J / L)" to "Seek -10s / +10s",
                        "Double-Click Left / Right" to "Quick Seek -10s / +10s",
                        "Up / Down or Scroll" to "Volume +5% / -5%",
                        "M" to "Mute / Unmute",
                        "F / F11" to "Toggle Fullscreen",
                        "Esc" to "Close panel / Exit fullscreen / Back",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        shortcuts.forEach { (k, desc) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(k, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            placeholder = { Text("Search tracks by language or name...") },
            modifier = Modifier.fillMaxWidth(),
        )
        if (filtered.isEmpty()) {
            Text(emptyMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(filtered, key = { idx, track -> "${idx}_${track.id}_${track.label}" }) { _, track ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (track.isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (track.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(track.id) },
                    ) {
                        Text(
                            text = track.label,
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
        // Embedded + Provider subtitles
        if (embeddedTracks.isNotEmpty()) {
            Text("Embedded Tracks", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                embeddedTracks.forEach { t ->
                    WhiteFilterChip(
                        selected = t.isSelected && activeSubtitlePath == null,
                        label = t.label,
                        onClick = { onSelectEmbedded(t.id) },
                    )
                }
            }
        }

        if (session.providerSubtitles.isNotEmpty()) {
            Text("Provider Subtitles", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                session.providerSubtitles.forEach { sub ->
                    WhiteFilterChip(
                        selected = false,
                        label = sub.lang,
                        onClick = { onSelectProviderSub(sub) },
                    )
                }
            }
        }

        // Online Subtitles Search
        Text("Search Online Subtitles", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Movie / Show title...") },
                modifier = Modifier.weight(1f),
            )
            WhiteButton(
                text = if (searching) "..." else "Search",
                onClick = {
                    if (searching || query.isBlank()) return@WhiteButton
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
            )
        }
        if (searchError != null) {
            Text(searchError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        if (onlineResults.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(onlineResults, key = { idx, sub -> "${idx}_${sub.source}_${sub.id}_${sub.downloadUrl}" }) { _, sub ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().clickable {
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
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${sub.language} · ${sub.source}${if (downloadingId == sub.id) " (Loading...)" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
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
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp),
                )
                Text("Inbuilt Player Notice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (installingEngine) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { (installProgressPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = installStatusText ?: "Downloading codec engine...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (!installStatusText.isNullOrBlank()) {
                Text(
                    text = installStatusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showDownloadEngine) {
                    WhiteButton(
                        text = if (installingEngine) "Installing..." else "Download Built-in Codec Engine",
                        onClick = onDownloadEngine,
                    )
                }
                if (showDownloadEngine) {
                    BlackButton(text = "Open in External Player", onClick = onOpenExternal)
                } else {
                    WhiteButton(text = "Open in External Player", onClick = onOpenExternal)
                }
                BlackButton(text = "Switch Source", onClick = onSwitchSource)
                BlackButton(text = "Back", onClick = onClose)
            }
        }
    }
}

@Composable
private fun PlayerHudButton(
    label: String,
    onClick: () -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            leadingIcon?.invoke()
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}
