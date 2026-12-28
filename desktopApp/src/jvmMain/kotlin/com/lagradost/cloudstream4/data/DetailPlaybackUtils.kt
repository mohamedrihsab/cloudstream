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

data class StreamMetadata(
    val qualityLabel: String,
    val languages: List<String>,
    val codecs: List<String>,
    val container: String,
    val sizeHint: String?,
)

object StreamMetadataParser {
    private val languageRules: List<Pair<Regex, String>> = listOf(
        Regex("""\bmulti[\s._-]*(?:audio|lang|sub)?\b""", RegexOption.IGNORE_CASE) to "Multi-Audio",
        Regex("""\bdual[\s._-]*(?:audio|lang)?\b""", RegexOption.IGNORE_CASE) to "Dual-Audio",
        Regex("""\b(?:eng|english)\b""", RegexOption.IGNORE_CASE) to "English",
        Regex("""\b(?:hin|hindi)\b""", RegexOption.IGNORE_CASE) to "Hindi",
        Regex("""\b(?:tam|tamil)\b""", RegexOption.IGNORE_CASE) to "Tamil",
        Regex("""\b(?:tel|telugu)\b""", RegexOption.IGNORE_CASE) to "Telugu",
        Regex("""\b(?:mal|malayalam)\b""", RegexOption.IGNORE_CASE) to "Malayalam",
        Regex("""\b(?:kan|kannada)\b""", RegexOption.IGNORE_CASE) to "Kannada",
        Regex("""\b(?:jpn|jap|japanese)\b""", RegexOption.IGNORE_CASE) to "Japanese",
        Regex("""\b(?:kor|korean)\b""", RegexOption.IGNORE_CASE) to "Korean",
        Regex("""\b(?:spa|esp|spanish|latino|castellano)\b""", RegexOption.IGNORE_CASE) to "Spanish",
        Regex("""\b(?:fre|fra|french|vostfr)\b""", RegexOption.IGNORE_CASE) to "French",
        Regex("""\b(?:ger|deu|german)\b""", RegexOption.IGNORE_CASE) to "German",
        Regex("""\b(?:ita|italian)\b""", RegexOption.IGNORE_CASE) to "Italian",
        Regex("""\b(?:por|portuguese|dublado|legendado)\b""", RegexOption.IGNORE_CASE) to "Portuguese",
        Regex("""\b(?:rus|russian)\b""", RegexOption.IGNORE_CASE) to "Russian",
        Regex("""\b(?:ara|arabic)\b""", RegexOption.IGNORE_CASE) to "Arabic",
        Regex("""\b(?:tur|turkish)\b""", RegexOption.IGNORE_CASE) to "Turkish",
        Regex("""\b(?:chi|zho|chinese|mandarin)\b""", RegexOption.IGNORE_CASE) to "Chinese",
        Regex("""\b(?:ind|indonesian)\b""", RegexOption.IGNORE_CASE) to "Indonesian",
        Regex("""\bsub(?:bed|titles?)?\b""", RegexOption.IGNORE_CASE) to "Subbed",
        Regex("""\bdub(?:bed)?\b""", RegexOption.IGNORE_CASE) to "Dubbed",
    )

    private val codecRules: List<Pair<Regex, String>> = listOf(
        Regex("""\b(?:x265|h\.?265|hevc)\b""", RegexOption.IGNORE_CASE) to "HEVC",
        Regex("""\b(?:x264|h\.?264|avc)\b""", RegexOption.IGNORE_CASE) to "AVC",
        Regex("""\bav1\b""", RegexOption.IGNORE_CASE) to "AV1",
        Regex("""\b10[\s._-]*bit\b""", RegexOption.IGNORE_CASE) to "10-bit",
        Regex("""\b(?:dolby[\s._-]*vision|dovi|\bdv\b)\b""", RegexOption.IGNORE_CASE) to "Dolby Vision",
        Regex("""\bhdr10\+?\b""", RegexOption.IGNORE_CASE) to "HDR10",
        Regex("""\bhdr\b""", RegexOption.IGNORE_CASE) to "HDR",
        Regex("""\b(?:atmos|ddp?5\.1|eac3|ac3)\b""", RegexOption.IGNORE_CASE) to "Surround",
        Regex("""\baac\b""", RegexOption.IGNORE_CASE) to "AAC",
        Regex("""\bflac\b""", RegexOption.IGNORE_CASE) to "FLAC",
        Regex("""\bdts\b""", RegexOption.IGNORE_CASE) to "DTS",
    )

    private val sizeRegex = Regex("""\b(\d+(?:\.\d+)?\s*(?:GB|MB|GiB|MiB))\b""", RegexOption.IGNORE_CASE)

    fun parse(link: ExtractorLink): StreamMetadata {
        val text = "${link.source} ${link.name}"
        val qualityLabel = when {
            link.quality >= 2160 -> "4K 2160p"
            link.quality > 0 -> "${link.quality}p"
            text.contains("2160", ignoreCase = true) || text.contains("4K", ignoreCase = true) -> "4K 2160p"
            text.contains("1080", ignoreCase = true) -> "1080p"
            text.contains("720", ignoreCase = true) -> "720p"
            text.contains("480", ignoreCase = true) -> "480p"
            else -> "Auto"
        }

        val languages = languageRules
            .filter { (regex, _) -> regex.containsMatchIn(text) }
            .map { it.second }
            .distinct()

        val codecs = codecRules
            .filter { (regex, _) -> regex.containsMatchIn(text) }
            .map { it.second }
            .distinct()

        val lowerUrl = link.url.lowercase()
        val container = when {
            lowerUrl.contains(".m3u8") -> "HLS"
            lowerUrl.contains(".mpd") -> "DASH"
            lowerUrl.contains(".mkv") -> "MKV"
            lowerUrl.contains(".mp4") -> "MP4"
            lowerUrl.contains(".webm") -> "WEBM"
            else -> link.type.name
        }

        val sizeHint = sizeRegex.find(link.name)?.groupValues?.getOrNull(1)?.uppercase()

        return StreamMetadata(
            qualityLabel = qualityLabel,
            languages = languages,
            codecs = codecs,
            container = container,
            sizeHint = sizeHint,
        )
    }
}

