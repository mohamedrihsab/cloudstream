package com.lagradost.cloudstream4.player

import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink

data class InbuiltPlaybackSession(
    val title: String,
    val subtitle: String? = null,
    val itemId: String,
    val detailUrl: String,
    val apiName: String,
    val typeName: String,
    val language: String,
    val posterUrl: String?,
    val links: List<ExtractorLink>,
    val initialLinkIndex: Int = 0,
    val providerSubtitles: List<SubtitleFile> = emptyList(),
    val initialOnlineSubtitlePath: String? = null,
    val initialOnlineSubtitleLabel: String? = null,
    val startPositionSeconds: Long = 0L,
    val episodes: List<Episode> = emptyList(),
    val currentEpisodeIndex: Int = -1,
    val isSeries: Boolean = false,
    val year: Int? = null,
    val onExtractEpisodeLinks: (suspend (Episode) -> Pair<List<ExtractorLink>, List<SubtitleFile>>)? = null,
)
