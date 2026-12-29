@file:Suppress("unused", "UNUSED_PARAMETER")

package com.lagradost.cloudstream3.network

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Desktop JVM compatibility shim for Android's `CloudflareKiller` OkHttp interceptor.
 * Since headless WebView Cloudflare solving is unavailable on JVM desktop, requests pass
 * through with any saved cookies attached.
 */
open class CloudflareKiller : Interceptor {
    companion object {
        const val TAG = "CloudflareKiller"

        @JvmStatic
        fun parseCookieMap(cookie: String): Map<String, String> =
            cookie.split(";")
                .mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx <= 0) null
                    else {
                        val key = part.substring(0, idx).trim()
                        val value = part.substring(idx + 1).trim()
                        if (key.isNotEmpty() && value.isNotEmpty()) key to value else null
                    }
                }
                .toMap()
    }

    val savedCookies: MutableMap<String, Map<String, String>> = java.util.concurrent.ConcurrentHashMap()

    fun getCookieHeaders(url: String): Headers {
        val builder = Headers.Builder()
        WebViewResolver.webViewUserAgent?.let { builder.add("user-agent", it) }
        val host = runCatching { java.net.URI(url).host }.getOrNull()
        val cookies = host?.let { savedCookies[it] }.orEmpty()
        val cookieHeader = if (cookies.isNotEmpty()) {
            cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        } else {
            runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull()
        }
        if (!cookieHeader.isNullOrBlank()) {
            builder.add("cookie", cookieHeader)
        }
        return builder.build()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val cookies = savedCookies[request.url.host]
        val cookieHeader = if (!cookies.isNullOrEmpty()) {
            cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        } else {
            runCatching { android.webkit.CookieManager.getInstance().getCookie(request.url.toString()) }.getOrNull()
        }
        if (cookieHeader.isNullOrBlank()) {
            return chain.proceed(request)
        }
        val updated = request.newBuilder()
            .header("cookie", cookieHeader)
            .build()
        return chain.proceed(updated)
    }
}
