package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lagradost.cloudstream4.DesktopAppInfo
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.data.DesktopAutoUpdater
import com.lagradost.cloudstream4.data.DesktopUpdateInfo
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DesktopUpdateDialog(
    update: DesktopUpdateInfo,
    onSkipVersion: (String) -> Unit,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progressPct by remember { mutableStateOf(0) }
    var progressLabel by remember { mutableStateOf<String?>(null) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(min = 460.dp, max = 600.dp).fillMaxWidth(0.9f),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = { if (!downloading) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Update Available — v${update.version}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Current: v${DesktopAppInfo.VERSION}  ·  Released ${update.publishedAt.ifBlank { "recently" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (update.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    ) {
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                }
                if (update.asset != null) {
                    val mb = update.asset.sizeBytes / (1024.0 * 1024.0)
                    Text(
                        text = if (mb > 0.1) "Package: ${update.asset.name} (%.1f MB)".format(mb) else "Package: ${update.asset.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { (progressPct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = progressLabel ?: "Downloading update ($progressPct%)...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                errorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                downloadedFile?.let { f ->
                    Text(
                        text = "Ready to install: ${f.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ready = downloadedFile
                val asset = update.asset
                when {
                    ready != null -> {
                        WhiteButton(
                            text = "Install Now",
                            onClick = {
                                DesktopAutoUpdater.launchInstallerOrReveal(ready)
                                    .onSuccess { onNotify(it) }
                                    .onFailure { onNotify(it.message ?: "Failed to launch installer") }
                                onDismiss()
                            },
                        )
                    }
                    asset != null -> {
                        WhiteButton(
                            text = if (downloading) "Downloading..." else "Download & Install",
                            onClick = {
                                if (!downloading) {
                                    downloading = true
                                    errorText = null
                                    progressPct = 0
                                    scope.launch {
                                        val res = DesktopAutoUpdater.downloadAsset(asset) { pct, dl, tot ->
                                            progressPct = pct
                                            val dlMb = dl / (1024.0 * 1024.0)
                                            val totMb = tot / (1024.0 * 1024.0)
                                            progressLabel = if (tot > 0L) {
                                                "Downloading %.1f / %.1f MB (%d%%)".format(dlMb, totMb, pct)
                                            } else {
                                                "Downloading %.1f MB...".format(dlMb)
                                            }
                                        }
                                        downloading = false
                                        res.onSuccess { file ->
                                            downloadedFile = file
                                            onNotify("Update downloaded: ${file.name}")
                                        }.onFailure { err ->
                                            errorText = err.message ?: "Failed to download update."
                                        }
                                    }
                                }
                            },
                        )
                    }
                    else -> {
                        WhiteButton(
                            text = "Open Release Page",
                            onClick = {
                                DesktopPaths.openUrl(update.htmlUrl)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!downloading) {
                    BlackButton(
                        text = "Skip v${update.version}",
                        onClick = {
                            onSkipVersion(update.tagName)
                            onDismiss()
                        },
                    )
                    BlackButton(
                        text = "GitHub",
                        onClick = { DesktopPaths.openUrl(update.htmlUrl) },
                    )
                    BlackButton(text = "Later", onClick = onDismiss)
                }
            }
        },
    )
}
