package com.lagradost.cloudstream3.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.components.GlassBottomSheetOverlay
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import kotlinx.collections.immutable.ImmutableList

/**
 * Floating Liquid Glass Provider Picker Sheet with direct `Manage Extensions` action.
 */
@Composable
fun ProviderPickerSheet(
    visible: Boolean,
    providers: ImmutableList<ProviderUi>,
    onSelectProvider: (String) -> Unit,
    onManageExtensions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalGlassTokens.current

    GlassBottomSheetOverlay(
        visible = visible,
        onDismiss = onDismiss,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.change_providers_img_des),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.foreground,
                )
                Text(
                    text = "${providers.size} installed",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.foregroundMuted,
                )
            }
            Box(
                modifier = Modifier
                    .clip(GlassShapes.Pill)
                    .background(tokens.accent.copy(alpha = 0.22f), GlassShapes.Pill)
                    .clickable(onClick = {
                        onDismiss()
                        onManageExtensions()
                    })
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.pref_category_extensions),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent,
                )
            }
        }

        if (providers.isEmpty()) {
            Text(
                text = "No providers installed yet. Tap Extensions to add repositories.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.foregroundMuted,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(
                    count = providers.size,
                    key = { idx -> val p = providers[idx]; "${idx}_${p.name}_${p.mainUrl}" },
                ) { idx ->
                    val provider = providers[idx]
                    val interaction = remember { MutableInteractionSource() }
                    GlassCard(
                        shape = GlassShapes.Card,
                        elevated = false,
                        accentBorder = provider.isActive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPressScale(interaction, 0.97f)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelectProvider(provider.name) },
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = provider.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = provider.language.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.foregroundMuted,
                                )
                            }
                            if (provider.isActive) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(GlassShapes.Pill)
                                        .background(tokens.accent),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
