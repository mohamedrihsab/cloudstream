package com.lagradost.cloudstream3.ui.feature.detail

import com.lagradost.cloudstream3.ui.player.MediaMimeResolver
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.getQualityFromName
import java.util.Locale

/**
 * Pure-Kotlin helpers to format stream quality, language hints, and file sizes
 * inside the Download Stream Picker.
 */
object StreamMetadataHelper {

    private val languagePatterns: List<Pair<Regex, String>> = listOf(
        Regex("\\bdual[\\s._-]*audio\\b", RegexOption.IGNORE_CASE) to "Dual Audio",
        Regex("\\bmulti[\\s._-]*audio\\b", RegexOption.IGNORE_CASE) to "Multi Audio",
        Regex("\\b(english|eng)\\b", RegexOption.IGNORE_CASE) to "English",
        Regex("\\b(hindi|hin)\\b", RegexOption.IGNORE_CASE) to "Hindi",
        Regex("\\b(tamil|tam)\\b", RegexOption.IGNORE_CASE) to "Tamil",
        Regex("\\b(telugu|tel)\\b", RegexOption.IGNORE_CASE) to "Telugu",
        Regex("\\b(malayalam|mal)\\b", RegexOption.IGNORE_CASE) to "Malayalam",
        Regex("\\b(kannada|kan)\\b", RegexOption.IGNORE_CASE) to "Kannada",
        Regex("\\b(bengali|ben|bangla)\\b", RegexOption.IGNORE_CASE) to "Bengali",
        Regex("\\b(japanese|jpn|jap)\\b", RegexOption.IGNORE_CASE) to "Japanese",
        Regex("\\b(korean|kor)\\b", RegexOption.IGNORE_CASE) to "Korean",
        Regex("\\b(spanish|spa|latino|castellano)\\b", RegexOption.IGNORE_CASE) to "Spanish",
        Regex("\\b(french|fre|vf|vostfr)\\b", RegexOption.IGNORE_CASE) to "French",
        Regex("\\b(arabic|ara)\\b", RegexOption.IGNORE_CASE) to "Arabic",
        Regex("\\b(russian|rus)\\b", RegexOption.IGNORE_CASE) to "Russian",
        Regex("\\b(italian|ita)\\b", RegexOption.IGNORE_CASE) to "Italian",
        Regex("\\b(german|ger|deu)\\b", RegexOption.IGNORE_CASE) to "German",
        Regex("\\b(portuguese|por|dublado|legendado)\\b", RegexOption.IGNORE_CASE) to "Portuguese",
        Regex("\\b(turkish|tur)\\b", RegexOption.IGNORE_CASE) to "Turkish",
        Regex("\\b(indonesian|indo|id)\\b", RegexOption.IGNORE_CASE) to "Indonesian",
        Regex("\\bdub(bed)?\\b", RegexOption.IGNORE_CASE) to "Dub",
        Regex("\\bsub(bed|s)?\\b", RegexOption.IGNORE_CASE) to "Sub",
    )

    fun formatQualityLabel(link: ExtractorLink): String {
        if (link.quality > 0) {
            return when {
                link.quality >= 2160 -> "4K"
                link.quality >= 1440 -> "1440p"
                else -> "${link.quality}p"
            }
        }
        val inferred = getQualityFromName(link.name)
        return when {
            inferred >= 2160 -> "4K"
            inferred > 0 -> "${inferred}p"
            else -> "Auto"
        }
    }

    fun detectLanguageLabel(name: String, source: String, audioTrackLangs: List<String> = emptyList()): String? {
        val trackLabels = audioTrackLangs.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct()
        if (trackLabels.size > 1) return trackLabels.take(2).joinToString(" / ")
        if (trackLabels.size == 1) return trackLabels.first()

        val text = "$name $source"
        val hits = linkedSetOf<String>()
        for ((regex, label) in languagePatterns) {
            if (regex.containsMatchIn(text)) {
                hits += label
                if (hits.size >= 2) break
            }
        }
        return if (hits.isEmpty()) null else hits.joinToString(" · ")
    }

    fun initialSizeLabel(link: ExtractorLink): String? = when {
        link.type == ExtractorLinkType.M3U8 || MediaMimeResolver.isLikelyHlsUrl(link.url) -> "HLS stream"
        link.type == ExtractorLinkType.DASH || MediaMimeResolver.isLikelyDashUrl(link.url) -> "DASH stream"
        link.type == ExtractorLinkType.TORRENT || link.type == ExtractorLinkType.MAGNET -> "Torrent"
        else -> null
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
