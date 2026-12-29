@file:Suppress("unused", "UNUSED_PARAMETER")

package android.util

import java.io.PrintWriter
import java.io.StringWriter
import java.util.Base64 as JavaBase64
import java.util.regex.Pattern

object Log {
    const val VERBOSE = 2
    const val DEBUG = 3
    const val INFO = 4
    const val WARN = 5
    const val ERROR = 6
    const val ASSERT = 7

    @JvmStatic fun v(tag: String?, msg: String?): Int = 0
    @JvmStatic fun v(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun d(tag: String?, msg: String?): Int = 0
    @JvmStatic fun d(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun i(tag: String?, msg: String?): Int = 0
    @JvmStatic fun i(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun w(tag: String?, msg: String?): Int = 0
    @JvmStatic fun w(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun w(tag: String?, tr: Throwable?): Int = 0
    @JvmStatic fun e(tag: String?, msg: String?): Int = 0
    @JvmStatic fun e(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun wtf(tag: String?, msg: String?): Int = 0
    @JvmStatic fun wtf(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun isLoggable(tag: String?, level: Int): Boolean = false

    @JvmStatic
    fun getStackTraceString(tr: Throwable?): String {
        if (tr == null) return ""
        val sw = StringWriter()
        tr.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}

object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val CRLF = 4
    const val URL_SAFE = 8
    const val NO_CLOSE = 16

    @JvmStatic
    fun decode(str: String, flags: Int): ByteArray = decode(str.toByteArray(Charsets.UTF_8), flags)

    @JvmStatic
    fun decode(input: ByteArray, flags: Int): ByteArray = decode(input, 0, input.size, flags)

    @JvmStatic
    fun decode(input: ByteArray, offset: Int, len: Int, flags: Int): ByteArray {
        val slice = input.copyOfRange(offset, offset + len)
        val cleaned = String(slice, Charsets.UTF_8).replace(Regex("\\s+"), "")
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        val preferUrl = flags and URL_SAFE != 0
        val primary = if (preferUrl) JavaBase64.getUrlDecoder() else JavaBase64.getDecoder()
        return try {
            primary.decode(padded)
        } catch (first: IllegalArgumentException) {
            // Extensions occasionally mix URL-safe and standard Base64 flags/alphabet.
            val fallback = if (preferUrl) JavaBase64.getDecoder() else JavaBase64.getUrlDecoder()
            runCatching { fallback.decode(padded) }.getOrElse {
                runCatching { JavaBase64.getMimeDecoder().decode(padded) }.getOrElse { throw first }
            }
        }
    }

    @JvmStatic
    fun encodeToString(input: ByteArray, flags: Int): String {
        return String(encode(input, flags), Charsets.US_ASCII)
    }

    @JvmStatic
    fun encodeToString(input: ByteArray, offset: Int, len: Int, flags: Int): String {
        return String(encode(input, offset, len, flags), Charsets.US_ASCII)
    }

    @JvmStatic
    fun encode(input: ByteArray, flags: Int): ByteArray = encode(input, 0, input.size, flags)

    @JvmStatic
    fun encode(input: ByteArray, offset: Int, len: Int, flags: Int): ByteArray {
        val slice = input.copyOfRange(offset, offset + len)
        var encoder = if (flags and URL_SAFE != 0) JavaBase64.getUrlEncoder() else JavaBase64.getEncoder()
        if (flags and NO_PADDING != 0) {
            encoder = encoder.withoutPadding()
        }
        val encoded = encoder.encodeToString(slice)
        val withWrap = if (flags and NO_WRAP != 0) {
            encoded
        } else {
            val sep = if (flags and CRLF != 0) "\r\n" else "\n"
            encoded.chunked(76).joinToString(sep)
        }
        return withWrap.toByteArray(Charsets.US_ASCII)
    }
}

object Patterns {
    @JvmField val WEB_URL: Pattern = Pattern.compile("https?://[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", Pattern.CASE_INSENSITIVE)
    @JvmField val EMAIL_ADDRESS: Pattern = Pattern.compile("[a-zA-Z0-9+._%\\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+")
    @JvmField val IP_ADDRESS: Pattern = Pattern.compile("((25[0-5]|2[0-4][0-9]|[0-1][0-9]{2}|[1-9][0-9]|[1-9])\\.(25[0-5]|2[0-4][0-9]|[0-1][0-9]{2}|[1-9][0-9]|[0-9])\\.(25[0-5]|2[0-4][0-9]|[0-1][0-9]{2}|[1-9][0-9]|[0-9])\\.(25[0-5]|2[0-4][0-9]|[0-1][0-9]{2}|[1-9][0-9]|[0-9]))")
    @JvmField val DOMAIN_NAME: Pattern = Pattern.compile("([a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}")
}

open class Pair<F, S>(@JvmField val first: F, @JvmField val second: S) {
    override fun equals(other: Any?): Boolean = other is Pair<*, *> && other.first == first && other.second == second
    override fun hashCode(): Int = (first?.hashCode() ?: 0) xor (second?.hashCode() ?: 0)
    override fun toString(): String = "Pair{$first $second}"

    companion object {
        @JvmStatic fun <A, B> create(a: A, b: B): Pair<A, B> = Pair(a, b)
    }
}

open class SparseArray<E>(initialCapacity: Int = 10) {
    private val map = java.util.TreeMap<Int, E>()

    open fun get(key: Int): E? = map[key]
    open fun get(key: Int, valueIfKeyNotFound: E): E = map[key] ?: valueIfKeyNotFound
    open fun put(key: Int, value: E) {
        map[key] = value
    }
    open fun append(key: Int, value: E) {
        map[key] = value
    }
    open fun remove(key: Int) {
        map.remove(key)
    }
    open fun delete(key: Int) = remove(key)
    open fun clear() = map.clear()
    open fun size(): Int = map.size
    open fun keyAt(index: Int): Int = map.keys.elementAt(index)
    open fun valueAt(index: Int): E = map.values.elementAt(index)
    open fun indexOfKey(key: Int): Int = map.keys.indexOf(key)
    open fun indexOfValue(value: E): Int = map.values.indexOf(value)
    open fun contains(key: Int): Boolean = map.containsKey(key)
}

open class DisplayMetrics {
    @JvmField var widthPixels: Int = 1920
    @JvmField var heightPixels: Int = 1080
    @JvmField var density: Float = 1.0f
    @JvmField var densityDpi: Int = 160
    @JvmField var scaledDensity: Float = 1.0f
    @JvmField var xdpi: Float = 96f
    @JvmField var ydpi: Float = 96f
}

open class TypedValue {
    @JvmField var type: Int = 0
    @JvmField var data: Int = 0
    @JvmField var resourceId: Int = 0

    companion object {
        const val COMPLEX_UNIT_PX = 0
        const val COMPLEX_UNIT_DIP = 1
        const val COMPLEX_UNIT_SP = 2

        @JvmStatic
        fun applyDimension(unit: Int, value: Float, metrics: DisplayMetrics?): Float = when (unit) {
            COMPLEX_UNIT_DIP -> value * (metrics?.density ?: 1f)
            COMPLEX_UNIT_SP -> value * (metrics?.scaledDensity ?: 1f)
            else -> value
        }
    }
}

open class LruCache<K : Any, V : Any>(private val maxSize: Int) {
    private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxSize
    }

    @Synchronized open fun get(key: K): V? = map[key]
    @Synchronized open fun put(key: K, value: V): V? = map.put(key, value)
    @Synchronized open fun remove(key: K): V? = map.remove(key)
    @Synchronized open fun evictAll() = map.clear()
    @Synchronized open fun size(): Int = map.size
}
