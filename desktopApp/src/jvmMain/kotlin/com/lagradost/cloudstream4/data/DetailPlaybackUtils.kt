package com.lagradost.cloudstream4.data

import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink

object DetailPlaybackUtils {

    fun extractEpisodesByDub(loadResponse: LoadResponse?): Map<DubStatus, List<Episode>> = when (loadResponse) {
        is TvSeriesLoadResponse -> {
            if (loadResponse.episodes.isEmpty()) emptyMap()
            else mapOf(DubStatus.None to loadResponse.episodes)
        }
        is AnimeLoadResponse -> {
            loadResponse.episodes.filterValues { it.isNotEmpty() }
        }
        else -> emptyMap()
    }

    fun episodeKey(ep: Episode): String = "S${ep.season ?: 0}E${ep.episode ?: 0}"

    fun filterEpisodes(
        episodes: List<Episode>,
        selectedSeason: Int?,
        query: String,
    ): List<Episode> {
        val seasonFiltered = if (selectedSeason == null) {
            episodes
        } else {
            episodes.filter { it.season == selectedSeason }
        }
        val q = query.trim()
        if (q.isEmpty()) return seasonFiltered
        val numQuery = q.toIntOrNull()
        return seasonFiltered.filter { ep ->
            (numQuery != null && ep.episode == numQuery) ||
                ep.name?.contains(q, ignoreCase = true) == true ||
                ep.description?.contains(q, ignoreCase = true) == true ||
                episodeKey(ep).contains(q, ignoreCase = true)
        }
    }

    fun findNextUnwatchedEpisode(
        episodes: List<Episode>,
        watchedKeys: Set<String>,
    ): Episode? {
        if (episodes.isEmpty()) return null
        return episodes.firstOrNull { episodeKey(it) !in watchedKeys } ?: episodes.firstOrNull()
    }

    fun episodeKeysUpTo(
        episodes: List<Episode>,
        target: Episode,
    ): List<String> {
        val targetKey = episodeKey(target)
        val idx = episodes.indexOfFirst { it === target || (it.data == target.data && episodeKey(it) == targetKey) }
        if (idx < 0) return listOf(targetKey)
        return episodes.take(idx + 1).map(::episodeKey).distinct()
    }

    fun sortLinksByQuality(links: List<ExtractorLink>): List<ExtractorLink> {
        return links.sortedWith(
            compareByDescending<ExtractorLink> { it.quality }
                .thenBy { if (it.url.contains(".m3u8", ignoreCase = true)) 1 else 0 }
                .thenBy { it.source.lowercase() }
                .thenBy { it.name.lowercase() },
        )
    }

    fun formatDurationHms(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val h = clamped / 3600L
        val m = (clamped % 3600L) / 60L
        val s = clamped % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
