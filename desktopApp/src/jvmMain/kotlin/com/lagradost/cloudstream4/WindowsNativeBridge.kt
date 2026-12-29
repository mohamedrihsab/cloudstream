package com.lagradost.cloudstream4

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.ptr.IntByReference
import java.awt.Window
import java.util.concurrent.atomic.AtomicBoolean

data class SystemMemorySnapshot(
    val jvmUsedMb: Long,
    val jvmMaxMb: Long,
    val systemTotalMb: Long?,
    val systemFreeMb: Long?,
    val memoryLoadPercent: Int? = null,
) {
    val jvmUsagePercent: Int
        get() = if (jvmMaxMb > 0L) ((jvmUsedMb * 100L) / jvmMaxMb).toInt().coerceIn(0, 100) else 0
}

/**
 * Native Windows Win32 integration bridge via JNA (zero extra native compiler toolchain required).
 * - Windows 10/11 immersive dark/light title bar, Windows 11 rounded corners & caption/border color sync
 * - Sleep/screen-off prevention (`SetThreadExecutionState`) during active media playback
 * - 1ms multimedia timer pacing (`winmm.timeBeginPeriod`) during active playback for smooth frame delivery
 * - Adaptive process priority (`ABOVE_NORMAL_PRIORITY_CLASS` during active playback)
 * - Working-set memory trimming (`SetProcessWorkingSetSize`) & live system RAM diagnostics (`GlobalMemoryStatusEx`)
 * - Single-instance mutex (`CreateMutexW`) to avoid duplicate RAM-heavy processes
 * - AC power awareness (`GetSystemPowerStatus`) to avoid keeping high-res timers raised on battery when idle
 *
 * Every method gracefully no-ops on Linux, macOS, and headless test environments.
 */
object WindowsNativeBridge {

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_LEGACY = 19
    private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWA_BORDER_COLOR = 34
    private const val DWMWA_CAPTION_COLOR = 35
    private const val DWMWA_TEXT_COLOR = 36
    private const val DWMWCP_ROUND = 2

    private const val ES_CONTINUOUS = 0x80000000.toInt()
    private const val ES_SYSTEM_REQUIRED = 0x00000001
    private const val ES_DISPLAY_REQUIRED = 0x00000002

    private const val NORMAL_PRIORITY_CLASS = 0x00000020
    private const val ABOVE_NORMAL_PRIORITY_CLASS = 0x00008000

    private const val ERROR_ALREADY_EXISTS = 183

    private val timerRaised = AtomicBoolean(false)
    private val sleepPrevented = AtomicBoolean(false)
    private val priorityBoosted = AtomicBoolean(false)

    @Volatile
    private var singleInstanceHandle: Pointer? = null

    val isWindowsNativeAvailable: Boolean
        get() = DesktopPaths.isWindows

    val isWindows11OrNewer: Boolean by lazy {
        if (!DesktopPaths.isWindows) return@lazy false
        val osName = System.getProperty("os.name").orEmpty()
        if (osName.contains("11")) return@lazy true
        val version = System.getProperty("os.version").orEmpty()
        val major = version.substringBefore('.').toIntOrNull() ?: 0
        major > 10
    }

    private interface Dwmapi : Library {
        fun DwmSetWindowAttribute(hwnd: HWND, dwAttribute: Int, pvAttribute: Pointer, cbAttribute: Int): Int

        companion object {
            val instance: Dwmapi? by lazy {
                if (!DesktopPaths.isWindows) null
                else runCatching { Native.load("dwmapi", Dwmapi::class.java) }.getOrNull()
            }
        }
    }

    private interface WinKernel32Ext : Library {
        fun SetThreadExecutionState(esFlags: Int): Int
        fun GetCurrentProcess(): Pointer?
        fun SetProcessWorkingSetSize(hProcess: Pointer, minSize: Long, maxSize: Long): Boolean
        fun SetPriorityClass(hProcess: Pointer, dwPriorityClass: Int): Boolean
        fun GlobalMemoryStatusEx(lpBuffer: MemoryStatusEx): Boolean
        fun GetSystemPowerStatus(lpSystemPowerStatus: SystemPowerStatus): Boolean
        fun CreateMutexW(lpMutexAttributes: Pointer?, bInitialOwner: Boolean, lpName: WString): Pointer?
        fun CloseHandle(hObject: Pointer): Boolean
        fun GetLastError(): Int

        companion object {
            val instance: WinKernel32Ext? by lazy {
                if (!DesktopPaths.isWindows) null
                else runCatching { Native.load("kernel32", WinKernel32Ext::class.java) }.getOrNull()
            }
        }
    }

    private interface WinMM : Library {
        fun timeBeginPeriod(uPeriod: Int): Int
        fun timeEndPeriod(uPeriod: Int): Int

        companion object {
            val instance: WinMM? by lazy {
                if (!DesktopPaths.isWindows) null
                else runCatching { Native.load("winmm", WinMM::class.java) }.getOrNull()
            }
        }
    }

    @Structure.FieldOrder(
        "dwLength",
        "dwMemoryLoad",
        "ullTotalPhys",
        "ullAvailPhys",
        "ullTotalPageFile",
        "ullAvailPageFile",
        "ullTotalVirtual",
        "ullAvailVirtual",
        "ullAvailExtendedVirtual",
    )
    open class MemoryStatusEx : Structure() {
        @JvmField var dwLength: Int = size()
        @JvmField var dwMemoryLoad: Int = 0
        @JvmField var ullTotalPhys: Long = 0L
        @JvmField var ullAvailPhys: Long = 0L
        @JvmField var ullTotalPageFile: Long = 0L
        @JvmField var ullAvailPageFile: Long = 0L
        @JvmField var ullTotalVirtual: Long = 0L
        @JvmField var ullAvailVirtual: Long = 0L
        @JvmField var ullAvailExtendedVirtual: Long = 0L
    }

    @Structure.FieldOrder(
        "acLineStatus",
        "batteryFlag",
        "batteryLifePercent",
        "systemStatusFlag",
        "batteryLifeTime",
        "batteryFullLifeTime",
    )
    open class SystemPowerStatus : Structure() {
        @JvmField var acLineStatus: Byte = 1
        @JvmField var batteryFlag: Byte = 0
        @JvmField var batteryLifePercent: Byte = 100
        @JvmField var systemStatusFlag: Byte = 0
        @JvmField var batteryLifeTime: Int = -1
        @JvmField var batteryFullLifeTime: Int = -1
    }

    /**
     * Converts 0xRRGGBB to Win32 COLORREF (0x00BBGGRR).
     */
    internal fun rgbToColorRef(rgb: Int): Int {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        return (b shl 16) or (g shl 8) or r
    }

    /**
     * Applies Windows 10/11 immersive dark/light title bar, rounded corners,
     * and seamless caption/border/text colors on Windows 11.
     */
    fun applyWindowTheme(
        window: Window,
        useDarkTitleBar: Boolean,
        captionRgb: Int? = null,
        borderRgb: Int? = null,
        textRgb: Int? = null,
    ) {
        if (!DesktopPaths.isWindows) return
        val dwm = Dwmapi.instance ?: return
        runCatching {
            val pointer = Native.getWindowPointer(window) ?: return
            val hwnd = HWND(pointer)

            val darkRef = IntByReference(if (useDarkTitleBar) 1 else 0)
            val hr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, darkRef.pointer, 4)
            if (hr != 0) {
                dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_LEGACY, darkRef.pointer, 4)
            }

            if (isWindows11OrNewer) {
                val cornerRef = IntByReference(DWMWCP_ROUND)
                dwm.DwmSetWindowAttribute(hwnd, DWMWA_WINDOW_CORNER_PREFERENCE, cornerRef.pointer, 4)

                captionRgb?.let {
                    val ref = IntByReference(rgbToColorRef(it))
                    dwm.DwmSetWindowAttribute(hwnd, DWMWA_CAPTION_COLOR, ref.pointer, 4)
                }
                borderRgb?.let {
                    val ref = IntByReference(rgbToColorRef(it))
                    dwm.DwmSetWindowAttribute(hwnd, DWMWA_BORDER_COLOR, ref.pointer, 4)
                }
                textRgb?.let {
                    val ref = IntByReference(rgbToColorRef(it))
                    dwm.DwmSetWindowAttribute(hwnd, DWMWA_TEXT_COLOR, ref.pointer, 4)
                }
            }
        }
    }

    /**
     * Prevents display/system sleep, boosts process priority slightly, and enables 1ms timer pacing
     * during active media playback. Restores defaults immediately when paused or released.
     */
    fun setPlaybackActive(active: Boolean) {
        if (!DesktopPaths.isWindows) return
        runCatching {
            val k32 = WinKernel32Ext.instance
            if (active) {
                if (sleepPrevented.compareAndSet(false, true)) {
                    k32?.SetThreadExecutionState(
                        ES_CONTINUOUS or ES_SYSTEM_REQUIRED or ES_DISPLAY_REQUIRED,
                    )
                }
                if (timerRaised.compareAndSet(false, true)) {
                    WinMM.instance?.timeBeginPeriod(1)
                }
                if (priorityBoosted.compareAndSet(false, true)) {
                    k32?.GetCurrentProcess()?.let { proc ->
                        k32.SetPriorityClass(proc, ABOVE_NORMAL_PRIORITY_CLASS)
                    }
                }
            } else {
                if (sleepPrevented.compareAndSet(true, false)) {
                    k32?.SetThreadExecutionState(ES_CONTINUOUS)
                }
                if (timerRaised.compareAndSet(true, false)) {
                    WinMM.instance?.timeEndPeriod(1)
                }
                if (priorityBoosted.compareAndSet(true, false)) {
                    k32?.GetCurrentProcess()?.let { proc ->
                        k32.SetPriorityClass(proc, NORMAL_PRIORITY_CLASS)
                    }
                }
            }
        }
    }

    /**
     * Acquires a named Win32 mutex so only one heavy desktop process runs simultaneously.
     * Returns true if this process owns the lock (or on non-Windows OSes).
     */
    fun tryAcquireSingleInstanceLock(mutexName: String = "Local\\CloudStreamDesktop_SingleInstance"): Boolean {
        if (!DesktopPaths.isWindows) return true
        return runCatching {
            val k32 = WinKernel32Ext.instance ?: return true
            val handle = k32.CreateMutexW(null, false, WString(mutexName)) ?: return true
            val alreadyExists = k32.GetLastError() == ERROR_ALREADY_EXISTS
            if (alreadyExists) {
                k32.CloseHandle(handle)
                false
            } else {
                singleInstanceHandle = handle
                true
            }
        }.getOrDefault(true)
    }

    fun releaseSingleInstanceLock() {
        val handle = singleInstanceHandle ?: return
        singleInstanceHandle = null
        if (!DesktopPaths.isWindows) return
        runCatching {
            WinKernel32Ext.instance?.CloseHandle(handle)
        }
    }

    /**
     * Returns true if Windows reports battery saver or unplugged battery state.
     */
    fun isOnBatterySaver(): Boolean {
        if (!DesktopPaths.isWindows) return false
        return runCatching {
            val k32 = WinKernel32Ext.instance ?: return false
            val ps = SystemPowerStatus()
            if (k32.GetSystemPowerStatus(ps)) {
                ps.systemStatusFlag.toInt() == 1 || (ps.acLineStatus.toInt() == 0 && ps.batteryLifePercent.toInt() in 1..25)
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Requests Windows to trim idle physical working-set pages (called after heavy player release).
     */
    fun trimWorkingSet() {
        if (!DesktopPaths.isWindows) return
        runCatching {
            val k32 = WinKernel32Ext.instance ?: return
            val proc = k32.GetCurrentProcess() ?: return
            k32.SetProcessWorkingSetSize(proc, -1L, -1L)
        }
    }

    /**
     * Returns JVM heap usage plus native Windows physical memory stats when running on Windows.
     */
    fun memoryPressureSnapshot(): SystemMemorySnapshot {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val maxMb = rt.maxMemory() / (1024L * 1024L)
        if (!DesktopPaths.isWindows) {
            return SystemMemorySnapshot(usedMb, maxMb, null, null, null)
        }
        val status = runCatching {
            val k32 = WinKernel32Ext.instance ?: return@runCatching null
            val st = MemoryStatusEx()
            if (k32.GlobalMemoryStatusEx(st)) st else null
        }.getOrNull()
        return SystemMemorySnapshot(
            jvmUsedMb = usedMb,
            jvmMaxMb = maxMb,
            systemTotalMb = status?.let { it.ullTotalPhys / (1024L * 1024L) },
            systemFreeMb = status?.let { it.ullAvailPhys / (1024L * 1024L) },
            memoryLoadPercent = status?.dwMemoryLoad,
        )
    }

    /**
     * Releases any raised native timers/execution-state/locks cleanly on JVM shutdown.
     */
    fun shutdown() {
        setPlaybackActive(false)
        releaseSingleInstanceLock()
    }
}
