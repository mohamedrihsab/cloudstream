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
    val brightnessPercent: Int = 100,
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
    fun setBrightness(percent: Int)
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

    fun clampBrightness(percent: Int): Int = percent.coerceIn(20, 150)

    fun clampSpeed(rate: Float): Float = rate.coerceIn(0.25f, 2.0f)

    fun nextAspectMode(current: PlayerAspectMode): PlayerAspectMode {
        val entries = PlayerAspectMode.entries
        return entries[(entries.indexOf(current) + 1) % entries.size]
    }
}

object InbuiltPlayerFactory {
    fun create(
        initialVolume: Int = 100,
        initialBrightness: Int = 100,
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
            VlcjInbuiltBackend(initialVolume, initialBrightness, initialSpeed, label)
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
    override fun setBrightness(percent: Int) = Unit
    override fun setSpeed(rate: Float) = Unit
    override fun setAspectMode(mode: PlayerAspectMode) = Unit
    override fun selectAudioTrack(id: Int) = Unit
    override fun selectSubtitleTrack(id: Int) = Unit
    override fun addExternalSubtitle(path: String) = Unit
    override fun release() = Unit
}

private class VlcjInbuiltBackend(
    initialVolume: Int,
    initialBrightness: Int,
    initialSpeed: Float,
    backendLabel: String,
) : InbuiltPlayerBackend {
    private val _state = MutableStateFlow(
        InbuiltPlayerState(
            volume = InbuiltPlayerHelpers.clampVolume(initialVolume),
            brightnessPercent = InbuiltPlayerHelpers.clampBrightness(initialBrightness),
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
    private var factory: MediaPlayerFactory? = null
    private var mediaPlayer: EmbeddedMediaPlayer? = null

    private var frameWidth = 0
    private var frameHeight = 0
    private var pixelBytes = ByteArray(0)
    private var skiaBitmap: Bitmap? = null

    private val bufferFormatCallback = object : BufferFormatCallback {
        override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
            val w = sourceWidth.coerceAtLeast(2)
            val h = sourceHeight.coerceAtLeast(2)
            synchronized(this@VlcjInbuiltBackend) {
                frameWidth = w
                frameHeight = h
                val needed = w * h * 4
                if (pixelBytes.size != needed) {
                    pixelBytes = ByteArray(needed)
                }
                skiaBitmap?.close()
                skiaBitmap = Bitmap().apply {
                    allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE))
                }
            }
            return RV32BufferFormat(w, h)
        }

        override fun allocatedBuffers(buffers: Array<ByteBuffer>) = Unit
    }

    private val renderCallback = RenderCallback { _, nativeBuffers, bufferFormat ->
        if (released.get() || nativeBuffers.isEmpty()) return@RenderCallback
        val buf = nativeBuffers[0] ?: return@RenderCallback
        synchronized(this@VlcjInbuiltBackend) {
            val bmp = skiaBitmap ?: return@RenderCallback
            val needed = bufferFormat.width * bufferFormat.height * 4
            if (pixelBytes.size != needed) return@RenderCallback
            buf.rewind()
            val toCopy = minOf(buf.remaining(), pixelBytes.size)
            buf.get(pixelBytes, 0, toCopy)
            bmp.installPixels(pixelBytes)
            currentFrame = bmp.asComposeImageBitmap()
        }
        _frameTick.update { it + 1L }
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
        ensurePlayerInitialized(preloadSeconds)
        val player = mediaPlayer ?: return

        val options = buildList {
            add(":network-caching=${(preloadSeconds.coerceIn(5, 60) * 1000)}")
            add(":http-reconnect")
            val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            if (!ua.isNullOrBlank()) add(":http-user-agent=$ua")
            val ref = referer?.takeIf { it.isNotBlank() }
                ?: headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
            if (!ref.isNullOrBlank()) add(":http-referrer=$ref")
            if (startPositionSeconds > 0L) add(":start-time=$startPositionSeconds")
            if (!subtitlePath.isNullOrBlank()) add(":sub-file=$subtitlePath")
        }.toTypedArray()

        _state.update {
            it.copy(
                isReady = false,
                isBuffering = true,
                bufferPercent = 0f,
                errorMessage = null,
                finished = false,
            )
        }
        player.media().play(url, *options)
        applyInitialSettings(player)
    }

    private fun ensurePlayerInitialized(preloadSeconds: Int) {
        if (mediaPlayer != null) return
        val cacheMs = preloadSeconds.coerceIn(5, 60) * 1000
        val f = runCatching {
            MediaPlayerFactory(
                "--no-video-title-show",
                "--network-caching=$cacheMs",
                "--live-caching=$cacheMs",
                "--file-caching=2000",
                "--avcodec-threads=0",
                "--avcodec-fast",
                "--avcodec-hw=none",
                "--http-reconnect",
                "--clock-jitter=0",
                "--quiet",
            )
        }.getOrElse {
            MediaPlayerFactory("--no-video-title-show", "--quiet")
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
                _state.update { it.copy(isReady = true, isPlaying = true, isBuffering = false, finished = false) }
                refreshTracks(mediaPlayer)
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
                refreshTracks(mediaPlayer)
            }

            override fun elementaryStreamSelected(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType?, id: Int) {
                refreshTracks(mediaPlayer)
            }

            override fun finished(mediaPlayer: MediaPlayer) {
                _state.update { it.copy(isPlaying = false, finished = true) }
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
        runCatching { player.audio().setVolume(current.volume) }
        runCatching { player.controls().setRate(current.speed) }
        runCatching {
            player.video().setAdjustVideo(true)
            player.video().setBrightness(current.brightnessPercent / 100f)
        }
    }

    private fun refreshTracks(player: MediaPlayer) {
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

    override fun playPause() {
        val player = mediaPlayer ?: return
        if (player.status().isPlaying) {
            player.controls().pause()
        } else {
            player.controls().play()
        }
    }

    override fun setPaused(paused: Boolean) {
        mediaPlayer?.controls()?.setPause(paused)
    }

    override fun seekTo(seconds: Long) {
        val player = mediaPlayer ?: return
        val clamped = seconds.coerceAtLeast(0L)
        player.controls().setTime(clamped * 1000L)
        _state.update { it.copy(positionSeconds = clamped) }
    }

    override fun seekBy(deltaSeconds: Long) {
        val target = (_state.value.positionSeconds + deltaSeconds).coerceAtLeast(0L)
        seekTo(target)
    }

    override fun setVolume(percent: Int) {
        val clamped = InbuiltPlayerHelpers.clampVolume(percent)
        mediaPlayer?.audio()?.setVolume(clamped)
        _state.update { it.copy(volume = clamped, isMuted = clamped == 0) }
    }

    override fun toggleMute() {
        val next = !_state.value.isMuted
        mediaPlayer?.audio()?.setMute(next)
        _state.update { it.copy(isMuted = next) }
    }

    override fun setBrightness(percent: Int) {
        val clamped = InbuiltPlayerHelpers.clampBrightness(percent)
        runCatching {
            mediaPlayer?.video()?.setAdjustVideo(true)
            mediaPlayer?.video()?.setBrightness(clamped / 100f)
        }
        _state.update { it.copy(brightnessPercent = clamped) }
    }

    override fun setSpeed(rate: Float) {
        val clamped = InbuiltPlayerHelpers.clampSpeed(rate)
        mediaPlayer?.controls()?.setRate(clamped)
        _state.update { it.copy(speed = clamped) }
    }

    override fun setAspectMode(mode: PlayerAspectMode) {
        runCatching { mediaPlayer?.video()?.setAspectRatio(mode.ratioString) }
        _state.update { it.copy(aspectMode = mode) }
    }

    override fun selectAudioTrack(id: Int) {
        val player = mediaPlayer ?: return
        player.audio().setTrack(id)
        refreshTracks(player)
    }

    override fun selectSubtitleTrack(id: Int) {
        val player = mediaPlayer ?: return
        player.subpictures().setTrack(id)
        refreshTracks(player)
    }

    override fun addExternalSubtitle(path: String) {
        val player = mediaPlayer ?: return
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
        runCatching { mediaPlayer?.controls()?.stop() }
        runCatching { mediaPlayer?.release() }
        runCatching { factory?.release() }
        synchronized(this) {
            skiaBitmap?.close()
            skiaBitmap = null
            currentFrame = null
        }
        mediaPlayer = null
        factory = null
    }
}
