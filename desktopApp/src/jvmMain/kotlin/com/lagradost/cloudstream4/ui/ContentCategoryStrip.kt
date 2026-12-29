package com.lagradost.cloudstream4.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.providers.ContentCategory
import kotlinx.coroutines.launch

/**
 * Reusable, accessible content-type filter pill strip (All, Movies, Series, Anime, Drama,
 * Cartoons, Docs, Live TV, Sports, Radio, Music, Torrents, and optionally NSFW 18+).
 */
@Composable
fun ContentCategoryStrip(
    categories: List<ContentCategory>,
    selectedCategory: ContentCategory,
    onSelectCategory: (ContentCategory) -> Unit,
    modifier: Modifier = Modifier,
    counts: Map<ContentCategory, Int> = emptyMap(),
    showZeroCountItems: Boolean = true,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    val displayedCategories = remember(categories, counts, showZeroCountItems, selectedCategory) {
        if (showZeroCountItems || counts.isEmpty()) {
            categories
        } else {
            categories.filter { cat ->
                cat == ContentCategory.All || cat == selectedCategory || (counts[cat] ?: 0) > 0
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space1),
    ) {
        SmallIconActionButton(
            icon = Res.drawable.ic_chevron_left,
            contentDescription = "Scroll categories left",
            onClick = { scope.launch { listState.scrollBy(-240f) } },
        )
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .desktopHorizontalWheelScroll(listState, scope, captureVerticalWheel = true),
            contentPadding = PaddingValues(horizontal = DesktopTokens.Space1),
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        ) {
            itemsIndexed(displayedCategories, key = { idx, cat -> "${idx}_${cat.name}" }) { _, cat ->
                val isSelected = cat == selectedCategory
                val count = counts[cat]
                CategoryPill(
                    category = cat,
                    selected = isSelected,
                    count = count,
                    reduceMotion = reduceMotion,
                    onClick = { onSelectCategory(cat) },
                )
            }
        }
        SmallIconActionButton(
            icon = Res.drawable.ic_chevron_right,
            contentDescription = "Scroll categories right",
            onClick = { scope.launch { listState.scrollBy(240f) } },
        )
    }
}

@Composable
private fun CategoryPill(
    category: ContentCategory,
    selected: Boolean,
    count: Int?,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val accent = if (category.isAdult) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val onAccent = if (category.isAdult) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary

    val targetBg = when {
        selected -> accent
        hovered -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val targetBorder = when {
        selected -> accent
        category.isAdult -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        hovered -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val targetFg = when {
        selected -> onAccent
        category.isAdult -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onBackground
    }

    val duration = if (reduceMotion) 0 else DesktopTokens.HoverTransitionMs
    val bg by animateColorAsState(targetBg, tween(duration), label = "catBg")
    val border by animateColorAsState(targetBorder, tween(duration), label = "catBorder")
    val fg by animateColorAsState(targetFg, tween(duration), label = "catFg")

    val description = if (count != null) "${category.label}, $count items" else category.label

    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = bg,
        border = BorderStroke(DesktopTokens.BorderWidth, border),
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                this.contentDescription = description
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = category.label,
                color = fg,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null && count > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) onAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = count.toString(),
                        color = if (selected) onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = DesktopTokens.TabularNumerals,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}
