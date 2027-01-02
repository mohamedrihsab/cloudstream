package com.lagradost.cloudstream3.ui.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.recommendations.ForYouCategory
import com.lagradost.cloudstream3.ui.designsystem.components.GlassChip
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.components.GlassPillButton
import com.lagradost.cloudstream3.ui.designsystem.components.GlassSegmentedPill
import com.lagradost.cloudstream3.ui.designsystem.components.HeroBanner
import com.lagradost.cloudstream3.ui.designsystem.components.PosterCard
import com.lagradost.cloudstream3.ui.designsystem.components.liquidGlass
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens

/**
 * Cinema Editorial Home Screen (Apple TV+ × iOS 26 Liquid Glass).
 * Combines full-bleed HeroBanner, floating `Discover | For You` GlassSegmentedPill,
 * compact `Provider ▾` pill nestled below the hero title, top-right Account Avatar orb,
 * scroll-ramped progressive top blur, and crisp 2:3 G2-squircle poster rails.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenAccount: () -> Unit,
    onManageExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val listState = rememberLazyListState()
    val topBarAlpha by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 1f)
        }
    }

    val activeHero = if (state.mode == HomeFeedMode.Discover) state.hero else state.forYouHero
    val activeRows = if (state.mode == HomeFeedMode.Discover) state.rows else state.forYouRows
    val activeLoading = if (state.mode == HomeFeedMode.Discover) state.isLoading else state.forYouLoading

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.mode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "HomeModeCrossfade",
        ) { mode ->
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (activeHero != null) {
                    item(key = "hero_${mode.name}") {
                        HeroBanner(
                            title = activeHero.title,
                            meta = if (mode == HomeFeedMode.ForYou) {
                                listOfNotNull(
                                    activeHero.year?.toString(),
                                    activeHero.typeLabel.ifBlank { null },
                                ).joinToString(" · ")
                            } else {
                                listOfNotNull(
                                    activeHero.year?.toString(),
                                    activeHero.typeLabel.ifBlank { null },
                                    activeHero.apiName.ifBlank { null },
                                ).joinToString(" · ")
                            },
                            posterUrl = activeHero.posterUrl,
                            primaryActionLabel = if (mode == HomeFeedMode.ForYou) "Search sources" else stringResource(R.string.play_movie_button),
                            secondaryActionLabel = if (mode == HomeFeedMode.ForYou) "Find title" else stringResource(R.string.home_info),
                            onPrimaryClick = { onEvent(HomeEvent.QuickPlay(activeHero)) },
                            onSecondaryClick = { onEvent(HomeEvent.OpenDetail(activeHero)) },
                            topChipContent = {
                                if (mode == HomeFeedMode.Discover) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true)
                                            .clickable { onEvent(HomeEvent.SetProviderSheetVisible(true)) }
                                            .padding(horizontal = 12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(GlassShapes.Pill)
                                                .background(tokens.accent),
                                        )
                                        Text(
                                            text = state.activeProviderName.ifBlank { "Select source" },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.foreground,
                                        )
                                    }
                                } else {
                                    activeHero.badgeText?.let { pct ->
                                        Box(
                                            modifier = Modifier
                                                .clip(GlassShapes.Pill)
                                                .background(tokens.accent.copy(alpha = 0.90f), GlassShapes.Pill)
                                                .padding(horizontal = 12.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = "$pct match",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.onAccent,
                                            )
                                        }
                                    }
                                }
                            },
                            trailingAction = {
                                GlassIconButton(
                                    onClick = { onEvent(HomeEvent.SetProviderSheetVisible(true)) },
                                    contentDescription = stringResource(R.string.change_providers_img_des),
                                    painter = painterResource(R.drawable.ic_baseline_add_24),
                                    size = 46.dp,
                                )
                            },
                        )
                    }
                } else {
                    item(key = "hero_spacer") {
                        Spacer(
                            modifier = Modifier
                                .statusBarsPadding()
                                .height(84.dp),
                        )
                    }
                }

                if (mode == HomeFeedMode.ForYou) {
                    item(key = "foryou_chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(ForYouCategory.entries, key = { it.name }) { category ->
                                GlassChip(
                                    label = stringResource(category.labelRes),
                                    selected = state.forYouCategory == category,
                                    onClick = { onEvent(HomeEvent.SelectForYouCategory(category)) },
                                )
                            }
                        }
                    }
                }

                if (activeLoading && activeRows.isEmpty()) {
                    item(key = "loading") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp),
                        ) {
                            CircularProgressIndicator(color = tokens.accent)
                        }
                    }
                } else if (activeRows.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 48.dp),
                        ) {
                            Text(
                                text = state.errorMessage ?: if (mode == HomeFeedMode.ForYou) {
                                    "Watch or search a few titles to see recommendations here."
                                } else {
                                    "No content returned from this provider."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.foregroundMuted,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                GlassPillButton(
                                    text = stringResource(R.string.reload_error),
                                    onClick = {
                                        if (mode == HomeFeedMode.ForYou) onEvent(HomeEvent.RefreshForYou)
                                        else onEvent(HomeEvent.Refresh)
                                    },
                                    primary = true,
                                )
                                GlassPillButton(
                                    text = stringResource(R.string.pref_category_extensions),
                                    onClick = onManageExtensions,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        count = activeRows.size,
                        key = { rIdx -> "${rIdx}_${activeRows[rIdx].key}" },
                        contentType = { "poster_rail" },
                    ) { rIdx ->
                        val row = activeRows[rIdx]
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.foreground,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    count = row.items.size,
                                    key = { cIdx -> "${rIdx}_${cIdx}_${row.items[cIdx].id}" },
                                    contentType = { "poster" },
                                ) { cIdx ->
                                    val card = row.items[cIdx]
                                    PosterCard(
                                        title = card.title,
                                        posterUrl = card.posterUrl,
                                        subtitle = card.subtitle,
                                        badgeText = card.badgeText,
                                        progressFraction = card.progressFraction,
                                        onClick = { onEvent(HomeEvent.OpenDetail(card)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scroll-ramped progressive top glass scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(114.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            tokens.glassHeavy.copy(alpha = 0.85f * topBarAlpha),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        // Floating Hero Top Bar: `Discover | For You` Glass Pill + Source Pill + Account Avatar Orb
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            GlassSegmentedPill(
                options = listOf(
                    stringResource(R.string.home_tab_browse),
                    stringResource(R.string.for_you_title),
                ),
                selectedIndex = if (state.mode == HomeFeedMode.Discover) 0 else 1,
                onSelect = { idx ->
                    onEvent(
                        HomeEvent.SwitchMode(
                            if (idx == 0) HomeFeedMode.Discover else HomeFeedMode.ForYou
                        )
                    )
                },
                modifier = Modifier.width(172.dp),
            )
            Spacer(modifier = Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .height(38.dp)
                    .widthIn(max = 112.dp)
                    .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true)
                    .clickable { onEvent(HomeEvent.SetProviderSheetVisible(true)) }
                    .padding(horizontal = 11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(GlassShapes.Pill)
                        .background(tokens.accent),
                )
                Text(
                    text = state.activeProviderName.ifBlank { "Source" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true)
                    .clickable(onClick = onOpenAccount),
            ) {
                Text(
                    text = state.accountInitial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.accent,
                )
            }
        }

        ProviderPickerSheet(
            visible = state.showProviderSheet,
            providers = state.providers,
            onSelectProvider = { onEvent(HomeEvent.SelectProvider(it)) },
            onManageExtensions = onManageExtensions,
            onDismiss = { onEvent(HomeEvent.SetProviderSheetVisible(false)) },
        )
    }
}
