package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.DesktopDownloadManager
import com.lagradost.cloudstream4.data.DesktopSubtitleSearch
import com.lagradost.cloudstream4.data.DetailPlaybackUtils
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.data.OnlineSubtitleResult
import com.lagradost.cloudstream4.player.ExternalPlayerLauncher
import com.lagradost.cloudstream4.player.PlaybackRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailEpisodesControls(
    totalCount: Int,
    filteredCount: Int,
    availableDubs: List<DubStatus>,
    selectedDub: DubStatus?,
    seasons: List<Int>,
    selectedSeason: Int?,
    episodeQuery: String,
    onSelectDub: (DubStatus) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenBatchDownload: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (filteredCount == totalCount) "Episodes ($totalCount)" else "Episodes ($filteredCount / $totalCount)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            BlackButton(
                text = "Batch Download",
                onClick = onOpenBatchDownload,
            )
        }

        if (availableDubs.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                availableDubs.forEach { dub ->
                    val label = when (dub) {
                        DubStatus.Subbed -> "Subbed"
                        DubStatus.Dubbed -> "Dubbed"
                        DubStatus.None -> "Default"
                    }
                    WhiteFilterChip(
                        selected = selectedDub == dub,
                        label = label,
                        onClick = { onSelectDub(dub) },
                    )
                }
            }
        }

        if (seasons.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(seasons, key = { it }) { seasonNum ->
                    WhiteFilterChip(
                        selected = selectedSeason == seasonNum,
                        label = "Season $seasonNum",
                        onClick = { onSelectSeason(seasonNum) },
                    )
                }
            }
        }

        if (totalCount > 4 || episodeQuery.isNotEmpty()) {
            BlackTextField(
                value = episodeQuery,
                placeHolder = "Filter episodes by number, title, or keyword...",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                onValueChange = onQueryChange,
            )
        }
    }
}

@Composable
fun OnlineSubtitlesDialog(
    initialTitle: String,
    isSeries: Boolean,
    season: Int?,
    episode: Int?,
    year: Int?,
    imdbHint: String?,
    onSelectedSubtitlePath: (path: String, label: String) -> Unit,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
) {
    var query by remember { mutableStateOf(initialTitle) }
    var searching by remember { mutableStateOf(true) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<OnlineSubtitleResult>>(emptyList()) }
    var searchNonce by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(searchNonce) {
        searching = true
        errorMessage = null
        val res = DesktopSubtitleSearch.searchSubtitles(
            query = query,
            isSeries = isSeries,
            season = season,
            episode = episode,
            year = year,
            imdbIdHint = imdbHint,
        )
        searching = false
        res.onSuccess { results = it }
        res.onFailure { errorMessage = it.message ?: "Subtitle lookup failed" }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("Online Subtitles", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.width(560.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BlackTextField(
                        value = query,
                        placeHolder = "Title or IMDb ID (tt...)",
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        onValueChange = { query = it },
                    )
                    WhiteButton(
                        text = "Search",
                        onClick = { searchNonce++ },
                    )
                }

                when {
                    searching -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Searching OpenSubtitles...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    errorMessage != null -> {
                        Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    results.isEmpty() -> {
                        Text(
                            "No online subtitles matched. Try entering an IMDb ID (e.g. tt1234567) or English title.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(results.take(40), key = { idx, it -> "${idx}_${it.source}::${it.id}::${it.downloadUrl}" }) { _, item ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        StatusPill(item.language.uppercase())
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.releaseName,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = item.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        WhiteButton(
                                            text = if (downloadingId == item.id) "Saving..." else "Use",
                                            onClick = {
                                                if (downloadingId != null) return@WhiteButton
                                                downloadingId = item.id
                                                scope.launch {
                                                    val dl = DesktopSubtitleSearch.downloadToCache(item)
                                                    downloadingId = null
                                                    dl.onSuccess { file ->
                                                        onSelectedSubtitlePath(
                                                            file.absolutePath,
                                                            "${item.language.uppercase()}: ${item.releaseName}",
                                                        )
                                                        onNotify("Subtitle ready: ${file.name}")
                                                        onDismiss()
                                                    }.onFailure { err ->
                                                        onNotify("Subtitle download error: ${err.message}")
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { BlackButton(text = "Close", onClick = onDismiss) },
    )
}

@Composable
fun BatchDownloadDialog(
    seriesTitle: String,
    provider: MainAPI,
    episodes: List<Episode>,
    watchedKeys: Set<String>,
    downloadManager: DesktopDownloadManager,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val selectedStates = remember(episodes) {
        mutableStateMapOf<String, Boolean>().apply {
            episodes.forEach { ep ->
                val k = DetailPlaybackUtils.episodeKey(ep)
                put(k, k !in watchedKeys)
            }
        }
    }
    var extractingJob by remember { mutableStateOf<Job?>(null) }
    var progressDone by remember { mutableStateOf(0) }
    var progressTotal by remember { mutableStateOf(0) }
    var queuedCount by remember { mutableStateOf(0) }
    var statusText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val selectedEpisodes = remember(episodes, selectedStates.toMap()) {
        episodes.filter { selectedStates[DetailPlaybackUtils.episodeKey(it)] == true }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = {
            if (extractingJob == null) onDismiss()
        },
        title = { Text("Batch Download Episodes") },
        text = {
            Column(
                modifier = Modifier.width(520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlackButton(
                        text = "Select Unwatched",
                        onClick = {
                            episodes.forEach { ep ->
                                val k = DetailPlaybackUtils.episodeKey(ep)
                                selectedStates[k] = k !in watchedKeys
                            }
                        },
                    )
                    BlackButton(
                        text = "Select All (${episodes.size})",
                        onClick = {
                            episodes.forEach { ep -> selectedStates[DetailPlaybackUtils.episodeKey(ep)] = true }
                        },
                    )
                    BlackButton(
                        text = "Clear",
                        onClick = {
                            episodes.forEach { ep -> selectedStates[DetailPlaybackUtils.episodeKey(ep)] = false }
                        },
                    )
                }

                if (extractingJob != null && progressTotal > 0) {
                    LinearProgressIndicator(
                        progress = { progressDone.toFloat() / progressTotal.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                    )
                    Text(
                        text = statusText ?: "Queued $queuedCount/$progressDone of $progressTotal...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(episodes, key = { idx, it -> "${idx}_${DetailPlaybackUtils.episodeKey(it)}_${it.data.hashCode()}" }) { _, ep ->
                        val key = DetailPlaybackUtils.episodeKey(ep)
                        val checked = selectedStates[key] == true
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = extractingJob == null,
                                    onCheckedChange = { selectedStates[key] = it },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$key${ep.name?.let { ": $it" }.orEmpty()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (extractingJob == null) {
                WhiteButton(
                    text = "Queue ${selectedEpisodes.size} Episode(s)",
                    onClick = {
                        if (selectedEpisodes.isEmpty()) return@WhiteButton
                        progressDone = 0
                        progressTotal = selectedEpisodes.size
                        queuedCount = 0
                        extractingJob = scope.launch {
                            try {
                                for (ep in selectedEpisodes) {
                                    val epKey = DetailPlaybackUtils.episodeKey(ep)
                                    val epLabel = "$seriesTitle - $epKey"
                                    statusText = "Extracting $epKey..."
                                    val links = withContext(Dispatchers.IO) {
                                        val collected = mutableListOf<ExtractorLink>()
                                        runCatching {
                                            provider.loadLinks(
                                                data = ep.data,
                                                isCasting = false,
                                                subtitleCallback = {},
                                                callback = { link -> collected += link },
                                            )
                                        }
                                        DetailPlaybackUtils.sortLinksByQuality(collected)
                                    }
                                    val best = links.firstOrNull()
                                    if (best != null) {
                                        val headers = buildMap {
                                            putAll(best.headers)
                                            if (best.referer.isNotBlank()) put("Referer", best.referer)
                                        }
                                        downloadManager.enqueue(title = epLabel, url = best.url, headers = headers)
                                        queuedCount++
                                    }
                                    progressDone++
                                }
                                onNotify("Queued $queuedCount of $progressTotal episode downloads")
                                onDismiss()
                            } catch (ce: CancellationException) {
                                throw ce
                            } finally {
                                extractingJob = null
                            }
                        }
                    },
                )
            } else {
                BlackButton(
                    text = "Stop",
                    onClick = {
                        extractingJob?.cancel()
                        extractingJob = null
                    },
                )
            }
        },
        dismissButton = {
            if (extractingJob == null) {
                BlackButton(text = "Cancel", onClick = onDismiss)
            }
        },
    )
}

fun launchDesktopPlayerWithTracking(
    request: PlaybackRequest,
    desktopPrefs: DesktopPreferences,
    libraryStore: LibraryStore,
    tasteStore: LocalTasteStore?,
    itemId: String,
    episodeKey: String?,
    title: String,
    url: String,
    apiName: String,
    typeName: String,
    language: String,
    posterUrl: String?,
    onNotify: (String) -> Unit,
): Result<String> {
    return ExternalPlayerLauncher.launch(
        request = request,
        prefs = desktopPrefs,
        onProgress = { update ->
            libraryStore.updatePlaybackProgress(
                itemId = itemId,
                episodeKey = episodeKey,
                positionSeconds = update.positionSeconds,
                durationSeconds = update.durationSeconds,
            )
        },
        onFinished = { finalUpdate ->
            if (finalUpdate != null && finalUpdate.positionSeconds > 0L) {
                libraryStore.updatePlaybackProgress(
                    itemId = itemId,
                    episodeKey = episodeKey,
                    positionSeconds = finalUpdate.positionSeconds,
                    durationSeconds = finalUpdate.durationSeconds,
                )
                tasteStore?.recordPlaybackEngagement(
                    itemId = itemId,
                    title = title,
                    url = url,
                    apiName = apiName,
                    type = typeName,
                    language = language,
                    posterUrl = posterUrl,
                    positionSeconds = finalUpdate.positionSeconds,
                    durationSeconds = finalUpdate.durationSeconds,
                    paused = desktopPrefs.pauseTasteLearning.get(),
                )
            }
        },
    )
        .onSuccess { onNotify(it) }
        .onFailure { onNotify("Playback error: ${it.message}") }
}
