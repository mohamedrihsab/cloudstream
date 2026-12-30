package com.lagradost.cloudstream3.ui.player

/**
 * Pure-Kotlin helper to detect mislabeled HLS/DASH stream URLs (including base64-encoded path
 * segments such as `/stream/bTN1OC80MS8...` that decode to `m3u8/.../1080p.m3u8?id=`).
 *
 * Avoids android.util.Base64 and java.util.Base64 so it works across all Android API levels
 * and standard JVM unit tests without stubbing.
 */
object MediaMimeResolver {
    private val BASE64_TABLE = IntArray(128) { -1 }.apply {
        for (i in 0..25) {
            this['A'.code + i] = i
            this['a'.code + i] = i + 26
        }
        for (i in 0..9) {
            this['0'.code + i] = i + 52
        }
        this['+'.code] = 62
        this['-'.code] = 62
        this['/'.code] = 63
        this['_'.code] = 63
    }

    fun isLikelyHlsUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (
            lower.contains(".m3u8") ||
            lower.contains("getm3u8") ||
            lower.contains("/m3u8/") ||
            lower.contains("m3u8?") ||
            lower.contains("/hls/") ||
            lower.contains("format=m3u8") ||
            lower.contains("mime=application/x-mpegurl") ||
            lower.contains("mime=application/vnd.apple.mpegurl")
        ) {
            return true
        }

        // Check path and query segments for base64-encoded ".m3u8" or "m3u8/" pointers
        val withoutScheme = url.substringAfter("://", url)
        val segments = withoutScheme.split('/', '?', '&', '=', '#', ';')
        for (segment in segments) {
            if (segment.length < 12) continue
            val decoded = decodeBase64Safe(segment)?.lowercase() ?: continue
            if (decoded.contains(".m3u8") || decoded.contains("m3u8/") || decoded.contains("/hls/")) {
                return true
            }
        }
        return false
    }

    fun isLikelyDashUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".mpd") || lower.contains("format=mpd") || lower.contains("/dash/")
    }

    internal fun decodeBase64Safe(input: String): String? {
        val trimmed = input.trimEnd('=')
        if (trimmed.length < 8) return null
        val out = ByteArray((trimmed.length * 3) / 4)
        var outIndex = 0
        var buffer = 0
        var bits = 0
        for (ch in trimmed) {
            val code = ch.code
            if (code >= 128) return null
            val value = BASE64_TABLE[code]
            if (value < 0) return null
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                if (outIndex >= out.size) return null
                out[outIndex++] = ((buffer shr bits) and 0xFF).toByte()
            }
        }
        if (outIndex == 0) return null
        // Reject binary garbage — decoded HLS paths are printable ASCII
        for (i in 0 until outIndex) {
            val b = out[i].toInt() and 0xFF
            if (b < 0x20 || b > 0x7E) return null
        }
        return String(out, 0, outIndex, Charsets.US_ASCII)
    }
}
