@file:Suppress("unused", "UNUSED_PARAMETER")

package android.net

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

open class Uri private constructor(private val raw: String) {
    private val parsed: URI? = runCatching { URI(raw) }.getOrNull()

    open fun getScheme(): String? = parsed?.scheme ?: raw.substringBefore("://", "").takeIf { it.isNotEmpty() && raw.contains("://") }
    open fun getAuthority(): String? = parsed?.rawAuthority
    open fun getHost(): String? = parsed?.host
    open fun getPort(): Int = parsed?.port ?: -1
    open fun getPath(): String? = parsed?.path
    open fun getEncodedPath(): String? = parsed?.rawPath
    open fun getQuery(): String? = parsed?.query ?: rawQueryFallback()?.let { decode(it) }
    open fun getEncodedQuery(): String? = parsed?.rawQuery ?: rawQueryFallback()
    open fun getFragment(): String? = parsed?.fragment
    open fun getEncodedFragment(): String? = parsed?.rawFragment
    open fun getSchemeSpecificPart(): String? = parsed?.schemeSpecificPart
    open fun getEncodedSchemeSpecificPart(): String? = parsed?.rawSchemeSpecificPart
    open fun isHierarchical(): Boolean = parsed?.let { !it.isOpaque } ?: !isOpaque()
    open fun isOpaque(): Boolean = parsed?.isOpaque ?: false
    open fun isAbsolute(): Boolean = parsed?.isAbsolute ?: !getScheme().isNullOrEmpty()
    open fun isRelative(): Boolean = !isAbsolute()

    open fun getPathSegments(): List<String> =
        parsed?.path
            ?.split('/')
            ?.filter { it.isNotEmpty() }
            .orEmpty()

    open fun getLastPathSegment(): String? =
        getPathSegments().lastOrNull()

    private fun rawQueryFallback(): String? {
        val qIdx = raw.indexOf('?')
        if (qIdx < 0) return null
        val after = raw.substring(qIdx + 1)
        return after.substringBefore('#').takeIf { it.isNotEmpty() }
    }

    open fun getQueryParameter(key: String): String? {
        val q = getEncodedQuery() ?: return null
        return q.split("&").firstNotNullOfOrNull { pair ->
            val idx = pair.indexOf('=')
            val k = if (idx >= 0) pair.substring(0, idx) else pair
            if (decode(k) == key) {
                if (idx >= 0) decode(pair.substring(idx + 1)) else ""
            } else null
        }
    }

    open fun getQueryParameters(key: String): List<String> {
        val q = getEncodedQuery() ?: return emptyList()
        return q.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            val k = if (idx >= 0) pair.substring(0, idx) else pair
            if (decode(k) == key) {
                if (idx >= 0) decode(pair.substring(idx + 1)) else ""
            } else null
        }
    }

    open fun getQueryParameterNames(): Set<String> {
        val q = getEncodedQuery() ?: return emptySet()
        return q.split("&").filter { it.isNotEmpty() }.map { pair ->
            val idx = pair.indexOf('=')
            decode(if (idx >= 0) pair.substring(0, idx) else pair)
        }.toSet()
    }

    open fun buildUpon(): Builder = Builder(this)

    override fun toString(): String = raw

    override fun equals(other: Any?): Boolean = other is Uri && other.raw == raw

    override fun hashCode(): Int = raw.hashCode()

    class Builder(base: Uri? = null) {
        private var scheme: String? = base?.getScheme()
        private var authority: String? = base?.getAuthority()
        private var opaquePart: String? = if (base?.isOpaque() == true) base.getSchemeSpecificPart() else null
        private var path: String? = if (base?.isOpaque() == true) null else base?.getEncodedPath()
        private var rawQueryOverride: String? = null
        private val params = mutableListOf<Pair<String, String>>()
        private var fragment: String? = base?.getEncodedFragment()

        init {
            base?.getEncodedQuery()?.split("&")?.filter { it.isNotEmpty() }?.forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx >= 0) {
                    params += decode(pair.substring(0, idx)) to decode(pair.substring(idx + 1))
                }
            }
        }

        fun scheme(s: String?): Builder = apply { scheme = s }
        fun opaquePart(part: String?): Builder = apply { opaquePart = part }
        fun authority(a: String?): Builder = apply { authority = a }
        fun encodedAuthority(a: String?): Builder = apply { authority = a }
        fun path(p: String?): Builder = apply { path = p }
        fun encodedPath(p: String?): Builder = apply { path = p }
        fun appendPath(seg: String): Builder = apply {
            val basePath = path.orEmpty().trimEnd('/')
            path = "$basePath/${encode(seg)}"
        }
        fun appendEncodedPath(seg: String): Builder = apply {
            val basePath = path.orEmpty().trimEnd('/')
            path = "$basePath/$seg"
        }
        fun query(q: String?): Builder = apply {
            rawQueryOverride = q?.let { encode(it) }
            params.clear()
        }
        fun encodedQuery(q: String?): Builder = apply {
            rawQueryOverride = q
            params.clear()
        }
        fun appendQueryParameter(key: String, value: String): Builder = apply {
            rawQueryOverride = null
            params += key to value
        }
        fun clearQuery(): Builder = apply {
            rawQueryOverride = null
            params.clear()
        }
        fun fragment(f: String?): Builder = apply { fragment = f?.let { encode(it) } }
        fun encodedFragment(f: String?): Builder = apply { fragment = f }

        fun build(): Uri {
            val sb = StringBuilder()
            if (!opaquePart.isNullOrEmpty() && authority.isNullOrEmpty() && path.isNullOrEmpty()) {
                if (!scheme.isNullOrEmpty()) sb.append(scheme).append(':')
                sb.append(opaquePart)
            } else {
                if (!scheme.isNullOrEmpty()) sb.append(scheme).append("://")
                if (!authority.isNullOrEmpty()) sb.append(authority)
                if (!path.isNullOrEmpty()) sb.append(path)
                val q = rawQueryOverride ?: params.takeIf { it.isNotEmpty() }
                    ?.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
                if (!q.isNullOrEmpty()) sb.append('?').append(q)
            }
            if (!fragment.isNullOrEmpty()) sb.append('#').append(fragment)
            return Uri(sb.toString())
        }
    }

    companion object {
        @JvmField
        val EMPTY: Uri = Uri("")

        @JvmStatic
        fun parse(uriString: String?): Uri = if (uriString == null) EMPTY else Uri(uriString)

        @JvmStatic
        fun fromFile(file: File?): Uri = if (file == null) EMPTY else Uri(file.toURI().toString())

        @JvmStatic
        fun encode(s: String?): String = if (s == null) "" else URLEncoder.encode(s, Charsets.UTF_8.name()).replace("+", "%20")

        @JvmStatic
        fun encode(s: String?, allow: String?): String {
            if (s == null) return ""
            val encoded = encode(s)
            if (allow.isNullOrEmpty()) return encoded
            var out = encoded
            for (ch in allow) {
                val hex = "%${ch.code.toString(16).uppercase().padStart(2, '0')}"
                out = out.replace(hex, ch.toString(), ignoreCase = true)
            }
            return out
        }

        @JvmStatic
        fun decode(s: String?): String = if (s == null) "" else runCatching {
            URLDecoder.decode(s, Charsets.UTF_8.name())
        }.getOrDefault(s)
    }
}
