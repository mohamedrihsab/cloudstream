package com.lagradost.cloudstream4.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_bookmark
import com.lagradost.cloudstream4.desktop.generated.resources.ic_bookmark_border
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_movie
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.desktop.generated.resources.ic_star
import com.lagradost.cloudstream4.desktop.generated.resources.ic_warning
import com.lagradost.cloudstream4.player.PlaybackRequest
import com.lagradost.cloudstream4.setPlainText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

@Composable
fun RatingLabel(
    scoreText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space1),
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_star),
            contentDescription = null,
            tint = DesktopTokens.RatingStarColor,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = scoreText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFeatureSettings = DesktopTokens.TabularNumerals,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun PosterCard(
    title: String,
    posterUrl: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    scoreText: String? = null,
    showTitle: Boolean = true,
    showRating: Boolean = true,
    width: Dp? = 168.dp,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    extraMenuItems: List<ContextMenuItem> = emptyList(),
    onClick: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val borderColor by animateColorAsState(
        targetValue = if (isHovered) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else DesktopTokens.HoverTransitionMs),
        label = "posterBorderColor",
    )
    val hoverScale by animateFloatAsState(
        targetValue = if (isHovered && !reduceMotion) 1.024f else 1.0f,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "posterHoverScale",
    )
    val playAlpha by animateFloatAsState(
        targetValue = if (isHovered) 1.0f else 0.0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else DesktopTokens.HoverTransitionMs),
        label = "posterPlayAlpha",
    )

    val cardModifier = if (width != null) modifier.width(width) else modifier.fillMaxWidth()

    ContextMenuArea(
        items = {
            buildList {
                add(ContextMenuItem("Open Details") { onClick() })
                if (onToggleFavorite != null) {
                    add(ContextMenuItem(if (isFavorite) "Remove from Favorites" else "Add to Favorites") { onToggleFavorite() })
                }
                addAll(extraMenuItems)
                add(ContextMenuItem("Copy Title") {
                    scope.launch { runCatching { clipboard.setPlainText("Title", title) } }
                })
            }
        },
    ) {
        Surface(
            modifier = cardModifier
                .graphicsLayer {
                    scaleX = hoverScale
                    scaleY = hoverScale
                }
                .clip(RoundedCornerShape(DesktopTokens.RadiusCard))
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(interactionSource)
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
            shape = RoundedCornerShape(DesktopTokens.RadiusCard),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(DesktopTokens.BorderWidth, borderColor),
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.ic_movie),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp).align(Alignment.Center),
                        )
                    }

                    if (!badge.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                            shape = RoundedCornerShape(DesktopTokens.RadiusSmall),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    if (showRating && !scoreText.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                            shape = RoundedCornerShape(DesktopTokens.RadiusSmall),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                        ) {
                            RatingLabel(
                                scoreText = scoreText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    if (onToggleFavorite != null && (isFavorite || isHovered)) {
                        Surface(
                            shape = CircleShape,
                            color = if (isFavorite) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.95f)
                            } else {
                                MaterialTheme.colorScheme.background.copy(alpha = 0.86f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClickLabel = if (isFavorite) "Remove $title from favorites" else "Add $title to favorites",
                                    onClick = onToggleFavorite,
                                ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(
                                        if (isFavorite) Res.drawable.ic_bookmark
                                        else Res.drawable.ic_bookmark_border
                                    ),
                                    contentDescription = if (isFavorite) "Favorited" else "Favorite",
                                    tint = if (isFavorite) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    if (playAlpha > 0.01f) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .graphicsLayer { alpha = playAlpha },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_play),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                if (showTitle) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = DesktopTokens.Space2)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingPosterGrid(
    posterWidth: Dp = 168.dp,
    itemCount: Int = 12,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val pulseAlpha = if (reduceMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "skeletonPulse")
        val animated by transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "skeletonAlpha",
        )
        animated
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = posterWidth),
        contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
        userScrollEnabled = false,
        modifier = modifier.fillMaxSize(),
    ) {
        items(itemCount, key = { "skeleton_$it" }) {
            Surface(
                shape = RoundedCornerShape(DesktopTokens.RadiusCard),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    DesktopTokens.BorderWidth,
                    MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Column(modifier = Modifier.graphicsLayer { alpha = pulseAlpha }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.desktopHorizontalWheelScroll(
    listState: LazyListState,
    scope: CoroutineScope,
    captureVerticalWheel: Boolean = true,
): Modifier = onPointerEvent(PointerEventType.Scroll) { event ->
    val change = event.changes.firstOrNull() ?: return@onPointerEvent
    val horiz = change.scrollDelta.x
    val vert = change.scrollDelta.y
    val delta = when {
        horiz != 0f -> horiz
        (captureVerticalWheel || event.keyboardModifiers.isShiftPressed) && vert != 0f -> vert
        else -> 0f
    }
    if (delta != 0f) {
        scope.launch { listState.scrollBy(delta * 56f) }
        change.consume()
    }
}

@Composable
fun desktopScrollbarStyle(): ScrollbarStyle {
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant
    return ScrollbarStyle(
        minimalHeight = 28.dp,
        thickness = 6.dp,
        shape = RoundedCornerShape(3.dp),
        hoverDurationMillis = 180,
        unhoverColor = thumbColor.copy(alpha = 0.28f),
        hoverColor = thumbColor.copy(alpha = 0.65f),
    )
}

@Composable
fun DesktopHorizontalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    HorizontalScrollbar(
        adapter = rememberScrollbarAdapter(listState),
        style = desktopScrollbarStyle(),
        modifier = modifier,
    )
}

@Composable
fun DesktopVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(listState),
        style = desktopScrollbarStyle(),
        modifier = modifier.fillMaxHeight(),
    )
}

@Composable
fun DesktopGridVerticalScrollbar(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
) {
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(gridState),
        style = desktopScrollbarStyle(),
        modifier = modifier.fillMaxHeight(),
    )
}

@Composable
fun SectionCarousel(
    title: String,
    items: List<SearchResponse>,
    posterWidth: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    onItemClick: (SearchResponse) -> Unit,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: ((SearchResponse) -> Unit)? = null,
    onLoadMore: (() -> Unit)? = null,
    isLoadingMore: Boolean = false,
) {
    if (items.isEmpty()) return
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onLoadMore != null) {
                    Text(
                        text = if (isLoadingMore) "Loading..." else "Load More",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isLoadingMore) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                enabled = !isLoadingMore,
                                role = androidx.compose.ui.semantics.Role.Button,
                                onClick = onLoadMore,
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space1)) {
                    SmallIconActionButton(
                        icon = Res.drawable.ic_chevron_left,
                        contentDescription = "Scroll $title left",
                        onClick = {
                            scope.launch {
                                val target = (listState.firstVisibleItemIndex - 3).coerceAtLeast(0)
                                listState.animateScrollToItem(target)
                            }
                        },
                    )
                    SmallIconActionButton(
                        icon = Res.drawable.ic_chevron_right,
                        contentDescription = "Scroll $title right",
                        onClick = {
                            scope.launch {
                                val target = (listState.firstVisibleItemIndex + 3).coerceAtMost((items.size - 1).coerceAtLeast(0))
                                listState.animateScrollToItem(target)
                            }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(DesktopTokens.Space3))

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter),
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
            modifier = Modifier.desktopHorizontalWheelScroll(listState, scope, captureVerticalWheel = false),
        ) {
            itemsIndexed(items, key = { idx, it -> "${idx}_${it.apiName}::${it.url}" }) { _, item ->
                val rating = item.score?.toDouble(10)?.takeIf { it > 0.0 }?.let { "%.1f".format(it) }
                val itemId = "${item.apiName}::${item.url}"
                PosterCard(
                    title = item.name,
                    posterUrl = item.posterUrl,
                    subtitle = item.apiName,
                    badge = formatTvTypeBadge(item.type),
                    scoreText = rating,
                    showTitle = showTitle,
                    showRating = showRating,
                    width = posterWidth,
                    isFavorite = itemId in favoriteIds,
                    onToggleFavorite = onToggleFavorite?.let { cb -> { cb(item) } },
                    onClick = { onItemClick(item) },
                )
            }
        }
        if (items.size > 4) {
            Spacer(Modifier.height(6.dp))
            DesktopHorizontalScrollbar(
                listState = listState,
                modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
            )
        }
    }
}

fun formatTvTypeBadge(type: TvType?): String? = when (type) {
    TvType.Movie -> "Movie"
    TvType.TvSeries -> "Series"
    TvType.Anime -> "Anime"
    TvType.AnimeMovie -> "Anime Movie"
    TvType.OVA -> "OVA"
    TvType.Cartoon -> "Cartoon"
    TvType.Documentary -> "Doc"
    TvType.Live -> "Live"
    TvType.AsianDrama -> "Drama"
    TvType.Music -> "Music"
    TvType.Audio -> "Radio"
    TvType.Podcast -> "Podcast"
    TvType.AudioBook -> "Audiobook"
    TvType.Torrent -> "Torrent"
    TvType.Video -> "Video"
    TvType.NSFW -> "NSFW"
    else -> null
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4, Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f, fill = true).widthIn(min = 220.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            actions()
        }
    }
}

@Composable
fun EmptyStateView(
    icon: DrawableResource,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(DesktopTokens.RadiusDialog),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(DesktopTokens.Space4))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(DesktopTokens.Space2))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 520.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(DesktopTokens.Space4))
            WhiteButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_warning),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.height(DesktopTokens.Space3))
        Text(
            text = "Could not load content",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(DesktopTokens.Space2))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 520.dp),
        )
        if (onRetry != null) {
            Spacer(Modifier.height(DesktopTokens.Space4))
            WhiteButton(text = "Retry", onClick = onRetry)
        }
    }
}

@Composable
fun LoadingView(label: String = "Loading...", modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(DesktopTokens.Space3))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SmallIconActionButton(
    icon: DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = tint,
        ),
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun PlayStreamDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onPlay: (PlaybackRequest) -> Unit,
    onDownload: (title: String, url: String, headers: Map<String, String>) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var url by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }
    var subtitleUrl by remember { mutableStateOf("") }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("Play or Download Stream URL") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BlackTextField(
                    value = title,
                    placeHolder = "Title (optional)",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { title = it },
                )
                BlackTextField(
                    value = url,
                    placeHolder = "https://example.com/stream.m3u8 or .mp4",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { url = it },
                )
                BlackTextField(
                    value = referer,
                    placeHolder = "Referer header (optional)",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { referer = it },
                )
                BlackTextField(
                    value = userAgent,
                    placeHolder = "User-Agent header (optional)",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { userAgent = it },
                )
                BlackTextField(
                    value = subtitleUrl,
                    placeHolder = "Subtitle URL or local file path (optional)",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { subtitleUrl = it },
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BlackButton(
                    text = "Download",
                    onClick = {
                        if (url.isNotBlank()) {
                            val headers = buildMap {
                                if (referer.isNotBlank()) put("Referer", referer.trim())
                                if (userAgent.isNotBlank()) put("User-Agent", userAgent.trim())
                            }
                            onDownload(title.ifBlank { "Stream" }, url.trim(), headers)
                            onDismiss()
                        }
                    },
                )
                WhiteButton(
                    text = "Play",
                    onClick = {
                        if (url.isNotBlank()) {
                            onPlay(
                                PlaybackRequest(
                                    url = url.trim(),
                                    title = title.ifBlank { "CloudStream" },
                                    referer = referer.trim().takeIf { it.isNotEmpty() },
                                    userAgent = userAgent.trim().takeIf { it.isNotEmpty() },
                                    subtitleUrl = subtitleUrl.trim().takeIf { it.isNotEmpty() },
                                )
                            )
                            onDismiss()
                        }
                    },
                )
            }
        },
        dismissButton = {
            BlackButton(text = "Cancel", onClick = onDismiss)
        },
    )
}
