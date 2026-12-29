package com.lagradost.cloudstream4.player

import com.lagradost.cloudstream4.DesktopOs
import com.lagradost.cloudstream4.DesktopPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.ZipInputStream

/**
 * On-demand fallback installer for the official VideoLAN 64-bit libvlc runtime + full codec suite.
 * Used when the app is run from a bare jar or an installation missing the bundled `vlc/` directory.
 */
object VlcEngineDownloader {
    private val mirrorUrls = listOf(
        "https://download.videolan.org/pub/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.zip",
        "https://download.videolan.org/pub/videolan/vlc/3.0.23/win64/vlc-3.0.23-win64.zip",
        "https://download.videolan.org/pub/videolan/vlc/3.0.21/win64/vlc-3.0.21-win64.zip",
        "https://ftp.osuosl.org/pub/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.zip",
        "https://ftp.osuosl.org/pub/videolan/vlc/3.0.21/win64/vlc-3.0.21-win64.zip",
    )

    fun installDir(): File = DesktopPaths.configDir.resolve("vlc")

    fun isInstalled(dir: File = installDir()): Boolean =
        dir.resolve("libvlc.dll").isFile &&
            dir.resolve("libvlccore.dll").isFile &&
            dir.resolve("plugins").isDirectory

    suspend fun downloadAndInstallWindows(
        onProgress: (percent: Int, status: String) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (DesktopPaths.currentOs != DesktopOs.Windows) {
            return@withContext Result.failure(
                UnsupportedOperationException("Automatic codec engine download is for Windows 64-bit. On Linux/macOS, install VLC via your package manager."),
            )
        }
        val targetDir = installDir()
        val tempZip = DesktopPaths.cacheDir.resolve("vlc-win64-engine.zip")
        var lastError: Throwable? = null
        try {
            tempZip.parentFile?.mkdirs()
            var downloaded = false
            for (url in mirrorUrls) {
                try {
                    onProgress(0, "Connecting to VideoLAN mirror...")
                    downloadFile(url, tempZip) { pct ->
                        onProgress((pct * 0.72f).toInt().coerceIn(0, 72), "Downloading codec engine ($pct%)...")
                    }
                    if (tempZip.length() > 20L * 1024L * 1024L) {
                        downloaded = true
                        break
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                }
            }
            if (!downloaded) {
                return@withContext Result.failure(
                    lastError ?: IllegalStateException("Failed to download VLC codec engine from VideoLAN mirrors."),
                )
            }

            onProgress(75, "Extracting libvlc & codecs (HEVC, AVC, MPEG-4, DivX, AAC, M4A, AV1)...")
            val stagingDir = DesktopPaths.cacheDir.resolve("vlc-staging")
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            extractRequiredEntries(tempZip, stagingDir) { extracted ->
                val p = (75 + (extracted / 18)).coerceIn(75, 96)
                onProgress(p, "Extracting codec plugins ($extracted files)...")
            }

            if (!isInstalled(stagingDir)) {
                return@withContext Result.failure(
                    IllegalStateException("Downloaded archive did not contain libvlc.dll, libvlccore.dll, and plugins/."),
                )
            }

            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.parentFile?.mkdirs()
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            }
            onProgress(100, "Codec engine installed!")
            Result.success(targetDir)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    private fun downloadFile(urlStr: String, dest: File, onPercent: (Int) -> Unit) {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects < 6) {
            val conn = (URI(currentUrl).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "CloudStream-Desktop/${com.lagradost.cloudstream4.DesktopAppInfo.VERSION}")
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
                    error("HTTP $code downloading $currentUrl")
                }
                val total = conn.contentLengthLong
                var readTotal = 0L
                var lastPct = -1
                conn.inputStream.buffered(64 * 1024).use { input ->
                    FileOutputStream(dest).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            if (total > 0L) {
                                val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onPercent(pct)
                                }
                            }
                        }
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        error("Too many redirects while downloading VLC engine")
    }

    private fun extractRequiredEntries(zipFile: File, targetDir: File, onFileExtracted: (Int) -> Unit) {
        val canonicalTarget = targetDir.canonicalFile
        var count = 0
        ZipInputStream(zipFile.inputStream().buffered(64 * 1024)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val parts = entry.name.replace('\\', '/').split('/').filter { it.isNotEmpty() }
                if (parts.size < 2) {
                    zis.closeEntry()
                    continue
                }
                val rel = parts.drop(1).joinToString("/")
                val wanted = rel == "libvlc.dll" ||
                    rel == "libvlccore.dll" ||
                    rel.startsWith("plugins/") ||
                    rel.startsWith("lua/") ||
                    rel.startsWith("hrtfs/")
                if (!wanted) {
                    zis.closeEntry()
                    continue
                }
                val outFile = File(canonicalTarget, rel).canonicalFile
                if (!outFile.path.startsWith(canonicalTarget.path + File.separator)) {
                    zis.closeEntry()
                    continue // guard against zip-slip
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        zis.copyTo(fos, 32 * 1024)
                    }
                    count++
                    if (count % 15 == 0) onFileExtracted(count)
                }
                zis.closeEntry()
            }
        }
        onFileExtracted(count)
    }
}
