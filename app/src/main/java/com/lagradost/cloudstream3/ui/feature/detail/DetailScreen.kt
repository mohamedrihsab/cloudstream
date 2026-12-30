package com.lagradost.cloudstream3.ui.feature.detail

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.CommonActivity.activity
import com.lagradost.cloudstream3.CommonActivity.showToast
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.LoadResponse.Companion.isMovie
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.TorrentLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.ui.APIRepository
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.ui.designsystem.components.GlassBottomSheetOverlay
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.GlassChip
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.components.GlassPillButton
import com.lagradost.cloudstream3.ui.designsystem.components.PosterCard
import com.lagradost.cloudstream3.ui.designsystem.components.liquidGlass
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.feature.home.MediaCardUi
import com.lagradost.cloudstream3.ui.player.GeneratorPlayer
import com.lagradost.cloudstream3.ui.player.MediaMimeResolver
import com.lagradost.cloudstream3.ui.player.RepoLinkGenerator
import com.lagradost.cloudstream3.ui.player.SubtitleData
import com.lagradost.cloudstream3.ui.player.SubtitleOrigin
import com.lagradost.cloudstream3.ui.result.ResultEpisode
import com.lagradost.cloudstream3.ui.result.buildResultEpisode
import com.lagradost.cloudstream3.ui.result.getId
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.UIHelper.navigate
import com.lagradost.cloudstream3.utils.downloader.DownloadObjects
import com.lagradost.cloudstream3.utils.downloader.DownloadQueueManager
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Immutable
data class CastUi(
    val name: String,
    val role: String?,
    val imageUrl: String?,
)

@Immutable
data class EpisodeUi(
    val id: String,
    val numericId: Int,
    val index: Int,
    val title: String,
    val subtitle: String,
    val description: String?,
    val posterUrl: String?,
    val season: Int?,
    val episode: Int,
    val data: String,
)

@Immutable
data class DownloadStreamOptionUi(
    val id: String,
    val name: String,
    val source: String,
    val qualityLabel: String,
    val languageLabel: String?,
    val sizeLabel: String?,
    val sizeBytes: Long? = null,
    val link: ExtractorLink,
)

@Immutable
data class DetailUiState(
    val apiName: String = "",
    val url: String = "",
    val title: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val posterHeaders: Map<String, String> = emptyMap(),
    val plot: String? = null,
    val year: Int? = null,
    val durationMinutes: Int? = null,
    val typeLabel: String = "",
    val ratingText: String? = null,
    val contentRating: String? = null,
    val isMovie: Boolean = true,
    val comingSoon: Boolean = false,
    val tags: ImmutableList<String> = persistentListOf(),
    val cast: ImmutableList<CastUi> = persistentListOf(),
    val recommendations: ImmutableList<MediaCardUi> = persistentListOf(),
    val seasons: ImmutableList<Int> = persistentListOf(),
    val selectedSeason: Int? = null,
    val watchState: WatchType = WatchType.NONE,
    val isLoading: Boolean = true,
    val error: String? = null,
    val episodes: ImmutableList<EpisodeUi> = persistentListOf(),
    val showDownloadPicker: Boolean = false,
    val isLoadingDownloadStreams: Boolean = false,
    val downloadTargetEpisodeIndex: Int = 0,
    val downloadTargetTitle: String = "",
    val downloadStreams: ImmutableList<DownloadStreamOptionUi> = persistentListOf(),
    val downloadStreamError: String? = null,
    val confirmedDownloadTitle: String? = null,
    val confirmedDownloadDetail: String? = null,
) {
    val isBookmarked: Boolean get() = watchState != WatchType.NONE
}

class DetailMviViewModel(
    private val apiName: String,
    private val url: String,
    initialTitle: String,
    initialPosterUrl: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        DetailUiState(
            apiName = apiName,
            url = url,
            title = initialTitle,
            posterUrl = initialPosterUrl,
            backdropUrl = initialPosterUrl,
            watchState = runCatching {
                val raw = DataStoreHelper.getResultWatchState(url.hashCode())
                raw
            }.getOrDefault(WatchType.NONE),
        )
    )
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    var loadedResponse: LoadResponse? = null
        private set
    private var resultEpisodes: List<ResultEpisode> = emptyList()
    private var streamLoadJob: Job? = null
    private val collectedSubs = mutableListOf<SubtitleData>()
    private val sizeProbeSemaphore = Semaphore(6)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                var api = APIHolder.getApiFromNameNull(apiName)
                if (api == null) {
                    val ctx = CloudStreamApp.context
                    if (ctx != null) {
                        runCatching { PluginManager.loadSinglePlugin(ctx, apiName) }
                        api = APIHolder.getApiFromNameNull(apiName)
                    }
                }
                if (api == null) return@withContext null
                APIRepository(api).load(url)
            }
            when (result) {
                is Resource.Success -> {
                    val data = result.value
                    loadedResponse = data
                    val parentId = runCatching { data.getId() }.getOrDefault(data.url.hashCode())
                    val isMovieType = data.isMovie()
                    val builtEpisodes: List<ResultEpisode> = when (data) {
                        is MovieLoadResponse -> listOf(
                            buildResultEpisode(
                                headerName = data.name,
                                name = data.name,
                                poster = data.posterUrl,
                                episode = 0,
                                data = data.dataUrl,
                                apiName = data.apiName,
                                id = parentId,
                                index = 0,
                                rating = data.score,
                                description = data.plot,
                                tvType = data.type,
                                parentId = parentId,
                                runTime = data.duration,
                            )
                        )
                        is LiveStreamLoadResponse -> listOf(
                            buildResultEpisode(
                                headerName = data.name,
                                name = data.name,
                                poster = data.posterUrl,
                                episode = 0,
                                data = data.dataUrl,
                                apiName = data.apiName,
                                id = parentId,
                                index = 0,
                                rating = data.score,
                                description = data.plot,
                                tvType = data.type,
                                parentId = parentId,
                            )
                        )
                        is TorrentLoadResponse -> listOf(
                            buildResultEpisode(
                                headerName = data.name,
                                name = data.name,
                                poster = data.posterUrl,
                                episode = 0,
                                data = data.torrent ?: data.magnet ?: "",
                                apiName = data.apiName,
                                id = parentId,
                                index = 0,
                                rating = data.score,
                                description = data.plot,
                                tvType = data.type,
                                parentId = parentId,
                            )
                        )
                        is AnimeLoadResponse -> {
                            val allAnimeEps = data.episodes.entries.flatMap { (_, list) -> list }
                            allAnimeEps
                                .sortedBy { (it.season?.times(10_000) ?: 0) + (it.episode ?: 0) }
                                .mapIndexed { idx, ep ->
                                    val epNum = ep.episode ?: (idx + 1)
                                    val epId = parentId + (ep.season?.times(100_000) ?: 0) + epNum + idx + 1
                                    buildResultEpisode(
                                        headerName = data.name,
                                        name = ep.name,
                                        poster = ep.posterUrl ?: data.posterUrl,
                                        episode = epNum,
                                        season = ep.season,
                                        data = ep.data,
                                        apiName = data.apiName,
                                        id = epId,
                                        index = idx,
                                        rating = ep.score,
                                        description = ep.description,
                                        tvType = data.type,
                                        parentId = parentId,
                                        airDate = ep.date,
                                        runTime = ep.runTime,
                                    )
                                }
                        }
                        is TvSeriesLoadResponse -> data.episodes
                            .sortedBy { (it.season?.times(10_000) ?: 0) + (it.episode ?: 0) }
                            .mapIndexed { idx, ep: Episode ->
                                val epNum = ep.episode ?: (idx + 1)
                                val epId = parentId + (ep.season?.times(100_000) ?: 0) + epNum + 1
                                buildResultEpisode(
                                    headerName = data.name,
                                    name = ep.name,
                                    poster = ep.posterUrl ?: data.posterUrl,
                                    episode = epNum,
                                    season = ep.season,
                                    data = ep.data,
                                    apiName = data.apiName,
                                    id = epId,
                                    index = idx,
                                    rating = ep.score,
                                    description = ep.description,
                                    tvType = data.type,
                                    parentId = parentId,
                                    airDate = ep.date,
                                    runTime = ep.runTime,
                                )
                            }
                        else -> emptyList()
                    }
                    resultEpisodes = builtEpisodes

                    val epUis = if (data is TvSeriesLoadResponse || data is AnimeLoadResponse) {
                        builtEpisodes.mapIndexed { idx, ep ->
                            EpisodeUi(
                                id = "${parentId}_${idx}_${ep.id}",
                                numericId = ep.id,
                                index = idx,
                                title = ep.name ?: "Episode ${ep.episode}",
                                subtitle = listOfNotNull(
                                    ep.season?.let { "S$it" },
                                    "E${ep.episode}",
                                    ep.runTime?.let { "${it}m" },
                                ).joinToString(" · "),
                                description = ep.description,
                                posterUrl = ep.poster ?: data.posterUrl,
                                season = ep.season,
                                episode = ep.episode,
                                data = ep.data,
                            )
                        }.toImmutableList()
                    } else {
                        persistentListOf()
                    }

                    val distinctSeasons = epUis.mapNotNull { it.season }.distinct().sorted().toImmutableList()
                    val castList = data.actors.orEmpty().map { actorData ->
                        CastUi(
                            name = actorData.actor.name,
                            role = actorData.roleString,
                            imageUrl = actorData.actor.image,
                        )
                    }.toImmutableList()

                    val recs = data.recommendations.orEmpty().map { sr ->
                        MediaCardUi(
                            id = "rec_${sr.apiName}_${sr.url}",
                            title = sr.name,
                            url = sr.url,
                            apiName = sr.apiName,
                            posterUrl = sr.posterUrl,
                            subtitle = sr.type?.name,
                            typeLabel = sr.type?.name.orEmpty(),
                        )
                    }.toImmutableList()

                    val currentWatch = runCatching { DataStoreHelper.getResultWatchState(parentId) }
                        .getOrDefault(WatchType.NONE)

                    val scoreText = data.score?.toDouble(10)?.takeIf { it > 0.0 }?.let {
                        String.format("%.1f", it)
                    }

                    _state.update {
                        it.copy(
                            title = data.name,
                            posterUrl = normalizeImageUrl(data.posterUrl) ?: it.posterUrl,
                            backdropUrl = normalizeImageUrl(data.backgroundPosterUrl ?: data.posterUrl) ?: it.backdropUrl,
                            posterHeaders = data.posterHeaders.orEmpty(),
                            plot = data.plot,
                            year = data.year,
                            durationMinutes = data.duration,
                            typeLabel = data.type.name,
                            ratingText = scoreText,
                            contentRating = data.contentRating,
                            isMovie = isMovieType,
                            comingSoon = data.comingSoon,
                            tags = data.tags.orEmpty().toImmutableList(),
                            cast = castList,
                            recommendations = recs,
                            seasons = distinctSeasons,
                            selectedSeason = distinctSeasons.firstOrNull(),
                            watchState = currentWatch,
                            isLoading = false,
                            episodes = epUis,
                        )
                    }
                }
                is Resource.Failure -> {
                    _state.update {
                        it.copy(isLoading = false, error = result.errorString.ifBlank { "Unable to load details" })
                    }
                }
                else -> {
                    _state.update { it.copy(isLoading = false, error = "Provider unavailable: $apiName") }
                }
            }
        }
    }

    fun selectSeason(season: Int) {
        _state.update { it.copy(selectedSeason = season) }
    }

    fun setWatchState(nextState: WatchType) {
        val current = _state.value
        val id = runCatching { loadedResponse?.getId() }.getOrNull() ?: (loadedResponse?.url ?: current.url).hashCode()
        runCatching {
            if (nextState != WatchType.NONE) {
                val tvType = loadedResponse?.type ?: TvType.Movie
                val now = System.currentTimeMillis()
                DataStoreHelper.setBookmarkedData(
                    id,
                    DataStoreHelper.BookmarkedData(
                        bookmarkedTime = now,
                        id = id,
                        latestUpdatedTime = now,
                        name = current.title,
                        url = current.url,
                        apiName = current.apiName,
                        type = tvType,
                        posterUrl = current.posterUrl,
                        year = loadedResponse?.year,
                        tags = loadedResponse?.tags,
                    ),
                )
            }
            DataStoreHelper.setResultWatchState(id, nextState.internalId)
        }
        _state.update { it.copy(watchState = nextState) }
    }

    fun toggleBookmark() {
        val next = if (_state.value.isBookmarked) WatchType.NONE else WatchType.PLANTOWATCH
        setWatchState(next)
    }

    /**
     * Launches CloudStream's full Media3 / FFmpeg / libass player DIRECTLY — never opens a second Detail screen.
     */
    fun playDirectly(episodeIndex: Int = 0) {
        val response = loadedResponse ?: run {
            showToast("Still loading details…", Toast.LENGTH_SHORT)
            return
        }
        val act = activity ?: return
        if (resultEpisodes.isEmpty()) {
            showToast("No playable streams found", Toast.LENGTH_SHORT)
            return
        }
        val safeIndex = episodeIndex.coerceIn(0, resultEpisodes.lastIndex)
        val syncData = HashMap<String, String>(response.syncData)
        val generator = RepoLinkGenerator(resultEpisodes, page = response)
        act.navigate(
            R.id.global_to_navigation_player,
            GeneratorPlayer.newInstance(generator, safeIndex, syncData),
        )
    }

    /**
     * Resolves available streams (with quality, language, and probed file size) and opens
     * the stream selection sheet before enqueueing a download.
     */
    fun requestDownloadStreams(episodeIndex: Int = 0) {
        val response = loadedResponse ?: run {
            showToast("Still loading details…", Toast.LENGTH_SHORT)
            return
        }
        val target = resultEpisodes.getOrNull(episodeIndex) ?: resultEpisodes.firstOrNull() ?: run {
            showToast("No downloadable stream found", Toast.LENGTH_SHORT)
            return
        }
        val targetLabel = if (response.isMovie()) {
            response.name
        } else {
            listOfNotNull(
                response.name,
                target.season?.let { "S$it" },
                "E${target.episode}",
            ).joinToString(" · ")
        }

        streamLoadJob?.cancel()
        collectedSubs.clear()
        _state.update {
            it.copy(
                showDownloadPicker = true,
                isLoadingDownloadStreams = true,
                downloadTargetEpisodeIndex = episodeIndex,
                downloadTargetTitle = targetLabel,
                downloadStreams = persistentListOf(),
                downloadStreamError = null,
            )
        }

        streamLoadJob = viewModelScope.launch {
            val api = withContext(Dispatchers.IO) { APIHolder.getApiFromNameNull(response.apiName) }
            if (api == null) {
                _state.update {
                    it.copy(
                        isLoadingDownloadStreams = false,
                        downloadStreamError = "Provider unavailable: ${response.apiName}",
                    )
                }
                return@launch
            }

            val seenUrls = linkedSetOf<String>()
            val accumulated = mutableListOf<DownloadStreamOptionUi>()
            val lock = Any()

            try {
                withContext(Dispatchers.IO) {
                    APIRepository(api).loadLinks(
                        data = target.data,
                        isCasting = false,
                        subtitleCallback = { sub ->
                            val mime = when {
                                sub.url.contains(".vtt", ignoreCase = true) -> "text/vtt"
                                sub.url.contains(".ass", ignoreCase = true) || sub.url.contains(".ssa", ignoreCase = true) -> "text/x-ssa"
                                else -> "application/x-subrip"
                            }
                            synchronized(collectedSubs) {
                                if (collectedSubs.none { it.url == sub.url }) {
                                    collectedSubs += SubtitleData(
                                        originalName = sub.lang,
                                        nameSuffix = "",
                                        url = sub.url,
                                        origin = SubtitleOrigin.URL,
                                        mimeType = mime,
                                        headers = sub.headers.orEmpty(),
                                        languageCode = null,
                                    )
                                }
                            }
                        },
                        callback = { link ->
                            val option = synchronized(lock) {
                                if (!seenUrls.add(link.url)) return@synchronized null
                                val optId = "${accumulated.size}_${link.url.hashCode()}"
                                val detectedLang = StreamMetadataHelper.detectLanguageLabel(link.name, link.source)
                                    ?: if (link.audioTracks.size > 1) "${link.audioTracks.size} Audio Tracks" else null
                                val item = DownloadStreamOptionUi(
                                    id = optId,
                                    name = link.name.ifBlank { link.source },
                                    source = link.source,
                                    qualityLabel = StreamMetadataHelper.formatQualityLabel(link),
                                    languageLabel = detectedLang,
                                    sizeLabel = StreamMetadataHelper.initialSizeLabel(link),
                                    sizeBytes = null,
                                    link = link,
                                )
                                accumulated += item
                                item
                            } ?: return@loadLinks

                            val sortedSnapshot = synchronized(lock) {
                                accumulated.sortedByDescending { it.link.quality }.toImmutableList()
                            }
                            _state.update { it.copy(downloadStreams = sortedSnapshot) }

                            // Probe exact file size asynchronously for direct video links
                            if (link.type == ExtractorLinkType.VIDEO && !MediaMimeResolver.isLikelyHlsUrl(link.url)) {
                                viewModelScope.launch(Dispatchers.IO) {
                                    val size = sizeProbeSemaphore.withPermit {
                                        runCatching { link.getVideoSize(timeoutSeconds = 2L) }.getOrNull()
                                    }
                                    if (size != null && size > 0L) {
                                        val formatted = StreamMetadataHelper.formatBytes(size)
                                        synchronized(lock) {
                                            val idx = accumulated.indexOfFirst { it.id == option.id }
                                            if (idx >= 0) {
                                                accumulated[idx] = accumulated[idx].copy(
                                                    sizeBytes = size,
                                                    sizeLabel = formatted,
                                                )
                                            }
                                        }
                                        val updated = synchronized(lock) {
                                            accumulated.sortedByDescending { it.link.quality }.toImmutableList()
                                        }
                                        _state.update { it.copy(downloadStreams = updated) }
                                    }
                                }
                            }
                        },
                    )
                }
                _state.update { current ->
                    current.copy(
                        isLoadingDownloadStreams = false,
                        downloadStreamError = if (current.downloadStreams.isEmpty()) {
                            "No downloadable streams found for this title."
                        } else {
                            null
                        },
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isLoadingDownloadStreams = false,
                        downloadStreamError = t.message?.takeIf(String::isNotBlank)
                            ?: "Unable to load streams.",
                    )
                }
            }
        }
    }

    fun dismissDownloadPicker() {
        streamLoadJob?.cancel()
        _state.update {
            it.copy(
                showDownloadPicker = false,
                isLoadingDownloadStreams = false,
            )
        }
    }

    /**
     * Enqueues the user-selected stream into CloudStream's DownloadQueueManager and triggers
     * the confirmation dialog offering direct navigation to Downloads.
     */
    fun confirmDownloadStream(option: DownloadStreamOptionUi) {
        val response = loadedResponse ?: return
        val epIndex = _state.value.downloadTargetEpisodeIndex
        val target = resultEpisodes.getOrNull(epIndex) ?: resultEpisodes.firstOrNull() ?: return
        val targetTitle = _state.value.downloadTargetTitle.ifBlank { response.name }
        val parentId = runCatching { response.getId() }.getOrDefault(response.url.hashCode())
        val subsSnapshot = synchronized(collectedSubs) { collectedSubs.toList() }

        streamLoadJob?.cancel()
        DownloadQueueManager.addToQueue(
            DownloadObjects.DownloadQueueItem(
                episode = target,
                isMovie = response.isMovie(),
                resultName = response.name,
                resultType = response.type,
                resultPoster = response.posterUrl,
                apiName = response.apiName,
                resultId = parentId,
                resultUrl = response.url,
                links = listOf(option.link),
                subs = subsSnapshot.ifEmpty { null },
            ).toWrapper(),
        )

        val detailSummary = listOfNotNull(
            option.qualityLabel,
            option.languageLabel,
            option.sizeLabel,
            option.name.takeIf { it.isNotBlank() },
        ).joinToString(" · ")

        _state.update {
            it.copy(
                showDownloadPicker = false,
                isLoadingDownloadStreams = false,
                confirmedDownloadTitle = targetTitle,
                confirmedDownloadDetail = detailSummary,
            )
        }
    }

    fun dismissDownloadConfirmation() {
        _state.update {
            it.copy(
                confirmedDownloadTitle = null,
                confirmedDownloadDetail = null,
            )
        }
    }

    override fun onCleared() {
        streamLoadJob?.cancel()
        super.onCleared()
    }
}

/**
 * Single Unified Editorial Liquid Glass Detail Screen.
 * Contains full movie/series metadata, top action buttons (Back, Share, Browser, Search, Watch status),
 * genres/tags, cast row, direct player launch, stream-selection download controls, confirmation dialog,
 * season selector, episodes, and recommendations.
 */
@Composable
fun DetailScreen(
    state: DetailUiState,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSetWatchState: (WatchType) -> Unit,
    onPlay: (episodeIndex: Int) -> Unit,
    onDownload: (episodeIndex: Int) -> Unit,
    onConfirmDownloadStream: (DownloadStreamOptionUi) -> Unit,
    onDismissDownloadPicker: () -> Unit,
    onDismissDownloadConfirmation: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRecommendation: (MediaCardUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    var showStatusMenu by remember { mutableStateOf(false) }
    var expandPlot by remember { mutableStateOf(false) }

    val visibleEpisodes = remember(state.episodes, state.selectedSeason) {
        if (state.seasons.size <= 1 || state.selectedSeason == null) state.episodes
        else state.episodes.filter { it.season == state.selectedSeason }.toImmutableList()
    }

    Box(modifier = modifier.fillMaxSize().background(tokens.background)) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp),
                ) {
                    val heroImageUrl = normalizeImageUrl(state.backdropUrl ?: state.posterUrl)
                    if (heroImageUrl != null) {
                        AsyncImage(
                            model = buildHeaderImageRequest(context, heroImageUrl, state.posterHeaders),
                            contentDescription = state.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tokens.backgroundElevated),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.52f),
                                    0.32f to Color.Transparent,
                                    0.78f to tokens.background.copy(alpha = 0.85f),
                                    1f to tokens.background,
                                ),
                            ),
                    )
                    // Top action bar: Back + Share + Browser + Search + Bookmark
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        GlassIconButton(
                            onClick = onBack,
                            contentDescription = stringResource(R.string.for_you_back),
                            painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                            size = 40.dp,
                            tint = Color.White,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassIconButton(
                                onClick = {
                                    runCatching {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "${state.title}\n${state.url}")
                                        }
                                        context.startActivity(Intent.createChooser(share, state.title))
                                    }
                                },
                                contentDescription = stringResource(R.string.result_share),
                                painter = painterResource(R.drawable.ic_outline_share_24),
                                size = 40.dp,
                                tint = Color.White,
                            )
                            GlassIconButton(
                                onClick = {
                                    runCatching { CloudStreamApp.openBrowser(state.url) }
                                },
                                contentDescription = "Open in browser",
                                painter = painterResource(R.drawable.ic_baseline_public_24),
                                size = 40.dp,
                                tint = Color.White,
                            )
                            GlassIconButton(
                                onClick = onOpenSearch,
                                contentDescription = stringResource(R.string.title_search),
                                painter = painterResource(R.drawable.search_icon),
                                size = 40.dp,
                                tint = Color.White,
                            )
                            GlassIconButton(
                                onClick = onToggleBookmark,
                                contentDescription = stringResource(R.string.library),
                                painter = painterResource(
                                    if (state.isBookmarked) R.drawable.ic_baseline_bookmark_24
                                    else R.drawable.ic_baseline_bookmark_border_24,
                                ),
                                active = state.isBookmarked,
                                size = 40.dp,
                            )
                        }
                    }

                    // Bottom hero metadata + title
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.apiName.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .liquidGlass(shape = GlassShapes.Pill, elevated = false, useLens = false)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = state.apiName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accent,
                                    )
                                }
                            }
                            val metaLine = listOfNotNull(
                                state.typeLabel.ifBlank { null },
                                state.year?.toString(),
                                state.durationMinutes?.let { "${it / 60}h ${it % 60}m".takeIf { _ -> it >= 60 } ?: "${it}m" },
                                state.ratingText?.let { "★ $it" },
                                state.contentRating?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.foregroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.displaySmall,
                            color = tokens.foreground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Primary Play + Download + Status controls
            item(key = "actions") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        GlassPillButton(
                            text = when {
                                state.comingSoon -> "Coming soon"
                                state.isMovie -> stringResource(R.string.play_movie_button)
                                else -> "Play"
                            },
                            onClick = { onPlay(0) },
                            primary = true,
                            height = 48.dp,
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            GlassPillButton(
                                text = watchStateLabel(state.watchState),
                                onClick = { showStatusMenu = true },
                                height = 48.dp,
                            )
                            DropdownMenu(
                                expanded = showStatusMenu,
                                onDismissRequest = { showStatusMenu = false },
                            ) {
                                WatchType.entries.forEach { wt ->
                                    DropdownMenuItem(
                                        text = { Text(watchStateLabel(wt)) },
                                        onClick = {
                                            showStatusMenu = false
                                            onSetWatchState(wt)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (state.isMovie) {
                        GlassPillButton(
                            text = stringResource(R.string.download),
                            onClick = { onDownload(0) },
                            height = 44.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (state.isLoading) {
                item(key = "loading") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    ) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }
            } else {
                // Synopsis
                state.plot?.takeIf { it.isNotBlank() }?.let { plot ->
                    item(key = "plot") {
                        Text(
                            text = plot,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.foregroundMuted,
                            maxLines = if (expandPlot) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .clickable { expandPlot = !expandPlot },
                        )
                    }
                }

                // Genres / Tags
                if (state.tags.isNotEmpty()) {
                    item(key = "tags") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.tags, key = { it }) { tag ->
                                GlassChip(label = tag, selected = false, onClick = {})
                            }
                        }
                    }
                }

                // Cast row
                if (state.cast.isNotEmpty()) {
                    item(key = "cast_header") {
                        Text(
                            text = "Cast",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.foreground,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    item(key = "cast_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(
                                count = state.cast.size,
                                key = { idx -> val m = state.cast[idx]; "${idx}_${m.name}_${m.role.orEmpty()}" },
                            ) { idx ->
                                val member = state.cast[idx]
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(74.dp),
                                ) {
                                    val castImg = normalizeImageUrl(member.imageUrl)
                                    if (castImg != null) {
                                        AsyncImage(
                                            model = buildHeaderImageRequest(context, castImg, state.posterHeaders),
                                            contentDescription = member.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(tokens.backgroundElevated),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(tokens.backgroundElevated),
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = member.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.foreground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (!member.role.isNullOrBlank()) {
                                        Text(
                                            text = member.role,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.foregroundDim,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Season selector + Episodes
                if (state.episodes.isNotEmpty()) {
                    item(key = "ep_header") {
                        Text(
                            text = "Episodes (${visibleEpisodes.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.foreground,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    if (state.seasons.size > 1) {
                        item(key = "season_chips") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(state.seasons, key = { it }) { seasonNum ->
                                    GlassChip(
                                        label = "Season $seasonNum",
                                        selected = state.selectedSeason == seasonNum,
                                        onClick = { onSelectSeason(seasonNum) },
                                    )
                                }
                            }
                        }
                    }
                    items(visibleEpisodes, key = { it.id }) { ep ->
                        val interaction = remember { MutableInteractionSource() }
                        GlassCard(
                            shape = GlassShapes.Card,
                            elevated = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .glassPressScale(interaction, 0.975f)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onPlay(ep.index) },
                                ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            ) {
                                val epImg = normalizeImageUrl(ep.posterUrl)
                                if (epImg != null) {
                                    AsyncImage(
                                        model = buildHeaderImageRequest(context, epImg, state.posterHeaders),
                                        contentDescription = ep.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(54.dp)
                                            .clip(GlassShapes.MiniThumb)
                                            .background(tokens.backgroundElevated),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(54.dp)
                                            .clip(GlassShapes.MiniThumb)
                                            .background(tokens.backgroundElevated),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (ep.subtitle.isNotBlank()) {
                                        Text(
                                            text = ep.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.foregroundMuted,
                                        )
                                    }
                                    if (!ep.description.isNullOrBlank()) {
                                        Text(
                                            text = ep.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.foregroundDim,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                GlassIconButton(
                                    onClick = { onDownload(ep.index) },
                                    contentDescription = stringResource(R.string.download),
                                    painter = painterResource(R.drawable.netflix_download),
                                    size = 34.dp,
                                    tint = tokens.foregroundMuted,
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_play_arrow_24),
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }

                // Recommendations
                if (state.recommendations.isNotEmpty()) {
                    item(key = "recs_header") {
                        Text(
                            text = stringResource(R.string.recommended),
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.foreground,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    item(key = "recs_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.recommendations, key = { it.id }) { card ->
                                PosterCard(
                                    title = card.title,
                                    posterUrl = card.posterUrl,
                                    subtitle = card.subtitle,
                                    badgeText = card.badgeText,
                                    progressFraction = card.progressFraction,
                                    onClick = { onOpenRecommendation(card) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Stream selection picker sheet (quality, language, and probed file size)
        GlassBottomSheetOverlay(
            visible = state.showDownloadPicker,
            onDismiss = onDismissDownloadPicker,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Select stream to download",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.foreground,
                        )
                        if (state.downloadTargetTitle.isNotBlank()) {
                            Text(
                                text = state.downloadTargetTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.foregroundMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (state.isLoadingDownloadStreams) {
                        CircularProgressIndicator(
                            color = tokens.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                when {
                    state.isLoadingDownloadStreams && state.downloadStreams.isEmpty() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        ) {
                            CircularProgressIndicator(
                                color = tokens.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = "Resolving streams, quality & file sizes…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.foregroundMuted,
                            )
                        }
                    }
                    state.downloadStreams.isEmpty() -> {
                        Text(
                            text = state.downloadStreamError ?: "No streams available to download.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.foregroundMuted,
                            modifier = Modifier.padding(vertical = 20.dp),
                        )
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                        ) {
                            items(
                                count = state.downloadStreams.size,
                                key = { idx -> state.downloadStreams[idx].id },
                            ) { idx ->
                                val option = state.downloadStreams[idx]
                                val interaction = remember { MutableInteractionSource() }
                                GlassCard(
                                    shape = GlassShapes.Card,
                                    elevated = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glassPressScale(interaction, 0.98f)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = { onConfirmDownloadStream(option) },
                                        ),
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        Text(
                                            text = option.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.foreground,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            StreamMetaBadge(option.qualityLabel, highlight = true)
                                            option.languageLabel?.let { lang ->
                                                StreamMetaBadge(lang, highlight = false)
                                            }
                                            option.sizeLabel?.let { sz ->
                                                StreamMetaBadge(sz, highlight = false)
                                            }
                                            if (option.source.isNotBlank() && !option.name.equals(option.source, ignoreCase = true)) {
                                                Text(
                                                    text = option.source,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.foregroundDim,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Confirmation dialog after user selects a stream to download
        if (state.confirmedDownloadTitle != null) {
            AlertDialog(
                onDismissRequest = onDismissDownloadConfirmation,
                containerColor = tokens.backgroundElevated,
                titleContentColor = tokens.foreground,
                textContentColor = tokens.foregroundMuted,
                title = {
                    Text(
                        text = "Download added",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = state.confirmedDownloadTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.foreground,
                        )
                        state.confirmedDownloadDetail?.takeIf { it.isNotBlank() }?.let { detail ->
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.foregroundMuted,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDismissDownloadConfirmation()
                            onOpenDownloads()
                        },
                    ) {
                        Text("Go to Downloads", color = tokens.accent, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissDownloadConfirmation) {
                        Text("Stay here", color = tokens.foregroundMuted)
                    }
                },
            )
        }
    }
}

@Composable
private fun StreamMetaBadge(
    label: String,
    highlight: Boolean,
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = Modifier
            .clip(GlassShapes.Pill)
            .background(
                if (highlight) tokens.accent.copy(alpha = 0.22f)
                else tokens.backgroundElevated.copy(alpha = 0.85f),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            color = if (highlight) tokens.accent else tokens.foregroundMuted,
            maxLines = 1,
        )
    }
}

private fun watchStateLabel(type: WatchType): String = when (type) {
    WatchType.NONE -> "Save"
    WatchType.WATCHING -> "Watching"
    WatchType.COMPLETED -> "Completed"
    WatchType.ONHOLD -> "On Hold"
    WatchType.DROPPED -> "Dropped"
    WatchType.PLANTOWATCH -> "Plan to Watch"
}

private fun normalizeImageUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
}

private fun buildHeaderImageRequest(
    context: android.content.Context,
    url: String,
    headers: Map<String, String>,
): ImageRequest {
    val netHeaders = NetworkHeaders.Builder().apply {
        set("User-Agent", USER_AGENT)
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) set(k, v)
        }
    }.build()
    return ImageRequest.Builder(context)
        .data(url)
        .httpHeaders(netHeaders)
        .build()
}
