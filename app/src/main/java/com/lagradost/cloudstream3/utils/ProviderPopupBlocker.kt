package com.lagradost.cloudstream3.utils

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Controls the optional "Block provider pop-ups" setting.
 * When enabled, unsolicited toasts and browser redirects triggered from third-party
 * provider/extractor plugins are suppressed while core app UI actions remain unaffected.
 */
object ProviderPopupBlocker {
    private const val TAG = "PopupBlocker"
    const val PREF_KEY = "block_provider_popups"

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        _enabled.value = prefs.getBoolean(PREF_KEY, false)
        initialized = true
    }

    fun isEnabled(context: Context?): Boolean {
        if (!initialized && context != null) {
            init(context)
        }
        return _enabled.value
    }

    fun setEnabled(context: Context, value: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        prefs.edit().putBoolean(PREF_KEY, value).apply()
        _enabled.value = value
        initialized = true
    }

    private val coreAppPrefixes = listOf(
        "com.lagradost.cloudstream3.MainActivity",
        "com.lagradost.cloudstream3.CloudStreamApp",
        "com.lagradost.cloudstream3.CommonActivity",
        "com.lagradost.cloudstream3.ui.",
        "com.lagradost.cloudstream3.plugins.",
        "com.lagradost.cloudstream3.services.",
        "com.lagradost.cloudstream3.syncproviders.",
        "com.lagradost.cloudstream3.utils.InAppUpdater",
        "com.lagradost.cloudstream3.utils.BackupUtils",
        "com.lagradost.cloudstream3.utils.DataStoreHelper",
        "com.lagradost.cloudstream3.utils.Coroutines",
        "com.lagradost.cloudstream3.utils.AppContextUtils",
        "com.lagradost.cloudstream3.utils.ProviderPopupBlocker",
        "com.lagradost.cloudstream3.utils.downloader.",
        "com.lagradost.cloudstream4.",
        "com.lagradost.api.",
        "java.",
        "javax.",
        "kotlin.",
        "kotlinx.",
        "android.",
        "androidx.",
        "dalvik.",
        "com.android.",
        "okhttp3.",
        "okio.",
    )

    /**
     * Returns true when the popup blocker is enabled AND the current call originated
     * from a third-party provider/extractor plugin class outside core app UI code.
     */
    fun shouldBlockCall(context: Context?, actionDescription: String): Boolean {
        if (!isEnabled(context)) return false
        val frames = Throwable().stackTrace
        val fromPlugin = isPluginStackTrace(frames.map { it.className })
        if (fromPlugin) {
            Log.i(TAG, "Blocked provider pop-up ($actionDescription)")
        }
        return fromPlugin
    }

    internal fun isPluginStackTrace(classNames: List<String>): Boolean {
        for (name in classNames) {
            if (name.startsWith("com.lagradost.cloudstream3.utils.ProviderPopupBlocker")) continue
            if (coreAppPrefixes.none { name.startsWith(it) }) {
                return true
            }
        }
        return false
    }
}
