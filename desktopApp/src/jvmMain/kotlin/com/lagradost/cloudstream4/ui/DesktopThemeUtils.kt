package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode

data class ThemeModeOption(
    val mode: CloudStreamThemeMode,
    val label: String,
    val subtitle: String,
    val previewBg: Color,
    val previewSurface: Color,
    val previewCard: Color,
    val previewText: Color,
)

data class AccentColorOption(
    val key: String,
    val label: String,
    val primaryColor: CloudStreamPrimaryColor,
)

object DesktopThemeUtils {
    val simplifiedThemes: List<ThemeModeOption> = listOf(
        ThemeModeOption(
            mode = CloudStreamThemeMode.Dark,
            label = "Dark",
            subtitle = "Balanced contrast",
            previewBg = Color(0xFF111114),
            previewSurface = Color(0xFF1B1C21),
            previewCard = Color(0xFF272830),
            previewText = Color(0xFFF1F2F6),
        ),
        ThemeModeOption(
            mode = CloudStreamThemeMode.Amoled,
            label = "AMOLED",
            subtitle = "Pure black, crisp cards",
            previewBg = Color(0xFF000000),
            previewSurface = Color(0xFF0D0D10),
            previewCard = Color(0xFF1A1B20),
            previewText = Color(0xFFF4F5F8),
        ),
        ThemeModeOption(
            mode = CloudStreamThemeMode.Light,
            label = "Light",
            subtitle = "High-clarity daylight",
            previewBg = Color(0xFFFFFFFF),
            previewSurface = Color(0xFFF3F4F7),
            previewCard = Color(0xFFE5E7EE),
            previewText = Color(0xFF17181C),
        ),
        ThemeModeOption(
            mode = CloudStreamThemeMode.FollowSystem,
            label = "System",
            subtitle = "Matches Windows",
            previewBg = Color(0xFF18191E),
            previewSurface = Color(0xFF262830),
            previewCard = Color(0xFF353844),
            previewText = Color(0xFFE9EAEE),
        ),
    )

    val curatedAccents: List<AccentColorOption> = listOf(
        AccentColorOption("Normal", "Indigo", CloudStreamPrimaryColor.NORMAL),
        AccentColorOption("COOL_BLUE", "Ocean Blue", CloudStreamPrimaryColor.COOL_BLUE),
        AccentColorOption("GREEN", "Emerald", CloudStreamPrimaryColor.GREEN),
        AccentColorOption("PURPLE", "Royal Purple", CloudStreamPrimaryColor.PURPLE),
        AccentColorOption("PARTY", "Coral Red", CloudStreamPrimaryColor.PARTY),
        AccentColorOption("DANDELION_YELLOW", "Amber Gold", CloudStreamPrimaryColor.DANDELION_YELLOW),
    )

    val themeModeEntries: Map<String, String> =
        simplifiedThemes.associate { it.mode.name to it.label }

    val primaryColorEntries: Map<String, String> =
        curatedAccents.associate { it.key to it.label }

    fun parseThemeMode(raw: String): CloudStreamThemeMode =
        CloudStreamThemeMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: CloudStreamThemeMode.Dark

    fun parsePrimaryColor(raw: String): CloudStreamPrimaryColor = when (raw.uppercase()) {
        "NORMAL", "" -> CloudStreamPrimaryColor.NORMAL
        else -> CloudStreamPrimaryColor.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: CloudStreamPrimaryColor.NORMAL
    }

    fun resolveStorageKey(color: CloudStreamPrimaryColor): String =
        if (color == CloudStreamPrimaryColor.NORMAL) "Normal" else color.name

    /**
     * Enhances upstream color schemes for Desktop contrast & card separation
     * (fixes Amoled having #000000 for all surfaces and boosts Light/Dark borders).
     */
    @Composable
    fun enhancedColorScheme(mode: CloudStreamThemeMode): ColorScheme {
        val base = MaterialTheme.colorScheme
        val effectiveMode = if (mode == CloudStreamThemeMode.FollowSystem) {
            if (isSystemInDarkTheme()) CloudStreamThemeMode.Dark else CloudStreamThemeMode.Light
        } else {
            mode
        }
        return when (effectiveMode) {
            CloudStreamThemeMode.Amoled, CloudStreamThemeMode.AmoledLight -> base.copy(
                background = Color(0xFF000000),
                surface = Color(0xFF0B0B0E),
                surfaceContainer = Color(0xFF141519),
                surfaceVariant = Color(0xFF23252C),
                onBackground = Color(0xFFF3F4F7),
                onSurface = Color(0xFFF3F4F7),
                onSurfaceVariant = Color(0xFFB4B8C2),
                outline = Color(0xFF3E414C),
                outlineVariant = Color(0xFF292B33),
            )
            CloudStreamThemeMode.Light -> base.copy(
                background = Color(0xFFF8F9FB),
                surface = Color(0xFFFFFFFF),
                surfaceContainer = Color(0xFFF1F3F7),
                surfaceVariant = Color(0xFFE3E6EE),
                onBackground = Color(0xFF16181D),
                onSurface = Color(0xFF16181D),
                onSurfaceVariant = Color(0xFF4C505C),
                outline = Color(0xFFC2C7D2),
                outlineVariant = Color(0xFFDCE0E8),
            )
            else -> base.copy(
                surfaceContainer = Color(0xFF18191E),
                surfaceVariant = Color(0xFF282A32),
                onBackground = Color(0xFFF1F2F6),
                onSurface = Color(0xFFF1F2F6),
                onSurfaceVariant = Color(0xFFB0B5C0),
                outline = Color(0xFF3C3F4A),
                outlineVariant = Color(0xFF2B2D36),
            )
        }
    }
}

@Composable
fun DesktopThemeEnhancer(
    mode: CloudStreamThemeMode,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DesktopThemeUtils.enhancedColorScheme(mode),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeModePreviewGrid(
    selectedMode: CloudStreamThemeMode,
    accentColor: Color,
    onSelectMode: (CloudStreamThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
    ) {
        DesktopThemeUtils.simplifiedThemes.forEach { option ->
            val selected = selectedMode == option.mode
            Surface(
                shape = RoundedCornerShape(DesktopTokens.RadiusCard),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .width(156.dp)
                    .clip(RoundedCornerShape(DesktopTokens.RadiusCard))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.RadioButton) { onSelectMode(option.mode) },
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Miniature desktop window preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(option.previewBg)
                            .border(1.dp, option.previewCard, RoundedCornerShape(6.dp))
                            .padding(6.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(option.previewSurface),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(option.previewText.copy(alpha = 0.85f)),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp, 26.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(option.previewCard),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp, 26.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(accentColor.copy(alpha = 0.85f)),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp, 26.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(option.previewCard),
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentColorSwatchRow(
    selectedColor: CloudStreamPrimaryColor,
    onSelectColor: (key: String, color: CloudStreamPrimaryColor) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
    ) {
        DesktopThemeUtils.curatedAccents.forEach { option ->
            val selected = selectedColor == option.primaryColor
            Surface(
                shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                color = if (selected) {
                    option.primaryColor.color.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) option.primaryColor.color else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.RadioButton) {
                        onSelectColor(option.key, option.primaryColor)
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(option.primaryColor.color)
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                    )
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}
