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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.components.liquidGlass
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.download.DOWNLOAD_ACTION_CANCEL_PENDING
import com.lagradost.cloudstream3.ui.download.DOWNLOAD_ACTION_DELETE_FILE
import com.lagradost.cloudstream3.ui.download.DOWNLOAD_ACTION_PAUSE_DOWNLOAD
import com.lagradost.cloudstream3.ui.download.DOWNLOAD_ACTION_PLAY_FILE
import com.lagradost.cloudstream3.ui.download.DOWNLOAD_ACTION_RESUME_DOWNLOAD
import com.lagradost.cloudstream3.ui.download.DownloadButtonSetup
import com.lagradost.cloudstream3.ui.download.DownloadClickEvent
import com.lagradost.cloudstream3.utils.DOWNLOAD_EPISODE_CACHE
import com.lagradost.cloudstream3.utils.DOWNLOAD_HEADER_CACHE
import com.lagradost.cloudstream3.utils.DataStore.getKey
import com.lagradost.cloudstream3.utils.DataStore.getKeys
import com.lagradost.cloudstream3.utils.downloader.DownloadObjects
import com.lagradost.cloudstream3.utils.downloader.DownloadQueueManager
import com.lagradost.cloudstream3.utils.downloader.VideoDownloadManager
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

enum class DownloadRowStatus {
    Downloading,
    Paused,
    Queued,
    Completed,
    Failed,
}

@Immutable
data class DownloadItemUi(
    val id: Int,
    val parentId: Int,
    val title: String,
    val apiName: String,
    val url: String,
    val posterUrl: String?,
    val subtitle: String,
    val status: DownloadRowStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val progressFraction: Float,
    val episode: Int,
    val season: Int?,
    val tvType: com.lagradost.cloudstream3.TvType,
    val metadata: DownloadObjects.DownloadEpisodeCached,
)

@Immutable
data class DownloadsUiState(
    val items: ImmutableList<DownloadItemUi> = persistentListOf(),
    val freeSpaceBytes: Long = 0L,
)

/**
 * Real Downloads ViewModel backed strictly by started, paused, queued, or completed download files.
 * Never lists un-downloaded metadata-only entries from DOWNLOAD_HEADER_CACHE.
 */
class DownloadsMviViewModel(
    private val appContext: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(DownloadsUiState())
    val state: StateFlow<DownloadsUiState> = _state.asStateFlow()

    private val onStatus: (Pair<Int, VideoDownloadManager.DownloadType>) -> Unit = { _ -> refresh() }
    private val onDelete: (Int) -> Unit = { _ -> refresh() }
    private val onProgress: (Triple<Int, Long, Long>) -> Unit = { (id, downloaded, total) ->
        _state.update { current ->
            val updated = current.items.map { item ->
                if (item.id != id) item else {
                    val safeTotal = if (total > 0L) total else item.totalBytes
                    val frac = if (safeTotal > 0L) (downloaded.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f) else item.progressFraction
                    item.copy(
                        bytesDownloaded = downloaded,
                        totalBytes = safeTotal,
                        progressFraction = frac,
                        status = if (safeTotal > 0L && downloaded >= safeTotal) DownloadRowStatus.Completed else DownloadRowStatus.Downloading,
                    )
                }
            }.toImmutableList()
            current.copy(items = updated)
        }
    }

    init {
        VideoDownloadManager.downloadStatusEvent += onStatus
        VideoDownloadManager.downloadDeleteEvent += onDelete
        VideoDownloadManager.downloadProgressEvent += onProgress
        refresh()
    }

    override fun onCleared() {
        VideoDownloadManager.downloadStatusEvent -= onStatus
        VideoDownloadManager.downloadDeleteEvent -= onDelete
        VideoDownloadManager.downloadProgressEvent -= onProgress
        super.onCleared()
    }

    fun refresh() {
        viewModelScope.launch {
            val (items, freeBytes) = withContext(Dispatchers.IO) {
                val headersById = runCatching {
                    appContext.getKeys(DOWNLOAD_HEADER_CACHE)
                        .mapNotNull { key -> appContext.getKey<DownloadObjects.DownloadHeaderCached>(key) }
                        .associateBy { it.id }
                }.getOrDefault(emptyMap())

                val episodeEntries = runCatching {
                    appContext.getKeys(DOWNLOAD_EPISODE_CACHE)
                        .mapNotNull { key -> appContext.getKey<DownloadObjects.DownloadEpisodeCached>(key) }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())

                val queuedIds = runCatching {
                    DownloadQueueManager.queue.value.map { it.id }.toSet()
                }.getOrDefault(emptySet())

                val knownInfoIds = runCatching {
                    appContext.getKeys(VideoDownloadManager.KEY_DOWNLOAD_INFO)
                        .mapNotNull { key -> key.substringAfterLast("/").toIntOrNull() }
                        .toSet()
                }.getOrDefault(emptySet())

                val realItems = mutableListOf<DownloadItemUi>()
                val seenIds = hashSetOf<Int>()

                for (ep in episodeEntries) {
                    val activeStatus = VideoDownloadManager.downloadStatus[ep.id]
                    val isQueued = ep.id in queuedIds
                    val hasInfoKey = ep.id in knownInfoIds
                    if (!hasInfoKey && activeStatus == null && !isQueued) continue

                    val info = if (hasInfoKey) {
                        runCatching { VideoDownloadManager.getDownloadFileInfo(appContext, ep.id) }.getOrNull()
                    } else {
                        null
                    }
                    val hasFile = info != null && info.fileLength > 1L

                    // STRICT filter: skip metadata-only cached pages with no real download file, active job, or queue item!
                    if (!hasFile && activeStatus == null && !isQueued) continue

                    val parent = headersById[ep.parentId]
                    val bytesDown = info?.fileLength ?: 0L
                    val total = info?.totalBytes ?: 0L
                    val status = when {
                        activeStatus == VideoDownloadManager.DownloadType.IsDownloading -> DownloadRowStatus.Downloading
                        activeStatus == VideoDownloadManager.DownloadType.IsPaused -> DownloadRowStatus.Paused
                        activeStatus == VideoDownloadManager.DownloadType.IsFailed -> DownloadRowStatus.Failed
                        isQueued || activeStatus == VideoDownloadManager.DownloadType.IsPending -> DownloadRowStatus.Queued
                        hasFile -> DownloadRowStatus.Completed
                        else -> continue
                    }
                    val progress = when {
                        status == DownloadRowStatus.Completed -> 1f
                        total > 0L -> (bytesDown.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    val displayTitle = listOfNotNull(
                        parent?.name ?: ep.name ?: "Download",
                        ep.season?.let { "S$it" },
                        if (ep.episode > 0) "E${ep.episode}" else null,
                    ).joinToString(" · ")

                    seenIds += ep.id
                    realItems += DownloadItemUi(
                        id = ep.id,
                        parentId = ep.parentId,
                        title = displayTitle,
                        apiName = parent?.apiName.orEmpty(),
                        url = parent?.url.orEmpty(),
                        posterUrl = ep.poster ?: parent?.poster,
                        subtitle = formatStatusLine(appContext, status, bytesDown, total),
                        status = status,
                        bytesDownloaded = bytesDown,
                        totalBytes = total,
                        progressFraction = progress,
                        episode = ep.episode,
                        season = ep.season,
                        tvType = parent?.type ?: com.lagradost.cloudstream3.TvType.Movie,
                        metadata = ep,
                    )
                }

                // Also surface queued items that haven't written an episode cache entry yet
                runCatching {
                    DownloadQueueManager.queue.value.forEach { wrapper ->
                        if (wrapper.id in seenIds) return@forEach
                        val qi = wrapper.downloadItem
                        val resumeEp = wrapper.resumePackage?.item?.ep
                        val title = listOfNotNull(
                            qi?.resultName ?: resumeEp?.mainName ?: "Queued download",
                            (qi?.episode?.season ?: resumeEp?.season)?.let { "S$it" },
                            (qi?.episode?.episode ?: resumeEp?.episode)?.takeIf { it > 0 }?.let { "E$it" },
                        ).joinToString(" · ")
                        val meta = DownloadObjects.DownloadEpisodeCached(
                            name = qi?.episode?.name ?: resumeEp?.name ?: title,
                            poster = qi?.resultPoster ?: resumeEp?.poster,
                            episode = qi?.episode?.episode ?: resumeEp?.episode ?: 0,
                            season = qi?.episode?.season ?: resumeEp?.season,
                            parentId = qi?.resultId ?: resumeEp?.parentId ?: wrapper.id,
                            score = null,
                            description = null,
                            cacheTime = System.currentTimeMillis(),
                            id = wrapper.id,
                        )
                        realItems += DownloadItemUi(
                            id = wrapper.id,
                            parentId = qi?.resultId ?: wrapper.id,
                            title = title,
                            apiName = qi?.apiName.orEmpty(),
                            url = qi?.resultUrl.orEmpty(),
                            posterUrl = qi?.resultPoster,
                            subtitle = "Queued",
                            status = DownloadRowStatus.Queued,
                            bytesDownloaded = 0L,
                            totalBytes = 0L,
                            progressFraction = 0f,
                            episode = qi?.episode?.episode ?: 0,
                            season = qi?.episode?.season,
                            tvType = qi?.resultType ?: com.lagradost.cloudstream3.TvType.Movie,
                            metadata = meta,
                        )
                    }
                }

                val free = runCatching { appContext.filesDir.usableSpace }.getOrDefault(0L)
                realItems.toImmutableList() to free
            }
            _state.update { it.copy(items = items, freeSpaceBytes = freeBytes) }
        }
    }

    fun playItem(item: DownloadItemUi) {
        DownloadButtonSetup.handleDownloadClick(
            DownloadClickEvent(DOWNLOAD_ACTION_PLAY_FILE, item.metadata),
        )
    }

    fun togglePauseResume(item: DownloadItemUi) {
        val action = when (item.status) {
            DownloadRowStatus.Downloading -> DOWNLOAD_ACTION_PAUSE_DOWNLOAD
            DownloadRowStatus.Paused, DownloadRowStatus.Failed -> DOWNLOAD_ACTION_RESUME_DOWNLOAD
            else -> return
        }
        DownloadButtonSetup.handleDownloadClick(DownloadClickEvent(action, item.metadata))
        refresh()
    }

    fun deleteOrCancel(item: DownloadItemUi) {
        val action = if (item.status == DownloadRowStatus.Queued) {
            DOWNLOAD_ACTION_CANCEL_PENDING
        } else {
            DOWNLOAD_ACTION_DELETE_FILE
        }
        DownloadButtonSetup.handleDownloadClick(DownloadClickEvent(action, item.metadata))
        refresh()
    }

    private fun formatStatusLine(
        context: Context,
        status: DownloadRowStatus,
        downloaded: Long,
        total: Long,
    ): String {
        val sizePart = when {
            total > 0L -> "${formatShortFileSize(context, downloaded)} / ${formatShortFileSize(context, total)}"
            downloaded > 0L -> formatShortFileSize(context, downloaded)
            else -> ""
        }
        val label = when (status) {
            DownloadRowStatus.Downloading -> "Downloading"
            DownloadRowStatus.Paused -> "Paused"
            DownloadRowStatus.Queued -> "Queued"
            DownloadRowStatus.Completed -> "Downloaded"
            DownloadRowStatus.Failed -> "Failed"
        }
        return if (sizePart.isNotBlank()) "$label · $sizePart" else label
    }
}

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    onPlay: (DownloadItemUi) -> Unit,
    onTogglePauseResume: (DownloadItemUi) -> Unit,
    onDeleteOrCancel: (DownloadItemUi) -> Unit,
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
                    text = if (state.items.isEmpty()) "No active downloads" else "${state.items.size} download(s)",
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
                    text = "Downloads you start or pause will appear here with offline playback controls.",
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
                            .glassPressScale(interaction, 0.98f)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = {
                                    if (item.status == DownloadRowStatus.Completed) onPlay(item)
                                    else if (item.url.isNotBlank()) onOpenDetail(item)
                                },
                            ),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (!item.posterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(80.dp)
                                            .clip(GlassShapes.MiniThumb)
                                            .background(tokens.backgroundElevated),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(80.dp)
                                            .clip(GlassShapes.MiniThumb)
                                            .background(tokens.backgroundElevated),
                                    )
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.foreground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.foregroundMuted,
                                        maxLines = 1,
                                    )
                                    if (item.status != DownloadRowStatus.Completed) {
                                        LinearProgressIndicator(
                                            progress = { item.progressFraction },
                                            color = tokens.accent,
                                            trackColor = tokens.backgroundElevated,
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(GlassShapes.Pill),
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (item.status == DownloadRowStatus.Completed) {
                                    GlassIconButton(
                                        onClick = { onPlay(item) },
                                        contentDescription = "Play offline",
                                        painter = painterResource(R.drawable.ic_baseline_play_arrow_24),
                                        size = 36.dp,
                                        tint = tokens.accent,
                                    )
                                }
                                if (item.status == DownloadRowStatus.Downloading ||
                                    item.status == DownloadRowStatus.Paused ||
                                    item.status == DownloadRowStatus.Failed
                                ) {
                                    GlassIconButton(
                                        onClick = { onTogglePauseResume(item) },
                                        contentDescription = if (item.status == DownloadRowStatus.Downloading) "Pause" else "Resume",
                                        painter = painterResource(
                                            if (item.status == DownloadRowStatus.Downloading) R.drawable.netflix_pause
                                            else R.drawable.ic_baseline_play_arrow_24,
                                        ),
                                        size = 36.dp,
                                        tint = tokens.foreground,
                                    )
                                }
                                GlassIconButton(
                                    onClick = { onDeleteOrCancel(item) },
                                    contentDescription = if (item.status == DownloadRowStatus.Queued) "Cancel" else "Delete",
                                    painter = painterResource(R.drawable.ic_baseline_delete_outline_24),
                                    size = 36.dp,
                                    tint = tokens.foregroundMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
