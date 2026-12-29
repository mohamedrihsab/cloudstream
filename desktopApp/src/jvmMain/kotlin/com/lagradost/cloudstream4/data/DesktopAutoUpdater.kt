package com.lagradost.cloudstream4.data

import com.lagradost.cloudstream4.DesktopAppInfo
import com.lagradost.cloudstream4.DesktopOs
import com.lagradost.cloudstream4.DesktopPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
)

data class DesktopUpdateInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val asset: GitHubReleaseAsset?,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: DesktopUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String?) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

object DesktopAutoUpdater {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Parses a version string such as "desktop-v4.9.6", "v4.10.0-beta", or "4.9.6" into numeric segments.
     */
    fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix(DesktopAppInfo.TAG_PREFIX)
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    /**
     * Returns true when [candidateTag] represents a strictly newer semantic version than [currentVersion].
     */
    fun isNewerVersion(candidateTag: String, currentVersion: String = DesktopAppInfo.VERSION): Boolean {
        val cand = parseVersionParts(candidateTag)
        val curr = parseVersionParts(currentVersion)
        if (cand.isEmpty() || curr.isEmpty()) return false
        val maxLen = maxOf(cand.size, curr.size)
        for (i in 0 until maxLen) {
            val c = cand.getOrElse(i) { 0 }
            val k = curr.getOrElse(i) { 0 }
            if (c != k) return c > k
        }
        return false
    }

    fun pickBestAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        if (assets.isEmpty()) return null
        return when (DesktopPaths.currentOs) {
            DesktopOs.Windows ->
                assets.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
                    ?: assets.firstOrNull { it.name.endsWith(".msi", ignoreCase = true) }
                    ?: assets.firstOrNull { it.name.contains("windows", ignoreCase = true) && it.name.endsWith(".zip", ignoreCase = true) }
            DesktopOs.MacOS ->
                assets.firstOrNull { it.name.endsWith(".dmg", ignoreCase = true) }
            else ->
                assets.firstOrNull { it.name.endsWith(".deb", ignoreCase = true) }
                    ?: assets.firstOrNull { it.name.endsWith(".AppImage", ignoreCase = true) }
        }
    }

    fun parseLatestDesktopRelease(
        rawJson: String,
        currentVersion: String = DesktopAppInfo.VERSION,
    ): UpdateCheckResult {
        val array = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull()
            ?: return UpdateCheckResult.Failed("Unexpected response from GitHub releases API.")

        val candidates = array.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val isDraft = obj["draft"]?.jsonPrimitive?.booleanOrNull == true
            val isPrerelease = obj["prerelease"]?.jsonPrimitive?.booleanOrNull == true
            val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (isDraft || isPrerelease || !tag.startsWith(DesktopAppInfo.TAG_PREFIX, ignoreCase = true)) {
                return@mapNotNull null
            }
            val assets = obj["assets"]?.let { assetsEl ->
                runCatching { assetsEl.jsonArray }.getOrNull()?.mapNotNull { a ->
                    val ao = runCatching { a.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val name = ao["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val url = ao["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val size = ao["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    GitHubReleaseAsset(name = name, downloadUrl = url, sizeBytes = size)
                }.orEmpty()
            }.orEmpty()

            DesktopUpdateInfo(
                tagName = tag,
                version = tag.removePrefix(DesktopAppInfo.TAG_PREFIX).removePrefix("v"),
                title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tag,
                releaseNotes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull ?: DesktopAppInfo.RELEASES_PAGE_URL,
                publishedAt = obj["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10),
                asset = pickBestAsset(assets),
            )
        }

        val newest = candidates.maxWithOrNull { a, b ->
            val ap = parseVersionParts(a.tagName)
            val bp = parseVersionParts(b.tagName)
            val len = maxOf(ap.size, bp.size)
            var cmp = 0
            for (i in 0 until len) {
                val diff = ap.getOrElse(i) { 0 }.compareTo(bp.getOrElse(i) { 0 })
                if (diff != 0) {
                    cmp = diff
                    break
                }
            }
            cmp
        } ?: return UpdateCheckResult.UpToDate(currentVersion, null)

        return if (isNewerVersion(newest.tagName, currentVersion)) {
            UpdateCheckResult.UpdateAvailable(newest)
        } else {
            UpdateCheckResult.UpToDate(currentVersion, newest.tagName)
        }
    }

    suspend fun checkForUpdates(
        currentVersion: String = DesktopAppInfo.VERSION,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val conn = (URI("${DesktopAppInfo.RELEASES_API_URL}?per_page=20").toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "CloudStream-Desktop/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Failed("GitHub returned HTTP $code while checking updates.")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseLatestDesktopRelease(body, currentVersion)
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            UpdateCheckResult.Failed(t.message ?: "Unable to reach GitHub to check for updates.")
        }
    }

    suspend fun downloadAsset(
        asset: GitHubReleaseAsset,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = DesktopPaths.cacheDir.resolve("updates")
        updatesDir.mkdirs()
        val safeName = asset.name.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
        val dest = File(updatesDir, safeName)
        val tmp = File(updatesDir, "$safeName.part")
        try {
            var currentUrl = asset.downloadUrl
            var redirects = 0
            while (redirects < 6) {
                val conn = (URI(currentUrl).toURL().openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 60_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "CloudStream-Desktop/${DesktopAppInfo.VERSION}")
                }
                try {
                    val code = conn.responseCode
                    if (code in 301..308) {
                        val loc = conn.getHeaderField("Location") ?: error("Redirect missing Location header")
                        currentUrl = URI(currentUrl).resolve(loc).toString()
                        redirects++
                        continue
                    }
                    if (code !in 200..299) {
                        error("HTTP $code downloading update asset")
                    }
                    val total = if (conn.contentLengthLong > 0L) conn.contentLengthLong else asset.sizeBytes
                    var downloaded = 0L
                    var lastPct = -1
                    conn.inputStream.buffered(64 * 1024).use { input ->
                        FileOutputStream(tmp).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                downloaded += n
                                val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct, downloaded, total)
                                }
                            }
                        }
                    }
                    if (tmp.length() <= 0L) error("Downloaded update file is empty")
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) {
                        tmp.copyTo(dest, overwrite = true)
                        tmp.delete()
                    }
                    onProgress(100, dest.length(), dest.length())
                    return@withContext Result.success(dest)
                } finally {
                    conn.disconnect()
                }
            }
            error("Too many redirects while downloading update")
        } catch (ce: CancellationException) {
            runCatching { tmp.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            Result.failure(t)
        }
    }

    fun launchInstallerOrReveal(file: File): Result<String> = runCatching {
        if (!file.exists()) error("Update file not found: ${file.name}")
        if (DesktopPaths.currentOs == DesktopOs.Windows &&
            (file.extension.equals("exe", ignoreCase = true) || file.extension.equals("msi", ignoreCase = true))
        ) {
            if (file.extension.equals("msi", ignoreCase = true)) {
                ProcessBuilder("msiexec", "/i", file.absolutePath).start()
            } else {
                ProcessBuilder(file.absolutePath).start()
            }
            "Launched installer: ${file.name}"
        } else {
            DesktopPaths.revealInFileManager(file)
            "Opened folder containing ${file.name}"
        }
    }
}
