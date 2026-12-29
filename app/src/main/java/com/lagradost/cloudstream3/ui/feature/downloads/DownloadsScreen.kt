package com.lagradost.cloudstream3.ui.feature.downloads

import android.content.Context
import android.text.format.Formatter.formatShortFileSize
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.liquidGlass
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.utils.DOWNLOAD_HEADER_CACHE
import com.lagradost.cloudstream3.utils.downloader.DownloadObjects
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
data class DownloadItemUi(
    val id: Int,
    val title: String,
    val apiName: String,
    val url: String,
    val posterUrl: String?,
    val subtitle: String,
    val progressFraction: Float,
)

@Immutable
data class DownloadsUiState(
    val items: ImmutableList<DownloadItemUi> = persistentListOf(),
    val freeSpaceBytes: Long = 0L,
)

class DownloadsMviViewModel(
    private val appContext: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(DownloadsUiState())
    val state: StateFlow<DownloadsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val (items, freeBytes) = withContext(Dispatchers.IO) {
                val keys = runCatching {
                    com.lagradost.cloudstream3.utils.DataStore.run { appContext.getKeys(DOWNLOAD_HEADER_CACHE) }
                }.getOrNull().orEmpty()
                val headers = keys.mapNotNull { key ->
                    runCatching {
                        com.lagradost.cloudstream3.utils.DataStore.run {
                            appContext.getKey<DownloadObjects.DownloadHeaderCached>(key)
                        }
                    }.getOrNull()
                }.map { h ->
                    DownloadItemUi(
                        id = h.id,
                        title = h.name,
                        apiName = h.apiName,
                        url = h.url,
                        posterUrl = h.poster,
                        subtitle = h.type.name,
                        progressFraction = 1f,
                    )
                }.toImmutableList()
                val free = runCatching { appContext.filesDir.usableSpace }.getOrDefault(0L)
                headers to free
            }
            _state.update { it.copy(items = items, freeSpaceBytes = freeBytes) }
        }
    }
}

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    onOpenDetail: (DownloadItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    val freeText = remember(state.freeSpaceBytes, context) {
        if (state.freeSpaceBytes > 0L) formatShortFileSize(context, state.freeSpaceBytes) else ""
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.title_downloads),
                    style = MaterialTheme.typography.displaySmall,
                    color = tokens.foreground,
                )
                Text(
                    text = "${state.items.size} cached titles",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.foregroundMuted,
                )
            }
            if (freeText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .liquidGlass(shape = GlassShapes.Pill, elevated = false, useLens = false)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "$freeText free",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = tokens.foreground,
                    )
                }
            }
        }

        if (state.items.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Text(
                    text = "Offline movies and episodes you save will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.foregroundMuted,
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 112.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(state.items, key = { it.id }) { item ->
                    val interaction = remember { MutableInteractionSource() }
                    GlassCard(
                        shape = GlassShapes.CardLarge,
                        elevated = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPressScale(interaction, 0.975f)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onOpenDetail(item) },
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        ) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(82.dp)
                                    .clip(GlassShapes.MiniThumb)
                                    .background(tokens.backgroundElevated),
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${item.subtitle} · ${item.apiName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.foregroundMuted,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(GlassShapes.Pill)
                                        .background(tokens.foreground.copy(alpha = 0.14f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(item.progressFraction.coerceIn(0f, 1f))
                                            .height(4.dp)
                                            .clip(GlassShapes.Pill)
                                            .background(tokens.accent),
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
