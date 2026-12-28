package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.DesktopPlayerKind
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.DesktopDownloadManager
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.StreamMetadataParser
import com.lagradost.cloudstream4.data.WatchHistoryEntry
import com.lagradost.cloudstream4.data.WatchStatus
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_bookmark
import com.lagradost.cloudstream4.desktop.generated.resources.ic_bookmark_border
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_down
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_copy
import com.lagradost.cloudstream4.desktop.generated.resources.ic_movie
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_downloads
import com.lagradost.cloudstream4.desktop.generated.resources.ic_open_in_new
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.generated.resources.Res as SharedRes
import com.lagradost.cloudstream4.generated.resources.arrow_back
import com.lagradost.cloudstream4.player.ExternalPlayerLauncher
import com.lagradost.cloudstream4.player.InbuiltPlaybackSession
import com.lagradost.cloudstream4.player.PlaybackRequest
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.setPlainText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    apiName: String,
    url: String,
    initialTitle: String,
    initialPosterUrl: String?,
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    downloadManager: DesktopDownloadManager,
    desktopPrefs: DesktopPreferences,
    tasteStore: com.lagradost.cloudstream4.data.LocalTasteStore? = null,
    onBack: () -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    onLaunchInbuiltPlayer: (InbuiltPlaybackSession) -> Unit = {},
    onNotify: (String) -> Unit,
) {
    val provider = remember(apiName) { registry.findByName(apiName) ?: registry.builtInTmdb }
    val librarySnapshot by libraryStore.snapshot.collectAsState()
    val itemId = remember(apiName, url) { libraryStore.itemId(apiName, url) }
    val savedItem = remember(librarySnapshot, itemId) { librarySnapshot.items.firstOrNull { it.id == itemId } }

    var isLoading by remember(url) { mutableStateOf(true) }
    var errorMessage by remember(url) { mutableStateOf<String?>(null) }
    var loadResponse by remember(url) { mutableStateOf<LoadResponse?>(null) }
    var selectedSeason by remember(url) { mutableStateOf<Int?>(null) }
    var statusMenuOpen by remember { mutableStateOf(false) }

    var activeExtractData by remember { mutableStateOf<Pair<String, String?>?>(null) } // (label, data)
    var showDirectPlayDialog by remember { mutableStateOf(false) }
    var episodeQuery by remember(url) { mutableStateOf("") }
    var selectedDub by remember(url) { mutableStateOf<com.lagradost.cloudstream3.DubStatus?>(null) }
    var showOnlineSubDialog by remember { mutableStateOf(false) }
    var showBatchDownloadDialog by remember { mutableStateOf(false) }
    var showTrailerDialog by remember { mutableStateOf(false) }
    var selectedOnlineSubtitle by remember(url) { mutableStateOf<Pair<String, String>?>(null) }
    var playingEpisodeContext by remember { mutableStateOf<Pair<Episode?, Long>?>(null) }
    var directPlayTitle by remember { mutableStateOf(initialTitle) }

    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(apiName, url) {
        isLoading = true
        errorMessage = null
        val result = withContext(Dispatchers.IO) {
            runCatching { provider.load(url) }
        }
        isLoading = false
        result.onSuccess { res ->
            if (res == null) {
                errorMessage = "No details returned by ${provider.name}."
            } else {
                loadResponse = res
                tasteStore?.recordLoadMetadata(
                    itemId = itemId,
                    apiName = apiName,
                    url = url,
                    language = provider.lang,
                    response = res,
                    paused = desktopPrefs.pauseTasteLearning.get() || desktopPrefs.privateMode.get(),
                )
                val firstSeason = when (res) {
                    is TvSeriesLoadResponse -> res.episodes.mapNotNull { it.season }.distinct().sorted().firstOrNull()
                    else -> null
                }
                selectedSeason = firstSeason
            }
        }.onFailure { t ->
            errorMessage = t.message ?: "Failed to load details"
        }
    }

    val episodes: List<Episode> = remember(loadResponse) { extractEpisodes(loadResponse) }
    val seasons = remember(episodes) {
        episodes.mapNotNull { it.season }.distinct().sorted()
    }
    val visibleEpisodes = remember(episodes, selectedSeason) {
        if (selectedSeason == null || seasons.isEmpty()) episodes
        else episodes.filter { it.season == selectedSeason }
    }

    fun episodeKey(ep: Episode): String = "S${ep.season ?: 0}E${ep.episode ?: 0}"

    fun recordPlayHistory(ep: Episode?, streamUrl: String?, positionSec: Long = 0L, durationSec: Long = 0L) {
        if (desktopPrefs.privateMode.get()) return
        val res = loadResponse
        val title = res?.name ?: initialTitle
        val typeName = res?.type?.name ?: "Movie"
        val poster = res?.posterUrl ?: initialPosterUrl
        libraryStore.recordHistory(
            WatchHistoryEntry(
                itemId = itemId,
                title = title,
                url = url,
                apiName = apiName,
                type = typeName,
                posterUrl = poster,
                episodeKey = ep?.let(::episodeKey),
                episodeLabel = ep?.let { "S${it.season ?: 1}E${it.episode ?: 1} ${it.name.orEmpty()}".trim() },
                streamUrl = streamUrl,
                positionSeconds = positionSec,
                durationSeconds = durationSec,
            )
        )
        tasteStore?.recordPlaybackEngagement(
            itemId = itemId,
            title = title,
            url = url,
            apiName = apiName,
            type = typeName,
            language = provider.lang,
            posterUrl = poster,
            positionSeconds = positionSec,
            durationSeconds = durationSec,
            paused = desktopPrefs.pauseTasteLearning.get(),
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top back bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallIconActionButton(
                icon = Res.drawable.ic_chevron_left,
                contentDescription = "Back",
                onClick = onBack,
            )
            Text(
                text = loadResponse?.name ?: initialTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            BlackButton(
                text = "Open in Browser",
                onClick = { DesktopPaths.openUrl(url) },
            )
        }

        val currentError = errorMessage
        val res = loadResponse
        when {
            isLoading -> LoadingView("Loading details from ${provider.name}...", modifier = Modifier.weight(1f))
            currentError != null -> ErrorStateView(
                message = currentError,
                onRetry = null,
                modifier = Modifier.weight(1f),
            )
            res != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item(key = "header") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(190.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    val poster = res.posterUrl ?: initialPosterUrl
                                    if (!poster.isNullOrBlank()) {
                                        AsyncImage(
                                            model = poster,
                                            contentDescription = res.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_movie),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(44.dp).align(Alignment.Center),
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = res.name,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        StatusPill(res.apiName)
                                        formatTvTypeBadge(res.type)?.let { StatusPill(it) }
                                        res.year?.let { StatusPill(it.toString()) }
                                        res.duration?.takeIf { it > 0 }?.let { StatusPill("${it}m") }
                                        res.contentRating?.takeIf { it.isNotBlank() }?.let { StatusPill(it) }
                                        res.score?.toDouble(10)?.takeIf { it > 0.0 }?.let {
                                            Surface(
                                                shape = RoundedCornerShape(DesktopTokens.RadiusSmall),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                            ) {
                                                RatingLabel(
                                                    scoreText = "%.1f / 10".format(it),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }

                                    if (!res.tags.isNullOrEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            res.tags.orEmpty().forEach { tag ->
                                                StatusPill(
                                                    text = tag,
                                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    contentColor = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }

                                    res.plot?.takeIf { it.isNotBlank() }?.let { plot ->
                                        Text(
                                            text = plot,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    Spacer(Modifier.height(4.dp))

                                    val episodesByDub = remember(res) {
                                        com.lagradost.cloudstream4.data.DetailPlaybackUtils.extractEpisodesByDub(res)
                                    }
                                    val availableDubs = remember(episodesByDub) { episodesByDub.keys.toList() }
                                    val effectiveDub = selectedDub?.takeIf { it in availableDubs }
                                        ?: availableDubs.firstOrNull { it == com.lagradost.cloudstream3.DubStatus.Subbed }
                                        ?: availableDubs.firstOrNull()
                                    val dubEpisodes = remember(episodesByDub, effectiveDub, episodes) {
                                        episodesByDub[effectiveDub] ?: episodes
                                    }
                                    val historyByEp = remember(librarySnapshot, itemId) {
                                        librarySnapshot.history.filter { it.itemId == itemId }.associateBy { it.episodeKey }
                                    }
                                    val movieResumeSec = historyByEp[null]?.positionSeconds?.takeIf { it > 10L } ?: 0L
                                    val nextEpisode = remember(dubEpisodes, savedItem) {
                                        com.lagradost.cloudstream4.data.DetailPlaybackUtils.findNextUnwatchedEpisode(
                                            dubEpisodes,
                                            savedItem?.watchedEpisodes.orEmpty(),
                                        )
                                    }
                                    val nextEpKey = nextEpisode?.let { episodeKey(it) }
                                    val nextEpResumeSec = nextEpKey?.let { historyByEp[it]?.positionSeconds }?.takeIf { it > 10L } ?: 0L

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (res is MovieLoadResponse) {
                                            val moviePlayLabel = if (movieResumeSec > 0L) {
                                                "Resume ${com.lagradost.cloudstream4.data.DetailPlaybackUtils.formatDurationHms(movieResumeSec)} / Links"
                                            } else {
                                                "Play / Links"
                                            }
                                            WhiteButton(
                                                text = moviePlayLabel,
                                                onClick = {
                                                    playingEpisodeContext = null to movieResumeSec
                                                    if (provider === registry.builtInTmdb) {
                                                        directPlayTitle = res.name
                                                        showDirectPlayDialog = true
                                                    } else {
                                                        activeExtractData = res.name to res.dataUrl
                                                    }
                                                },
                                            )
                                        } else {
                                            if (nextEpisode != null && nextEpKey != null) {
                                                val nextBtnLabel = if (nextEpResumeSec > 0L) {
                                                    "Resume $nextEpKey (${com.lagradost.cloudstream4.data.DetailPlaybackUtils.formatDurationHms(nextEpResumeSec)})"
                                                } else {
                                                    "Play $nextEpKey"
                                                }
                                                WhiteButton(
                                                    text = nextBtnLabel,
                                                    onClick = {
                                                        val epLabel = "${res.name} - $nextEpKey"
                                                        playingEpisodeContext = nextEpisode to nextEpResumeSec
                                                        recordPlayHistory(nextEpisode, null, nextEpResumeSec, 0L)
                                                        if (provider === registry.builtInTmdb) {
                                                            directPlayTitle = epLabel
                                                            showDirectPlayDialog = true
                                                        } else {
                                                            activeExtractData = epLabel to nextEpisode.data
                                                        }
                                                    },
                                                )
                                            }
                                            BlackButton(
                                                text = "Play Stream URL",
                                                onClick = {
                                                    playingEpisodeContext = null to movieResumeSec
                                                    directPlayTitle = res.name
                                                    showDirectPlayDialog = true
                                                },
                                            )
                                        }

                                        Box {
                                            BlackButton(
                                                text = savedItem?.status?.label ?: "Add to Library",
                                                onClick = { statusMenuOpen = true },
                                            )
                                            DropdownMenu(
                                                expanded = statusMenuOpen,
                                                onDismissRequest = { statusMenuOpen = false },
                                                containerColor = MaterialTheme.colorScheme.surface,
                                            ) {
                                                WatchStatus.entries.forEach { st ->
                                                    DropdownMenuItem(
                                                        text = { Text(st.label) },
                                                        onClick = {
                                                            libraryStore.setWatchStatus(
                                                                apiName = apiName,
                                                                url = url,
                                                                title = res.name,
                                                                type = res.type.name,
                                                                posterUrl = res.posterUrl,
                                                                year = res.year,
                                                                score = res.score?.toDouble(10),
                                                                status = st,
                                                                totalEpisodes = episodes.size.takeIf { it > 0 },
                                                            )
                                                            statusMenuOpen = false
                                                            onNotify("Saved as ${st.label}")
                                                        },
                                                    )
                                                }
                                                if (savedItem != null) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "Remove from Library",
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        onClick = {
                                                            libraryStore.removeItem(itemId)
                                                            statusMenuOpen = false
                                                            onNotify("Removed from Library")
                                                        },
                                                    )
                                                }
                                            }
                                        }

                                        WhiteFilterChip(
                                            selected = savedItem?.isFavorite == true,
                                            label = if (savedItem?.isFavorite == true) "Favorited" else "Favorite",
                                            onClick = {
                                                val wasFav = savedItem?.isFavorite == true
                                                libraryStore.toggleFavorite(
                                                    apiName = apiName,
                                                    url = url,
                                                    title = res.name,
                                                    type = res.type.name,
                                                    posterUrl = res.posterUrl,
                                                    year = res.year,
                                                    score = res.score?.toDouble(10),
                                                )
                                                onNotify(if (wasFav) "Removed from favorites" else "Added to favorites")
                                            },
                                        )

                                        BlackButton(
                                            text = if (selectedOnlineSubtitle != null) "Sub: Ready" else "Find Subtitles",
                                            onClick = { showOnlineSubDialog = true },
                                        )

                                        if (res.trailers.isNotEmpty()) {
                                            BlackButton(
                                                text = "Watch Trailer",
                                                onClick = { showTrailerDialog = true },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val episodesByDub = com.lagradost.cloudstream4.data.DetailPlaybackUtils.extractEpisodesByDub(res)
                    val availableDubs = episodesByDub.keys.toList()
                    val effectiveDub = selectedDub?.takeIf { it in availableDubs }
                        ?: availableDubs.firstOrNull { it == com.lagradost.cloudstream3.DubStatus.Subbed }
                        ?: availableDubs.firstOrNull()
                    val dubEpisodes = episodesByDub[effectiveDub] ?: episodes
                    val dubSeasons = dubEpisodes.mapNotNull { it.season }.distinct().sorted()
                    val effectiveSeason = selectedSeason?.takeIf { it in dubSeasons } ?: dubSeasons.firstOrNull()
                    val filteredEpisodes = com.lagradost.cloudstream4.data.DetailPlaybackUtils.filterEpisodes(
                        dubEpisodes,
                        effectiveSeason,
                        episodeQuery,
                    )
                    val historyByEp = librarySnapshot.history.filter { it.itemId == itemId }.associateBy { it.episodeKey }

                    if (dubEpisodes.isNotEmpty()) {
                        item(key = "episodes-header") {
                            DetailEpisodesControls(
                                totalCount = dubEpisodes.size,
                                filteredCount = filteredEpisodes.size,
                                availableDubs = availableDubs,
                                selectedDub = effectiveDub,
                                seasons = dubSeasons,
                                selectedSeason = effectiveSeason,
                                episodeQuery = episodeQuery,
                                onSelectDub = { selectedDub = it },
                                onSelectSeason = { selectedSeason = it },
                                onQueryChange = { episodeQuery = it },
                                onOpenBatchDownload = { showBatchDownloadDialog = true },
                            )
                        }

                        itemsIndexed(filteredEpisodes, key = { idx, it -> "${idx}_${it.season ?: 0}_${it.episode ?: 0}_${it.data.hashCode()}" }) { _, ep ->
                            val epKey = episodeKey(ep)
                            val epResumeSec = historyByEp[epKey]?.positionSeconds?.takeIf { it > 10L } ?: 0L
                            DetailEpisodeRow(
                                ep = ep,
                                epKey = epKey,
                                isWatched = savedItem?.watchedEpisodes?.contains(epKey) == true,
                                resumeSeconds = epResumeSec,
                                onToggleWatched = {
                                    libraryStore.toggleEpisodeWatched(
                                        apiName = apiName,
                                        url = url,
                                        title = res.name,
                                        type = res.type.name,
                                        posterUrl = res.posterUrl,
                                        episodeKey = epKey,
                                        totalEpisodes = dubEpisodes.size,
                                    )
                                },
                                onMarkWatchedBelow = {
                                    val keys = com.lagradost.cloudstream4.data.DetailPlaybackUtils.episodeKeysUpTo(dubEpisodes, ep)
                                    libraryStore.markEpisodesWatched(
                                        apiName = apiName,
                                        url = url,
                                        title = res.name,
                                        type = res.type.name,
                                        posterUrl = res.posterUrl,
                                        episodeKeys = keys,
                                        totalEpisodes = dubEpisodes.size,
                                    )
                                    onNotify("Marked ${keys.size} episode(s) watched up to $epKey")
                                },
                                onPlay = {
                                    val epLabel = "${res.name} - $epKey"
                                    playingEpisodeContext = ep to epResumeSec
                                    recordPlayHistory(ep, null, epResumeSec, 0L)
                                    if (provider === registry.builtInTmdb) {
                                        directPlayTitle = epLabel
                                        showDirectPlayDialog = true
                                    } else {
                                        activeExtractData = epLabel to ep.data
                                    }
                                },
                            )
                        }
                    }

                    val actors = res.actors
                    if (!actors.isNullOrEmpty()) {
                        item(key = "cast") {
                            DetailCastSection(actors = actors.take(20))
                        }
                    }

                    val recs = res.recommendations
                    if (!recs.isNullOrEmpty()) {
                        item(key = "recommendations") {
                            SectionCarousel(
                                title = "Recommendations",
                                items = recs,
                                posterWidth = 152.dp,
                                showTitle = true,
                                showRating = true,
                                onItemClick = { item ->
                                    onOpenDetail(item.apiName, item.url, item.name, item.posterUrl)
                                },
                            )
                        }
                    }

                    item(key = "bottom-spacer") { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showDirectPlayDialog) {
        PlayStreamDialog(
            initialTitle = directPlayTitle,
            onDismiss = { showDirectPlayDialog = false },
            onPlay = { request ->
                val ep = playingEpisodeContext?.first
                val resumeSec = if (request.startPositionSeconds > 0L) request.startPositionSeconds else (playingEpisodeContext?.second ?: 0L)
                val mergedReq = request.copy(
                    subtitleUrl = request.subtitleUrl?.takeIf { it.isNotBlank() } ?: selectedOnlineSubtitle?.first,
                    startPositionSeconds = resumeSec,
                )
                recordPlayHistory(ep, mergedReq.url, resumeSec, 0L)
                launchDesktopPlayerWithTracking(
                    request = mergedReq,
                    desktopPrefs = desktopPrefs,
                    libraryStore = libraryStore,
                    tasteStore = tasteStore,
                    itemId = itemId,
                    episodeKey = ep?.let(::episodeKey),
                    title = loadResponse?.name ?: initialTitle,
                    url = url,
                    apiName = apiName,
                    typeName = loadResponse?.type?.name ?: "Movie",
                    language = provider.lang,
                    posterUrl = loadResponse?.posterUrl ?: initialPosterUrl,
                    onNotify = onNotify,
                )
            },
            onDownload = { title, streamUrl, headers ->
                downloadManager.enqueue(title = title, url = streamUrl, headers = headers)
                onNotify("Added \"$title\" to Downloads")
            },
        )
    }

    activeExtractData?.let { (label, data) ->
        ExtractLinksDialog(
            title = label,
            provider = provider,
            data = data.orEmpty(),
            desktopPrefs = desktopPrefs,
            onlineSubLabel = selectedOnlineSubtitle?.second,
            onlineSubPath = selectedOnlineSubtitle?.first,
            defaultStartPositionSeconds = playingEpisodeContext?.second ?: 0L,
            onOpenOnlineSubtitles = { showOnlineSubDialog = true },
            onClearOnlineSubtitle = { selectedOnlineSubtitle = null },
            onDismiss = { activeExtractData = null },
            onPlay = { req, allLinks, selectedIdx, providerSubs, useInbuilt ->
                val ep = playingEpisodeContext?.first
                val resumeSec = if (req.startPositionSeconds > 0L) req.startPositionSeconds else (playingEpisodeContext?.second ?: 0L)
                val mergedReq = req.copy(startPositionSeconds = resumeSec)
                recordPlayHistory(ep, mergedReq.url, resumeSec, 0L)
                if (useInbuilt) {
                    val epIdx = if (ep != null) episodes.indexOfFirst { it === ep || it.data == ep.data } else -1
                    val isSeries = loadResponse is TvSeriesLoadResponse || loadResponse is AnimeLoadResponse || episodes.isNotEmpty()
                    activeExtractData = null
                    onLaunchInbuiltPlayer(
                        InbuiltPlaybackSession(
                            title = loadResponse?.name ?: initialTitle,
                            subtitle = ep?.let { "${episodeKey(it)}${it.name?.let { n -> " · $n" }.orEmpty()}" },
                            itemId = itemId,
                            detailUrl = url,
                            apiName = apiName,
                            typeName = loadResponse?.type?.name ?: "Movie",
                            language = provider.lang,
                            posterUrl = loadResponse?.posterUrl ?: initialPosterUrl,
                            links = allLinks,
                            initialLinkIndex = selectedIdx.coerceIn(0, (allLinks.size - 1).coerceAtLeast(0)),
                            providerSubtitles = providerSubs,
                            initialOnlineSubtitlePath = selectedOnlineSubtitle?.first,
                            initialOnlineSubtitleLabel = selectedOnlineSubtitle?.second,
                            startPositionSeconds = resumeSec,
                            episodes = episodes,
                            currentEpisodeIndex = epIdx,
                            isSeries = isSeries,
                            year = loadResponse?.year,
                            onExtractEpisodeLinks = { nextEp ->
                                val nextLinks = java.util.Collections.synchronizedList(mutableListOf<ExtractorLink>())
                                val nextSubs = java.util.Collections.synchronizedList(mutableListOf<SubtitleFile>())
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        provider.loadLinks(
                                            data = nextEp.data,
                                            isCasting = false,
                                            subtitleCallback = { sub ->
                                                if (sub.url.isNotBlank()) nextSubs += sub
                                            },
                                            callback = { l ->
                                                if (l.url.isNotBlank()) nextLinks += l
                                            },
                                        )
                                    }
                                }
                                val uniqueLinks = synchronized(nextLinks) {
                                    nextLinks.distinctBy { "${it.url}::${it.name}::${it.source}" }
                                }
                                val uniqueSubs = synchronized(nextSubs) {
                                    nextSubs.distinctBy { it.url.trim() }
                                }
                                com.lagradost.cloudstream4.data.DetailPlaybackUtils.sortLinksByQuality(uniqueLinks) to uniqueSubs
                            },
                        )
                    )
                } else {
                    launchDesktopPlayerWithTracking(
                        request = mergedReq,
                        desktopPrefs = desktopPrefs,
                        libraryStore = libraryStore,
                        tasteStore = tasteStore,
                        itemId = itemId,
                        episodeKey = ep?.let(::episodeKey),
                        title = loadResponse?.name ?: initialTitle,
                        url = url,
                        apiName = apiName,
                        typeName = loadResponse?.type?.name ?: "Movie",
                        language = provider.lang,
                        posterUrl = loadResponse?.posterUrl ?: initialPosterUrl,
                        onNotify = onNotify,
                    )
                }
            },
            onDownload = { title, streamUrl, headers ->
                downloadManager.enqueue(title = title, url = streamUrl, headers = headers)
                onNotify("Added \"$title\" to Downloads")
            },
            onCopy = { text, msg ->
                scope.launch {
                    clipboard.setPlainText("CloudStream", text)
                    onNotify(msg)
                }
            },
        )
    }

    if (showOnlineSubDialog) {
        val targetEp = playingEpisodeContext?.first ?: episodes.firstOrNull()
        val isSeries = loadResponse is TvSeriesLoadResponse || loadResponse is AnimeLoadResponse || episodes.isNotEmpty()
        OnlineSubtitlesDialog(
            initialTitle = loadResponse?.name ?: initialTitle,
            isSeries = isSeries,
            season = targetEp?.season,
            episode = targetEp?.episode,
            year = loadResponse?.year,
            imdbHint = url,
            onSelectedSubtitlePath = { path, lbl -> selectedOnlineSubtitle = path to lbl },
            onDismiss = { showOnlineSubDialog = false },
            onNotify = onNotify,
        )
    }

    if (showTrailerDialog) {
        val trailers = loadResponse?.trailers.orEmpty()
        if (trailers.isNotEmpty()) {
            TrailerPlayerDialog(
                title = loadResponse?.name ?: initialTitle,
                trailers = trailers,
                onDismiss = { showTrailerDialog = false },
                onNotify = onNotify,
            )
        } else {
            showTrailerDialog = false
        }
    }

    if (showBatchDownloadDialog) {
        val episodesByDub = com.lagradost.cloudstream4.data.DetailPlaybackUtils.extractEpisodesByDub(loadResponse)
        val availableDubs = episodesByDub.keys.toList()
        val effectiveDub = selectedDub?.takeIf { it in availableDubs }
            ?: availableDubs.firstOrNull { it == com.lagradost.cloudstream3.DubStatus.Subbed }
            ?: availableDubs.firstOrNull()
        val dubEpisodes = episodesByDub[effectiveDub] ?: episodes
        val dubSeasons = dubEpisodes.mapNotNull { it.season }.distinct().sorted()
        val effectiveSeason = selectedSeason?.takeIf { it in dubSeasons } ?: dubSeasons.firstOrNull()
        val targetEpisodes = com.lagradost.cloudstream4.data.DetailPlaybackUtils.filterEpisodes(
            dubEpisodes,
            effectiveSeason,
            episodeQuery,
        )
        BatchDownloadDialog(
            seriesTitle = loadResponse?.name ?: initialTitle,
            provider = provider,
            episodes = targetEpisodes,
            watchedKeys = savedItem?.watchedEpisodes.orEmpty(),
            downloadManager = downloadManager,
            onDismiss = { showBatchDownloadDialog = false },
            onNotify = onNotify,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtractLinksDialog(
    title: String,
    provider: com.lagradost.cloudstream3.MainAPI,
    data: String,
    desktopPrefs: DesktopPreferences,
    onlineSubLabel: String?,
    onlineSubPath: String?,
    defaultStartPositionSeconds: Long,
    onOpenOnlineSubtitles: () -> Unit,
    onClearOnlineSubtitle: () -> Unit,
    onDismiss: () -> Unit,
    onPlay: (
        request: PlaybackRequest,
        allLinks: List<ExtractorLink>,
        selectedIndex: Int,
        providerSubtitles: List<SubtitleFile>,
        useInbuilt: Boolean,
    ) -> Unit,
    onDownload: (title: String, url: String, headers: Map<String, String>) -> Unit,
    onCopy: (text: String, message: String) -> Unit,
) {
    val links = remember { mutableStateListOf<ExtractorLink>() }
    val subtitles = remember { mutableStateListOf<SubtitleFile>() }
    var selectedExtractedSubUrl by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var useInbuilt by remember { mutableStateOf(desktopPrefs.isInbuiltPlayerPreferred()) }
    var selectedFilter by remember { mutableStateOf("All") }

    LaunchedEffect(provider, data) {
        loading = true
        error = null
        val collectedLinks = java.util.Collections.synchronizedList(mutableListOf<ExtractorLink>())
        val collectedSubs = java.util.Collections.synchronizedList(mutableListOf<SubtitleFile>())
        val res = withContext(Dispatchers.IO) {
            runCatching {
                provider.loadLinks(
                    data = data,
                    isCasting = false,
                    subtitleCallback = { sub ->
                        if (sub.url.isNotBlank()) {
                            collectedSubs += sub
                        }
                    },
                    callback = { link ->
                        if (link.url.isNotBlank()) {
                            collectedLinks += link
                        }
                    },
                )
            }
        }
        val uniqueLinks = synchronized(collectedLinks) {
            collectedLinks.distinctBy { "${it.url}::${it.name}::${it.source}" }
        }
        val uniqueSubs = synchronized(collectedSubs) {
            collectedSubs.distinctBy { it.url.trim() }
        }
        links.clear()
        links.addAll(com.lagradost.cloudstream4.data.DetailPlaybackUtils.sortLinksByQuality(uniqueLinks))
        subtitles.clear()
        subtitles.addAll(uniqueSubs)
        if (selectedExtractedSubUrl == null) {
            selectedExtractedSubUrl = subtitles.firstOrNull()?.url
        }
        loading = false
        res.onFailure { t -> error = t.message ?: "Failed to extract links" }
    }

    val effectiveSubUrl = onlineSubPath ?: selectedExtractedSubUrl
    val parsedPairs = remember(links.toList()) {
        links.mapIndexed { idx, link -> Triple(idx, link, StreamMetadataParser.parse(link)) }
    }
    val detectedLanguages = remember(parsedPairs) {
        parsedPairs.flatMap { it.third.languages }.distinct().take(6)
    }
    val filteredPairs = remember(parsedPairs, selectedFilter) {
        when (selectedFilter) {
            "All" -> parsedPairs
            "1080p+" -> parsedPairs.filter { it.second.quality >= 1080 || it.third.qualityLabel.contains("1080") || it.third.qualityLabel.contains("4K") }
            else -> parsedPairs.filter { selectedFilter in it.third.languages }
        }
    }

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(min = 560.dp, max = 820.dp).fillMaxWidth(0.92f),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sources for $title", maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (loading) "Scanning ${provider.name}..." else "${links.size} source(s) found",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WhiteFilterChip(
                            selected = useInbuilt,
                            label = "Inbuilt Player",
                            onClick = {
                                useInbuilt = true
                                desktopPrefs.playerKind.set(DesktopPlayerKind.Inbuilt.name)
                            },
                        )
                        WhiteFilterChip(
                            selected = !useInbuilt,
                            label = "External Player",
                            onClick = {
                                useInbuilt = false
                                if (desktopPrefs.resolvedPlayerKind() == DesktopPlayerKind.Inbuilt) {
                                    desktopPrefs.playerKind.set(DesktopPlayerKind.Auto.name)
                                }
                            },
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (loading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Extracting streams...")
                    }
                }
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
                if (!loading && links.isEmpty() && error == null) {
                    Text(
                        "No stream links were returned by ${provider.name}.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (links.size > 1) {
                    val filterOptions = buildList {
                        add("All")
                        if (parsedPairs.any { it.second.quality >= 1080 }) add("1080p+")
                        addAll(detectedLanguages)
                    }
                    if (filterOptions.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(filterOptions, key = { idx, opt -> "${idx}_$opt" }) { _, opt ->
                                WhiteFilterChip(
                                    selected = selectedFilter == opt,
                                    label = opt,
                                    onClick = { selectedFilter = opt },
                                )
                            }
                        }
                    }
                }
                if (filteredPairs.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(filteredPairs, key = { rowIdx, (idx, link, _) -> "${rowIdx}_${idx}_${link.url}" }) { _, (idx, link, meta) ->
                            val req = PlaybackRequest(
                                url = link.url,
                                title = title,
                                referer = link.referer.takeIf { it.isNotBlank() },
                                headers = link.headers,
                                subtitleUrl = effectiveSubUrl,
                                startPositionSeconds = defaultStartPositionSeconds,
                            )
                            SourceLinkCard(
                                link = link,
                                meta = meta,
                                onPlay = { onPlay(req, links.toList(), idx, subtitles.toList(), useInbuilt) },
                                onDownload = { onDownload(title, link.url, link.headers) },
                                onCopy = {
                                    onCopy(
                                        ExternalPlayerLauncher.buildMpvCommandString(req),
                                        "Copied mpv command"
                                    )
                                },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = when {
                            onlineSubLabel != null -> "Sub: $onlineSubLabel"
                            subtitles.isNotEmpty() -> "${subtitles.size} provider subtitle(s)"
                            else -> "No subtitle selected"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (onlineSubPath != null) {
                        BlackButton(text = "Clear Sub", onClick = onClearOnlineSubtitle)
                        Spacer(Modifier.width(6.dp))
                    }
                    BlackButton(text = "Find Online...", onClick = onOpenOnlineSubtitles)
                }
                if (subtitles.size > 1 && onlineSubPath == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(subtitles, key = { idx, sub -> "${idx}_${sub.url}" }) { _, sub ->
                            WhiteFilterChip(
                                selected = selectedExtractedSubUrl == sub.url,
                                label = sub.lang,
                                onClick = { selectedExtractedSubUrl = sub.url },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            BlackButton(text = "Close", onClick = onDismiss)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceLinkCard(
    link: ExtractorLink,
    meta: com.lagradost.cloudstream4.data.StreamMetadata,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCopy: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = link.name.ifBlank { link.source },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SourceBadge(
                        text = meta.qualityLabel,
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                    if (link.source.isNotBlank()) {
                        SourceBadge(text = link.source)
                    }
                    meta.languages.forEach { lang ->
                        SourceBadge(
                            text = lang,
                            containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    meta.codecs.forEach { codec ->
                        SourceBadge(text = codec)
                    }
                    SourceBadge(text = meta.container)
                    meta.sizeHint?.let { size ->
                        SourceBadge(text = size)
                    }
                }
            }
            SmallIconActionButton(
                icon = Res.drawable.ic_copy,
                contentDescription = "Copy mpv command",
                onClick = onCopy,
            )
            SmallIconActionButton(
                icon = Res.drawable.ic_nav_downloads,
                contentDescription = "Download",
                onClick = onDownload,
            )
            WhiteButton(
                text = "Play",
                onClick = onPlay,
            )
        }
    }
}

@Composable
private fun SourceBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFeatureSettings = DesktopTokens.TabularNumerals,
            ),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

private fun extractEpisodes(loadResponse: LoadResponse?): List<Episode> = when (loadResponse) {
    is TvSeriesLoadResponse -> loadResponse.episodes
    is AnimeLoadResponse -> loadResponse.episodes[DubStatus.Subbed]
        ?: loadResponse.episodes[DubStatus.Dubbed]
        ?: loadResponse.episodes.values.firstOrNull()
        ?: emptyList()
    else -> emptyList()
}

@Composable
private fun DetailEpisodeRow(
    ep: Episode,
    epKey: String,
    isWatched: Boolean,
    resumeSeconds: Long,
    onToggleWatched: () -> Unit,
    onMarkWatchedBelow: () -> Unit,
    onPlay: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(checked = isWatched, onCheckedChange = { onToggleWatched() })
            if (!ep.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ep.posterUrl,
                    contentDescription = ep.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(116.dp)
                        .height(66.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = buildString {
                            append("Episode ${ep.episode ?: "?"}")
                            if (!ep.name.isNullOrBlank()) append(": ${ep.name}")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (resumeSeconds > 0L) {
                        StatusPill(
                            text = "Resume ${com.lagradost.cloudstream4.data.DetailPlaybackUtils.formatDurationHms(resumeSeconds)}",
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                ep.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            BlackButton(text = "<= $epKey", onClick = onMarkWatchedBelow)
            WhiteButton(
                text = if (resumeSeconds > 0L) "Resume" else "Play",
                onClick = onPlay,
            )
        }
    }
}

@Composable
private fun DetailCastSection(actors: List<com.lagradost.cloudstream3.ActorData>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Cast",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(actors, key = { idx, it -> "${idx}_${it.actor.name}_${it.roleString}" }) { _, actorData ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(100.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (!actorData.actor.image.isNullOrBlank()) {
                            AsyncImage(
                                model = actorData.actor.image,
                                contentDescription = actorData.actor.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = actorData.actor.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    actorData.roleString?.takeIf { it.isNotBlank() }?.let { role ->
                        Text(
                            text = role,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
