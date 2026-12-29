package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lagradost.cloudstream3.TrailerData
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.DetailPlaybackUtils
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_open_in_new
import com.lagradost.cloudstream4.desktop.generated.resources.ic_pause
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.player.InbuiltPlayerFactory
import com.lagradost.cloudstream4.player.pollUiSafeFrame
import org.jetbrains.compose.resources.painterResource

/**
 * Embedded 16:9 trailer player dialog backed by the bundled libvlc engine (with YouTube Lua & full codecs).
 * Keeps playback inside CloudStream with a fallback button to open externally if a host blocks embedded playback.
 */
@Composable
fun TrailerPlayerDialog(
    title: String,
    trailers: List<TrailerData>,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
) {
    if (trailers.isEmpty()) {
        onDismiss()
        return
    }
    var selectedIdx by remember(trailers) { mutableStateOf(0) }
    val activeTrailer = trailers.getOrElse(selectedIdx) { trailers.first() }
    val backend = remember {
        InbuiltPlayerFactory.create(
            initialVolume = 90,
            initialBrightness = 100,
            initialSpeed = 1.0f,
        )
    }
    val state by backend.state.collectAsState()
    val frameTick by backend.frameTick.collectAsState()
    var draggingValue by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(activeTrailer.extractorUrl) {
        if (state.nativeAvailable) {
            backend.open(
                url = activeTrailer.extractorUrl,
                headers = activeTrailer.headers,
                referer = activeTrailer.referer?.takeIf { it.isNotBlank() },
                preloadSeconds = 10,
            )
        }
    }

    DisposableEffect(backend) {
        onDispose {
            backend.release()
        }
    }

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(min = 640.dp, max = 920.dp).fillMaxWidth(0.9f),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Trailer: $title",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.backendName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BlackButton(
                    text = "Open in Browser",
                    onClick = {
                        DesktopPaths.openUrl(activeTrailer.extractorUrl)
                        onNotify("Opening trailer in browser")
                    },
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (trailers.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(trailers, key = { idx, t -> "${idx}_${t.extractorUrl}" }) { idx, _ ->
                            WhiteFilterChip(
                                selected = selectedIdx == idx,
                                label = "Trailer ${idx + 1}",
                                onClick = { selectedIdx = idx },
                            )
                        }
                    }
                }

                // Embedded 16:9 Video Container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                        .clickable { if (state.nativeAvailable) backend.playPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    val frame = remember(frameTick) { backend.pollUiSafeFrame() }
                    if (frame != null) {
                        Image(
                            bitmap = frame,
                            contentDescription = "Trailer for $title",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (!state.nativeAvailable || state.errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = state.errorMessage ?: "Embedded trailer playback unavailable for this URL.",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                WhiteButton(
                                    text = "Open Trailer in Browser",
                                    onClick = {
                                        DesktopPaths.openUrl(activeTrailer.extractorUrl)
                                        onNotify("Opening trailer in browser")
                                    },
                                )
                            }
                        }
                    } else if (state.isBuffering && !state.isPlaying) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                            Text("Loading trailer...", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Embedded Controls Bar
                if (state.nativeAvailable) {
                    val dur = state.durationSeconds.coerceAtLeast(1L)
                    val sliderPos = draggingValue ?: state.positionSeconds.coerceIn(0L, dur).toFloat()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(34.dp)
                                .clickable(role = Role.Button) { backend.playPause() }
                                .semantics { contentDescription = if (state.isPlaying) "Pause trailer" else "Play trailer" },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(if (state.isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Text(
                            text = DetailPlaybackUtils.formatDurationHms(sliderPos.toLong()),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                        )
                        Slider(
                            value = sliderPos,
                            onValueChange = { draggingValue = it },
                            onValueChangeFinished = {
                                draggingValue?.let { backend.seekTo(it.toLong()) }
                                draggingValue = null
                            },
                            valueRange = 0f..dur.toFloat(),
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Text(
                            text = DetailPlaybackUtils.formatDurationHms(state.durationSeconds),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                        )
                        BlackButton(
                            text = if (state.isMuted || state.volume == 0) "Muted" else "${state.volume}%",
                            onClick = { backend.toggleMute() },
                        )
                    }
                }
            }
        },
        confirmButton = {
            BlackButton(text = "Close", onClick = onDismiss)
        },
    )
}
