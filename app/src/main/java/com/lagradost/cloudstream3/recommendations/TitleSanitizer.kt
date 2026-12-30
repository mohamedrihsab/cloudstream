package com.lagradost.cloudstream3.recommendations

/**
 * Cleans noisy extension/provider titles into clean show/movie names for Search.
 *
 * Examples:
 * - "Mayan * Chapter - 1" -> "Mayan"
 * - "Harry Potter • S1" -> "Harry Potter"
 * - "Avengers: Infinity War - (Hindi Dub) HVEC MKV 1080p" -> "Avengers: Infinity War"
 */
object TitleSanitizer {

    private val bracketNoiseRegex = Regex("""[\(\[\{][^)\]}]*(?:hindi|tamil|telugu|malayalam|kannada|english|bengali|dub|sub|dual|multi|audio|hevc|hvec|x264|x265|h264|h265|10bit|mkv|mp4|avi|web-?dl|webrip|hdrip|bluray|brrip|hdr|1080p|720p|480p|360p|2160p|4k|uhd|esub|msub|aac|ac3|ddp|season|ep\b|episode|chapter|complete|full movie|\b\d{4}\b)[^)\]}]*[\)\]\}]""", RegexOption.IGNORE_CASE)

    // Cut everything after a decorative delimiter (•, *, |, —, –, or spaced dash) when followed by
    // season/chapter/episode/language/quality/codec tags.
    private val trailingDelimitedNoiseRegex = Regex(
        """\s*(?:[•*\|—–]|-\s*)\s*(?:s\d{1,2}(?:\s*[-–]\s*s?\d{1,2})?|season\s*\d+.*|chapter\s*[-–]?\s*\d+.*|ep(?:isode)?\s*\d+.*|\(.*|\[.*|(?:hindi|tamil|telugu|malayalam|kannada|english|dual|multi|dub|sub|hevc|hvec|mkv|mp4|1080p|720p|480p|2160p|4k|web-?dl|bluray|hdrip|x264|x265|aac|complete|full\s+movie).*)$""",
        RegexOption.IGNORE_CASE,
    )

    private val trailingUnpunctuatedNoiseRegex = Regex(
        """\s+(?:s\d{1,2}(?:\s*e\d{1,3})?(?:\s*[-–]\s*s?\d{1,2})?|season\s*\d+(?:\s*[-–]\s*\d+)?|chapter\s*[-–]?\s*\d+|ep(?:isode)?\s*\d+|dual\s+audio|multi\s+audio|hindi\s+dub(?:bed)?|tamil\s+dub(?:bed)?|telugu\s+dub(?:bed)?|eng(?:lish)?\s+dub(?:bed)?|dub(?:bed)?|sub(?:bed)?|esubs?|msubs?|hevc|hvec|x264|x265|h\.?264|h\.?265|10bit|mkv|mp4|avi|web-?dl|webrip|hdrip|brrip|bluray|bdrip|dvdrip|hdts|camrip|hdr10?|uhd|2160p|1440p|1080p|720p|480p|360p|4k|aac|ac3|ddp?5\.?1|atmos|complete|full\s+movie)\b.*$""",
        RegexOption.IGNORE_CASE,
    )

    private val trailingSeparatorsRegex = Regex("""[\s•*|\-–—:]+$""")
    private val multiSpaceRegex = Regex("""\s{2,}""")

    fun cleanForSearch(raw: String): String {
        val original = raw.trim()
        if (original.isEmpty()) return ""

        var s = original
        // Strip bracketed language/quality/year noise first
        s = bracketNoiseRegex.replace(s, " ")
        // Strip trailing noise after delimiters like •, *, |, -
        s = trailingDelimitedNoiseRegex.replace(s, "")
        // Strip remaining unpunctuated trailing noise tokens
        s = trailingUnpunctuatedNoiseRegex.replace(s, "")
        // Tidy dangling separators and extra whitespace
        s = trailingSeparatorsRegex.replace(s, "")
        s = multiSpaceRegex.replace(s, " ").trim()

        // Guard against stripping the entire title on unusual single-token names
        return if (s.length >= 2) s else original
    }
}
