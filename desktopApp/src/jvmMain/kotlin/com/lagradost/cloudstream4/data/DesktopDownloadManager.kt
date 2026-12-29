package com.lagradost.cloudstream4.data

import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DesktopDownloadManager(
    private val settings: AppSettings,
    private val downloadsFile: File = DesktopPaths.downloadsFile,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val lock = Any()
    @Volatile
    private var configuredParallel = settings.general.parallelDownloads.get().coerceIn(1, 6)
    @Volatile
    private var queueSemaphore = Semaphore(configuredParallel)

    private val _tasks = MutableStateFlow(loadInitialTasks())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private fun currentSemaphore(): Semaphore {
        val desired = settings.general.parallelDownloads.get().coerceIn(1, 6)
        if (desired != configuredParallel) {
            synchronized(lock) {
                if (desired != configuredParallel) {
                    configuredParallel = desired
                    queueSemaphore = Semaphore(desired)
                }
            }
        }
        return queueSemaphore
    }

    private fun loadInitialTasks(): List<DownloadTask> {
        return DesktopStorage.readJson<List<DownloadTask>>(downloadsFile, emptyList()).map { task ->
            // Active downloads interrupted by app exit become Paused so partial bytes can resume cleanly
            if (task.status == DownloadStatus.Downloading || task.status == DownloadStatus.Queued) {
                task.copy(status = DownloadStatus.Paused, speedBytesPerSec = 0L)
            } else task
        }
    }

    @Volatile
    private var lastPersistMs = 0L

    private fun persist(list: List<DownloadTask>, immediate: Boolean = true) {
        if (immediate) {
            lastPersistMs = System.currentTimeMillis()
            runCatching { DesktopStorage.writeJsonAtomic(downloadsFile, list, compact = true) }
        } else {
            val now = System.currentTimeMillis()
            if (now - lastPersistMs >= 2_500L) {
                lastPersistMs = now
                DesktopStorage.writeJsonAsync(downloadsFile, list, compact = true)
            }
        }
    }

    private fun updateTask(
        id: String,
        immediatePersist: Boolean = true,
        transform: (DownloadTask) -> DownloadTask,
    ) {
        val next: List<DownloadTask>
        synchronized(lock) {
            var found = false
            next = _tasks.value.map {
                if (it.id == id) {
                    found = true
                    transform(it)
                } else it
            }
            if (!found) return
            _tasks.value = next
        }
        persist(next, immediate = immediatePersist)
    }

    fun shutdown() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        pausedIds.clear()
        val snap = synchronized(lock) { _tasks.value }
        persist(snap, immediate = true)
    }

    fun enqueue(
        title: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        preferredFileName: String? = null,
    ): DownloadTask {
        val dir = DesktopPaths.resolveDownloadsDir(settings.general.downloadPath.get())
        val isHls = isHlsUrl(url)
        val ext = guessExtension(url, isHls)
        val baseName = sanitizeFileName(preferredFileName ?: title)
        val outputFile = uniqueFile(dir, baseName, ext)

        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { baseName },
            url = url.trim(),
            outputPath = outputFile.absolutePath,
            headers = headers,
            isHls = isHls,
            status = DownloadStatus.Queued,
        )

        val next: List<DownloadTask>
        synchronized(lock) {
            next = listOf(task) + _tasks.value
            _tasks.value = next
        }
        persist(next, immediate = true)

        startJob(task, resumePartial = false)
        return task
    }

    fun pause(id: String) {
        val existing = _tasks.value.firstOrNull { it.id == id } ?: return
        if (existing.status != DownloadStatus.Downloading && existing.status != DownloadStatus.Queued) return
        pausedIds.add(id)
        jobs.remove(id)?.cancel()
        updateTask(id) {
            it.copy(
                status = DownloadStatus.Paused,
                speedBytesPerSec = 0L,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    fun resume(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.status == DownloadStatus.Downloading || task.status == DownloadStatus.Queued) return
        pausedIds.remove(id)
        val queued = task.copy(
            status = DownloadStatus.Queued,
            errorMessage = null,
            updatedAtMs = System.currentTimeMillis(),
        )
        updateTask(id) { queued }
        startJob(queued, resumePartial = true)
    }

    fun retry(id: String) {
        val task = _tasks.value.firstOrNull { it.id == id } ?: return
        if (task.status == DownloadStatus.Downloading) return
        pausedIds.remove(id)
        val reset = task.copy(
            status = DownloadStatus.Queued,
            bytesDownloaded = 0L,
            speedBytesPerSec = 0L,
            completedSegments = 0,
            errorMessage = null,
            updatedAtMs = System.currentTimeMillis(),
        )
        updateTask(id) { reset }
        startJob(reset, resumePartial = false)
    }

    fun moveToFront(id: String) {
        val next: List<DownloadTask>
        synchronized(lock) {
            val target = _tasks.value.firstOrNull { it.id == id } ?: return
            next = listOf(target) + _tasks.value.filterNot { it.id == id }
            _tasks.value = next
        }
        persist(next, immediate = true)
    }

    fun pauseAll() {
        _tasks.value
            .filter { it.status == DownloadStatus.Downloading || it.status == DownloadStatus.Queued }
            .forEach { pause(it.id) }
    }

    fun resumeAll() {
        _tasks.value
            .filter { it.status == DownloadStatus.Paused }
            .forEach { resume(it.id) }
    }

    fun cancel(id: String) {
        pausedIds.remove(id)
        jobs.remove(id)?.cancel()
        updateTask(id) {
            it.copy(
                status = DownloadStatus.Cancelled,
                speedBytesPerSec = 0L,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    fun remove(id: String, deleteFile: Boolean = false) {
        pausedIds.remove(id)
        jobs.remove(id)?.cancel()
        val existing = _tasks.value.firstOrNull { it.id == id }
        if (deleteFile && existing != null) {
            runCatching { File(existing.outputPath).delete() }
        }
        val next: List<DownloadTask>
        synchronized(lock) {
            next = _tasks.value.filterNot { it.id == id }
            _tasks.value = next
        }
        persist(next, immediate = true)
    }

    fun clearCompleted() {
        val next: List<DownloadTask>
        synchronized(lock) {
            next = _tasks.value.filterNot { it.status == DownloadStatus.Completed }
            _tasks.value = next
        }
        persist(next, immediate = true)
    }

    private fun startJob(task: DownloadTask, resumePartial: Boolean) {
        val semaphore = currentSemaphore()
        val job = scope.launch {
            semaphore.withPermit {
                if (pausedIds.contains(task.id)) return@withPermit
                updateTask(task.id) {
                    it.copy(status = DownloadStatus.Downloading, errorMessage = null, updatedAtMs = System.currentTimeMillis())
                }
                try {
                    if (task.isHls) {
                        downloadHls(task, resumePartial)
                    } else {
                        downloadDirect(task, resumePartial)
                    }
                    updateTask(task.id) {
                        it.copy(
                            status = DownloadStatus.Completed,
                            speedBytesPerSec = 0L,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                } catch (_: CancellationException) {
                    val isPaused = pausedIds.remove(task.id)
                    updateTask(task.id) {
                        it.copy(
                            status = if (isPaused) DownloadStatus.Paused else DownloadStatus.Cancelled,
                            speedBytesPerSec = 0L,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                } catch (t: Throwable) {
                    updateTask(task.id) {
                        it.copy(
                            status = DownloadStatus.Failed,
                            speedBytesPerSec = 0L,
                            errorMessage = t.message ?: t::class.simpleName ?: "Download failed",
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                } finally {
                    pausedIds.remove(task.id)
                    jobs.remove(task.id)
                }
            }
        }
        jobs[task.id] = job
    }

    private suspend fun downloadDirect(task: DownloadTask, resumePartial: Boolean) {
        val outputFile = File(task.outputPath)
        outputFile.parentFile?.mkdirs()
        val existingBytes = if (resumePartial && outputFile.isFile) outputFile.length() else 0L
        val requestHeaders = if (existingBytes > 0L) {
            task.headers + ("Range" to "bytes=$existingBytes-")
        } else {
            task.headers
        }
        app.get(task.url, headers = requestHeaders).okhttpResponse.use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} ${response.message}")
            }
            val appendMode = existingBytes > 0L && response.code == 206
            val body = response.body
            val remainingLen = body.contentLength().takeIf { it > 0L }
            val total = when {
                appendMode && remainingLen != null -> existingBytes + remainingLen
                remainingLen != null -> remainingLen
                else -> null
            }
            var downloaded = if (appendMode) existingBytes else 0L
            var lastEmitMs = System.currentTimeMillis()
            var lastBytes = downloaded
            val ctx = kotlinx.coroutines.currentCoroutineContext()

            body.byteStream().use { input ->
                java.io.FileOutputStream(outputFile, appendMode).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (!kotlinx.coroutines.currentCoroutineContext().let { ctx.get(kotlinx.coroutines.Job)?.isActive ?: true }) {
                            throw CancellationException("Download canceled")
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 300L) {
                            val deltaBytes = downloaded - lastBytes
                            val deltaSec = (now - lastEmitMs).coerceAtLeast(1L) / 1000.0
                            val speed = if (deltaSec > 0) (deltaBytes / deltaSec).toLong() else 0L
                            lastEmitMs = now
                            lastBytes = downloaded
                            updateTask(task.id, immediatePersist = false) {
                                it.copy(
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                    speedBytesPerSec = speed,
                                    updatedAtMs = now,
                                )
                            }
                        }
                    }
                }
            }
            updateTask(task.id, immediatePersist = true) {
                it.copy(bytesDownloaded = downloaded, totalBytes = total ?: downloaded, speedBytesPerSec = 0L)
            }
        }
    }

    private suspend fun downloadHls(task: DownloadTask, resumePartial: Boolean) {
        val outputFile = File(task.outputPath)
        outputFile.parentFile?.mkdirs()
        var playlistUrl = task.url
        var playlistText = app.get(playlistUrl, headers = task.headers).text

        val variantUrl = pickBestHlsVariant(playlistUrl, playlistText)
        if (variantUrl != null) {
            playlistUrl = variantUrl
            playlistText = app.get(playlistUrl, headers = task.headers).text
        }

        val segments = parseHlsSegments(playlistUrl, playlistText)
        require(segments.isNotEmpty()) { "HLS playlist contained no downloadable segments." }

        val startIndex = if (resumePartial && outputFile.isFile && outputFile.length() > 0L) {
            task.completedSegments.coerceIn(0, segments.size)
        } else {
            0
        }
        val appendMode = startIndex > 0
        var totalBytes = if (appendMode) outputFile.length() else 0L
        var lastEmitMs = System.currentTimeMillis()
        var lastBytes = totalBytes
        val ctx = kotlinx.coroutines.currentCoroutineContext()

        java.io.FileOutputStream(outputFile, appendMode).use { output ->
            val buffer = ByteArray(32 * 1024)
            for (index in startIndex until segments.size) {
                if (!ctx.isActive) throw CancellationException("HLS download canceled")
                val segmentUrl = segments[index]
                app.get(segmentUrl, headers = task.headers).okhttpResponse.use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Segment ${index + 1} HTTP ${resp.code}")
                    }
                    resp.body.byteStream().use { segIn ->
                        while (true) {
                            if (!ctx.isActive) throw CancellationException("HLS download canceled")
                            val read = segIn.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            totalBytes += read
                        }
                    }
                }
                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= 300L || index == segments.lastIndex) {
                    val deltaSec = (now - lastEmitMs).coerceAtLeast(1L) / 1000.0
                    val speed = ((totalBytes - lastBytes) / deltaSec).toLong().coerceAtLeast(0L)
                    lastEmitMs = now
                    lastBytes = totalBytes
                    updateTask(task.id, immediatePersist = (index == segments.lastIndex)) {
                        it.copy(
                            bytesDownloaded = totalBytes,
                            completedSegments = index + 1,
                            totalSegments = segments.size,
                            speedBytesPerSec = speed,
                            updatedAtMs = now,
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun isHlsUrl(url: String): Boolean {
            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return clean.endsWith(".m3u8") || clean.endsWith(".m3u")
        }

        fun guessExtension(url: String, isHls: Boolean): String {
            if (isHls) return "ts"
            val path = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                path.endsWith(".mp4") -> "mp4"
                path.endsWith(".mkv") -> "mkv"
                path.endsWith(".webm") -> "webm"
                path.endsWith(".avi") -> "avi"
                path.endsWith(".mov") -> "mov"
                path.endsWith(".mp3") -> "mp3"
                path.endsWith(".m4a") -> "m4a"
                else -> "mp4"
            }
        }

        fun sanitizeFileName(raw: String): String {
            return raw
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trimEnd('.')
                .take(120)
                .ifBlank { "cloudstream_download" }
        }

        private fun uniqueFile(dir: File, baseName: String, ext: String): File {
            var candidate = File(dir, "$baseName.$ext")
            var index = 1
            while (candidate.exists()) {
                candidate = File(dir, "$baseName ($index).$ext")
                index++
            }
            return candidate
        }

        fun pickBestHlsVariant(baseUrl: String, playlist: String): String? {
            if (!playlist.contains("#EXT-X-STREAM-INF", ignoreCase = true)) return null
            val lines = playlist.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            var bestBw = -1L
            var bestUrl: String? = null
            val bwRegex = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)

            for (i in lines.indices) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    val bw = bwRegex.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val next = lines.getOrNull(i + 1) ?: continue
                    if (!next.startsWith("#") && bw >= bestBw) {
                        bestBw = bw
                        bestUrl = resolveRelativeUrl(baseUrl, next)
                    }
                }
            }
            return bestUrl
        }

        fun parseHlsSegments(baseUrl: String, playlist: String): List<String> =
            playlist.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { resolveRelativeUrl(baseUrl, it) }
                .toList()

        fun resolveRelativeUrl(baseUrl: String, relative: String): String {
            if (relative.startsWith("http://", true) || relative.startsWith("https://", true)) {
                return relative
            }
            return runCatching {
                URI(baseUrl).resolve(relative).toString()
            }.getOrDefault(relative)
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return "%.1f KB".format(kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return "%.1f MB".format(mb)
            val gb = mb / 1024.0
            return "%.2f GB".format(gb)
        }

        fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"
    }
}
