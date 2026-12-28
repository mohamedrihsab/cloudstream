package com.lagradost.cloudstream4.data

import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream4.DesktopPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URLEncoder

data class OnlineSubtitleResult(
    val id: String,
    val language: String,
    val releaseName: String,
    val downloadUrl: String,
    val source: String,
)

object DesktopSubtitleSearch {
    private val json = Json { ignoreUnknownKeys = true }
    private val imdbRegex = Regex("""(tt\d{5,10})""")

    fun extractImdbId(text: String?): String? =
        text?.let { imdbRegex.find(it)?.groupValues?.getOrNull(1) }

    suspend fun searchSubtitles(
        query: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        year: Int? = null,
        imdbIdHint: String? = null,
        preferredLang: String = "eng",
    ): Result<List<OnlineSubtitleResult>> = withContext(Dispatchers.IO) {
        try {
            val cleanQuery = query.trim()
            val imdbId = extractImdbId(imdbIdHint)
                ?: resolveImdbId(cleanQuery, isSeries = isSeries, year = year)
            if (imdbId == null) {
                return@withContext Result.success(emptyList())
            }

            val endpoint = buildOpenSubtitlesUrl(
                imdbId = imdbId,
                isSeries = isSeries,
                season = season,
                episode = episode,
            )
            val resp = app.get(endpoint, headers = mapOf("Accept" to "application/json"))
            val parsed = parseOpenSubtitlesJson(resp.text)
            val sorted = sortSubtitlesForLocale(parsed, preferredLang)
            Result.success(sorted)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun downloadToCache(result: OnlineSubtitleResult): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(DesktopPaths.cacheDir, "subtitles").apply { mkdirs() }
            val ext = when {
                result.downloadUrl.contains(".vtt", ignoreCase = true) -> "vtt"
                result.downloadUrl.contains(".ass", ignoreCase = true) -> "ass"
                else -> "srt"
            }
            val safeName = DesktopDownloadManager.sanitizeFileName("${result.source}_${result.language}_${result.id}")
            val target = File(dir, "$safeName.$ext")
            if (target.isFile && target.length() > 16L) {
                return@withContext Result.success(target)
            }
            val resp = app.get(result.downloadUrl).okhttpResponse
            if (!resp.isSuccessful) {
                return@withContext Result.failure(IllegalStateException("Subtitle download failed: HTTP ${resp.code}"))
            }
            val bytes = resp.body.bytes()
            require(bytes.isNotEmpty()) { "Downloaded subtitle file was empty." }
            target.writeBytes(bytes)
            Result.success(target)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    internal suspend fun resolveImdbId(
        title: String,
        isSeries: Boolean,
        year: Int?,
    ): String? {
        if (title.isBlank()) return null
        val kind = if (isSeries) "series" else "movie"
        val encoded = URLEncoder.encode(title, Charsets.UTF_8.name())
        val url = "https://v3-cinemeta.strem.io/catalog/$kind/top/search=$encoded.json"
        val text = app.get(url, headers = mapOf("Accept" to "application/json")).text
        return parseCinemetaImdbId(text, year)
    }

    internal fun buildOpenSubtitlesUrl(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?,
    ): String {
        return if (isSeries && season != null && episode != null && season > 0 && episode > 0) {
            "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:$season:$episode.json"
        } else if (isSeries) {
            "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:1:1.json"
        } else {
            "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
        }
    }

    internal fun parseCinemetaImdbId(rawJson: String, preferredYear: Int?): String? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val metas = root["metas"]?.jsonArray ?: return null
        if (metas.isEmpty()) return null

        if (preferredYear != null) {
            val yearMatch = metas.firstOrNull { el ->
                val obj = el.jsonObject
                val releaseInfo = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val yearVal = obj["year"]?.jsonPrimitive?.intOrNull
                yearVal == preferredYear || releaseInfo.startsWith(preferredYear.toString())
            }
            val matchedId = yearMatch?.jsonObject?.get("imdb_id")?.jsonPrimitive?.contentOrNull
                ?: yearMatch?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
            extractImdbId(matchedId)?.let { return it }
        }

        val firstObj = metas.first().jsonObject
        val candidate = firstObj["imdb_id"]?.jsonPrimitive?.contentOrNull
            ?: firstObj["id"]?.jsonPrimitive?.contentOrNull
        return extractImdbId(candidate)
    }

    internal fun parseOpenSubtitlesJson(rawJson: String): List<OnlineSubtitleResult> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val array = root["subtitles"]?.jsonArray ?: return emptyList()
        return array.mapIndexedNotNull { index, el ->
            val obj = el.jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim()
            if (url.isNullOrBlank()) return@mapIndexedNotNull null
            val lang = obj["lang"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "unknown" }
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "sub-$index" }
            val release = obj["release"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: "${lang.uppercase()} #$id"
            OnlineSubtitleResult(
                id = id,
                language = lang,
                releaseName = release,
                downloadUrl = url,
                source = "OpenSubtitles",
            )
        }
    }

    internal fun sortSubtitlesForLocale(
        results: List<OnlineSubtitleResult>,
        preferredLang: String,
    ): List<OnlineSubtitleResult> {
        val pref = preferredLang.lowercase()
        return results.sortedWith(
            compareByDescending<OnlineSubtitleResult> {
                val lang = it.language.lowercase()
                lang == pref || lang.startsWith("en")
            }.thenBy { it.language.lowercase() }.thenBy { it.releaseName.lowercase() },
        )
    }
}
