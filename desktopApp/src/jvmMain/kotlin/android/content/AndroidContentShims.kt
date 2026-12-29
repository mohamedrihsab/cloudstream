@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content

import android.app.DownloadManager
import android.app.NotificationManager
import android.app.UiModeManager
import android.content.res.AssetManager
import android.content.res.Resources
import android.net.Uri
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.data.DesktopStorage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executor

open class Context {
    open fun getApplicationContext(): Context = this
    open fun getPackageName(): String = "com.lagradost.cloudstream3"
    open fun getCacheDir(): File = DesktopPaths.cacheDir
    open fun getFilesDir(): File = DesktopPaths.configDir
    open fun getDataDir(): File = DesktopPaths.configDir
    open fun getExternalCacheDir(): File = DesktopPaths.cacheDir
    open fun getExternalFilesDir(type: String?): File =
        if (type.isNullOrBlank()) DesktopPaths.configDir else File(DesktopPaths.configDir, type).apply { mkdirs() }
    open fun getExternalFilesDirs(type: String?): Array<File> = arrayOf(getExternalFilesDir(type))
    open fun getObbDir(): File = DesktopPaths.cacheDir
    open fun getDir(name: String?, mode: Int): File =
        File(DesktopPaths.configDir, name?.ifBlank { "app_dir" } ?: "app_dir").apply { mkdirs() }
    open fun getResources(): Resources = sharedResources
    open fun getAssets(): AssetManager = sharedAssets
    open fun getContentResolver(): ContentResolver = sharedResolver
    open fun getPackageManager(): android.content.pm.PackageManager = sharedPackageManager
    open fun getApplicationInfo(): android.content.pm.ApplicationInfo = sharedAppInfo
    open fun getTheme(): Resources.Theme = sharedTheme
    open fun getMainExecutor(): Executor = directExecutor
    open fun getSystemService(name: String): Any? = when (name) {
        ACTIVITY_SERVICE -> sharedActivityManager
        CLIPBOARD_SERVICE -> sharedClipboard
        NOTIFICATION_SERVICE -> sharedNotifications
        UI_MODE_SERVICE -> sharedUiMode
        DOWNLOAD_SERVICE -> sharedDownloads
        else -> null
    }
    open fun checkSelfPermission(permission: String): Int = 0
    open fun checkCallingOrSelfPermission(permission: String): Int = 0
    open fun startActivity(intent: Intent?) = Unit
    open fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter?): Intent? = null
    open fun unregisterReceiver(receiver: BroadcastReceiver?) = Unit
    open fun sendBroadcast(intent: Intent?) = Unit
    open fun getColor(id: Int): Int = 0
    open fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
        val safeName = name?.takeIf { it.isNotBlank() } ?: "default"
        return sharedPrefsMap.getOrPut(safeName) { PersistentSharedPreferences(safeName) }
    }
    open fun getString(resId: Int): String = ""
    open fun getString(resId: Int, vararg formatArgs: Any?): String = ""

    companion object {
        const val MODE_PRIVATE = 0
        const val ACTIVITY_SERVICE = "activity"
        const val CLIPBOARD_SERVICE = "clipboard"
        const val CONNECTIVITY_SERVICE = "connectivity"
        const val WINDOW_SERVICE = "window"
        const val AUDIO_SERVICE = "audio"
        const val NOTIFICATION_SERVICE = "notification"
        const val LAYOUT_INFLATER_SERVICE = "layout_inflater"
        const val DOWNLOAD_SERVICE = "download"
        const val UI_MODE_SERVICE = "uimode"

        private val sharedPrefsMap = ConcurrentHashMap<String, SharedPreferences>()
        private val sharedResources = Resources()
        private val sharedAssets = AssetManager()
        private val sharedResolver = ContentResolver()
        private val sharedPackageManager = android.content.pm.PackageManager()
        private val sharedAppInfo = android.content.pm.ApplicationInfo().apply {
            dataDir = DesktopPaths.configDir.absolutePath
        }
        private val sharedTheme = Resources.Theme()
        private val sharedActivityManager = android.app.ActivityManager()
        private val sharedClipboard = ClipboardManager()
        private val sharedNotifications = NotificationManager()
        private val sharedUiMode = UiModeManager()
        private val sharedDownloads = DownloadManager()
        private val directExecutor = Executor { it.run() }
    }
}

open class ContextWrapper(base: Context? = null) : Context()

open class BroadcastReceiver {
    open fun onReceive(context: Context?, intent: Intent?) = Unit
}

open class IntentFilter(action: String? = null) {
    open fun addAction(action: String?) = Unit
    open fun addCategory(category: String?) = Unit
}

open class ContentResolver

open class ClipData(val label: CharSequence?, val text: CharSequence?) {
    companion object {
        @JvmStatic fun newPlainText(label: CharSequence?, text: CharSequence?): ClipData = ClipData(label, text)
    }
}

open class ClipboardManager {
    @Volatile private var primaryClip: ClipData? = null
    open fun setPrimaryClip(clip: ClipData) {
        primaryClip = clip
    }
    open fun getPrimaryClip(): ClipData? = primaryClip
    open fun hasPrimaryClip(): Boolean = primaryClip != null
    open fun clearPrimaryClip() {
        primaryClip = null
    }
}

interface SharedPreferences {
    fun getString(key: String?, defValue: String?): String?
    fun getInt(key: String?, defValue: Int): Int
    fun getLong(key: String?, defValue: Long): Long
    fun getFloat(key: String?, defValue: Float): Float
    fun getBoolean(key: String?, defValue: Boolean): Boolean
    fun getStringSet(key: String?, defValues: Set<String>?): Set<String>?
    fun contains(key: String?): Boolean
    fun getAll(): Map<String, *>
    fun edit(): Editor
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener?) = Unit
    fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener?) = Unit

    interface OnSharedPreferenceChangeListener {
        fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?)
    }

    interface Editor {
        fun putString(key: String?, value: String?): Editor
        fun putInt(key: String?, value: Int): Editor
        fun putLong(key: String?, value: Long): Editor
        fun putFloat(key: String?, value: Float): Editor
        fun putBoolean(key: String?, value: Boolean): Editor
        fun putStringSet(key: String?, values: Set<String>?): Editor
        fun remove(key: String?): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }
}

private class PersistentSharedPreferences(name: String) : SharedPreferences {
    private val prefsFile: File = File(
        File(DesktopPaths.configDir, "plugin_prefs").apply { mkdirs() },
        "${name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.json",
    )
    private val data = ConcurrentHashMap<String, Any>()
    private val listeners = CopyOnWriteArraySet<SharedPreferences.OnSharedPreferenceChangeListener>()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        runCatching {
            val saved: Map<String, PrefEntry> = DesktopStorage.readJson(prefsFile, emptyMap())
            for ((k, entry) in saved) {
                when (entry.type) {
                    "s" -> entry.stringValue?.let { data[k] = it }
                    "i" -> entry.longValue?.let { data[k] = it.toInt() }
                    "l" -> entry.longValue?.let { data[k] = it }
                    "f" -> entry.doubleValue?.let { data[k] = it.toFloat() }
                    "b" -> entry.boolValue?.let { data[k] = it }
                    "ss" -> entry.stringSet?.let { data[k] = it.toSet() }
                }
            }
        }
    }

    private fun persistToDisk() {
        runCatching {
            val snapshot = linkedMapOf<String, PrefEntry>()
            for ((k, v) in data) {
                when (v) {
                    is String -> snapshot[k] = PrefEntry(type = "s", stringValue = v)
                    is Int -> snapshot[k] = PrefEntry(type = "i", longValue = v.toLong())
                    is Long -> snapshot[k] = PrefEntry(type = "l", longValue = v)
                    is Float -> snapshot[k] = PrefEntry(type = "f", doubleValue = v.toDouble())
                    is Boolean -> snapshot[k] = PrefEntry(type = "b", boolValue = v)
                    is Set<*> -> snapshot[k] = PrefEntry(
                        type = "ss",
                        stringSet = v.filterIsInstance<String>(),
                    )
                }
            }
            DesktopStorage.writeJsonAsync(prefsFile, snapshot)
        }
    }

    @kotlinx.serialization.Serializable
    private data class PrefEntry(
        val type: String,
        val stringValue: String? = null,
        val longValue: Long? = null,
        val doubleValue: Double? = null,
        val boolValue: Boolean? = null,
        val stringSet: List<String>? = null,
    )

    override fun getString(key: String?, defValue: String?): String? =
        key?.let { data[it] } as? String ?: defValue

    override fun getInt(key: String?, defValue: Int): Int =
        (key?.let { data[it] } as? Number)?.toInt() ?: defValue

    override fun getLong(key: String?, defValue: Long): Long =
        (key?.let { data[it] } as? Number)?.toLong() ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float =
        (key?.let { data[it] } as? Number)?.toFloat() ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        key?.let { data[it] } as? Boolean ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? =
        (key?.let { data[it] } as? Set<String>)?.toSet() ?: defValues

    override fun contains(key: String?): Boolean = key != null && data.containsKey(key)

    override fun getAll(): Map<String, *> = data.toMap()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        if (listener != null) listeners += listener
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        if (listener != null) listeners -= listener
    }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor = apply { if (key != null) pending[key] = values?.toSet() }
        override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = null }
        override fun clear(): SharedPreferences.Editor = apply { clearAll = true; pending.clear() }
        override fun commit(): Boolean {
            val changed = mutableListOf<String>()
            if (clearAll) {
                changed += data.keys
                data.clear()
            }
            for ((k, v) in pending) {
                if (v == null) data.remove(k) else data[k] = v
                changed += k
            }
            persistToDisk()
            for (k in changed.distinct()) {
                listeners.forEach { runCatching { it.onSharedPreferenceChanged(this@PersistentSharedPreferences, k) } }
            }
            return true
        }
        override fun apply() {
            commit()
        }
    }
}

open class Intent(var action: String? = null, var data: Uri? = null) {
    private val extras = ConcurrentHashMap<String, Any?>()
    var type: String? = null
    var flags: Int = 0

    constructor(context: Context?, cls: Class<*>?) : this()

    open fun setData(data: Uri?): Intent = apply { this.data = data }
    open fun setType(type: String?): Intent = apply { this.type = type }
    open fun setAction(action: String?): Intent = apply { this.action = action }
    open fun addFlags(flags: Int): Intent = apply { this.flags = this.flags or flags }
    open fun setFlags(flags: Int): Intent = apply { this.flags = flags }
    open fun putExtra(name: String, value: String?): Intent = apply { extras[name] = value }
    open fun putExtra(name: String, value: Int): Intent = apply { extras[name] = value }
    open fun putExtra(name: String, value: Long): Intent = apply { extras[name] = value }
    open fun putExtra(name: String, value: Boolean): Intent = apply { extras[name] = value }
    open fun getStringExtra(name: String): String? = extras[name] as? String
    open fun getIntExtra(name: String, defaultValue: Int): Int = (extras[name] as? Number)?.toInt() ?: defaultValue
    open fun getLongExtra(name: String, defaultValue: Long): Long = (extras[name] as? Number)?.toLong() ?: defaultValue
    open fun getBooleanExtra(name: String, defaultValue: Boolean): Boolean = (extras[name] as? Boolean) ?: defaultValue

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val ACTION_SEND = "android.intent.action.SEND"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
    }
}

interface DialogInterface {
    fun cancel()
    fun dismiss()

    interface OnClickListener {
        fun onClick(dialog: DialogInterface?, which: Int)
    }

    interface OnMultiChoiceClickListener {
        fun onClick(dialog: DialogInterface?, which: Int, isChecked: Boolean)
    }

    interface OnCancelListener {
        fun onCancel(dialog: DialogInterface?)
    }

    interface OnDismissListener {
        fun onDismiss(dialog: DialogInterface?)
    }
}
