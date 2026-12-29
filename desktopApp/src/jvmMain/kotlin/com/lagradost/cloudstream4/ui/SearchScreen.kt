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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_down
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_close
import com.lagradost.cloudstream4.desktop.generated.resources.ic_filter
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_search
import com.lagradost.cloudstream4.desktop.generated.resources.ic_refresh
import com.lagradost.cloudstream4.providers.ContentCategory
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.providers.ProviderEntry
import com.lagradost.cloudstream4.providers.ProviderSearchResult
import com.lagradost.cloudstream4.providers.ProviderSearchStatus
import com.lagradost.cloudstream4.providers.SearchCoordinator
import com.lagradost.cloudstream4.providers.SearchProgressSnapshot
import com.lagradost.cloudstream4.providers.SearchSortOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@Stable
class SearchUiStateHolder(initialGrouped: Boolean) {
    var query by mutableStateOf("")
    var submittedQuery by mutableStateOf("")
    var selectedProviders by mutableStateOf<Set<String>>(emptySet())
    var selectedCategory by mutableStateOf(ContentCategory.All)
    var sortOrder by mutableStateOf(SearchSortOrder.Relevance)
    var groupByProvider by mutableStateOf(initialGrouped)
    var snapshot by mutableStateOf<SearchProgressSnapshot?>(null)
    var collapsedProviders by mutableStateOf<Set<String>>(emptySet())
    var expandedGridProviders by mutableStateOf<Set<String>>(emptySet())
    var activeJob by mutableStateOf<Job?>(null)
    var pendingAutoSearchQuery by mutableStateOf<String?>(null)
    val groupedListState = LazyListState()
    val flatGridState = LazyGridState()

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        snapshot = snapshot?.copy(isRunning = false)
    }

    fun clear() {
        cancel()
        query = ""
        submittedQuery = ""
        snapshot = null
        collapsedProviders = emptySet()
        expandedGridProviders = emptySet()
    }
}

private data class QuickCategoryCardData(
    val category: ContentCategory,
    val subtitle: String,
    val seedQuery: String,
)

private val quickExploreCategories = listOf(
    QuickCategoryCardData(ContentCategory.Movie, "Feature films & cinema", "2025"),
    QuickCategoryCardData(ContentCategory.Series, "Shows & seasons", "season"),
    QuickCategoryCardData(ContentCategory.Anime, "Sub, dub & OVA", "anime"),
    QuickCategoryCardData(ContentCategory.Live, "Channels & broadcasts", "live"),
    QuickCategoryCardData(ContentCategory.Sports, "Football, F1, UFC & more", "sports"),
    QuickCategoryCardData(ContentCategory.Radio, "FM, talk & podcasts", "radio"),
    QuickCategoryCardData(ContentCategory.Documentary, "Nature, science & history", "documentary"),
    QuickCategoryCardData(ContentCategory.Drama, "Korean, Asian & romance", "drama"),
    QuickCategoryCardData(ContentCategory.Cartoon, "Animated classics & kids", "animation"),
    QuickCategoryCardData(ContentCategory.Music, "Concerts & music videos", "music"),
)

private val trendingTopics = listOf(
    "Action",
    "Sci-Fi",
    "Thriller",
    "Anime",
    "Live Sports",
    "FM Radio",
    "Documentary",
    "Korean Drama",
    "Comedy",
    "Horror",
)

@Composable
fun SearchScreen(
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    tasteStore: LocalTasteStore? = null,
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    focusSignal: Int,
    uiState: SearchUiStateHolder = remember {
        SearchUiStateHolder(desktopPrefs.searchGroupedByProvider.get())
    },
    searchScope: CoroutineScope = rememberCoroutineScope(),
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    onNotify: (String) -> Unit = {},
) {
    val allProviders by registry.providers.collectAsState()
    val preferredMedia by settings.provider.preferredMedia.changes()
        .collectAsState(initial = settings.provider.preferredMedia.get())
    val nsfwEnabled = remember(preferredMedia) {
        ContentFilters.nsfwOrdinalKey in preferredMedia
    }
    val visibleProviders = remember(allProviders, nsfwEnabled) {
        ContentFilters.filterVisibleProviders(allProviders, nsfwEnabled)
    }
    val availableCategories = remember(nsfwEnabled) {
        ContentFilters.categoriesForSearch(nsfwEnabled)
    }

    val librarySnapshot by libraryStore.snapshot.collectAsState()
    val favoriteIds = remember(librarySnapshot.items) {
        librarySnapshot.items.filter { it.isFavorite }.mapTo(hashSetOf()) { it.id }
    }

    val focusRequester = remember { FocusRequester() }
    val scrollScope = rememberCoroutineScope()
    var showPickerDialog by remember { mutableStateOf(false) }
    val incognito by desktopPrefs.incognitoSearch.changes()
        .collectAsState(initial = desktopPrefs.incognitoSearch.get())

    val posterSize = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp
    val showTitle = settings.ui.posterShowTitle.get()
    val showRating = settings.ui.posterShowRating.get()
    val timeoutMs = (desktopPrefs.searchTimeoutSeconds.get().coerceIn(3, 60)) * 1000L
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(focusSignal) {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(nsfwEnabled) {
        if (!nsfwEnabled && uiState.selectedCategory.isAdult) {
            uiState.selectedCategory = ContentCategory.All
        }
        val visibleNames = visibleProviders.mapTo(hashSetOf()) { it.name }
        if (uiState.selectedProviders.any { it !in visibleNames }) {
            uiState.selectedProviders = uiState.selectedProviders.filterTo(linkedSetOf()) { it in visibleNames }
        }
    }

    fun executeSearch(
        targetQuery: String,
        providerOverride: Set<String>? = null,
        categoryOverride: ContentCategory? = null,
    ) {
        val trimmed = targetQuery.trim()
        if (trimmed.isEmpty()) return
        val activeSelection = providerOverride ?: uiState.selectedProviders
        val activeCategory = categoryOverride ?: uiState.selectedCategory
        if (providerOverride != null) uiState.selectedProviders = providerOverride
        if (categoryOverride != null) uiState.selectedCategory = categoryOverride
        uiState.activeJob?.cancel()
        uiState.query = trimmed
        uiState.submittedQuery = trimmed
        if (!incognito && !desktopPrefs.privateMode.get()) {
            libraryStore.addSearchQuery(trimmed)
            if (!desktopPrefs.pauseTasteLearning.get()) {
                tasteStore?.recordSearch(trimmed)
            }
        }
        val baseTargets = visibleProviders.filter { activeSelection.isEmpty() || it.name in activeSelection }
        // Keep all explicitly selected providers; otherwise scope softly if category is adult-only
        val targets = if (activeSelection.isEmpty() && activeCategory == ContentCategory.NSFW) {
            baseTargets.filter { ContentFilters.matchesProviderCategory(it.api, ContentCategory.NSFW) }
                .ifEmpty { baseTargets }
        } else {
            baseTargets
        }
        uiState.activeJob = searchScope.launch {
            SearchCoordinator.searchIncremental(
                targetProviders = targets,
                query = trimmed,
                timeoutMs = timeoutMs,
                nsfwEnabled = nsfwEnabled,
            ).collect { update ->
                uiState.snapshot = update
            }
        }
    }

    fun retryProviders(names: Set<String>) {
        if (names.isEmpty() || uiState.submittedQuery.isBlank()) return
        val existing = uiState.snapshot
        val retryTargets = visibleProviders.filter { it.name in names }
        if (retryTargets.isEmpty()) return
        uiState.activeJob?.cancel()
        uiState.activeJob = searchScope.launch {
            SearchCoordinator.searchIncremental(
                targetProviders = retryTargets,
                query = uiState.submittedQuery,
                timeoutMs = timeoutMs,
                nsfwEnabled = nsfwEnabled,
            ).collect { update ->
                val merged = LinkedHashMap<String, ProviderSearchResult>()
                existing?.resultsByProvider?.let { merged.putAll(it) }
                merged.putAll(update.resultsByProvider)
                val baseTotal = existing?.totalProviders ?: update.totalProviders
                val done = merged.size.coerceAtMost(baseTotal)
                uiState.snapshot = SearchProgressSnapshot(
                    query = uiState.submittedQuery,
                    totalProviders = baseTotal,
                    completedProviders = done,
                    isRunning = update.isRunning,
                    resultsByProvider = merged,
                )
            }
        }
    }

    fun toggleFavoriteItem(item: SearchResponse) {
        val itemId = "${item.apiName}::${item.url}"
        val wasFav = itemId in favoriteIds
        libraryStore.toggleFavorite(
            apiName = item.apiName,
            url = item.url,
            title = item.name,
            type = item.type?.name ?: "Movie",
            posterUrl = item.posterUrl,
            score = item.score?.toDouble(10)?.takeIf { it > 0.0 },
        )
        onNotify(if (wasFav) "Removed \"${item.name}\" from favorites" else "Added \"${item.name}\" to favorites")
    }

    LaunchedEffect(uiState.pendingAutoSearchQuery) {
        val pending = uiState.pendingAutoSearchQuery
        if (!pending.isNullOrBlank()) {
            uiState.pendingAutoSearchQuery = null
            executeSearch(pending)
        }
    }

    val categoryCounts = remember(uiState.snapshot, uiState.selectedProviders, nsfwEnabled) {
        SearchCoordinator.categoryCounts(uiState.snapshot, uiState.selectedProviders, nsfwEnabled)
    }
    val matchedGroups = remember(uiState.snapshot, uiState.selectedProviders, uiState.selectedCategory, nsfwEnabled, uiState.sortOrder) {
        SearchCoordinator.matchedGroupsByCategory(
            snapshot = uiState.snapshot,
            selectedProviders = uiState.selectedProviders,
            selectedCategory = uiState.selectedCategory,
            nsfwEnabled = nsfwEnabled,
            sortOrder = uiState.sortOrder,
        )
    }
    val flatResults = remember(matchedGroups, uiState.sortOrder) {
        SearchCoordinator.flatItemsSorted(matchedGroups, uiState.sortOrder)
    }
    val (timedOut, failed, empty) = remember(uiState.snapshot) {
        SearchCoordinator.summaryBuckets(uiState.snapshot)
    }

    if (showPickerDialog) {
        ProviderPickerDialog(
            title = "Select Search Providers",
            providers = visibleProviders,
            selectedNames = uiState.selectedProviders,
            multiSelect = true,
            onDismiss = { showPickerDialog = false },
            onConfirmMulti = { picked ->
                uiState.selectedProviders = picked
                if (uiState.submittedQuery.isNotBlank()) {
                    executeSearch(uiState.submittedQuery, providerOverride = picked)
                }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = "Search",
            subtitle = buildSearchSubtitle(
                visibleCount = visibleProviders.size,
                selectedCount = uiState.selectedProviders.size,
                selectedCategory = uiState.selectedCategory,
                submittedQuery = uiState.submittedQuery,
                groups = matchedGroups,
                totalResults = flatResults.size,
                nsfwEnabled = nsfwEnabled,
            ),
            actions = {
                WhiteFilterChip(
                    selected = incognito,
                    label = if (incognito) "Incognito" else "Save History",
                    onClick = { desktopPrefs.incognitoSearch.set(!incognito) },
                )
                SearchViewModeToggle(
                    grouped = uiState.groupByProvider,
                    onChange = { grouped ->
                        uiState.groupByProvider = grouped
                        desktopPrefs.searchGroupedByProvider.set(grouped)
                    },
                )
            },
        )

        // Elevated Search Command Bar
        SearchCommandBar(
            query = uiState.query,
            isRunning = uiState.snapshot?.isRunning == true,
            hasContent = uiState.query.isNotEmpty() || uiState.snapshot != null,
            activeCategory = uiState.selectedCategory,
            focusRequester = focusRequester,
            onQueryChange = { uiState.query = it },
            onSearch = { executeSearch(uiState.query) },
            onCancel = { uiState.cancel() },
            onClear = { uiState.clear() },
        )

        Spacer(Modifier.height(10.dp))

        // Tier 1: Dedicated Content Type Filter Strip (Movies, Series, Anime, Live, Sports, Radio, NSFW, etc.)
        ContentCategoryStrip(
            categories = availableCategories,
            selectedCategory = uiState.selectedCategory,
            counts = if (uiState.snapshot != null) categoryCounts else emptyMap(),
            onSelectCategory = { cat -> uiState.selectedCategory = cat },
        )

        Spacer(Modifier.height(8.dp))

        // Tier 2: Dedicated Provider Filter Strip + Sort Controls
        SearchProviderToolbar(
            providers = visibleProviders,
            selectedProviders = uiState.selectedProviders,
            snapshot = uiState.snapshot,
            sortOrder = uiState.sortOrder,
            showSort = matchedGroups.isNotEmpty(),
            onClearProviders = { uiState.selectedProviders = emptySet() },
            onToggleProvider = { name ->
                uiState.selectedProviders = if (name in uiState.selectedProviders) {
                    uiState.selectedProviders - name
                } else {
                    uiState.selectedProviders + name
                }
            },
            onOpenPicker = { showPickerDialog = true },
            onChangeSort = { uiState.sortOrder = it },
        )

        val currentSnapshot = uiState.snapshot
        val showProgress = currentSnapshot != null &&
            (currentSnapshot.isRunning || currentSnapshot.completedProviders < currentSnapshot.totalProviders)
        AnimatedVisibility(
            visible = showProgress,
            enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
        ) {
            if (currentSnapshot != null) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    SearchProgressBanner(
                        snapshot = currentSnapshot,
                        matchedCount = flatResults.size,
                        onCancel = { uiState.cancel() },
                    )
                }
            }
        }

        // Quick Provider Jump Strip when grouped results span multiple providers
        if (uiState.groupByProvider && matchedGroups.size > 1) {
            Spacer(Modifier.height(8.dp))
            ProviderJumpStrip(
                groups = matchedGroups,
                onJumpTo = { idx ->
                    scrollScope.launch { uiState.groupedListState.animateScrollToItem(idx) }
                },
            )
        }

        Spacer(Modifier.height(10.dp))

        SearchResultsContent(
            submittedQuery = uiState.submittedQuery,
            selectedCategory = uiState.selectedCategory,
            snapshot = currentSnapshot,
            matchedGroups = matchedGroups,
            flatResults = flatResults,
            timedOut = timedOut,
            failed = failed,
            empty = empty,
            history = librarySnapshot.searchHistory,
            favoriteIds = favoriteIds,
            groupByProvider = uiState.groupByProvider,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            collapsedProviders = uiState.collapsedProviders,
            expandedGridProviders = uiState.expandedGridProviders,
            groupedListState = uiState.groupedListState,
            flatGridState = uiState.flatGridState,
            onQuickCategory = { card ->
                executeSearch(card.seedQuery, categoryOverride = card.category)
            },
            onSelectTopic = { topic -> executeSearch(topic) },
            onClearHistory = { libraryStore.clearSearchHistory() },
            onResetCategory = { uiState.selectedCategory = ContentCategory.All },
            onToggleFavorite = ::toggleFavoriteItem,
            onToggleCollapse = { name ->
                uiState.collapsedProviders = if (name in uiState.collapsedProviders) {
                    uiState.collapsedProviders - name
                } else {
                    uiState.collapsedProviders + name
                }
            },
            onToggleGrid = { name ->
                uiState.expandedGridProviders = if (name in uiState.expandedGridProviders) {
                    uiState.expandedGridProviders - name
                } else {
                    uiState.expandedGridProviders + name
                }
            },
            onSearchOnlyProvider = { name -> executeSearch(uiState.submittedQuery, providerOverride = setOf(name)) },
            onRetryFailed = {
                val names = (timedOut + failed).mapTo(linkedSetOf()) { it.providerName }
                retryProviders(names)
            },
            onOpenDetail = { apiName, itemUrl, title, posterUrl ->
                if (!incognito && !desktopPrefs.privateMode.get() && !desktopPrefs.pauseTasteLearning.get() && uiState.submittedQuery.isNotBlank()) {
                    tasteStore?.recordSearchClick(uiState.submittedQuery, "$apiName::$itemUrl", title)
                }
                onOpenDetail(apiName, itemUrl, title, posterUrl)
            },
            modifier = Modifier.weight(1f),
        )
    }
}

private fun buildSearchSubtitle(
    visibleCount: Int,
    selectedCount: Int,
    selectedCategory: ContentCategory,
    submittedQuery: String,
    groups: List<ProviderSearchResult>,
    totalResults: Int,
    nsfwEnabled: Boolean,
): String {
    if (submittedQuery.isBlank()) {
        val scopeLabel = if (selectedCount == 0) "$visibleCount providers ready" else "$selectedCount of $visibleCount selected"
        val catLabel = if (selectedCategory == ContentCategory.All) "" else " · ${selectedCategory.label}"
        val nsfwLabel = if (nsfwEnabled) " · 18+ enabled" else ""
        return "$scopeLabel$catLabel$nsfwLabel"
    }
    val resWord = if (totalResults == 1) "result" else "results"
    val provWord = if (groups.size == 1) "provider" else "providers"
    val catSuffix = if (selectedCategory == ContentCategory.All) "" else " in ${selectedCategory.label}"
    return "$totalResults $resWord$catSuffix across ${groups.size} $provWord for \"$submittedQuery\""
}

@Composable
private fun SearchViewModeToggle(
    grouped: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            SegmentedChoicePill("By Provider", selected = grouped) { onChange(true) }
            SegmentedChoicePill("All Grid", selected = !grouped) { onChange(false) }
        }
    }
}

@Composable
private fun SegmentedChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusSmall),
        color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(DesktopTokens.RadiusSmall))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Tab, onClick = onClick),
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SearchCommandBar(
    query: String,
    isRunning: Boolean,
    hasContent: Boolean,
    activeCategory: ContentCategory,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onCancel: () -> Unit,
    onClear: () -> Unit,
) {
    val placeholder = if (activeCategory == ContentCategory.All) {
        "Search movies, series, anime, live TV, sports, radio..."
    } else {
        "Search ${activeCategory.label.lowercase()} across installed providers..."
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            BlackTextField(
                value = query,
                placeHolder = placeholder,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                onValueChange = onQueryChange,
            )
            if (query.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .size(24.dp)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onClear)
                        .semantics { contentDescription = "Clear search query" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_close),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
                ) {
                    Text(
                        text = "Ctrl+K",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (isRunning) {
            BlackButton(text = "Stop", onClick = onCancel)
        } else {
            WhiteButton(text = "Search", onClick = onSearch)
            if (hasContent) {
                BlackButton(text = "Clear", onClick = onClear)
            }
        }
    }
}

@Composable
private fun SearchProviderToolbar(
    providers: List<ProviderEntry>,
    selectedProviders: Set<String>,
    snapshot: SearchProgressSnapshot?,
    sortOrder: SearchSortOrder,
    showSort: Boolean,
    onClearProviders: () -> Unit,
    onToggleProvider: (String) -> Unit,
    onOpenPicker: () -> Unit,
    onChangeSort: (SearchSortOrder) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
    ) {
        Surface(
            shape = RoundedCornerShape(DesktopTokens.RadiusControl),
            color = if (selectedProviders.isNotEmpty()) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                DesktopTokens.BorderWidth,
                if (selectedProviders.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onOpenPicker),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_filter),
                    contentDescription = "Pick providers",
                    tint = if (selectedProviders.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = if (selectedProviders.isEmpty()) "Providers (${providers.size})" else "${selectedProviders.size} selected",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        SmallIconActionButton(
            icon = Res.drawable.ic_chevron_left,
            contentDescription = "Scroll providers left",
            onClick = { scope.launch { listState.scrollBy(-260f) } },
        )
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .desktopHorizontalWheelScroll(listState, scope, captureVerticalWheel = true),
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "all-prov") {
                WhiteFilterChip(
                    selected = selectedProviders.isEmpty(),
                    label = "All",
                    onClick = onClearProviders,
                )
            }
            itemsIndexed(providers, key = { idx, p -> "${idx}_${p.name}" }) { _, entry ->
                val result = snapshot?.resultsByProvider?.get(entry.name)
                val suffix = when (result?.status) {
                    ProviderSearchStatus.Done -> " (${result.items.size})"
                    ProviderSearchStatus.TimedOut -> " ⏱"
                    ProviderSearchStatus.Failed -> " !"
                    else -> ""
                }
                val label = "${entry.name}${if (entry.isNsfwOnly) " 18+" else ""}$suffix"
                WhiteFilterChip(
                    selected = entry.name in selectedProviders,
                    label = label,
                    onClick = { onToggleProvider(entry.name) },
                )
            }
        }
        SmallIconActionButton(
            icon = Res.drawable.ic_chevron_right,
            contentDescription = "Scroll providers right",
            onClick = { scope.launch { listState.scrollBy(260f) } },
        )

        if (showSort) {
            Surface(
                shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        val entries = SearchSortOrder.entries
                        val next = entries[(entries.indexOf(sortOrder) + 1) % entries.size]
                        onChangeSort(next)
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Sort:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = sortOrder.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderJumpStrip(
    groups: List<ProviderSearchResult>,
    onJumpTo: (Int) -> Unit,
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Jump:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .desktopHorizontalWheelScroll(state, scope, captureVerticalWheel = true),
        ) {
            itemsIndexed(groups, key = { idx, g -> "jump_${idx}_${g.providerName}" }) { idx, g ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) { onJumpTo(idx) },
                ) {
                    Text(
                        text = "${g.providerName} · ${g.items.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchProgressBanner(
    snapshot: SearchProgressSnapshot,
    matchedCount: Int,
    onCancel: () -> Unit,
) {
    val fraction = if (snapshot.totalProviders > 0) {
        snapshot.completedProviders.toFloat() / snapshot.totalProviders.toFloat()
    } else {
        0f
    }
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Searched ${snapshot.completedProviders} / ${snapshot.totalProviders} providers · $matchedCount matches found",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (snapshot.isRunning) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onCancel)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchDiscoveryLaunchpad(
    history: List<String>,
    onQuickCategory: (QuickCategoryCardData) -> Unit,
    onSelectTopic: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberLazyListState()
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = scrollState,
            contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
        ) {
            if (history.isNotEmpty()) {
                item(key = "recent") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Recent Searches",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            BlackButton(text = "Clear History", onClick = onClearHistory)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            history.take(16).forEach { past ->
                                WhiteFilterChip(
                                    selected = false,
                                    label = past,
                                    onClick = { onSelectTopic(past) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "browse-categories") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Browse by Content Type",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Jump straight into Movies, Series, Anime, Live TV, Sports, Radio, and more",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        quickExploreCategories.forEach { card ->
                            QuickCategoryCard(
                                data = card,
                                onClick = { onQuickCategory(card) },
                            )
                        }
                    }
                }
            }

            item(key = "quick-topics") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Quick Topics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        trendingTopics.forEach { topic ->
                            Surface(
                                shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { onSelectTopic(topic) },
                            ) {
                                Text(
                                    text = topic,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        DesktopVerticalScrollbar(
            listState = scrollState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun QuickCategoryCard(
    data: QuickCategoryCardData,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusCard),
        color = if (hovered) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            DesktopTokens.BorderWidth,
            if (hovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .widthIn(min = 185.dp, max = 240.dp)
            .clip(RoundedCornerShape(DesktopTokens.RadiusCard))
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = data.category.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = data.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SearchResultsContent(
    submittedQuery: String,
    selectedCategory: ContentCategory,
    snapshot: SearchProgressSnapshot?,
    matchedGroups: List<ProviderSearchResult>,
    flatResults: List<SearchResponse>,
    timedOut: List<ProviderSearchResult>,
    failed: List<ProviderSearchResult>,
    empty: List<ProviderSearchResult>,
    history: List<String>,
    favoriteIds: Set<String>,
    groupByProvider: Boolean,
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    collapsedProviders: Set<String>,
    expandedGridProviders: Set<String>,
    groupedListState: LazyListState,
    flatGridState: LazyGridState,
    onQuickCategory: (QuickCategoryCardData) -> Unit,
    onSelectTopic: (String) -> Unit,
    onClearHistory: () -> Unit,
    onResetCategory: () -> Unit,
    onToggleFavorite: (SearchResponse) -> Unit,
    onToggleCollapse: (String) -> Unit,
    onToggleGrid: (String) -> Unit,
    onSearchOnlyProvider: (String) -> Unit,
    onRetryFailed: () -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRunning = snapshot?.isRunning == true
    when {
        submittedQuery.isBlank() || snapshot == null -> SearchDiscoveryLaunchpad(
            history = history,
            onQuickCategory = onQuickCategory,
            onSelectTopic = onSelectTopic,
            onClearHistory = onClearHistory,
            modifier = modifier,
        )
        matchedGroups.isEmpty() && isRunning -> LoadingView(
            label = "Searching \"$submittedQuery\" (${snapshot.completedProviders}/${snapshot.totalProviders})...",
            modifier = modifier,
        )
        matchedGroups.isEmpty() -> Column(modifier = modifier.fillMaxWidth()) {
            val hasCategoryFilter = selectedCategory != ContentCategory.All && snapshot.totalItems > 0
            EmptyStateView(
                icon = Res.drawable.ic_nav_search,
                title = if (hasCategoryFilter) "No ${selectedCategory.label} matches" else "No results found",
                description = if (hasCategoryFilter) {
                    "Found ${snapshot.totalItems} results in other categories. Switch back to All to inspect every match."
                } else {
                    "Try another keyword, increase search timeout in Settings, or change your selected providers."
                },
                actionLabel = if (hasCategoryFilter) "Show All Categories" else null,
                onAction = if (hasCategoryFilter) onResetCategory else null,
                modifier = Modifier.weight(1f),
            )
            if (timedOut.isNotEmpty() || failed.isNotEmpty() || empty.isNotEmpty()) {
                ProviderStatusFooter(
                    timedOut = timedOut,
                    failed = failed,
                    empty = empty,
                    onRetryFailed = onRetryFailed,
                    modifier = Modifier.padding(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
                )
            }
        }
        groupByProvider -> GroupedSearchResults(
            groups = matchedGroups,
            timedOut = timedOut,
            failed = failed,
            empty = empty,
            favoriteIds = favoriteIds,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            collapsedProviders = collapsedProviders,
            expandedGridProviders = expandedGridProviders,
            listState = groupedListState,
            onToggleFavorite = onToggleFavorite,
            onToggleCollapse = onToggleCollapse,
            onToggleGrid = onToggleGrid,
            onSearchOnlyProvider = onSearchOnlyProvider,
            onRetryFailed = onRetryFailed,
            onOpenDetail = onOpenDetail,
            modifier = modifier,
        )
        else -> FlatSearchResults(
            results = flatResults,
            favoriteIds = favoriteIds,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            gridState = flatGridState,
            onToggleFavorite = onToggleFavorite,
            onOpenDetail = onOpenDetail,
            modifier = modifier,
        )
    }
}

@Composable
private fun GroupedSearchResults(
    groups: List<ProviderSearchResult>,
    timedOut: List<ProviderSearchResult>,
    failed: List<ProviderSearchResult>,
    empty: List<ProviderSearchResult>,
    favoriteIds: Set<String>,
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    collapsedProviders: Set<String>,
    expandedGridProviders: Set<String>,
    listState: LazyListState,
    onToggleFavorite: (SearchResponse) -> Unit,
    onToggleCollapse: (String) -> Unit,
    onToggleGrid: (String) -> Unit,
    onSearchOnlyProvider: (String) -> Unit,
    onRetryFailed: () -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = DesktopTokens.Space8),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
        ) {
            itemsIndexed(groups, key = { idx, g -> "grp_${idx}_${g.providerName}" }) { _, group ->
                ProviderResultSection(
                    group = group,
                    favoriteIds = favoriteIds,
                    collapsed = group.providerName in collapsedProviders,
                    expandedGrid = group.providerName in expandedGridProviders,
                    posterSize = posterSize,
                    showTitle = showTitle,
                    showRating = showRating,
                    onToggleFavorite = onToggleFavorite,
                    onToggleCollapse = { onToggleCollapse(group.providerName) },
                    onToggleGrid = { onToggleGrid(group.providerName) },
                    onSearchOnly = { onSearchOnlyProvider(group.providerName) },
                    onOpenDetail = onOpenDetail,
                )
            }
            if (timedOut.isNotEmpty() || failed.isNotEmpty() || empty.isNotEmpty()) {
                item(key = "status-footer") {
                    ProviderStatusFooter(
                        timedOut = timedOut,
                        failed = failed,
                        empty = empty,
                        onRetryFailed = onRetryFailed,
                        modifier = Modifier.padding(horizontal = DesktopTokens.PageGutter),
                    )
                }
            }
        }
        DesktopVerticalScrollbar(
            listState = listState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderResultSection(
    group: ProviderSearchResult,
    favoriteIds: Set<String>,
    collapsed: Boolean,
    expandedGrid: Boolean,
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    onToggleFavorite: (SearchResponse) -> Unit,
    onToggleCollapse: () -> Unit,
    onToggleGrid: () -> Unit,
    onSearchOnly: () -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
) {
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onToggleCollapse)
                    .padding(vertical = 4.dp),
            ) {
                Icon(
                    painter = painterResource(if (collapsed) Res.drawable.ic_chevron_right else Res.drawable.ic_chevron_down),
                    contentDescription = if (collapsed) "Expand ${group.providerName}" else "Collapse ${group.providerName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = group.providerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            StatusPill(
                text = "${group.items.size}",
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                contentColor = MaterialTheme.colorScheme.primary,
            )
            if (group.badge == "NSFW") {
                StatusPill(
                    text = "18+",
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                StatusPill(group.badge)
            }
            Text(
                text = formatElapsedMs(group.durationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "Only",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onSearchOnly)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            if (!collapsed && group.items.size > 4) {
                Text(
                    text = if (expandedGrid) "Row" else "Show All",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onToggleGrid)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (!collapsed && !expandedGrid) {
                SmallIconActionButton(
                    icon = Res.drawable.ic_chevron_left,
                    contentDescription = "Scroll ${group.providerName} left",
                    onClick = {
                        scope.launch {
                            val target = (rowState.firstVisibleItemIndex - 3).coerceAtLeast(0)
                            rowState.animateScrollToItem(target)
                        }
                    },
                )
                SmallIconActionButton(
                    icon = Res.drawable.ic_chevron_right,
                    contentDescription = "Scroll ${group.providerName} right",
                    onClick = {
                        scope.launch {
                            val maxIdx = (group.items.size - 1).coerceAtLeast(0)
                            val target = (rowState.firstVisibleItemIndex + 3).coerceAtMost(maxIdx)
                            rowState.animateScrollToItem(target)
                        }
                    },
                )
            }
        }

        val reduceMotion = LocalReduceMotion.current
        AnimatedVisibility(
            visible = !collapsed,
            enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                if (expandedGrid) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
                        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
                    ) {
                        group.items.forEach { item ->
                            val itemId = "${item.apiName}::${item.url}"
                            SearchPosterCard(
                                item = item,
                                isFavorite = itemId in favoriteIds,
                                showTitle = showTitle,
                                showRating = showRating,
                                showSubtitle = false,
                                width = posterSize,
                                onToggleFavorite = { onToggleFavorite(item) },
                                onClick = { onOpenDetail(item.apiName, item.url, item.name, item.posterUrl) },
                            )
                        }
                    }
                } else {
                    LazyRow(
                        state = rowState,
                        contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
                        modifier = Modifier.desktopHorizontalWheelScroll(rowState, scope, captureVerticalWheel = false),
                    ) {
                        itemsIndexed(group.items, key = { idx, it -> "${idx}_${it.apiName}::${it.url}" }) { _, item ->
                            val itemId = "${item.apiName}::${item.url}"
                            SearchPosterCard(
                                item = item,
                                isFavorite = itemId in favoriteIds,
                                showTitle = showTitle,
                                showRating = showRating,
                                showSubtitle = false,
                                width = posterSize,
                                onToggleFavorite = { onToggleFavorite(item) },
                                onClick = { onOpenDetail(item.apiName, item.url, item.name, item.posterUrl) },
                            )
                        }
                    }
                    if (group.items.size > 4) {
                        Spacer(Modifier.height(6.dp))
                        DesktopHorizontalScrollbar(
                            listState = rowState,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlatSearchResults(
    results: List<SearchResponse>,
    favoriteIds: Set<String>,
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    gridState: LazyGridState,
    onToggleFavorite: (SearchResponse) -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = posterSize),
            contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
        ) {
            gridItemsIndexed(results, key = { idx, it -> "${idx}_${it.apiName}::${it.url}" }) { _, item ->
                val itemId = "${item.apiName}::${item.url}"
                SearchPosterCard(
                    item = item,
                    isFavorite = itemId in favoriteIds,
                    showTitle = showTitle,
                    showRating = showRating,
                    showSubtitle = true,
                    width = null,
                    onToggleFavorite = { onToggleFavorite(item) },
                    onClick = { onOpenDetail(item.apiName, item.url, item.name, item.posterUrl) },
                )
            }
        }
        DesktopGridVerticalScrollbar(
            gridState = gridState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun SearchPosterCard(
    item: SearchResponse,
    isFavorite: Boolean,
    showTitle: Boolean,
    showRating: Boolean,
    showSubtitle: Boolean,
    width: Dp?,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    val rating = item.score?.toDouble(10)?.takeIf { it > 0.0 }?.let { "%.1f".format(it) }
    val badge = ContentFilters.primaryCategoryBadge(
        type = item.type,
        title = item.name,
        providerName = item.apiName,
    )
    PosterCard(
        title = item.name,
        posterUrl = item.posterUrl,
        subtitle = if (showSubtitle) item.apiName else null,
        badge = badge,
        scoreText = rating,
        showTitle = showTitle,
        showRating = showRating,
        width = width,
        isFavorite = isFavorite,
        onToggleFavorite = onToggleFavorite,
        onClick = onClick,
    )
}

@Composable
private fun ProviderStatusFooter(
    timedOut: List<ProviderSearchResult>,
    failed: List<ProviderSearchResult>,
    empty: List<ProviderSearchResult>,
    onRetryFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val parts = buildList {
        if (empty.isNotEmpty()) add("${empty.size} no matches")
        if (timedOut.isNotEmpty()) add("${timedOut.size} timed out")
        if (failed.isNotEmpty()) add("${failed.size} errors")
    }
    val canRetry = timedOut.isNotEmpty() || failed.isNotEmpty()
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Other providers: ${parts.joinToString(" · ")}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = DesktopTokens.TabularNumerals),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (expanded) "Hide" else "Details",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (canRetry) {
                    Surface(
                        shape = RoundedCornerShape(DesktopTokens.RadiusSmall),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesktopTokens.RadiusSmall))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onRetryFailed),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_refresh),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Retry (${timedOut.size + failed.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                if (timedOut.isNotEmpty()) {
                    Text(
                        text = "Timed out: ${timedOut.joinToString(", ") { it.providerName }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (failed.isNotEmpty()) {
                    failed.forEach { err ->
                        Text(
                            text = "${err.providerName}: ${err.errorMessage ?: "error"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (empty.isNotEmpty()) {
                    Text(
                        text = "No matches: ${empty.joinToString(", ") { it.providerName }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatElapsedMs(ms: Long): String =
    if (ms < 1000L) "${ms}ms" else "%.1fs".format(ms / 1000.0)
