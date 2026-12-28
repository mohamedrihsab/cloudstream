package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollbarStyle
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

@Composable
fun SearchScreen(
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    focusSignal: Int,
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
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var selectedProviders by remember { mutableStateOf<Set<String>>(emptySet()) } // empty = all
    var selectedType by remember { mutableStateOf<TvType?>(null) }
    var groupByProvider by remember { mutableStateOf(desktopPrefs.searchGroupedByProvider.get()) }
    var showPickerDialog by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<SearchProgressSnapshot?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    var collapsedProviders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedGridProviders by remember { mutableStateOf<Set<String>>(emptySet()) }

    val posterSize = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp
    val showTitle = settings.ui.posterShowTitle.get()
    val showRating = settings.ui.posterShowRating.get()
    val timeoutMs = (desktopPrefs.searchTimeoutSeconds.get().coerceIn(3, 60)) * 1000L

    LaunchedEffect(focusSignal) {
        runCatching { focusRequester.requestFocus() }
    }
    DisposableEffect(Unit) {
        onDispose { activeJob?.cancel() }
    }
    LaunchedEffect(nsfwEnabled) {
        if (!nsfwEnabled && selectedType == TvType.NSFW) {
            selectedType = null
        }
        val visibleNames = visibleProviders.mapTo(hashSetOf()) { it.name }
        if (selectedProviders.any { it !in visibleNames }) {
            selectedProviders = selectedProviders.filterTo(linkedSetOf()) { it in visibleNames }
        }
    }

    fun cancelSearch() {
        activeJob?.cancel()
        activeJob = null
        snapshot = snapshot?.copy(isRunning = false)
    }

    fun executeSearch(targetQuery: String, providerOverride: Set<String>? = null) {
        val trimmed = targetQuery.trim()
        if (trimmed.isEmpty()) return
        val activeSelection = providerOverride ?: selectedProviders
        if (providerOverride != null) {
            selectedProviders = providerOverride
        }
        activeJob?.cancel()
        query = trimmed
        submittedQuery = trimmed
        libraryStore.addSearchQuery(trimmed)
        val targets = visibleProviders.filter { activeSelection.isEmpty() || it.name in activeSelection }
        activeJob = scope.launch {
            SearchCoordinator.searchIncremental(
                targetProviders = targets,
                query = trimmed,
                timeoutMs = timeoutMs,
                nsfwEnabled = nsfwEnabled,
            ).collect { update ->
                snapshot = update
            }
        }
    }

    val matchedGroups = remember(snapshot, selectedProviders, selectedType, nsfwEnabled) {
        SearchCoordinator.matchedGroups(snapshot, selectedProviders, selectedType, nsfwEnabled)
    }
    val flatResults = remember(matchedGroups) {
        SearchCoordinator.flatItems(matchedGroups)
    }
    val (timedOut, failed, empty) = remember(snapshot) {
        SearchCoordinator.summaryBuckets(snapshot)
    }

    if (showPickerDialog) {
        ProviderPickerDialog(
            title = "Select Search Providers",
            providers = visibleProviders,
            selectedNames = selectedProviders,
            multiSelect = true,
            onDismiss = { showPickerDialog = false },
            onConfirmMulti = { picked ->
                selectedProviders = picked
                if (submittedQuery.isNotBlank()) {
                    executeSearch(submittedQuery, providerOverride = picked)
                }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = "Search",
            subtitle = buildSearchSubtitle(visibleProviders.size, selectedProviders.size, submittedQuery, matchedGroups, flatResults.size, nsfwEnabled),
            actions = {
                ViewModeToggle(
                    grouped = groupByProvider,
                    onChange = { grouped ->
                        groupByProvider = grouped
                        desktopPrefs.searchGroupedByProvider.set(grouped)
                    },
                )
            },
        )

        SearchBarRow(
            query = query,
            isRunning = snapshot?.isRunning == true,
            hasContent = query.isNotEmpty() || snapshot != null,
            focusRequester = focusRequester,
            onQueryChange = { query = it },
            onSearch = { executeSearch(query) },
            onCancel = ::cancelSearch,
            onClear = {
                cancelSearch()
                query = ""
                submittedQuery = ""
                snapshot = null
            },
        )

        Spacer(Modifier.height(10.dp))

        DesktopProviderChipStrip(
            providers = visibleProviders,
            selectedProviders = selectedProviders,
            availableTypes = availableTypes,
            selectedType = selectedType,
            onClearProviders = { selectedProviders = emptySet() },
            onToggleProvider = { name ->
                selectedProviders = if (name in selectedProviders) selectedProviders - name else selectedProviders + name
            },
            onToggleType = { type ->
                selectedType = if (selectedType == type) null else type
            },
            onOpenPicker = { showPickerDialog = true },
        )

        val currentSnapshot = snapshot
        if (currentSnapshot != null && (currentSnapshot.isRunning || currentSnapshot.completedProviders < currentSnapshot.totalProviders)) {
            Spacer(Modifier.height(8.dp))
            SearchProgressBanner(
                snapshot = currentSnapshot,
                matchedCount = flatResults.size,
                onCancel = ::cancelSearch,
            )
        }

        if (librarySnapshot.searchHistory.isNotEmpty() && submittedQuery.isBlank() && currentSnapshot == null) {
            Spacer(Modifier.height(12.dp))
            RecentSearchesRow(
                history = librarySnapshot.searchHistory,
                onSelect = { executeSearch(it) },
                onClear = { libraryStore.clearSearchHistory() },
            )
        }

        Spacer(Modifier.height(10.dp))

        SearchResultsContent(
            submittedQuery = submittedQuery,
            snapshot = currentSnapshot,
            matchedGroups = matchedGroups,
            flatResults = flatResults,
            timedOut = timedOut,
            failed = failed,
            empty = empty,
            groupByProvider = groupByProvider,
            posterSize = posterSize,
            showTitle = showTitle,
            showRating = showRating,
            collapsedProviders = collapsedProviders,
            expandedGridProviders = expandedGridProviders,
            onToggleCollapse = { name ->
                collapsedProviders = if (name in collapsedProviders) collapsedProviders - name else collapsedProviders + name
            },
            onToggleGrid = { name ->
                expandedGridProviders = if (name in expandedGridProviders) expandedGridProviders - name else expandedGridProviders + name
            },
            onSearchOnlyProvider = { name -> executeSearch(submittedQuery, providerOverride = setOf(name)) },
            onOpenDetail = onOpenDetail,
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
    onToggleCollapse: (String) -> Unit,
    onToggleGrid: (String) -> Unit,
    onSearchOnlyProvider: (String) -> Unit,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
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
    val scrollColor = MaterialTheme.colorScheme.onSurfaceVariant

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

        if (!collapsed) {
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
                ) {
                    items(group.items, key = { "${it.apiName}::${it.url}" }) { item ->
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
                    HorizontalScrollbar(
                        adapter = rememberScrollbarAdapter(rowState),
                        style = ScrollbarStyle(
                            minimalHeight = 24.dp,
                            thickness = 5.dp,
                            shape = RoundedCornerShape(3.dp),
                            hoverDurationMillis = 200,
                            unhoverColor = scrollColor.copy(alpha = 0.22f),
                            hoverColor = scrollColor.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
                    )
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
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = posterSize),
        contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
        modifier = modifier.fillMaxSize(),
    ) {
        items(results, key = { "${it.apiName}::${it.url}" }) { item ->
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
