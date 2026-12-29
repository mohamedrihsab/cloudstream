@file:Suppress("unused", "UNUSED_PARAMETER")

package android.webkit

import android.content.Context
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

open class CookieManager {
    private val cookiesByHost = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()
    @Volatile private var acceptCookies: Boolean = true

    open fun acceptCookie(): Boolean = acceptCookies
    open fun setAcceptCookie(accept: Boolean) {
        acceptCookies = accept
    }
    open fun setAcceptThirdPartyCookies(webview: WebView?, accept: Boolean) = Unit
    open fun acceptThirdPartyCookies(webview: WebView?): Boolean = acceptCookies
    open fun hasCookies(): Boolean = cookiesByHost.values.any { it.isNotEmpty() }

    open fun getCookie(url: String?): String? {
        val host = extractHost(url) ?: return null
        val merged = linkedMapOf<String, String>()
        for ((cookieHost, jar) in cookiesByHost) {
            if (host == cookieHost || host.endsWith(".$cookieHost")) {
                merged.putAll(jar)
            }
        }
        return if (merged.isEmpty()) null else merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    open fun setCookie(url: String?, value: String?) {
        val host = extractHost(url) ?: return
        if (value.isNullOrBlank()) return
        val jar = cookiesByHost.getOrPut(host) { ConcurrentHashMap() }
        // Parse Set-Cookie header or semicolon-delimited Cookie pairs, skipping standard attributes.
        for (part in value.split(';')) {
            val idx = part.indexOf('=')
            if (idx <= 0) continue
            val k = part.substring(0, idx).trim()
            val v = part.substring(idx + 1).trim()
            val lower = k.lowercase()
            if (lower in COOKIE_ATTRIBUTES) continue
            if (k.isNotEmpty()) {
                if (v.isEmpty()) jar.remove(k) else jar[k] = v
            }
        }
    }

    open fun setCookie(url: String?, value: String?, callback: ValueCallback<Boolean>?) {
        setCookie(url, value)
        callback?.onReceiveValue(true)
    }

    open fun flush() = Unit

    open fun removeAllCookies(callback: Any?) {
        cookiesByHost.clear()
        if (callback is ValueCallback<*>) {
            @Suppress("UNCHECKED_CAST")
            (callback as ValueCallback<Boolean>).onReceiveValue(true)
        }
    }

    open fun removeAllCookie() {
        cookiesByHost.clear()
    }

    open fun removeSessionCookies(callback: Any?) {
        if (callback is ValueCallback<*>) {
            @Suppress("UNCHECKED_CAST")
            (callback as ValueCallback<Boolean>).onReceiveValue(false)
        }
    }

    open fun removeSessionCookie() = Unit

    private fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val normalized = if (url.contains("://")) url else "https://$url"
        return runCatching { URI(normalized).host?.lowercase()?.removePrefix("www.") }.getOrNull()
    }

    companion object {
        private val COOKIE_ATTRIBUTES = setOf(
            "path", "domain", "expires", "max-age", "samesite", "secure", "httponly", "priority", "partitioned"
        )
        private val instance = CookieManager()
        @JvmStatic fun getInstance(): CookieManager = instance
    }
}

object URLUtil {
    @JvmStatic fun isValidUrl(url: String?): Boolean =
        url != null && (url.startsWith("http://", true) || url.startsWith("https://", true))
    @JvmStatic fun isHttpUrl(url: String?): Boolean = url?.startsWith("http://", true) == true
    @JvmStatic fun isHttpsUrl(url: String?): Boolean = url?.startsWith("https://", true) == true
    @JvmStatic fun isNetworkUrl(url: String?): Boolean = isHttpUrl(url) || isHttpsUrl(url)
    @JvmStatic fun isDataUrl(url: String?): Boolean = url?.startsWith("data:", true) == true
    @JvmStatic fun isFileUrl(url: String?): Boolean = url?.startsWith("file:", true) == true
    @JvmStatic fun isJavaScriptUrl(url: String?): Boolean = url?.startsWith("javascript:", true) == true
    @JvmStatic fun guessFileName(url: String?, contentDisposition: String?, mimeType: String?): String =
        url?.substringBefore('?')?.substringAfterLast('/')?.ifBlank { "download" } ?: "download"
}

interface ValueCallback<T> {
    fun onReceiveValue(value: T)
}

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class JavascriptInterface

open class WebSettings {
    var javaScriptEnabled: Boolean = true
    var domStorageEnabled: Boolean = true
    var databaseEnabled: Boolean = true
    var userAgentString: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    var mediaPlaybackRequiresUserGesture: Boolean = false
    var useWideViewPort: Boolean = true
    var loadWithOverviewMode: Boolean = true
    var allowFileAccess: Boolean = false
    var allowContentAccess: Boolean = false
    var blockNetworkImage: Boolean = false
    var loadsImagesAutomatically: Boolean = true
    var cacheMode: Int = LOAD_DEFAULT
    var mixedContentMode: Int = 0

    open fun setJavaScriptCanOpenWindowsAutomatically(flag: Boolean) = Unit
    open fun setSupportMultipleWindows(support: Boolean) = Unit
    open fun setSupportZoom(support: Boolean) = Unit
    open fun setBuiltInZoomControls(enabled: Boolean) = Unit
    open fun setDisplayZoomControls(enabled: Boolean) = Unit

    companion object {
        const val LOAD_DEFAULT = -1
        const val LOAD_CACHE_ELSE_NETWORK = 1
        const val LOAD_NO_CACHE = 2
        const val LOAD_CACHE_ONLY = 3
        const val MIXED_CONTENT_ALWAYS_ALLOW = 0
        const val MIXED_CONTENT_NEVER_ALLOW = 1
        const val MIXED_CONTENT_COMPATIBILITY_MODE = 2

        @JvmStatic
        fun getDefaultUserAgent(context: Context?): String =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

open class WebResourceRequest
open class WebResourceResponse(
    mimeType: String? = null,
    encoding: String? = null,
    data: java.io.InputStream? = null,
)
open class WebResourceError
open class SslErrorHandler {
    open fun proceed() = Unit
    open fun cancel() = Unit
}

open class WebViewClient {
    open fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = false
    open fun shouldInterceptRequest(view: WebView?, url: String?): WebResourceResponse? = null
    open fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? = null
    open fun onPageStarted(view: WebView?, url: String?, favicon: Any?) = Unit
    open fun onPageFinished(view: WebView?, url: String?) = Unit
    open fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) = Unit
    open fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: Any?) {
        handler?.cancel()
    }
}

open class WebChromeClient {
    open fun onProgressChanged(view: WebView?, newProgress: Int) = Unit
    open fun onReceivedTitle(view: WebView?, title: String?) = Unit
    open fun onConsoleMessage(consoleMessage: Any?): Boolean = false
}

open class WebView(context: Context? = null) {
    private val settingsObj = WebSettings()
    var webViewClient: WebViewClient? = null
    var webChromeClient: WebChromeClient? = null
    var url: String? = null
        protected set

    open fun getSettings(): WebSettings = settingsObj
    open fun loadUrl(url: String) {
        this.url = url
    }
    open fun loadUrl(url: String, additionalHttpHeaders: Map<String, String>) {
        this.url = url
    }
    open fun loadData(data: String, mimeType: String?, encoding: String?) = Unit
    open fun loadDataWithBaseURL(baseUrl: String?, data: String, mimeType: String?, encoding: String?, historyUrl: String?) = Unit
    open fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
        resultCallback?.onReceiveValue("null")
    }
    open fun addJavascriptInterface(obj: Any, name: String) = Unit
    open fun removeJavascriptInterface(name: String) = Unit
    open fun stopLoading() = Unit
    open fun clearCache(includeDiskFiles: Boolean) = Unit
    open fun clearHistory() = Unit
    open fun onPause() = Unit
    open fun onResume() = Unit
    open fun destroy() = Unit

    companion object {
        @JvmStatic fun setWebContentsDebuggingEnabled(enabled: Boolean) = Unit
    }
}

object WebStorage {
    private val instance = WebStorage
    @JvmStatic fun getInstance(): WebStorage = instance
    fun deleteAllData() = Unit
}
