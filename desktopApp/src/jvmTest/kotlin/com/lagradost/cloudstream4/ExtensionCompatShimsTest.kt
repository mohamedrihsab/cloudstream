package com.lagradost.cloudstream4

import android.app.ActivityManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Base64
import android.util.LruCache
import android.util.Pair as AndroidPair
import android.util.Patterns
import android.util.SparseArray
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.extractors.GMPlayer
import com.lagradost.cloudstream3.syncproviders.AccountManager
import com.lagradost.cloudstream3.utils.DataStore.getKeys
import com.lagradost.cloudstream3.utils.Event
import com.lagradost.cloudstream4.data.DesktopRepositoryManager
import com.lagradost.cloudstream4.data.RepositoryUrlParser
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtensionCompatShimsTest {

    @Test
    fun repositoryUrlParserStripsRefsHeadsAndConvertsBlobUrls() {
        val refsUrl = "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json"
        assertEquals(
            "https://cdn.jsdelivr.net/gh/phisher98/cloudstream-extensions-phisher@builds/repo.json",
            RepositoryUrlParser.convertRawGitUrl(refsUrl, useJsDelivrProxy = true),
        )
        assertEquals(refsUrl, RepositoryUrlParser.convertRawGitUrl(refsUrl, useJsDelivrProxy = false))

        val tagsUrl = "https://raw.githubusercontent.com/org/repo/refs/tags/v1.0/repo.json"
        assertEquals(
            "https://cdn.jsdelivr.net/gh/org/repo@v1.0/repo.json",
            RepositoryUrlParser.convertRawGitUrl(tagsUrl, useJsDelivrProxy = true),
        )

        val blobUrl = "https://github.com/recloudstream/extensions/blob/master/repo.json"
        assertEquals(
            "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json",
            RepositoryUrlParser.normalizeUrl(blobUrl),
        )
    }

    @Test
    fun buildDownloadCandidatesIncludesProxyDirectAndFallback() {
        val jarUrl = "https://raw.githubusercontent.com/user/repo/builds/Plugin.jar"
        val cs3Url = "https://raw.githubusercontent.com/user/repo/builds/Plugin.cs3"
        val candidates = DesktopRepositoryManager.buildDownloadCandidates(jarUrl, useProxy = true, fallbackUrl = cs3Url)
        assertEquals(
            listOf(
                "https://cdn.jsdelivr.net/gh/user/repo@builds/Plugin.jar",
                jarUrl,
                "https://cdn.jsdelivr.net/gh/user/repo@builds/Plugin.cs3",
                cs3Url,
            ),
            candidates,
        )
    }

    @Test
    fun cookieManagerStoresMergesAndClearsCookiesPerHost() {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.setCookie("https://www.example.com/path", "cf_clearance=abc123; Path=/; HttpOnly")
        cm.setCookie("https://example.com", "session=xyz; SameSite=Lax")
        val cookie = cm.getCookie("https://sub.example.com/watch")
        assertNotNull(cookie)
        assertTrue(cookie.contains("cf_clearance=abc123"))
        assertTrue(cookie.contains("session=xyz"))
        assertNull(cm.getCookie("https://other.org"))
        assertTrue(cm.hasCookies())
        cm.removeAllCookies(null)
        assertFalse(cm.hasCookies())
    }

    @Test
    fun handlerPostDelayedIsAsynchronousAndDoesNotStackOverflow() {
        val handler = Handler(Looper.getMainLooper())
        val count = AtomicInteger(0)
        val latch = CountDownLatch(1)
        val task = object : Runnable {
            override fun run() {
                if (count.incrementAndGet() < 5) {
                    handler.postDelayed(this, 10L)
                } else {
                    latch.countDown()
                }
            }
        }
        assertTrue(handler.postDelayed(task, 5L))
        assertTrue(latch.await(3, TimeUnit.SECONDS))
        assertEquals(5, count.get())
    }

    @Test
    fun sharedPreferencesReturnsDefensiveStringSetAndNotifiesListeners() {
        val ctx = Context()
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val notifiedKeys = mutableListOf<String>()
        val listener = object : android.content.SharedPreferences.OnSharedPreferenceChangeListener {
            override fun onSharedPreferenceChanged(sharedPreferences: android.content.SharedPreferences?, key: String?) {
                if (key != null) notifiedKeys += key
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        try {
            val original = linkedSetOf("a", "b")
            prefs.edit().putStringSet("shim_test_set", original).putString("shim_test_str", "ok").apply()
            original.add("mutated")
            assertEquals(setOf("a", "b"), prefs.getStringSet("shim_test_set", emptySet()))
            assertEquals("ok", prefs.getString("shim_test_str", null))
            assertTrue("shim_test_set" in notifiedKeys)
            prefs.edit().remove("shim_test_set").remove("shim_test_str").commit()
        } finally {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    @Test
    fun androidUriAndUtilShimsWorkAsExpected() {
        val uri = Uri.parse("https://example.com/a/b/c?x=1&x=2&y=hello%20world#frag")
        assertTrue(uri.isHierarchical())
        assertTrue(uri.isAbsolute())
        assertFalse(uri.isRelative())
        assertEquals(listOf("a", "b", "c"), uri.getPathSegments())
        assertEquals("c", uri.getLastPathSegment())
        assertEquals(listOf("1", "2"), uri.getQueryParameters("x"))
        assertEquals("hello world", uri.getQueryParameter("y"))

        val rebuilt = uri.buildUpon().encodedPath("/v2/play").encodedQuery("q=test").encodedFragment("t=10").build()
        assertEquals("https://example.com/v2/play?q=test#t=10", rebuilt.toString())

        val fileUri = Uri.fromFile(File("/tmp/sample.mp4"))
        assertEquals("file", fileUri.getScheme())

        // Base64 fallback handles URL-safe strings decoded with DEFAULT flag.
        val urlSafe = Base64.encodeToString(byteArrayOf(0xfb.toByte(), 0xff.toByte(), 0xfe.toByte()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        assertEquals(3, Base64.decode(urlSafe, Base64.DEFAULT).size)

        assertTrue(TextUtils.isEmpty(""))
        assertEquals("a,b", TextUtils.join(",", listOf("a", "b")))
        assertEquals(0xFF112233.toInt(), Color.parseColor("#112233"))
        assertTrue(Patterns.WEB_URL.matcher("https://example.com").matches())

        val pair = AndroidPair.create("k", 42)
        assertEquals("k", pair.first)
        assertEquals(42, pair.second)

        val sparse = SparseArray<String>()
        sparse.put(10, "ten")
        assertEquals("ten", sparse.get(10))

        val cache = LruCache<String, Int>(2)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.get("a")
        cache.put("c", 3)
        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a"))
    }

    @Test
    fun contextPackageManagerBuildEventAndCloudStreamShimsAreAvailable() {
        val ctx = Context()
        assertNotNull(ctx.getApplicationInfo())
        assertFalse(ctx.getPackageManager().hasSystemFeature("android.software.leanback"))
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        assertTrue(memInfo.totalMem > 0L)

        val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("label", "value"))
        assertTrue(clip.hasPrimaryClip())

        assertTrue(Build.FINGERPRINT.isNotBlank())
        assertNotNull(ContextCompat.getMainExecutor(ctx))

        val bundle = Bundle().apply { putString("k", "v"); putInt("n", 7) }
        assertEquals("v", bundle.getString("k"))
        assertEquals(7, bundle.getInt("n"))

        val app = Application()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {})
        val view = View(ctx)
        assertEquals(View.VISIBLE, view.visibility)

        val webView = WebView(ctx)
        webView.getSettings().javaScriptEnabled = true
        assertTrue(webView.getSettings().javaScriptEnabled)

        assertNotNull(AccountManager.aniListApi)
        assertNotNull(AccountManager.malApi)
        assertNotNull(AccountManager.kitsuApi)
        assertNotNull(AccountManager.simklApi)
        assertNotNull(AccountManager.openSubtitlesApi)
        assertNotNull(GMPlayer().name)
        assertEquals("demo", com.lagradost.cloudstream3.plugins.PluginData(internalName = "demo").internalName)

        var fired = false
        val event: Event<Boolean> = MainActivity.bookmarksUpdatedEvent
        val observer: (Boolean) -> Unit = { fired = it }
        event += observer
        event(true)
        event -= observer
        assertTrue(fired)

        CloudStreamApp.setKey("shim_folder", "a", "1")
        CloudStreamApp.setKey("shim_folder", "b", "2")
        assertTrue(ctx.getKeys("shim_folder").containsAll(listOf("shim_folder/a", "shim_folder/b")))
        CloudStreamApp.removeKeys("shim_folder")
    }
}
