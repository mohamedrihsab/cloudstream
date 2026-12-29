@file:Suppress("unused", "UNUSED_PARAMETER")

package com.lagradost.cloudstream3.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Desktop JVM compatibility shim for Android's `DdosGuardKiller` OkHttp interceptor.
 */
open class DdosGuardKiller(private val alwaysBypass: Boolean = false) : Interceptor {
    val savedCookiesMap: MutableMap<String, Map<String, String>> = java.util.concurrent.ConcurrentHashMap()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val cookies = savedCookiesMap[request.url.host]
        val cookieHeader = if (!cookies.isNullOrEmpty()) {
            cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        } else {
            runCatching { android.webkit.CookieManager.getInstance().getCookie(request.url.toString()) }.getOrNull()
        }
        if (cookieHeader.isNullOrBlank()) {
            return chain.proceed(request)
        }
        return chain.proceed(
            request.newBuilder()
                .header("cookie", cookieHeader)
                .build()
        )
    }
}
