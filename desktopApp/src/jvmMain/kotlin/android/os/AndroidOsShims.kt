@file:Suppress("unused", "UNUSED_PARAMETER")

package android.os

import java.io.File
import java.io.Serializable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

object Build {
    @JvmField val MANUFACTURER: String = "Desktop"
    @JvmField val MODEL: String = System.getProperty("os.name").orEmpty().ifBlank { "JVM" }
    @JvmField val BRAND: String = "CloudStream"
    @JvmField val DEVICE: String = "desktop"
    @JvmField val PRODUCT: String = "CloudStreamDesktop"
    @JvmField val HARDWARE: String = "jvm"
    @JvmField val BOARD: String = "desktop"
    @JvmField val BOOTLOADER: String = "unknown"
    @JvmField val DISPLAY: String = "CloudStreamDesktop"
    @JvmField val FINGERPRINT: String = "CloudStream/desktop:14/REL/1:user/release-keys"
    @JvmField val HOST: String = "desktop"
    @JvmField val ID: String = "REL"
    @JvmField val TAGS: String = "release-keys"
    @JvmField val TYPE: String = "user"
    @JvmField val USER: String = "desktop"
    @JvmField val SUPPORTED_ABIS: Array<String> = arrayOf("x86_64", "arm64-v8a")

    object VERSION {
        @JvmField val SDK_INT: Int = 34
        @JvmField val RELEASE: String = "14"
        @JvmField val CODENAME: String = "REL"
    }

    object VERSION_CODES {
        const val JELLY_BEAN = 16
        const val KITKAT = 19
        const val LOLLIPOP = 21
        const val LOLLIPOP_MR1 = 22
        const val M = 23
        const val N = 24
        const val N_MR1 = 25
        const val O = 26
        const val O_MR1 = 27
        const val P = 28
        const val Q = 29
        const val R = 30
        const val S = 31
        const val S_V2 = 32
        const val TIRAMISU = 33
        const val UPSIDE_DOWN_CAKE = 34
        const val VANILLA_ICE_CREAM = 35
    }
}

object SystemClock {
    private val bootMs = System.currentTimeMillis()
    @JvmStatic fun elapsedRealtime(): Long = (System.currentTimeMillis() - bootMs).coerceAtLeast(0L)
    @JvmStatic fun uptimeMillis(): Long = elapsedRealtime()
    @JvmStatic fun sleep(ms: Long) {
        if (ms > 0L) runCatching { Thread.sleep(ms) }
    }
}

object Environment {
    const val DIRECTORY_DOWNLOADS = "Download"
    const val DIRECTORY_MOVIES = "Movies"
    const val DIRECTORY_PICTURES = "Pictures"
    const val MEDIA_MOUNTED = "mounted"

    @JvmStatic fun getExternalStorageState(): String = MEDIA_MOUNTED
    @JvmStatic fun getExternalStorageDirectory(): File = File(System.getProperty("user.home"))
    @JvmStatic fun getExternalStoragePublicDirectory(type: String?): File =
        File(System.getProperty("user.home"), type ?: DIRECTORY_DOWNLOADS)
}

open class Looper {
    companion object {
        private val main = Looper()
        @JvmStatic fun getMainLooper(): Looper = main
        @JvmStatic fun myLooper(): Looper = main
        @JvmStatic fun prepare() = Unit
        @JvmStatic fun loop() = Unit
    }
}

open class Handler(looper: Looper? = null) {
    private val scheduled = ConcurrentHashMap<Runnable, ScheduledFuture<*>>()

    constructor() : this(Looper.getMainLooper())

    open fun post(r: Runnable): Boolean {
        return try {
            executor.execute { runCatching { r.run() } }
            true
        } catch (_: Throwable) {
            false
        }
    }

    open fun postDelayed(r: Runnable, delayMillis: Long): Boolean {
        val safeDelay = delayMillis.coerceAtLeast(0L)
        return try {
            val future = executor.schedule(
                {
                    scheduled.remove(r)
                    runCatching { r.run() }
                },
                safeDelay,
                TimeUnit.MILLISECONDS,
            )
            scheduled.put(r, future)?.cancel(false)
            true
        } catch (_: Throwable) {
            false
        }
    }

    open fun postAtFrontOfQueue(r: Runnable): Boolean = post(r)

    open fun removeCallbacks(r: Runnable) {
        scheduled.remove(r)?.cancel(false)
    }

    open fun removeCallbacksAndMessages(token: Any?) {
        if (token == null) {
            val keys = scheduled.keys.toList()
            for (k in keys) {
                scheduled.remove(k)?.cancel(false)
            }
        }
    }

    open fun hasCallbacks(r: Runnable): Boolean = scheduled.containsKey(r)

    companion object {
        private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "CloudStream-AndroidHandler").apply { isDaemon = true }
        }
    }
}

interface Parcelable {
    fun describeContents(): Int = 0
    fun writeToParcel(dest: Parcel, flags: Int) = Unit

    interface Creator<T> {
        fun createFromParcel(source: Parcel): T
        fun newArray(size: Int): Array<T?>
    }
}

open class Parcel {
    open fun recycle() = Unit
}

open class Bundle() : Parcelable {
    private val map = ConcurrentHashMap<String, Any?>()

    constructor(other: Bundle?) : this() {
        if (other != null) map.putAll(other.map)
    }

    open fun containsKey(key: String?): Boolean = key != null && map.containsKey(key)
    open fun keySet(): Set<String> = map.keys.toSet()
    open fun isEmpty(): Boolean = map.isEmpty()
    open fun size(): Int = map.size
    open fun clear() = map.clear()
    open fun remove(key: String?) {
        if (key != null) map.remove(key)
    }

    open fun putString(key: String?, value: String?) {
        if (key != null) map[key] = value
    }
    open fun getString(key: String?): String? = key?.let { map[it] as? String }
    open fun getString(key: String?, defaultValue: String?): String? = getString(key) ?: defaultValue

    open fun putInt(key: String?, value: Int) {
        if (key != null) map[key] = value
    }
    open fun getInt(key: String?): Int = getInt(key, 0)
    open fun getInt(key: String?, defaultValue: Int): Int = (key?.let { map[it] } as? Number)?.toInt() ?: defaultValue

    open fun putLong(key: String?, value: Long) {
        if (key != null) map[key] = value
    }
    open fun getLong(key: String?): Long = getLong(key, 0L)
    open fun getLong(key: String?, defaultValue: Long): Long = (key?.let { map[it] } as? Number)?.toLong() ?: defaultValue

    open fun putFloat(key: String?, value: Float) {
        if (key != null) map[key] = value
    }
    open fun getFloat(key: String?): Float = getFloat(key, 0f)
    open fun getFloat(key: String?, defaultValue: Float): Float = (key?.let { map[it] } as? Number)?.toFloat() ?: defaultValue

    open fun putDouble(key: String?, value: Double) {
        if (key != null) map[key] = value
    }
    open fun getDouble(key: String?): Double = getDouble(key, 0.0)
    open fun getDouble(key: String?, defaultValue: Double): Double = (key?.let { map[it] } as? Number)?.toDouble() ?: defaultValue

    open fun putBoolean(key: String?, value: Boolean) {
        if (key != null) map[key] = value
    }
    open fun getBoolean(key: String?): Boolean = getBoolean(key, false)
    open fun getBoolean(key: String?, defaultValue: Boolean): Boolean = (key?.let { map[it] } as? Boolean) ?: defaultValue

    open fun putSerializable(key: String?, value: Serializable?) {
        if (key != null) map[key] = value
    }
    open fun getSerializable(key: String?): Serializable? = key?.let { map[it] as? Serializable }

    open fun putBundle(key: String?, value: Bundle?) {
        if (key != null) map[key] = value
    }
    open fun getBundle(key: String?): Bundle? = key?.let { map[it] as? Bundle }

    open fun putAll(bundle: Bundle?) {
        if (bundle != null) map.putAll(bundle.map)
    }

    companion object {
        @JvmField val EMPTY: Bundle = Bundle()
    }
}

object Process {
    @JvmStatic fun myPid(): Int = ProcessHandle.current().pid().toInt()
    @JvmStatic fun killProcess(pid: Int) = Unit
}
