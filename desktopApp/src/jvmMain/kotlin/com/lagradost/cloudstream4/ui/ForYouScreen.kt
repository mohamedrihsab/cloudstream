package com.lagradost.cloudstream4.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_foryou
import com.lagradost.cloudstream4.desktop.generated.resources.ic_refresh
import com.lagradost.cloudstream4.providers.ComputedTasteProfile
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.providers.LocalRecommendationEngine
import com.lagradost.cloudstream4.providers.RecommendationFeed
import com.lagradost.cloudstream4.providers.RecommendationSection
import com.lagradost.cloudstream4.providers.ScoredRecommendation
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@Stable
class ForYouUiStateHolder {
    var feedState by mutableStateOf<LoadState<RecommendationFeed>>(LoadState.Idle)
    var refreshCount by mutableStateOf(0)
    var showTasteDetails by mutableStateOf(false)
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
    onNotify: (String) -> Unit,
) {
    val allProviders by registry.providers.collectAsState()
    val librarySnapshot by libraryStore.snapshot.collectAsState()
    val tasteSnapshot by tasteStore.snapshot.collectAsState()
    val preferredMedia by settings.provider.preferredMedia.changes()
        .collectAsState(initial = settings.provider.preferredMedia.get())
    val nsfwEnabled = remember(preferredMedia) { ContentFilters.nsfwOrdinalKey in preferredMedia }

    var learningPaused by remember { mutableStateOf(desktopPrefs.pauseTasteLearning.get()) }
    var showResetDialog by remember { mutableStateOf(false) }

    val posterWidth = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp
    val showTitle = settings.ui.posterShowTitle.get()
    val showRating = settings.ui.posterShowRating.get()

    val liveProfile = remember(tasteSnapshot, librarySnapshot) {
        LocalRecommendationEngine.buildTasteProfile(tasteSnapshot, librarySnapshot)
    }

    LaunchedEffect(uiState.refreshCount, nsfwEnabled, allProviders.size) {
        if (uiState.feedState is LoadState.Idle || uiState.refreshCount > 0) {
            uiState.feedState = LoadState.Loading
            val res = runCatching {
                LocalRecommendationEngine.generateRecommendations(
                    providers = allProviders,
                    taste = tasteSnapshot,
                    library = librarySnapshot,
                    nsfwEnabled = nsfwEnabled,
                )
            }
            uiState.feedState = res.fold(
                onSuccess = { LoadState.Success(it) },
                onFailure = { LoadState.Error(it.message ?: "Failed to analyze local recommendations") },
            )
        }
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
            subtitle = "100% on-device recommendations from ${liveProfile.totalSignals} local watch, library, and search signals",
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
                    text = if (uiState.showTasteDetails) "Hide Profile" else "Taste Profile",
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
                TasteBreakdownCard(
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
                val visibleTopPicks = remember(feed.topPicks, tasteSnapshot.dismissedIds) {
                    feed.topPicks.filter { it.id !in tasteSnapshot.dismissedIds }
                }
                val visibleSections = remember(feed.sections, tasteSnapshot.dismissedIds) {
                    feed.sections.mapNotNull { sec ->
                        val items = sec.items.filter { it.id !in tasteSnapshot.dismissedIds }
                        if (items.isEmpty()) null else sec.copy(items = items)
                    }
                }

                if (visibleTopPicks.isEmpty() && visibleSections.isEmpty()) {
                    EmptyStateView(
                        icon = Res.drawable.ic_nav_foryou,
                        title = "No recommendations yet",
                        description = "Watch, search, or open a few titles so CloudStream can analyze your genres, actors, languages, and eras locally on this device.",
                        actionLabel = "Analyze Now",
                        onAction = { uiState.refreshCount++ },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = uiState.listState,
                            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                            contentPadding = PaddingValues(bottom = DesktopTokens.Space8),
                            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
                        ) {
                            if (visibleTopPicks.isNotEmpty()) {
                                item(key = "top-picks") {
                                    RecommendationCarousel(
                                        title = "Top Picks For You",
                                        subtitle = "Analyzed locally across ${feed.candidatesScanned} titles (zero cloud upload)",
                                        items = visibleTopPicks,
                                        posterWidth = posterWidth,
                                        showTitle = showTitle,
                                        showRating = showRating,
                                        onItemClick = { item ->
                                            onOpenDetail(item.apiName, item.url, item.title, item.posterUrl)
                                        },
                                        onDismissItem = { item ->
                                            tasteStore.dismissCandidate(item.id)
                                            onNotify("Hidden ${item.title} from recommendations")
                                        },
                                    )
                                }
                            }
                            items(visibleSections, key = { it.key }) { section ->
                                RecommendationCarousel(
                                    title = section.title,
                                    subtitle = section.subtitle,
                                    items = section.items,
                                    posterWidth = posterWidth,
                                    showTitle = showTitle,
                                    showRating = showRating,
                                    onItemClick = { item ->
                                        onOpenDetail(item.apiName, item.url, item.title, item.posterUrl)
                                    },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteBreakdownCard(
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
                    Text(
                        text = "Your On-Device Taste Profile",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    val meta = listOfNotNull(
                        profile.languages.firstOrNull()?.let { "Language: ${it.label}" },
                        profile.eras.firstOrNull()?.let { "Era: ${it.label}" },
                        profile.preferredDurationLabel?.let { "Duration: $it" },
                    ).joinToString(" | ")
                    Text(
                        text = meta.ifBlank { "Click any genre or actor below to mute it from recommendations." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BlackButton(text = "Reset Profile", onClick = onResetProfile)
            }

            if (profile.genres.isNotEmpty() || mutedGenres.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    profile.genres.take(8).forEach { g ->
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

            if (profile.actors.isNotEmpty() || mutedActors.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    profile.actors.take(6).forEach { a ->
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
    }
}

@Composable
private fun RecommendationCarousel(
    title: String,
    subtitle: String,
    items: List<ScoredRecommendation>,
    posterWidth: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    onItemClick: (ScoredRecommendation) -> Unit,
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
            items(items, key = { it.id }) { item ->
                Column(modifier = Modifier.width(posterWidth)) {
                    PosterCard(
                        title = item.title,
                        posterUrl = item.posterUrl,
                        subtitle = item.reasons.firstOrNull() ?: item.apiName,
                        badge = formatTvTypeBadge(item.type) ?: item.apiName,
                        scoreText = item.scoreText,
                        showTitle = showTitle,
                        showRating = showRating,
                        width = posterWidth,
                        onClick = { onItemClick(item) },
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.apiName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
