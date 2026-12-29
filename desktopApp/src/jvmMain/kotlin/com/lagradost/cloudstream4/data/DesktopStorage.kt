package com.lagradost.cloudstream4.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object DesktopStorage {
    val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Compact JSON serializer for high-frequency state stores (smaller disk footprint & faster GC).
     */
    val compactJson: Json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
        coerceInputValues = true
    }

    private val fileLocks = ConcurrentHashMap<String, Any>()
    private val tempCounter = AtomicLong(0L)
    private val pendingAsyncWrites = ConcurrentHashMap<String, () -> Unit>()
    private val writerExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "cloudstream-storage-writer").apply { isDaemon = true }
    }

    fun stripBom(raw: String): String = raw.removePrefix("\uFEFF").trim()

    inline fun <reified T> decodeJson(raw: String): T =
        json.decodeFromString(stripBom(raw))

    inline fun <reified T> readJson(file: File, default: T): T {
        if (!file.exists() || file.length() == 0L) return default
        return runCatching {
            decodeJson<T>(file.readText(Charsets.UTF_8))
        }.getOrDefault(default)
    }

    private fun lockFor(file: File): Any =
        fileLocks.computeIfAbsent(file.canonicalPath) { Any() }

    /**
     * Thread-safe atomic JSON write with unique temp filenames, retry on transient Windows file locks
     * (e.g., Defender scanning), and guaranteed temp-file cleanup.
     */
    inline fun <reified T> writeJsonAtomic(file: File, value: T, compact: Boolean = false) {
        val encoded = if (compact) compactJson.encodeToString(value) else json.encodeToString(value)
        writeEncodedAtomic(file, encoded)
    }

    fun writeEncodedAtomic(file: File, encoded: String) {
        val canonicalKey = file.canonicalPath
        synchronized(lockFor(file)) {
            // Discard any older queued async payload so it can never clobber this newer snapshot
            pendingAsyncWrites.remove(canonicalKey)
            val parent = file.parentFile ?: file.absoluteFile.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            @Suppress("DEPRECATION")
            val tid = Thread.currentThread().id
            val unique = "${file.name}.$tid.${tempCounter.incrementAndGet()}.tmp"
            val temp = File(parent, unique)
            try {
                temp.writeText(encoded, Charsets.UTF_8)
                var attempt = 0
                while (true) {
                    try {
                        try {
                            Files.move(
                                temp.toPath(),
                                file.toPath(),
                                StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.ATOMIC_MOVE,
                            )
                        } catch (_: AtomicMoveNotSupportedException) {
                            Files.move(
                                temp.toPath(),
                                file.toPath(),
                                StandardCopyOption.REPLACE_EXISTING,
                            )
                        }
                        break
                    } catch (e: java.nio.file.AccessDeniedException) {
                        attempt++
                        if (attempt >= 3) throw e
                        Thread.sleep(20L * attempt)
                    } catch (e: java.io.IOException) {
                        attempt++
                        if (attempt >= 3) throw e
                        Thread.sleep(20L * attempt)
                    }
                }
            } finally {
                if (temp.exists()) {
                    runCatching { temp.delete() }
                }
            }
        }
    }

    /**
     * Coalesces high-frequency disk writes off the Compose UI thread.
     * Newer writes for the same file overwrite older queued payloads before flushing.
     */
    inline fun <reified T> writeJsonAsync(file: File, value: T, compact: Boolean = true) {
        val encoded = if (compact) compactJson.encodeToString(value) else json.encodeToString(value)
        enqueueEncodedAsync(file, encoded)
    }

    fun enqueueEncodedAsync(file: File, encoded: String) {
        val key = file.canonicalPath
        val wasAbsent = pendingAsyncWrites.put(key) {
            runCatching { writeEncodedAtomic(file, encoded) }
        } == null
        if (wasAbsent) {
            runCatching {
                writerExecutor.schedule({
                    val task = pendingAsyncWrites.remove(key)
                    task?.invoke()
                }, 80L, TimeUnit.MILLISECONDS)
            }
        }
    }

    /**
     * Synchronously drains all queued async writes (called during app shutdown and in tests).
     */
    fun flushAsyncWrites() {
        val keys = pendingAsyncWrites.keys.toList()
        for (key in keys) {
            pendingAsyncWrites.remove(key)?.invoke()
        }
    }

    /**
     * Appends a capped crash entry to `crash.log` without throwing.
     */
    fun appendCrashLog(crashFile: File, threadName: String, throwable: Throwable) {
        runCatching {
            crashFile.parentFile?.mkdirs()
            if (crashFile.exists() && crashFile.length() > 256L * 1024L) {
                val backup = File(crashFile.parentFile, "${crashFile.name}.old")
                if (backup.exists()) backup.delete()
                crashFile.renameTo(backup)
            }
            val stamp = java.time.Instant.now().toString()
            val trace = throwable.stackTraceToString().take(8000)
            crashFile.appendText("[$stamp] Thread=$threadName\n$trace\n\n", Charsets.UTF_8)
        }
    }
}
