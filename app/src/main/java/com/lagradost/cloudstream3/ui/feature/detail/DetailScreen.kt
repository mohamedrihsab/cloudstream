package com.lagradost.cloudstream3.ui.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.ui.APIRepository
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.components.GlassPillButton
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.utils.DataStoreHelper
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class EpisodeUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val posterUrl: String?,
    val data: String,
)

@Immutable
data class DetailUiState(
    val apiName: String = "",
    val url: String = "",
    val title: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val plot: String? = null,
    val meta: String = "",
    val isLoading: Boolean = true,
    val isBookmarked: Boolean = false,
    val error: String? = null,
    val episodes: ImmutableList<EpisodeUi> = persistentListOf(),
)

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
            isBookmarked = runCatching {
                DataStoreHelper.getResultWatchState(url.hashCode()) != WatchType.NONE
            }.getOrDefault(false),
        )
    )
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    var loadedResponse: LoadResponse? = null
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                val api = APIHolder.getApiFromNameNull(apiName) ?: return@withContext null
                APIRepository(api).load(url)
            }
            when (result) {
                is Resource.Success -> {
                    val data = result.value
                    loadedResponse = data
                    val eps = when (data) {
                        is TvSeriesLoadResponse -> data.episodes.mapIndexed { idx, ep: Episode ->
                            EpisodeUi(
                                id = "${data.url}_${idx}_${ep.data.hashCode()}",
                                title = ep.name ?: "Episode ${ep.episode ?: (idx + 1)}",
                                subtitle = listOfNotNull(
                                    ep.season?.let { "S$it" },
                                    ep.episode?.let { "E$it" },
                                    ep.runTime?.let { "${it}m" },
                                ).joinToString(" · "),
                                posterUrl = ep.posterUrl ?: data.posterUrl,
                                data = ep.data,
                            )
                        }.toImmutableList()
                        else -> persistentListOf()
                    }
                    val meta = listOfNotNull(
                        data.year?.toString(),
                        data.type.name,
                        data.duration?.let { "${it}m" },
                        apiName,
                    ).joinToString(" · ")
                    _state.update {
                        it.copy(
                            title = data.name,
                            posterUrl = data.posterUrl ?: it.posterUrl,
                            backdropUrl = data.backgroundPosterUrl ?: data.posterUrl ?: it.backdropUrl,
                            plot = data.plot,
                            meta = meta,
                            isLoading = false,
                            episodes = eps,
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

    fun toggleBookmark() {
        val current = _state.value
        val id = (loadedResponse?.url ?: current.url).hashCode()
        val next = !current.isBookmarked
        runCatching {
            if (next) {
                val tvType = loadedResponse?.type ?: com.lagradost.cloudstream3.TvType.Movie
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
                DataStoreHelper.setResultWatchState(id, WatchType.PLANTOWATCH.internalId)
            } else {
                DataStoreHelper.setResultWatchState(id, WatchType.NONE.internalId)
            }
        }
        _state.update { it.copy(isBookmarked = next) }
    }

    fun isMovie(): Boolean = loadedResponse is MovieLoadResponse
}

/**
 * Editorial Liquid Glass Detail / Results Screen.
 * Seamlessly bridges into CloudStream's full Media3 / FFmpeg / libass player for playback.
 */
@Composable
fun DetailScreen(
    state: DetailUiState,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenFullLegacyPlayer: () -> Unit,
    onPlayEpisode: (EpisodeUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current

    Box(modifier = modifier.fillMaxSize().background(tokens.background)) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp),
                ) {
                    AsyncImage(
                        model = state.backdropUrl ?: state.posterUrl,
                        contentDescription = state.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.45f),
                                    0.32f to Color.Transparent,
                                    0.85f to tokens.background.copy(alpha = 0.9f),
                                    1f to tokens.background,
                                ),
                            ),
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        GlassIconButton(
                            onClick = onBack,
                            contentDescription = stringResource(R.string.for_you_back),
                            painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                            size = 42.dp,
                            tint = Color.White,
                        )
                        GlassIconButton(
                            onClick = onToggleBookmark,
                            contentDescription = stringResource(R.string.library),
                            painter = painterResource(
                                if (state.isBookmarked) R.drawable.ic_baseline_bookmark_24 else R.drawable.ic_baseline_bookmark_border_24,
                            ),
                            active = state.isBookmarked,
                            size = 42.dp,
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        if (state.meta.isNotBlank()) {
                            Text(
                                text = state.meta,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent,
                            )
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

            item(key = "actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    GlassPillButton(
                        text = stringResource(R.string.play_movie_button),
                        onClick = onOpenFullLegacyPlayer,
                        primary = true,
                        height = 48.dp,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPillButton(
                        text = if (state.isBookmarked) "Saved" else "Save",
                        onClick = onToggleBookmark,
                        height = 48.dp,
                    )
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
                state.plot?.takeIf { it.isNotBlank() }?.let { plot ->
                    item(key = "plot") {
                        Text(
                            text = plot,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.foregroundMuted,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }

                if (state.episodes.isNotEmpty()) {
                    item(key = "ep_header") {
                        Text(
                            text = "Episodes (${state.episodes.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.foreground,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    items(state.episodes, key = { it.id }) { ep ->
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
                                    onClick = { onPlayEpisode(ep) },
                                ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            ) {
                                AsyncImage(
                                    model = ep.posterUrl,
                                    contentDescription = ep.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(86.dp)
                                        .height(54.dp)
                                        .clip(GlassShapes.MiniThumb)
                                        .background(tokens.backgroundElevated),
                                )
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
                                }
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
            }
        }
    }
}
