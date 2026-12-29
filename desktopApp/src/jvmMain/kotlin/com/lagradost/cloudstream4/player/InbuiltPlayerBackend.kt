package com.lagradost.cloudstream4.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.lagradost.cloudstream4.DesktopOs
import com.lagradost.cloudstream4.DesktopPaths
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.WString
import com.sun.jna.win32.StdCallLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

private interface WinKernel32 : StdCallLibrary {
    fun SetDllDirectoryW(lpPathName: WString?): Boolean

    companion object {
        val instance: WinKernel32? by lazy {
            runCatching { Native.load("kernel32", WinKernel32::class.java) }.getOrNull()
        }
    }
}

data class PlayerTrack(
    val id: Int,
    val label: String,
    val isSelected: Boolean,
)

enum class PlayerAspectMode(val label: String, val ratioString: String?) {
    Fit("Fit", null),
    Fill("Fill", null),
    Zoom("Zoom", null),
    Ratio16x9("16:9", "16:9"),
    Ratio4x3("4:3", "4:3"),
}

data class InbuiltPlayerState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val bufferPercent: Float = 0f,
    val positionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val volume: Int = 100,
    val isMuted: Boolean = false,
    val speed: Float = 1.0f,
    val aspectMode: PlayerAspectMode = PlayerAspectMode.Fit,
    val audioTracks: List<PlayerTrack> = emptyList(),
    val subtitleTracks: List<PlayerTrack> = emptyList(),
    val errorMessage: String? = null,
    val backendName: String = "Inbuilt Player",
    val nativeAvailable: Boolean = true,
    val finished: Boolean = false,
)

interface InbuiltPlayerBackend {
    val state: StateFlow<InbuiltPlayerState>
    val frameTick: StateFlow<Long>
    val currentFrame: ImageBitmap?

    fun open(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        startPositionSeconds: Long = 0L,
        subtitlePath: String? = null,
        preloadSeconds: Int = 20,
    )

    fun playPause()
    fun setPaused(paused: Boolean)
    fun seekTo(seconds: Long)
    fun seekBy(deltaSeconds: Long)
    fun setVolume(percent: Int)
    fun toggleMute()
    fun setSpeed(rate: Float)
    fun setAspectMode(mode: PlayerAspectMode)
    fun selectAudioTrack(id: Int)
    fun selectSubtitleTrack(id: Int)
    fun addExternalSubtitle(path: String)
    fun release()
}

object InbuiltPlayerHelpers {
    fun filterTracks(tracks: List<PlayerTrack>, query: String): List<PlayerTrack> {
        val q = query.trim()
        if (q.isEmpty()) return tracks
        return tracks.filter { it.label.contains(q, ignoreCase = true) }
    }

    fun clampVolume(percent: Int): Int = percent.coerceIn(0, 150)

    fun clampSpeed(rate: Float): Float = rate.coerceIn(0.25f, 2.0f)

    fun nextAspectMode(current: PlayerAspectMode): PlayerAspectMode {
        val entries = PlayerAspectMode.entries
        return entries[(entries.indexOf(current) + 1) % entries.size]
    }
}

object InbuiltPlayerFactory {
    fun create(
        initialVolume: Int = 100,
        initialSpeed: Float = 1.0f,
    ): InbuiltPlayerBackend {
        return runCatching {
            val locatedDir = locateAndRegisterNativeDir()
            val discovered = if (locatedDir != null) {
                true
            } else {
                NativeDiscovery().discover()
            }
            if (!discovered) {
                return FallbackInbuiltBackend(
                    "Built-in media engine (libvlc + codecs) was not found. Click \"Download Built-in Codec Engine\" below to install all codecs (HEVC, AVC, MPEG-4, DivX, AV1, AAC, M4A, AC3, DTS, FLAC, Opus, HLS/DASH) automatically, or open in an external player.",
                )
            }
            val label = if (locatedDir != null && locatedDir.canonicalPath.startsWith(DesktopPaths.configDir.canonicalPath)) {
                "VLC Full Codecs (Local)"
            } else if (locatedDir != null && isBundledPath(locatedDir)) {
                "VLC Full Codecs (Bundled)"
            } else {
                "VLC Full Codecs (System)"
            }
            VlcjInbuiltBackend(initialVolume, initialSpeed, label)
        }.getOrElse { err ->
            FallbackInbuiltBackend(
                "Unable to initialize inbuilt media engine: ${err.message ?: err::class.simpleName}. You can download the built-in codec engine or open this stream in an external player.",
            )
        }
    }

    private fun isBundledPath(dir: File): Boolean {
        val resDir = System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let(::File)
        return resDir != null && runCatching { dir.canonicalPath.startsWith(resDir.canonicalPath) }.getOrDefault(false)
    }

    fun candidateVlcDirectories(): List<File> {
        val out = LinkedHashSet<File>()
        // 1. Compose Desktop bundled app resources (MSI, EXE, and portable zip)
        System.getProperty("compose.application.resources.dir")
            ?.takeIf { it.isNotBlank() }
            ?.let { res ->
                out += File(res, "vlc")
                out += File(res)
            }
        // 2. Executable directory siblings (for portable / jpackage layouts)
        runCatching {
            ProcessHandle.current().info().command().orElse(null)?.let { cmd ->
                val exeDir = File(cmd).parentFile
                if (exeDir != null) {
                    out += File(exeDir, "app/resources/vlc")
                    out += File(exeDir, "resources/vlc")
                    out += File(exeDir, "vlc")
                }
            }
        }
        // 3. Working directory siblings
        val userDir = System.getProperty("user.dir")?.takeIf { it.isNotBlank() }?.let(::File)
        if (userDir != null) {
            out += File(userDir, "app/resources/vlc")
            out += File(userDir, "resources/vlc")
            out += File(userDir, "vlc")
            out += File(userDir, "desktopApp/src/appResources/windows/vlc")
        }
        // 4. On-demand downloaded engine in appDataDir
        out += VlcEngineDownloader.installDir()
        // 5. Standard OS VLC installations
        when (DesktopPaths.currentOs) {
            DesktopOs.Windows -> {
                out += File("""C:\Program Files\VideoLAN\VLC""")
                out += File("""C:\Program Files (x86)\VideoLAN\VLC""")
                System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let {
                    out += File(it, """Programs\VLC""")
                }
                System.getenv("USERPROFILE")?.takeIf { it.isNotBlank() }?.let {
                    out += File(it, """scoop\apps\vlc\current""")
                }
            }
            DesktopOs.MacOS -> {
                out += File("/Applications/VLC.app/Contents/MacOS/lib")
                out += File("/opt/homebrew/lib")
            }
            else -> {
                out += File("/usr/lib/x86_64-linux-gnu")
                out += File("/usr/lib")
                out += File("/usr/local/lib")
            }
        }
        return out.toList()
    }

    private fun hasLibVlcBinary(dir: File): Boolean {
        if (!dir.isDirectory) return false
        return when (DesktopPaths.currentOs) {
            DesktopOs.Windows -> File(dir, "libvlc.dll").isFile && File(dir, "libvlccore.dll").isFile
            DesktopOs.MacOS -> File(dir, "libvlc.dylib").isFile
            else -> File(dir, "libvlc.so").isFile || File(dir, "libvlc.so.5").isFile
        }
    }

    private fun locateAndRegisterNativeDir(): File? {
        val validDir = candidateVlcDirectories().firstOrNull(::hasLibVlcBinary) ?: return null
        val abs = validDir.absolutePath
        runCatching { System.setProperty("jna.library.path", abs) }
        runCatching { NativeLibrary.addSearchPath(RuntimeUtil.getLibVlcLibraryName(), abs) }
        runCatching { NativeLibrary.addSearchPath("libvlc", abs) }
        runCatching { NativeLibrary.addSearchPath("vlc", abs) }
        if (DesktopPaths.currentOs == DesktopOs.Windows) {
            runCatching { NativeLibrary.addSearchPath("libvlccore", abs) }
            // Ensure Windows loader resolves libvlccore.dll and plugins/ transitive DLLs
            runCatching { WinKernel32.instance?.SetDllDirectoryW(WString(abs)) }
            runCatching { NativeLibrary.getInstance(File(validDir, "libvlccore.dll").absolutePath) }
        }
        return validDir
    }
}

private class FallbackInbuiltBackend(reason: String) : InbuiltPlayerBackend {
    private val _state = MutableStateFlow(
        InbuiltPlayerState(
            nativeAvailable = false,
            errorMessage = reason,
            backendName = "Inbuilt Player (Engine Missing)",
        ),
    )
    override val state: StateFlow<InbuiltPlayerState> = _state.asStateFlow()
    private val _frameTick = MutableStateFlow(0L)
    override val frameTick: StateFlow<Long> = _frameTick.asStateFlow()
    override val currentFrame: ImageBitmap? = null

    override fun open(
        url: String,
        headers: Map<String, String>,
        referer: String?,
        startPositionSeconds: Long,
        subtitlePath: String?,
        preloadSeconds: Int,
    ) = Unit

    override fun playPause() = Unit
    override fun setPaused(paused: Boolean) = Unit
    override fun seekTo(seconds: Long) = Unit
    override fun seekBy(deltaSeconds: Long) = Unit
    override fun setVolume(percent: Int) = Unit
    override fun toggleMute() = Unit
    override fun setSpeed(rate: Float) = Unit
    override fun setAspectMode(mode: PlayerAspectMode) = Unit
    override fun selectAudioTrack(id: Int) = Unit
    override fun selectSubtitleTrack(id: Int) = Unit
    override fun addExternalSubtitle(path: String) = Unit
    override fun release() = Unit
}

private class VlcjInbuiltBackend(
    initialVolume: Int,
    initialSpeed: Float,
    backendLabel: String,
) : InbuiltPlayerBackend {
    private val _state = MutableStateFlow(
        InbuiltPlayerState(
            volume = InbuiltPlayerHelpers.clampVolume(initialVolume),
            speed = InbuiltPlayerHelpers.clampSpeed(initialSpeed),
            backendName = backendLabel,
            nativeAvailable = true,
        ),
    )
    override val state: StateFlow<InbuiltPlayerState> = _state.asStateFlow()

    private val _frameTick = MutableStateFlow(0L)
    override val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    @Volatile
    override var currentFrame: ImageBitmap? = null
        private set

    private val released = AtomicBoolean(false)
    private val controlExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "cloudstream-vlc-ctrl").apply { isDaemon = true }
    }

    @Volatile
    private var factory: MediaPlayerFactory? = null

    @Volatile
    private var mediaPlayer: EmbeddedMediaPlayer? = null

    private val frameLock = Any()
    private var frameWidth = 0
    private var frameHeight = 0
    private var stagingBytes = ByteArray(0)
    private var hasNewFrame = false
    private var lastEmitNs = 0L

    // Double-buffered UI-thread-owned Bitmaps (never closed while Compose holds a reference; constant RAM)
    private val uiBitmaps = arrayOfNulls<Bitmap>(2)
    private val uiImages = arrayOfNulls<ImageBitmap>(2)
    private var uiBufferIdx = 0
    private var uiBitmapW = 0
    private var uiBitmapH = 0
    private var uiCopyBytes = ByteArray(0)

    private val bufferFormatCallback = object : BufferFormatCallback {
        override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
            // Cap video frame buffer to 1280x720 max (aspect-preserving) to keep RAM flat & prevent 4K crashes
            val maxW = 1280
            val maxH = 720
            val sw = sourceWidth.coerceAtLeast(2)
            val sh = sourceHeight.coerceAtLeast(2)
            val scale = minOf(1.0, maxW.toDouble() / sw, maxH.toDouble() / sh)
            val w = ((sw * scale).toInt() and 1.inv()).coerceAtLeast(2)
            val h = ((sh * scale).toInt() and 1.inv()).coerceAtLeast(2)
            synchronized(frameLock) {
                frameWidth = w
                frameHeight = h
                val needed = w * h * 4
                if (stagingBytes.size != needed) {
                    stagingBytes = ByteArray(needed)
                }
                hasNewFrame = false
            }
            return RV32BufferFormat(w, h)
        }

        override fun allocatedBuffers(buffers: Array<ByteBuffer>) = Unit
    }

    private val renderCallback = RenderCallback { _, nativeBuffers, bufferFormat ->
        if (released.get() || nativeBuffers.isEmpty()) return@RenderCallback
        val buf = nativeBuffers[0] ?: return@RenderCallback
        val nowNs = System.nanoTime()
        // Throttle UI frame notifications to ~30 FPS to drastically reduce RAM & CPU pressure
        if (nowNs - lastEmitNs < 30_000_000L) return@RenderCallback
        synchronized(frameLock) {
            if (released.get()) return@RenderCallback
            val w = bufferFormat.width
            val h = bufferFormat.height
            val rowBytes = w * 4
            val needed = rowBytes * h
            if (stagingBytes.size != needed || needed <= 0) return@RenderCallback
            val pitch = bufferFormat.pitches?.firstOrNull()?.takeIf { it >= rowBytes } ?: rowBytes
            buf.rewind()
            copyRgbaRows(buf, stagingBytes, rowBytes, h, pitch)
            frameWidth = w
            frameHeight = h
            hasNewFrame = true
        }
        lastEmitNs = nowNs
        _frameTick.update { it + 1L }
    }

    /**
     * Copies the latest decoded BGRA frame into double-buffered UI-thread-owned Skia Bitmaps without
     * ever closing a Bitmap that Compose may still be drawing. Zero native crashes and flat RAM.
     */
    fun getUiSafeFrame(): ImageBitmap? {
        if (released.get()) return currentFrame
        val w: Int
        val h: Int
        synchronized(frameLock) {
            if (!hasNewFrame || frameWidth <= 0 || frameHeight <= 0) return currentFrame
            w = frameWidth
            h = frameHeight
            val needed = w * h * 4
            if (stagingBytes.size != needed) return currentFrame
            if (uiCopyBytes.size != needed) {
                uiCopyBytes = ByteArray(needed)
            }
            System.arraycopy(stagingBytes, 0, uiCopyBytes, 0, needed)
            hasNewFrame = false
        }
        if (uiBitmapW != w || uiBitmapH != h || uiBitmaps[0] == null || uiBitmaps[1] == null) {
            val stale = listOfNotNull(uiBitmaps[0], uiBitmaps[1])
            val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
            for (i in 0..1) {
                val b = Bitmap().apply { allocPixels(info) }
                uiBitmaps[i] = b
                uiImages[i] = b.asComposeImageBitmap()
            }
            uiBitmapW = w
            uiBitmapH = h
            uiBufferIdx = 0
            if (stale.isNotEmpty()) {
                javax.swing.SwingUtilities.invokeLater {
                    stale.forEach { runCatching { it.close() } }
                }
            }
        }
        val idx = uiBufferIdx
        val bmp = uiBitmaps[idx] ?: return currentFrame
        bmp.installPixels(uiCopyBytes)
        bmp.notifyPixelsChanged()
        val img = uiImages[idx]
        uiBufferIdx = (idx + 1) and 1
        currentFrame = img
        return img
    }

    private fun runCtrl(block: () -> Unit) {
        if (released.get()) return
        runCatching {
            controlExecutor.execute {
                if (!released.get()) {
                    runCatching(block)
                }
            }
        }
    }

    override fun open(
        url: String,
        headers: Map<String, String>,
        referer: String?,
        startPositionSeconds: Long,
        subtitlePath: String?,
        preloadSeconds: Int,
    ) {
        if (released.get()) return
        _state.update {
            it.copy(
                isReady = false,
                isPlaying = false,
                isBuffering = true,
                bufferPercent = 0f,
                positionSeconds = startPositionSeconds.coerceAtLeast(0L),
                durationSeconds = 0L,
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                errorMessage = null,
                finished = false,
            )
        }
        runCtrl {
            ensurePlayerInitialized(preloadSeconds)
            val player = mediaPlayer ?: return@runCtrl
            runCatching { player.controls().stop() }

            val cacheMs = preloadSeconds.coerceIn(5, 60) * 1000
            val defaultUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?.takeIf { it.isNotBlank() } ?: defaultUa
            val ref = referer?.takeIf { it.isNotBlank() }
                ?: headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value

            val options = buildList {
                add(":network-caching=$cacheMs")
                add(":http-reconnect")
                add(":http-user-agent=$ua")
                if (!ref.isNullOrBlank()) add(":http-referrer=$ref")
                if (startPositionSeconds > 0L) add(":start-time=$startPositionSeconds")
                if (!subtitlePath.isNullOrBlank()) add(":sub-file=$subtitlePath")
            }.toTypedArray()

            val started = runCatching { player.media().play(url, *options) }.getOrDefault(false)
            if (!started) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Could not start this stream in the inbuilt player. Try switching source or opening in an external player.",
                    )
                }
                return@runCtrl
            }
            applyInitialSettings(player)
        }
    }

    private fun ensurePlayerInitialized(preloadSeconds: Int) {
        if (mediaPlayer != null) return
        // Wait for any previous libVLC instance teardown so two native heaps never overlap
        runCatching { lastReleaseFuture?.get(3L, java.util.concurrent.TimeUnit.SECONDS) }
        val cacheMs = preloadSeconds.coerceIn(5, 60) * 1000
        val baseArgs = arrayOf(
            "--no-video-title-show",
            "--no-osd",
            "--network-caching=$cacheMs",
            "--live-caching=$cacheMs",
            "--file-caching=1500",
            "--disc-caching=1500",
            "--drop-late-frames",
            "--skip-frames",
            "--avcodec-threads=0",
            "--http-reconnect",
            "--quiet",
        )
        val f = runCatching {
            MediaPlayerFactory(*baseArgs, "--avcodec-hw=any")
        }.recoverCatching {
            MediaPlayerFactory(*baseArgs, "--avcodec-hw=none")
        }.getOrElse {
            MediaPlayerFactory("--no-video-title-show", "--no-osd", "--quiet")
        }
        val p = f.mediaPlayers().newEmbeddedMediaPlayer()
        val surface = f.videoSurfaces().newVideoSurface(
            bufferFormatCallback,
            renderCallback,
            true,
        )
        p.videoSurface().set(surface)
        p.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) {
                _state.update { it.copy(isReady = true, isPlaying = true, isBuffering = false, finished = false, errorMessage = null) }
                // NEVER call libvlc APIs directly on the native event callback thread (causes deadlocks/crashes)
                runCtrl { refreshTracks(mediaPlayer) }
            }

            override fun paused(mediaPlayer: MediaPlayer) {
                _state.update { it.copy(isPlaying = false) }
            }

            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
                _state.update {
                    it.copy(
                        isBuffering = newCache < 99.5f,
                        bufferPercent = newCache.coerceIn(0f, 100f),
                    )
                }
            }

            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
                _state.update { it.copy(positionSeconds = (newTime / 1000L).coerceAtLeast(0L)) }
            }

            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
                _state.update { it.copy(durationSeconds = (newLength / 1000L).coerceAtLeast(0L)) }
            }

            override fun elementaryStreamAdded(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType?, id: Int) {
                runCtrl { refreshTracks(mediaPlayer) }
            }

            override fun elementaryStreamSelected(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType?, id: Int) {
                runCtrl { refreshTracks(mediaPlayer) }
            }

            override fun finished(mediaPlayer: MediaPlayer) {
                _state.update { it.copy(isPlaying = false, isBuffering = false, finished = true) }
            }

            override fun error(mediaPlayer: MediaPlayer) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Playback error occurred while streaming this source. Try switching quality/source or using an external player.",
                    )
                }
            }
        })
        factory = f
        mediaPlayer = p
    }

    private fun applyInitialSettings(player: MediaPlayer) {
        val current = _state.value
        runCatching { player.audio().setMute(current.isMuted || current.volume == 0) }
        runCatching { player.audio().setVolume(current.volume) }
        runCatching { player.controls().setRate(current.speed) }
    }

    private fun refreshTracks(player: MediaPlayer) {
        if (released.get()) return
        val currentAid = runCatching { player.audio().track() }.getOrDefault(-1)
        val audio = runCatching {
            player.audio().trackDescriptions().map { desc ->
                PlayerTrack(
                    id = desc.id(),
                    label = desc.description().ifBlank { "Track ${desc.id()}" },
                    isSelected = desc.id() == currentAid,
                )
            }
        }.getOrDefault(emptyList())

        val currentSid = runCatching { player.subpictures().track() }.getOrDefault(-1)
        val subs = runCatching {
            player.subpictures().trackDescriptions().map { desc ->
                PlayerTrack(
                    id = desc.id(),
                    label = desc.description().ifBlank { "Subtitle ${desc.id()}" },
                    isSelected = desc.id() == currentSid,
                )
            }
        }.getOrDefault(emptyList())

        _state.update { it.copy(audioTracks = audio, subtitleTracks = subs) }
    }

    override fun playPause() = runCtrl {
        val player = mediaPlayer ?: return@runCtrl
        if (player.status().isPlaying) {
            player.controls().pause()
        } else {
            player.controls().play()
        }
    }

    override fun setPaused(paused: Boolean) = runCtrl {
        mediaPlayer?.controls()?.setPause(paused)
    }

    override fun seekTo(seconds: Long) {
        val dur = _state.value.durationSeconds
        if (dur <= 0L) {
            // Avoid getting trapped in buffering state for live or unknown-duration streams
            return
        }
        val clamped = seconds.coerceIn(0L, dur)
        _state.update { it.copy(positionSeconds = clamped, isBuffering = true) }
        runCtrl {
            val player = mediaPlayer ?: return@runCtrl
            val seekable = runCatching { player.status().isSeekable }.getOrDefault(false)
            if (seekable) {
                runCatching { player.controls().setTime(clamped * 1000L) }
                    .onFailure { _state.update { st -> st.copy(isBuffering = false) } }
            } else {
                _state.update { st -> st.copy(isBuffering = false) }
            }
        }
    }

    override fun seekBy(deltaSeconds: Long) {
        val target = (_state.value.positionSeconds + deltaSeconds).coerceAtLeast(0L)
        seekTo(target)
    }

    override fun setVolume(percent: Int) {
        val clamped = InbuiltPlayerHelpers.clampVolume(percent)
        val shouldMute = clamped == 0
        _state.update { it.copy(volume = clamped, isMuted = shouldMute) }
        runCtrl {
            val audio = mediaPlayer?.audio() ?: return@runCtrl
            runCatching { audio.setMute(shouldMute) }
            runCatching { audio.setVolume(clamped) }
        }
    }

    override fun toggleMute() {
        val next = !_state.value.isMuted
        _state.update { it.copy(isMuted = next) }
        runCtrl { mediaPlayer?.audio()?.setMute(next) }
    }

    override fun setSpeed(rate: Float) {
        val clamped = InbuiltPlayerHelpers.clampSpeed(rate)
        _state.update { it.copy(speed = clamped) }
        runCtrl { mediaPlayer?.controls()?.setRate(clamped) }
    }

    override fun setAspectMode(mode: PlayerAspectMode) {
        _state.update { it.copy(aspectMode = mode) }
        runCtrl { mediaPlayer?.video()?.setAspectRatio(mode.ratioString) }
    }

    override fun selectAudioTrack(id: Int) = runCtrl {
        val player = mediaPlayer ?: return@runCtrl
        player.audio().setTrack(id)
        refreshTracks(player)
    }

    override fun selectSubtitleTrack(id: Int) = runCtrl {
        val player = mediaPlayer ?: return@runCtrl
        player.subpictures().setTrack(id)
        refreshTracks(player)
    }

    override fun addExternalSubtitle(path: String) = runCtrl {
        val player = mediaPlayer ?: return@runCtrl
        runCatching {
            if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) {
                player.subpictures().setSubTitleUri(path)
            } else {
                player.subpictures().setSubTitleFile(path)
            }
        }
        refreshTracks(player)
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        val mp = mediaPlayer
        val fac = factory
        mediaPlayer = null
        factory = null
        controlExecutor.shutdownNow()
        synchronized(frameLock) {
            hasNewFrame = false
            stagingBytes = ByteArray(0)
        }
        uiCopyBytes = ByteArray(0)
        currentFrame = null
        val staleBitmaps = listOfNotNull(uiBitmaps[0], uiBitmaps[1])
        uiImages[0] = null
        uiImages[1] = null
        uiBitmaps[0] = null
        uiBitmaps[1] = null
        uiBitmapW = 0
        uiBitmapH = 0
        if (staleBitmaps.isNotEmpty()) {
            javax.swing.SwingUtilities.invokeLater {
                staleBitmaps.forEach { runCatching { it.close() } }
            }
        }
        // Serialize native VLC teardown so opening a new stream never overlaps two native libVLC heaps
        lastReleaseFuture = vlcTeardownExecutor.submit {
            runCatching { mp?.controls()?.stop() }
            runCatching { mp?.release() }
            runCatching { fac?.release() }
        }
    }

    companion object {
        private val vlcTeardownExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "cloudstream-vlc-release").apply { isDaemon = true }
        }

        @Volatile
        private var lastReleaseFuture: java.util.concurrent.Future<*>? = null
    }
}

/**
 * Copies a decoded RV32/BGRA frame from [src] into tightly packed [dst], honoring row [pitch]
 * so padded libVLC decoder strides never cause diagonal smearing or color corruption.
 */
internal fun copyRgbaRows(
    src: ByteBuffer,
    dst: ByteArray,
    rowBytes: Int,
    height: Int,
    pitch: Int,
) {
    if (rowBytes <= 0 || height <= 0 || dst.size < rowBytes * height) return
    val srcLimit = src.limit()
    if (pitch <= rowBytes) {
        val toCopy = minOf(src.remaining(), rowBytes * height)
        if (toCopy > 0) src.get(dst, 0, toCopy)
        return
    }
    for (row in 0 until height) {
        val srcPos = row * pitch
        if (srcPos >= srcLimit) break
        src.position(srcPos)
        val toCopy = minOf(rowBytes, srcLimit - srcPos)
        src.get(dst, row * rowBytes, toCopy)
    }
}

fun InbuiltPlayerBackend.pollUiSafeFrame(): ImageBitmap? =
    if (this is VlcjInbuiltBackend) getUiSafeFrame() else currentFrame

