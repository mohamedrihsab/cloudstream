package com.lagradost.cloudstream4.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Coordinates desktop window modes (Normal, Fullscreen, On-Screen Mini/PiP, Always-on-Top)
 * between the top-level Compose Desktop [androidx.compose.ui.window.Window] and screens.
 */
@Stable
class DesktopWindowController(
    private val onToggleFullscreenImpl: () -> Unit = {},
    private val onToggleMiniModeImpl: () -> Unit = {},
    private val onExitMiniModeImpl: () -> Unit = {},
    private val onToggleAlwaysOnTopImpl: () -> Unit = {},
    private val onMoveWindowByImpl: (dxPx: Int, dyPx: Int) -> Unit = { _, _ -> },
) {
    var isFullscreen by mutableStateOf(false)
        internal set
    var isMiniMode by mutableStateOf(false)
        internal set
    var isAlwaysOnTop by mutableStateOf(false)
        internal set

    fun toggleFullscreen() = onToggleFullscreenImpl()
    fun toggleMiniMode() = onToggleMiniModeImpl()
    fun exitMiniMode() = onExitMiniModeImpl()
    fun toggleAlwaysOnTop() = onToggleAlwaysOnTopImpl()
    fun moveWindowBy(dxPx: Int, dyPx: Int) = onMoveWindowByImpl(dxPx, dyPx)
}
