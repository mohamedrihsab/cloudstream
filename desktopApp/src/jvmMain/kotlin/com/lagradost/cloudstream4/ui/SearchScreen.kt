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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_down
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_search
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import com.lagradost.cloudstream4.providers.ProviderSearchResult
import com.lagradost.cloudstream4.providers.SearchCoordinator
import com.lagradost.cloudstream4.providers.SearchProgressSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@androidx.compose.runtime.Stable
class SearchUiStateHolder(initialGrouped: Boolean) {
    var query by mutableStateOf("")
    var submittedQuery by mutableStateOf("")
    var selectedProviders by mutableStateOf<Set<String>>(emptySet())
    var selectedType by mutableStateOf<TvType?>(null)
    var groupByProvider by mutableStateOf(initialGrouped)
    var snapshot by mutableStateOf<SearchProgressSnapshot?>(null)
    var collapsedProviders by mutableStateOf<Set<String>>(emptySet())
    var expandedGridProviders by mutableStateOf<Set<String>>(emptySet())
    var activeJob by mutableStateOf<Job?>(null)
    var pendingAutoSearchQuery by mutableStateOf<String?>(null)
    val groupedListState = androidx.compose.foundation.lazy.LazyListState()
    val flatGridState = androidx.compose.foundation.lazy.grid.LazyGridState()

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
    }
}

@Composable
fun SearchScreen(
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    tasteStore: com.lagradost.cloudstream4.data.LocalTasteStore? = null,
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    focusSignal: Int,
    uiState: SearchUiStateHolder = remember {
        SearchUiStateHolder(desktopPrefs.searchGroupedByProvider.get())
    },
    searchScope: kotlinx.coroutines.CoroutineScope = rememberCoroutineScope(),
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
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
    val availableTypes = remember(nsfwEnabled) {
        buildList {
            add(TvType.Movie)
            add(TvType.TvSeries)
            add(TvType.Anime)
            add(TvType.AsianDrama)
            add(TvType.Documentary)
            add(TvType.Live)
            if (nsfwEnabled) add(TvType.NSFW)
        }
    }

    val librarySnapshot by libraryStore.snapshot.collectAsState()
    val focusRequester = remember { FocusRequester() }
    var showPickerDialog by remember { mutableStateOf(false) }
    var incognito by remember { mutableStateOf(desktopPrefs.incognitoSearch.get()) }

    val posterSize = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp
    val showTitle = settings.ui.posterShowTitle.get()
    val showRating = settings.ui.posterShowRating.get()
    val timeoutMs = (desktopPrefs.searchTimeoutSeconds.get().coerceIn(3, 60)) * 1000L
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(focusSignal) {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(nsfwEnabled) {
        if (!nsfwEnabled && uiState.selectedType == TvType.NSFW) {
            uiState.selectedType = null
        }
        val visibleNames = visibleProviders.mapTo(hashSetOf()) { it.name }
        if (uiState.selectedProviders.any { it !in visibleNames }) {
            uiState.selectedProviders = uiState.selectedProviders.filterTo(linkedSetOf()) { it in visibleNames }
        }
    }

    fun executeSearch(targetQuery: String, providerOverride: Set<String>? = null) {
        val trimmed = targetQuery.trim()
        if (trimmed.isEmpty()) return
        val activeSelection = providerOverride ?: uiState.selectedProviders
        if (providerOverride != null) {
            uiState.selectedProviders = providerOverride
        }
        uiState.activeJob?.cancel()
        uiState.query = trimmed
        uiState.submittedQuery = trimmed
        if (!incognito && !desktopPrefs.privateMode.get()) {
            libraryStore.addSearchQuery(trimmed)
            if (!desktopPrefs.pauseTasteLearning.get()) {
                tasteStore?.recordSearch(trimmed)
            }
        }
        val targets = visibleProviders.filter { activeSelection.isEmpty() || it.name in activeSelection }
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

    LaunchedEffect(uiState.pendingAutoSearchQuery) {
        val pending = uiState.pendingAutoSearchQuery
        if (!pending.isNullOrBlank()) {
            uiState.pendingAutoSearchQuery = null
            executeSearch(pending)
        }
    }

    val matchedGroups = remember(uiState.snapshot, uiState.selectedProviders, uiState.selectedType, nsfwEnabled) {
        SearchCoordinator.matchedGroups(uiState.snapshot, uiState.selectedProviders, uiState.selectedType, nsfwEnabled)
    }
    val flatResults = remember(matchedGroups) {
        SearchCoordinator.flatItems(matchedGroups)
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
                visibleProviders.size,
                uiState.selectedProviders.size,
                uiState.submittedQuery,
                matchedGroups,
                flatResults.size,
                nsfwEnabled,
            ),
            actions = {
                WhiteFilterChip(
                    selected = incognito,
                    label = if (incognito) "Private Search" else "Save History",
                    onClick = { incognito = !incognito },
                )
                ViewModeToggle(
                    grouped = uiState.groupByProvider,
                    onChange = { grouped ->
                        uiState.groupByProvider = grouped
                        desktopPrefs.searchGroupedByProvider.set(grouped)
                    },
                )
            },
        )

        SearchBarRow(
            query = uiState.query,
            isRunning = uiState.snapshot?.isRunning == true,
            hasContent = uiState.query.isNotEmpty() || uiState.snapshot != null,
            focusRequester = focusRequester,
            onQueryChange = { uiState.query = it },
            onSearch = { executeSearch(uiState.query) },
            onCancel = { uiState.cancel() },
            onClear = { uiState.clear() },
        )

        Spacer(Modifier.height(10.dp))

        DesktopProviderChipStrip(
            providers = visibleProviders,
            selectedProviders = uiState.selectedProviders,
            availableTypes = availableTypes,
            selectedType = uiState.selectedType,
            onClearProviders = { uiState.selectedProviders = emptySet() },
            onToggleProvider = { name ->
                uiState.selectedProviders = if (name in uiState.selectedProviders) {
                    uiState.selectedProviders - name
                } else {
                    uiState.selectedProviders + name
                }
            },
            onToggleType = { type ->
                uiState.selectedType = if (uiState.selectedType == type) null else type
            },
            onOpenPicker = { showPickerDialog = true },
        )

        val currentSnapshot = uiState.snapshot
        val showProgress = currentSnapshot != null && (currentSnapshot.isRunning || currentSnapshot.completedProviders < currentSnapshot.totalProviders)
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

        if (librarySnapshot.searchHistory.isNotEmpty() && uiState.submittedQuery.isBlank() && currentSnapshot == null) {
            Spacer(Modifier.height(12.dp))
            RecentSearchesRow(
                history = librarySnapshot.searchHistory,
                onSelect = { executeSearch(it) },
                onClear = { libraryStore.clearSearchHistory() },
            )
        }

        Spacer(Modifier.height(10.dp))

        SearchResultsContent(
            submittedQuery = uiState.submittedQuery,
            snapshot = currentSnapshot,
            matchedGroups = matchedGroups,
            flatResults = flatResults,
            timedOut = timedOut,
            failed = failed,
            empty = empty,
            groupByProvider = uiState.groupByProvider,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            collapsedProviders = uiState.collapsedProviders,
            expandedGridProviders = uiState.expandedGridProviders,
            groupedListState = uiState.groupedListState,
            flatGridState = uiState.flatGridState,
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
    submittedQuery: String,
    groups: List<ProviderSearchResult>,
    totalResults: Int,
    nsfwEnabled: Boolean,
): String {
    if (submittedQuery.isBlank()) {
        val scopeLabel = if (selectedCount == 0) "$visibleCount active providers" else "$selectedCount of $visibleCount selected"
        return if (nsfwEnabled) "$scopeLabel (18+ enabled)" else scopeLabel
    }
    val resWord = if (totalResults == 1) "result" else "results"
    val provWord = if (groups.size == 1) "provider" else "providers"
    return "$totalResults $resWord across ${groups.size} $provWord for \"$submittedQuery\""
}

@Composable
private fun ViewModeToggle(
    grouped: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space1)) {
        WhiteFilterChip(
            selected = grouped,
            label = "By Provider",
            onClick = { onChange(true) },
        )
        WhiteFilterChip(
            selected = !grouped,
            label = "All Grid",
            onClick = { onChange(false) },
        )
    }
}

@Composable
private fun SearchBarRow(
    query: String,
    isRunning: Boolean,
    hasContent: Boolean,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onCancel: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BlackTextField(
            value = query,
            placeHolder = "Search movies, TV series, anime... (Ctrl+K)",
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            onValueChange = onQueryChange,
        )
        WhiteButton(text = "Search", onClick = onSearch)
        if (isRunning) {
            BlackButton(text = "Stop", onClick = onCancel)
        }
        if (hasContent && !isRunning) {
            BlackButton(text = "Clear", onClick = onClear)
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
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Searched ${snapshot.completedProviders} / ${snapshot.totalProviders} providers, $matchedCount results so far",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = DesktopTokens.TabularNumerals,
                    ),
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
                            .padding(horizontal = 8.dp, vertical = 4.dp),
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

@Composable
private fun RecentSearchesRow(
    history: List<String>,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Recent Searches",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BlackButton(text = "Clear History", onClick = onClear)
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter),
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        ) {
            items(history, key = { it }) { past ->
                WhiteFilterChip(
                    selected = false,
                    label = past,
                    onClick = { onSelect(past) },
                )
            }
        }
    }
}

@Composable
private fun SearchResultsContent(
    submittedQuery: String,
    snapshot: SearchProgressSnapshot?,
    matchedGroups: List<ProviderSearchResult>,
    flatResults: List<SearchResponse>,
    timedOut: List<ProviderSearchResult>,
    failed: List<ProviderSearchResult>,
    empty: List<ProviderSearchResult>,
    groupByProvider: Boolean,
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    collapsedProviders: Set<String>,
    expandedGridProviders: Set<String>,
    groupedListState: androidx.compose.foundation.lazy.LazyListState,
    flatGridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onToggleCollapse: (String) -> Unit,
    onToggleGrid: (String) -> Unit,
    onSearchOnlyProvider: (String) -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRunning = snapshot?.isRunning == true
    when {
        submittedQuery.isBlank() || snapshot == null -> EmptyStateView(
            icon = Res.drawable.ic_nav_search,
            title = "Find something to watch",
            description = "Enter a title above. Results appear immediately as each provider responds, grouped by source.",
            modifier = modifier,
        )
        matchedGroups.isEmpty() && isRunning -> LoadingView(
            label = "Searching \"$submittedQuery\" (${snapshot.completedProviders}/${snapshot.totalProviders})...",
            modifier = modifier,
        )
        matchedGroups.isEmpty() -> Column(modifier = modifier.fillMaxWidth()) {
            EmptyStateView(
                icon = Res.drawable.ic_nav_search,
                title = "No results found",
                description = "Try another keyword, increase search timeout in Settings, or change your selected providers.",
                modifier = Modifier.weight(1f),
            )
            if (timedOut.isNotEmpty() || failed.isNotEmpty() || empty.isNotEmpty()) {
                ProviderStatusFooter(
                    timedOut = timedOut,
                    failed = failed,
                    empty = empty,
                    modifier = Modifier.padding(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
                )
            }
        }
        groupByProvider -> GroupedSearchResults(
            groups = matchedGroups,
            timedOut = timedOut,
            failed = failed,
            empty = empty,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            collapsedProviders = collapsedProviders,
            expandedGridProviders = expandedGridProviders,
            listState = groupedListState,
            onToggleCollapse = onToggleCollapse,
            onToggleGrid = onToggleGrid,
            onSearchOnlyProvider = onSearchOnlyProvider,
            onOpenDetail = onOpenDetail,
            modifier = modifier,
        )
        else -> FlatSearchResults(
            results = flatResults,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            gridState = flatGridState,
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
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    collapsedProviders: Set<String>,
    expandedGridProviders: Set<String>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onToggleCollapse: (String) -> Unit,
    onToggleGrid: (String) -> Unit,
    onSearchOnlyProvider: (String) -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = DesktopTokens.Space8),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
        ) {
            items(groups, key = { "grp_${it.providerName}" }) { group ->
                ProviderResultSection(
                    group = group,
                    collapsed = group.providerName in collapsedProviders,
                    expandedGrid = group.providerName in expandedGridProviders,
                    posterSize = posterSize,
                    showTitle = showTitle,
                    showRating = showRating,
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
    collapsed: Boolean,
    expandedGrid: Boolean,
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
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
                    modifier = Modifier.size(22.dp),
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
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                contentColor = MaterialTheme.colorScheme.primary,
            )
            if (group.badge == "NSFW") {
                StatusPill(
                    text = "18+",
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.2f),
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                StatusPill(group.badge)
            }
            Text(
                text = formatElapsedMs(group.durationMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = DesktopTokens.TabularNumerals,
                ),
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
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
                        .padding(horizontal = 8.dp, vertical = 6.dp),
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
                            SearchPosterCard(
                                item = item,
                                showTitle = showTitle,
                                showRating = showRating,
                                showSubtitle = false,
                                width = posterSize,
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
                            SearchPosterCard(
                                item = item,
                                showTitle = showTitle,
                                showRating = showRating,
                                showSubtitle = false,
                                width = posterSize,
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
    posterSize: Dp,
    showTitle: Boolean,
    showRating: Boolean,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = posterSize),
            contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
            modifier = Modifier.fillMaxSize().padding(end = 10.dp),
        ) {
            gridItemsIndexed(results, key = { idx, it -> "${idx}_${it.apiName}::${it.url}" }) { _, item ->
                SearchPosterCard(
                    item = item,
                    showTitle = showTitle,
                    showRating = showRating,
                    showSubtitle = true,
                    width = null,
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
    showTitle: Boolean,
    showRating: Boolean,
    showSubtitle: Boolean,
    width: Dp?,
    onClick: () -> Unit,
) {
    val rating = item.score?.toDouble(10)?.takeIf { it > 0.0 }?.let { "%.1f".format(it) }
    PosterCard(
        title = item.name,
        posterUrl = item.posterUrl,
        subtitle = if (showSubtitle) item.apiName else null,
        badge = formatTvTypeBadge(item.type),
        scoreText = rating,
        showTitle = showTitle,
        showRating = showRating,
        width = width,
        onClick = onClick,
    )
}

@Composable
private fun ProviderStatusFooter(
    timedOut: List<ProviderSearchResult>,
    failed: List<ProviderSearchResult>,
    empty: List<ProviderSearchResult>,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val parts = buildList {
        if (empty.isNotEmpty()) add("${empty.size} no matches")
        if (timedOut.isNotEmpty()) add("${timedOut.size} timed out")
        if (failed.isNotEmpty()) add("${failed.size} errors")
    }
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Other providers: ${parts.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = DesktopTokens.TabularNumerals,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (expanded) "Hide details" else "Show details",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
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
