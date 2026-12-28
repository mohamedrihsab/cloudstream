package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPaths
import com.lagradost.cloudstream4.DesktopPlayerKind
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_cs_logo
import com.lagradost.cloudstream4.desktop.generated.resources.ic_folder_open
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_extensions
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.desktop.generated.resources.ic_warning
import com.lagradost.cloudstream4.player.ExternalPlayerLauncher
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode
import org.jetbrains.compose.resources.painterResource

private val setupSteps = listOf(
    "Appearance",
    "Content",
    "Playback",
    "Extensions",
)

@Composable
fun SetupScreen(
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    currentThemeMode: CloudStreamThemeMode,
    currentPrimaryColor: CloudStreamPrimaryColor,
    onThemeModeChange: (CloudStreamThemeMode) -> Unit,
    onPrimaryColorChange: (CloudStreamPrimaryColor) -> Unit,
    onComplete: (openExtensions: Boolean) -> Unit,
) {
    var stepIndex by remember { mutableStateOf(0) }
    var selectedTypes by remember { mutableStateOf(ContentFilters.getSelectedMediaTypes(settings)) }
    var nsfwEnabled by remember { mutableStateOf(ContentFilters.isNsfwEnabled(settings)) }
    var showNsfwConfirm by remember { mutableStateOf(false) }

    var detectedPlayers by remember { mutableStateOf(ExternalPlayerLauncher.detectInstalledPlayers()) }
    var playerKind by remember { mutableStateOf(desktopPrefs.resolvedPlayerKind()) }
    var downloadPath by remember {
        mutableStateOf(DesktopPaths.resolveDownloadsDir(settings.general.downloadPath.get()).absolutePath)
    }
    var searchTimeoutSec by remember { mutableStateOf(desktopPrefs.searchTimeoutSeconds.get().coerceIn(3, 60)) }
    var groupSearch by remember { mutableStateOf(desktopPrefs.searchGroupedByProvider.get()) }

    fun applyNsfw(enabled: Boolean) {
        nsfwEnabled = enabled
        selectedTypes = if (enabled) selectedTypes + TvType.NSFW else selectedTypes - TvType.NSFW
        ContentFilters.setNsfwEnabled(settings, enabled)
    }

    fun finishSetup(openExtensions: Boolean) {
        ContentFilters.setSelectedMediaTypes(settings, selectedTypes)
        desktopPrefs.playerKind.set(playerKind.name)
        desktopPrefs.searchTimeoutSeconds.set(searchTimeoutSec)
        desktopPrefs.searchGroupedByProvider.set(groupSearch)
        desktopPrefs.hasCompletedSetup.set(true)
        onComplete(openExtensions)
    }

    if (showNsfwConfirm) {
        NsfwConfirmDialog(
            onConfirm = {
                applyNsfw(true)
                showNsfwConfirm = false
            },
            onDismiss = { showNsfwConfirm = false },
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(DesktopTokens.Space6),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(DesktopTokens.RadiusDialog),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(DesktopTokens.Space6)) {
                    SetupHeader(
                        stepIndex = stepIndex,
                        onSkip = { finishSetup(openExtensions = false) },
                    )
                    Spacer(Modifier.height(DesktopTokens.Space4))
                    LinearProgressIndicator(
                        progress = { (stepIndex + 1).toFloat() / setupSteps.size.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Spacer(Modifier.height(DesktopTokens.Space6))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        when (stepIndex) {
                            0 -> SetupAppearanceStep(
                                currentThemeMode = currentThemeMode,
                                currentPrimaryColor = currentPrimaryColor,
                                onThemeModeChange = { mode ->
                                    settings.ui.theme.set(mode.name)
                                    onThemeModeChange(mode)
                                },
                                onPrimaryColorChange = { key, color ->
                                    settings.ui.primaryColor.set(key)
                                    onPrimaryColorChange(color)
                                },
                            )
                            1 -> SetupContentStep(
                                selectedTypes = selectedTypes,
                                nsfwEnabled = nsfwEnabled,
                                onToggleType = { type ->
                                    if (type == TvType.NSFW && !nsfwEnabled) {
                                        showNsfwConfirm = true
                                    } else {
                                        val enable = type !in selectedTypes
                                        selectedTypes = if (enable) selectedTypes + type else selectedTypes - type
                                        if (type == TvType.NSFW) {
                                            nsfwEnabled = enable
                                        }
                                        ContentFilters.toggleMediaType(settings, type, enable)
                                    }
                                },
                                onToggleNsfw = { wantEnabled ->
                                    if (wantEnabled) showNsfwConfirm = true else applyNsfw(false)
                                },
                            )
                            2 -> SetupPlaybackStep(
                                detectedPlayersText = detectedPlayers.joinToString(", ") { it.displayName }
                                    .ifBlank { "None detected (install MPV or VLC for best playback)" },
                                playerKind = playerKind,
                                downloadPath = downloadPath,
                                searchTimeoutSec = searchTimeoutSec,
                                groupSearch = groupSearch,
                                onRescanPlayers = { detectedPlayers = ExternalPlayerLauncher.detectInstalledPlayers() },
                                onSelectPlayer = { playerKind = it },
                                onPickDownloads = {
                                    val picked = DesktopPaths.pickFolder("Select Downloads Folder")
                                    if (picked != null) {
                                        downloadPath = picked.absolutePath
                                        settings.general.downloadPath.set(picked.absolutePath)
                                    }
                                },
                                onSelectTimeout = { searchTimeoutSec = it },
                                onToggleGroupSearch = { groupSearch = it },
                            )
                            else -> SetupReadyStep(
                                themeLabel = DesktopThemeUtils.themeModeEntries[currentThemeMode.name] ?: currentThemeMode.name,
                                mediaCount = selectedTypes.size,
                                nsfwEnabled = nsfwEnabled,
                                playerLabel = playerKind.displayName,
                                timeoutSec = searchTimeoutSec,
                            )
                        }
                    }

                    Spacer(Modifier.height(DesktopTokens.Space4))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    Spacer(Modifier.height(DesktopTokens.Space4))

                    SetupFooter(
                        stepIndex = stepIndex,
                        totalSteps = setupSteps.size,
                        onBack = { stepIndex = (stepIndex - 1).coerceAtLeast(0) },
                        onNext = { stepIndex = (stepIndex + 1).coerceAtMost(setupSteps.lastIndex) },
                        onFinishHome = { finishSetup(openExtensions = false) },
                        onFinishExtensions = { finishSetup(openExtensions = true) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupHeader(
    stepIndex: Int,
    onSkip: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_cs_logo),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(28.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Welcome to CloudStream Desktop",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Step ${stepIndex + 1} of ${setupSteps.size}: ${setupSteps[stepIndex]}",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = DesktopTokens.TabularNumerals,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BlackButton(text = "Skip Setup", onClick = onSkip)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupAppearanceStep(
    currentThemeMode: CloudStreamThemeMode,
    currentPrimaryColor: CloudStreamPrimaryColor,
    onThemeModeChange: (CloudStreamThemeMode) -> Unit,
    onPrimaryColorChange: (String, CloudStreamPrimaryColor) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4)) {
        Text(
            text = "Choose how CloudStream looks. You can change this anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2)) {
            Text(
                text = "Theme Mode",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                DesktopThemeUtils.themeModeEntries.forEach { (key, label) ->
                    val mode = DesktopThemeUtils.parseThemeMode(key)
                    WhiteFilterChip(
                        selected = currentThemeMode == mode,
                        label = label,
                        onClick = { onThemeModeChange(mode) },
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2)) {
            Text(
                text = "Accent Color",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                DesktopThemeUtils.primaryColorEntries.forEach { (key, label) ->
                    val color = DesktopThemeUtils.parsePrimaryColor(key)
                    WhiteFilterChip(
                        selected = currentPrimaryColor == color,
                        label = label,
                        onClick = { onPrimaryColorChange(key, color) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupContentStep(
    selectedTypes: Set<TvType>,
    nsfwEnabled: Boolean,
    onToggleType: (TvType) -> Unit,
    onToggleNsfw: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4)) {
        Text(
            text = "Select the types of content and extensions you want shown in CloudStream.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        ) {
            ContentFilters.selectableMediaTypes
                .filter { it != TvType.NSFW }
                .forEach { type ->
                    WhiteFilterChip(
                        selected = type in selectedTypes,
                        label = formatTvTypeBadge(type) ?: type.name,
                        onClick = { onToggleType(type) },
                    )
                }
        }
        Surface(
            shape = RoundedCornerShape(DesktopTokens.RadiusCard),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                DesktopTokens.BorderWidth,
                if (nsfwEnabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesktopTokens.RadiusCard))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable { onToggleNsfw(!nsfwEnabled) },
        ) {
            Row(
                modifier = Modifier.padding(DesktopTokens.Space4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_warning),
                    contentDescription = null,
                    tint = if (nsfwEnabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NSFW / Adult Extensions (18+)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Hidden by default. Enable to show adult extensions in repositories and 18+ results in Search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = nsfwEnabled,
                    onCheckedChange = onToggleNsfw,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupPlaybackStep(
    detectedPlayersText: String,
    playerKind: DesktopPlayerKind,
    downloadPath: String,
    searchTimeoutSec: Int,
    groupSearch: Boolean,
    onRescanPlayers: () -> Unit,
    onSelectPlayer: (DesktopPlayerKind) -> Unit,
    onPickDownloads: () -> Unit,
    onSelectTimeout: (Int) -> Unit,
    onToggleGroupSearch: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4)) {
        Surface(
            shape = RoundedCornerShape(DesktopTokens.RadiusControl),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(DesktopTokens.Space3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_play),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Detected Players",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = detectedPlayersText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BlackButton(text = "Re-scan", onClick = onRescanPlayers)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2)) {
            Text("Preferred Video Player", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                listOf(DesktopPlayerKind.Auto, DesktopPlayerKind.Mpv, DesktopPlayerKind.Vlc, DesktopPlayerKind.PotPlayer, DesktopPlayerKind.SystemDefault)
                    .forEach { kind ->
                        WhiteFilterChip(
                            selected = playerKind == kind,
                            label = kind.displayName.substringBefore(" ("),
                            onClick = { onSelectPlayer(kind) },
                        )
                    }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_folder_open),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Download Folder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(downloadPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BlackButton(text = "Browse", onClick = onPickDownloads)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Search Timeout per Provider", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Fast providers show results immediately while slower ones stop after ${searchTimeoutSec}s.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space1)) {
                listOf(5, 8, 12, 20).forEach { sec ->
                    WhiteFilterChip(
                        selected = searchTimeoutSec == sec,
                        label = "${sec}s",
                        onClick = { onSelectTimeout(sec) },
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onToggleGroupSearch(!groupSearch) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Group Search Results by Provider", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Organize results into collapsible sections for each source.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = groupSearch, onCheckedChange = onToggleGroupSearch)
        }
    }
}

@Composable
private fun SetupReadyStep(
    themeLabel: String,
    mediaCount: Int,
    nsfwEnabled: Boolean,
    playerLabel: String,
    timeoutSec: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4)) {
        Text(
            text = "You are all set. Next, add a repository in Extensions to install plugins and unlock streaming sources.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(DesktopTokens.RadiusCard),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(DesktopTokens.Space4),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                SummaryLine("Theme", themeLabel)
                SummaryLine("Media Types", "$mediaCount selected")
                SummaryLine("NSFW (18+)", if (nsfwEnabled) "Enabled" else "Hidden")
                SummaryLine("Video Player", playerLabel)
                SummaryLine("Search Timeout", "${timeoutSec}s per provider")
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_nav_extensions),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Supported repository links: https://.../repo.json or cloudstreamrepo:// URLs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun SetupFooter(
    stepIndex: Int,
    totalSteps: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinishHome: () -> Unit,
    onFinishExtensions: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (stepIndex > 0) {
            BlackButton(text = "Back", onClick = onBack)
        } else {
            Spacer(Modifier.width(1.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2)) {
            if (stepIndex < totalSteps - 1) {
                WhiteButton(text = "Next", onClick = onNext)
            } else {
                BlackButton(text = "Finish & Go Home", onClick = onFinishHome)
                WhiteButton(text = "Finish & Open Extensions", onClick = onFinishExtensions)
            }
        }
    }
}

@Composable
fun NsfwConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(Res.drawable.ic_warning),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = "Enable NSFW Content (18+)?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = "Enabling this option displays adult (18+) extensions when loading repositories and allows NSFW providers and results in Home and Search. You must be at least 18 years old to enable this.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            WhiteButton(text = "I am 18+, Enable", onClick = onConfirm)
        },
        dismissButton = {
            BlackButton(text = "Cancel", onClick = onDismiss)
        },
    )
}
