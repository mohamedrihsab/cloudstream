package com.lagradost.cloudstream4.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_bookmark
import com.lagradost.cloudstream4.desktop.generated.resources.ic_bookmark_border
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_movie
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_foryou
import com.lagradost.cloudstream4.desktop.generated.resources.ic_refresh
import com.lagradost.cloudstream4.providers.ComputedTasteProfile
import com.lagradost.cloudstream4.providers.ContentCategory
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.providers.LocalRecommendationEngine
import com.lagradost.cloudstream4.providers.RecommendationFeed
import com.lagradost.cloudstream4.providers.RecommendationSection
import com.lagradost.cloudstream4.providers.ScoredRecommendation
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

enum class ForYouSortMode(val label: String) {
    BestMatch("Best Match"),
    TopRated("Top Rated"),
    TitleAZ("A–Z"),
}

@Stable
class ForYouUiStateHolder {
    var feedState by mutableStateOf<LoadState<RecommendationFeed>>(LoadState.Idle)
    var refreshCount by mutableStateOf(0)
    var showTasteDetails by mutableStateOf(false)
    var selectedCategory by mutableStateOf(ContentCategory.All)
    var sortMode by mutableStateOf(ForYouSortMode.BestMatch)
    val listState = LazyListState()
}

@Composable
fun ForYouScreen(
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    tasteStore: LocalTasteStore,
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    uiState: ForYouUiStateHolder = remember { ForYouUiStateHolder() },
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    onDiscoverCategory: (ContentCategory) -> Unit = {},
    onNotify: (String) -> Unit,
) {
    val allProviders by registry.providers.collectAsState()
    val librarySnapshot by libraryStore.snapshot.collectAsState()
    val tasteSnapshot by tasteStore.snapshot.collectAsState()

    val favoriteIds = remember(librarySnapshot.items) {
        librarySnapshot.items.filter { it.isFavorite }.mapTo(hashSetOf()) { it.id }
    }

    // For You strictly excludes NSFW content at all times
    val categories = remember { ContentFilters.categoriesForForYou() }

    var learningPaused by remember { mutableStateOf(desktopPrefs.pauseTasteLearning.get()) }
    var showResetDialog by remember { mutableStateOf(false) }

    val posterWidth = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp
    val showTitle = settings.ui.posterShowTitle.get()
    val showRating = settings.ui.posterShowRating.get()

    val liveProfile = remember(tasteSnapshot, librarySnapshot) {
        LocalRecommendationEngine.buildTasteProfile(tasteSnapshot, librarySnapshot)
    }

    LaunchedEffect(uiState.refreshCount, allProviders.isNotEmpty()) {
        val shouldLoad = (uiState.feedState is LoadState.Idle || uiState.refreshCount > 0) &&
            (allProviders.isNotEmpty() || uiState.refreshCount > 0)
        if (!shouldLoad) return@LaunchedEffect
        uiState.feedState = LoadState.Loading
        try {
            val feed = LocalRecommendationEngine.generateRecommendations(
                providers = allProviders,
                taste = tasteSnapshot,
                library = librarySnapshot,
                nsfwEnabled = false,
                forceRefresh = uiState.refreshCount > 0,
            )
            uiState.feedState = LoadState.Success(feed)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            // Never surface normal composition cancellation ("coroutine scope left the composition") as an error
            if (uiState.feedState is LoadState.Loading) {
                uiState.feedState = LoadState.Idle
            }
            throw ce
        } catch (t: Throwable) {
            uiState.feedState = LoadState.Error(t.message ?: "Failed to analyze local recommendations")
        }
    }

    fun toggleFavoriteItem(item: ScoredRecommendation) {
        val wasFav = item.id in favoriteIds
        libraryStore.toggleFavorite(
            apiName = item.apiName,
            url = item.url,
            title = item.title,
            type = item.typeName,
            posterUrl = item.posterUrl,
            score = item.scoreText?.toDoubleOrNull(),
        )
        onNotify(if (wasFav) "Removed \"${item.title}\" from favorites" else "Added \"${item.title}\" to favorites")
    }

    fun sortRecs(items: List<ScoredRecommendation>, mode: ForYouSortMode): List<ScoredRecommendation> =
        when (mode) {
            ForYouSortMode.BestMatch -> items.sortedByDescending { it.relevanceScore }
            ForYouSortMode.TopRated -> items.sortedByDescending { it.scoreText?.toDoubleOrNull() ?: 0.0 }
            ForYouSortMode.TitleAZ -> items.sortedBy { it.title.lowercase() }
        }

    if (showResetDialog) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Local Taste Profile?") },
            text = {
                Text(
                    "Clears locally learned genres, actors, languages, muted tags, and dismissed suggestions from this device. Your Library and History stay untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                WhiteButton(
                    text = "Reset Profile",
                    onClick = {
                        tasteStore.clearAll()
                        showResetDialog = false
                        uiState.refreshCount++
                        onNotify("Cleared local taste profile")
                    },
                )
            },
            dismissButton = {
                BlackButton(text = "Cancel", onClick = { showResetDialog = false })
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = "For You",
            subtitle = "On-device recommendations from ${liveProfile.totalSignals} local watch, library, and search signals · Safe mode",
            actions = {
                WhiteFilterChip(
                    selected = learningPaused,
                    label = if (learningPaused) "Learning Paused" else "On-Device Only",
                    onClick = {
                        learningPaused = !learningPaused
                        desktopPrefs.pauseTasteLearning.set(learningPaused)
                        onNotify(if (learningPaused) "Local taste learning paused" else "Local taste learning resumed")
                    },
                )
                BlackButton(
                    text = if (uiState.showTasteDetails) "Hide Studio" else "Taste Studio",
                    onClick = { uiState.showTasteDetails = !uiState.showTasteDetails },
                )
                SmallIconActionButton(
                    icon = Res.drawable.ic_refresh,
                    contentDescription = "Refresh recommendations",
                    onClick = { uiState.refreshCount++ },
                )
            },
        )

        val reduceMotion = LocalReduceMotion.current
        AnimatedVisibility(
            visible = uiState.showTasteDetails,
            enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
        ) {
            Column {
                TasteStudioCard(
                    profile = liveProfile,
                    mutedGenres = tasteSnapshot.mutedGenres,
                    mutedActors = tasteSnapshot.mutedActors,
                    onToggleMuteGenre = { genre ->
                        tasteStore.toggleMutedGenre(genre)
                        uiState.refreshCount++
                    },
                    onToggleMuteActor = { actor ->
                        tasteStore.toggleMutedActor(actor)
                        uiState.refreshCount++
                    },
                    onResetProfile = { showResetDialog = true },
                    modifier = Modifier.padding(horizontal = DesktopTokens.PageGutter),
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        // Content Type Filter Strip + Sort toggle
        val successFeed = (uiState.feedState as? LoadState.Success)?.data
        val categoryCounts = remember(successFeed, tasteSnapshot.dismissedIds) {
            if (successFeed == null) emptyMap()
            else {
                val uniquePool = (successFeed.topPicks + successFeed.sections.flatMap { it.items })
                    .filter { it.id !in tasteSnapshot.dismissedIds }
                    .distinctBy { it.id }
                val map = LinkedHashMap<ContentCategory, Int>()
                for (cat in categories) {
                    val c = uniquePool.count { item ->
                        ContentFilters.matchesCategory(
                            type = item.type,
                            title = item.title,
                            providerName = item.apiName,
                            sectionHint = item.sectionHint,
                            category = cat,
                        )
                    }
                    if (cat == ContentCategory.All || c > 0) map[cat] = c
                }
                map
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContentCategoryStrip(
                categories = categories,
                selectedCategory = uiState.selectedCategory,
                counts = categoryCounts,
                onSelectCategory = { cat -> uiState.selectedCategory = cat },
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .padding(end = DesktopTokens.PageGutter)
                    .height(34.dp)
                    .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        val entries = ForYouSortMode.entries
                        uiState.sortMode = entries[(entries.indexOf(uiState.sortMode) + 1) % entries.size]
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Sort:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = uiState.sortMode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when (val state = uiState.feedState) {
            LoadState.Idle, LoadState.Loading -> {
                LoadingView("Analyzing local preferences across installed providers...", modifier = Modifier.weight(1f))
            }
            is LoadState.Error -> {
                ErrorStateView(
                    message = state.message,
                    onRetry = { uiState.refreshCount++ },
                    modifier = Modifier.weight(1f),
                )
            }
            is LoadState.Success -> {
                val feed = state.data
                val maxScore = remember(feed.topPicks) {
                    feed.topPicks.maxOfOrNull { it.relevanceScore }?.coerceAtLeast(1.0) ?: 10.0
                }

                val filteredTopPicks = remember(feed.topPicks, tasteSnapshot.dismissedIds, uiState.selectedCategory, uiState.sortMode) {
                    sortRecs(
                        feed.topPicks.filter { item ->
                            item.id !in tasteSnapshot.dismissedIds &&
                                ContentFilters.matchesCategory(item.type, item.title, item.apiName, item.sectionHint, uiState.selectedCategory)
                        },
                        uiState.sortMode,
                    )
                }

                val filteredSections = remember(feed.sections, tasteSnapshot.dismissedIds, uiState.selectedCategory, uiState.sortMode) {
                    feed.sections.mapNotNull { sec ->
                        val items = sortRecs(
                            sec.items.filter { item ->
                                item.id !in tasteSnapshot.dismissedIds &&
                                    ContentFilters.matchesCategory(item.type, item.title, item.apiName, item.sectionHint ?: sec.title, uiState.selectedCategory)
                            },
                            uiState.sortMode,
                        )
                        if (items.isEmpty()) null else sec.copy(items = items)
                    }
                }

                // Deduplicated hero spotlight picks the #1 matching recommendation
                val heroItem = filteredTopPicks.firstOrNull()
                    ?: filteredSections.firstOrNull()?.items?.firstOrNull()
                val carouselTopPicks = if (heroItem != null && filteredTopPicks.size > 1) {
                    filteredTopPicks.filterNot { it.id == heroItem.id }
                } else {
                    filteredTopPicks
                }

                if (heroItem == null && filteredSections.isEmpty()) {
                    val isFiltered = uiState.selectedCategory != ContentCategory.All
                    EmptyStateView(
                        icon = Res.drawable.ic_nav_foryou,
                        title = if (isFiltered) "No ${uiState.selectedCategory.label} picks yet" else "No recommendations yet",
                        description = if (isFiltered) {
                            "Watch or search a few ${uiState.selectedCategory.label.lowercase()} titles to train your local feed—or explore them right now in Search."
                        } else {
                            "Watch, search, or open a few titles so CloudStream can analyze your genres, actors, languages, and eras locally on this device."
                        },
                        actionLabel = if (isFiltered) "Explore ${uiState.selectedCategory.label} in Search" else "Analyze Now",
                        onAction = {
                            if (isFiltered) onDiscoverCategory(uiState.selectedCategory)
                            else uiState.refreshCount++
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = uiState.listState,
                            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = DesktopTokens.Space8),
                            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
                        ) {
                            if (heroItem != null) {
                                item(key = "hero-spotlight") {
                                    RecommendationHeroSpotlight(
                                        item = heroItem,
                                        matchPercent = computeMatchPercent(heroItem.relevanceScore, maxScore),
                                        isFavorite = heroItem.id in favoriteIds,
                                        candidatesScanned = feed.candidatesScanned,
                                        onOpen = { onOpenDetail(heroItem.apiName, heroItem.url, heroItem.title, heroItem.posterUrl) },
                                        onToggleFavorite = { toggleFavoriteItem(heroItem) },
                                        onDismiss = {
                                            tasteStore.dismissCandidate(heroItem.id)
                                            onNotify("Hidden ${heroItem.title} from recommendations")
                                        },
                                        modifier = Modifier.padding(horizontal = DesktopTokens.PageGutter),
                                    )
                                }
                            }
                            if (carouselTopPicks.isNotEmpty()) {
                                item(key = "top-picks") {
                                    RecommendationCarousel(
                                        title = if (uiState.selectedCategory == ContentCategory.All) "Top Picks For You" else "Top ${uiState.selectedCategory.label} Picks",
                                        subtitle = "Ranked locally across ${feed.candidatesScanned} titles · Zero cloud upload",
                                        items = carouselTopPicks,
                                        maxScore = maxScore,
                                        favoriteIds = favoriteIds,
                                        posterWidth = posterWidth,
                                        showTitle = showTitle,
                                        showRating = showRating,
                                        onItemClick = { item -> onOpenDetail(item.apiName, item.url, item.title, item.posterUrl) },
                                        onToggleFavorite = ::toggleFavoriteItem,
                                        onDismissItem = { item ->
                                            tasteStore.dismissCandidate(item.id)
                                            onNotify("Hidden ${item.title} from recommendations")
                                        },
                                    )
                                }
                            }
                            itemsIndexed(filteredSections, key = { idx, s -> "${idx}_${s.key}" }) { _, section ->
                                RecommendationCarousel(
                                    title = section.title,
                                    subtitle = section.subtitle,
                                    items = section.items,
                                    maxScore = maxScore,
                                    favoriteIds = favoriteIds,
                                    posterWidth = posterWidth,
                                    showTitle = showTitle,
                                    showRating = showRating,
                                    onItemClick = { item -> onOpenDetail(item.apiName, item.url, item.title, item.posterUrl) },
                                    onToggleFavorite = ::toggleFavoriteItem,
                                    onDismissItem = { item ->
                                        tasteStore.dismissCandidate(item.id)
                                        onNotify("Hidden ${item.title} from recommendations")
                                    },
                                )
                            }
                        }
                        DesktopVerticalScrollbar(
                            listState = uiState.listState,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
        }
    }
}

private fun computeMatchPercent(score: Double, maxScore: Double): Int {
    if (score <= 0.0 || maxScore <= 0.0) return 70
    return ((score / maxScore) * 32.0 + 66.0).roundToInt().coerceIn(65, 99)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecommendationHeroSpotlight(
    item: ScoredRecommendation,
    matchPercent: Int,
    isFavorite: Boolean,
    candidatesScanned: Int,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badge = ContentFilters.primaryCategoryBadge(item.type, item.title, item.apiName, item.sectionHint)
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusDialog),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().height(236.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Atmospheric backdrop image + high-contrast directional scrim
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.24f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
                            ),
                        ),
                    ),
            )

            Row(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Crisp poster thumbnail
                Surface(
                    shape = RoundedCornerShape(DesktopTokens.RadiusCard),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(DesktopTokens.RadiusCard))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onOpen),
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_movie),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }

                // Spotlight metadata & actions
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            text = "$matchPercent% Match",
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                        if (badge != null) {
                            StatusPill(badge)
                        }
                        if (!item.scoreText.isNullOrBlank()) {
                            RatingLabel(scoreText = item.scoreText)
                        }
                        Text(
                            text = "· ${item.apiName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (item.reasons.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            item.reasons.forEach { reason ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                ) {
                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            Text(
                                text = "· Chosen from $candidatesScanned local candidates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WhiteButton(text = "Open Details", onClick = onOpen)
                        Surface(
                            shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                            color = if (isFavorite) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                DesktopTokens.BorderWidth,
                                if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onToggleFavorite),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(if (isFavorite) Res.drawable.ic_bookmark else Res.drawable.ic_bookmark_border),
                                    contentDescription = null,
                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (isFavorite) "Favorited" else "Favorite",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                        BlackButton(text = "Hide", onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteStudioCard(
    profile: ComputedTasteProfile,
    mutedGenres: Set<String>,
    mutedActors: Set<String>,
    onToggleMuteGenre: (String) -> Unit,
    onToggleMuteActor: (String) -> Unit,
    onResetProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusCard),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(DesktopTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "On-Device Taste Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        StatusPill(
                            text = "100% Local",
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = "Click any genre or actor chip to mute/unmute it from recommendations. Nothing leaves this PC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BlackButton(text = "Reset Profile", onClick = onResetProfile)
            }

            // 3-Column KPI summary row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TasteMetricTile(
                    label = "Signals Analyzed",
                    value = "${profile.totalSignals}",
                    modifier = Modifier.weight(1f),
                )
                TasteMetricTile(
                    label = "Top Language & Era",
                    value = listOfNotNull(
                        profile.languages.firstOrNull()?.label,
                        profile.eras.firstOrNull()?.label,
                    ).joinToString(" · ").ifBlank { "Learning..." },
                    modifier = Modifier.weight(1f),
                )
                TasteMetricTile(
                    label = "Preferred Runtime",
                    value = profile.preferredDurationLabel ?: "Adaptive",
                    modifier = Modifier.weight(1f),
                )
            }

            if (profile.genres.isNotEmpty() || mutedGenres.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Genre Affinities",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.genres.take(10).forEach { g ->
                            WhiteFilterChip(
                                selected = true,
                                label = g.label,
                                onClick = { onToggleMuteGenre(g.label) },
                            )
                        }
                        mutedGenres.forEach { mg ->
                            WhiteFilterChip(
                                selected = false,
                                label = "Muted: $mg",
                                onClick = { onToggleMuteGenre(mg) },
                            )
                        }
                    }
                }
            }

            if (profile.actors.isNotEmpty() || mutedActors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Actors & Cast",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.actors.take(8).forEach { a ->
                            WhiteFilterChip(
                                selected = true,
                                label = a.label,
                                onClick = { onToggleMuteActor(a.label) },
                            )
                        }
                        mutedActors.forEach { ma ->
                            WhiteFilterChip(
                                selected = false,
                                label = "Muted: $ma",
                                onClick = { onToggleMuteActor(ma) },
                            )
                        }
                    }
                }
            }

            if (profile.searchKeywords.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Learned Search Interests",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.searchKeywords.take(10).forEach { kw ->
                            StatusPill(
                                text = kw.label,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasteMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecommendationCarousel(
    title: String,
    subtitle: String,
    items: List<ScoredRecommendation>,
    maxScore: Double,
    favoriteIds: Set<String>,
    posterWidth: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    onItemClick: (ScoredRecommendation) -> Unit,
    onToggleFavorite: (ScoredRecommendation) -> Unit,
    onDismissItem: (ScoredRecommendation) -> Unit,
) {
    if (items.isEmpty()) return
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space1)) {
                SmallIconActionButton(
                    icon = Res.drawable.ic_chevron_left,
                    contentDescription = "Scroll $title left",
                    onClick = {
                        scope.launch {
                            val target = (rowState.firstVisibleItemIndex - 3).coerceAtLeast(0)
                            rowState.animateScrollToItem(target)
                        }
                    },
                )
                SmallIconActionButton(
                    icon = Res.drawable.ic_chevron_right,
                    contentDescription = "Scroll $title right",
                    onClick = {
                        scope.launch {
                            val maxIdx = (items.size - 1).coerceAtLeast(0)
                            val target = (rowState.firstVisibleItemIndex + 3).coerceAtMost(maxIdx)
                            rowState.animateScrollToItem(target)
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(DesktopTokens.Space3))

        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter),
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
            modifier = Modifier.desktopHorizontalWheelScroll(rowState, scope, captureVerticalWheel = false),
        ) {
            itemsIndexed(items, key = { idx, it -> "${idx}_${it.id}" }) { _, item ->
                val matchPct = computeMatchPercent(item.relevanceScore, maxScore)
                val badge = ContentFilters.primaryCategoryBadge(item.type, item.title, item.apiName, item.sectionHint)
                    ?: "$matchPct%"
                Column(modifier = Modifier.width(posterWidth)) {
                    PosterCard(
                        title = item.title,
                        posterUrl = item.posterUrl,
                        subtitle = item.reasons.firstOrNull() ?: item.apiName,
                        badge = badge,
                        scoreText = item.scoreText,
                        showTitle = showTitle,
                        showRating = showRating,
                        width = posterWidth,
                        isFavorite = item.id in favoriteIds,
                        onToggleFavorite = { onToggleFavorite(item) },
                        onClick = { onItemClick(item) },
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "$matchPct% · ${item.apiName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Hide",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { onDismissItem(item) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        if (items.size > 4) {
            Spacer(Modifier.height(6.dp))
            DesktopHorizontalScrollbar(
                listState = rowState,
                modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
            )
        }
    }
}
