package com.lagradost.cloudstream3.ui.feature.search

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.recommendations.AndroidTasteStore
import com.lagradost.cloudstream3.ui.APIRepository
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.GlassChip
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.components.liquidGlass
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.feature.home.MediaCardUi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class SearchCategoryFilter(val label: String) {
    All("All"),
    Movies("Movies"),
    Series("Series"),
    Anime("Anime"),
    Live("Live"),
}

enum class SearchResultViewMode(val label: String) {
    Compact("Compact"),
    Tile("Tiles"),
    List("List"),
}

@Immutable
data class SearchProviderGroupUi(
    val providerName: String,
    val items: ImmutableList<MediaCardUi>,
)

@Immutable
data class SearchUiState(
    val query: String = "",
    val filter: SearchCategoryFilter = SearchCategoryFilter.All,
    val isSearching: Boolean = false,
    val isPrivate: Boolean = false,
    val groups: ImmutableList<SearchProviderGroupUi> = persistentListOf(),
)

/**
 * Strict-MVI Search ViewModel searching across all active providers concurrently
 * and grouping results cleanly by provider.
 */
class SearchMviViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(
        SearchUiState(
            isPrivate = runCatching { AndroidTasteStore.isIncognitoSearch(appContext) }.getOrDefault(false),
        )
    )
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var rawGroups: List<SearchProviderGroupUi> = emptyList()

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            rawGroups = emptyList()
            _state.update { it.copy(isSearching = false, groups = persistentListOf()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300)
            executeSearch(query.trim())
        }
    }

    fun submitNow() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { executeSearch(q) }
    }

    fun openWithQuery(query: String) {
        val q = query.trim()
        _state.update { it.copy(query = q, filter = SearchCategoryFilter.All) }
        searchJob?.cancel()
        if (q.isEmpty()) {
            rawGroups = emptyList()
            _state.update { it.copy(isSearching = false, groups = persistentListOf()) }
            return
        }
        searchJob = viewModelScope.launch { executeSearch(q) }
    }

    fun onFilterSelect(filter: SearchCategoryFilter) {
        _state.update { it.copy(filter = filter, groups = applyFilter(rawGroups, filter)) }
    }

    fun togglePrivate() {
        val next = !_state.value.isPrivate
        runCatching { AndroidTasteStore.setIncognitoSearch(appContext, next) }
        _state.update { it.copy(isPrivate = next) }
    }

    private suspend fun executeSearch(query: String) {
        rawGroups = emptyList()
        _state.update { it.copy(isSearching = true, groups = persistentListOf()) }
        val apis = withContext(Dispatchers.IO) {
            runCatching {
                APIHolder.apis.withLock {
                    APIHolder.apis.filter { it.supportedTypes.isNotEmpty() }.ifEmpty { APIHolder.apis.toList() }
                }
            }.getOrDefault(emptyList())
        }
        if (apis.isEmpty()) {
            _state.update { it.copy(isSearching = false, groups = persistentListOf()) }
            return
        }
        val mutex = Mutex()
        val accumulated = mutableListOf<SearchProviderGroupUi>()
        val semaphore = Semaphore(6)
        try {
            withContext(Dispatchers.IO) {
                supervisorScope {
                    apis.take(18).map { api ->
                        launch {
                            val group = semaphore.withPermit {
                                val resp = try {
                                    withTimeoutOrNull(PROVIDER_SEARCH_TIMEOUT_MS) {
                                        APIRepository(api).search(query, 1)
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                    null
                                }
                                val list = (resp as? Resource.Success)?.value?.items.orEmpty()
                                if (list.isEmpty()) null else SearchProviderGroupUi(
                                    providerName = api.name,
                                    items = list.map { sr ->
                                        MediaCardUi(
                                            id = "s_${api.name}_${sr.url}",
                                            title = sr.name,
                                            url = sr.url,
                                            apiName = sr.apiName,
                                            posterUrl = sr.posterUrl,
                                            subtitle = sr.type?.name,
                                            typeLabel = sr.type?.name.orEmpty(),
                                        )
                                    }.toImmutableList(),
                                )
                            }
                            if (group != null) {
                                val snapshot = mutex.withLock {
                                    accumulated.add(group)
                                    accumulated.toList()
                                }
                                rawGroups = snapshot
                                _state.update { current ->
                                    if (current.query.trim() == query) {
                                        current.copy(groups = applyFilter(snapshot, current.filter))
                                    } else {
                                        current
                                    }
                                }
                            }
                        }
                    }.joinAll()
                }
            }
            _state.update { current ->
                if (current.query.trim() == query) {
                    current.copy(
                        isSearching = false,
                        groups = applyFilter(rawGroups, current.filter),
                    )
                } else {
                    current
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            _state.update { it.copy(isSearching = false) }
        }
    }

    private companion object {
        const val PROVIDER_SEARCH_TIMEOUT_MS = 7_000L
    }

    private fun applyFilter(
        groups: List<SearchProviderGroupUi>,
        filter: SearchCategoryFilter,
    ): ImmutableList<SearchProviderGroupUi> {
        if (filter == SearchCategoryFilter.All) return groups.toImmutableList()
        val key = filter.label.lowercase().take(4)
        return groups.mapNotNull { g ->
            val filtered = g.items.filter { item ->
                val t = item.typeLabel.lowercase()
                when (filter) {
                    SearchCategoryFilter.Series -> t.contains("series") || t.contains("tv") || t.contains("drama")
                    else -> t.contains(key)
                }
            }
            if (filtered.isEmpty()) null else g.copy(items = filtered.toImmutableList())
        }.toImmutableList()
    }
}

/**
 * iOS 26 Thumb-Friendly Expanding Glass Search Overlay.
 * Morphs out of the detached bottom-right Search orb into a floating capsule right above the keyboard.
 */
@Composable
fun SearchOverlay(
    visible: Boolean,
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFilterSelect: (SearchCategoryFilter) -> Unit,
    onTogglePrivate: () -> Unit,
    onSelectResult: (MediaCardUi) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backHandlerEnabled: Boolean = true,
) {
    val tokens = LocalGlassTokens.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun hideKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun submitAndDismissKeyboard() {
        hideKeyboard()
        onSubmit()
    }

    // Intercept system back button and edge-swipe gestures while Search is visible
    // so Back dismisses the overlay instead of closing the app or popping underlying Detail.
    BackHandler(enabled = visible && backHandlerEnabled) {
        hideKeyboard()
        onDismiss()
    }

    LaunchedEffect(visible) {
        if (visible) {
            if (state.query.isBlank()) {
                delay(140)
                runCatching { focusRequester.requestFocus() }
            } else {
                hideKeyboard()
            }
        } else {
            hideKeyboard()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background.copy(alpha = 0.95f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.title_search),
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.foreground,
                    )
                    GlassIconButton(
                        onClick = {
                            hideKeyboard()
                            onDismiss()
                        },
                        contentDescription = stringResource(R.string.cancel),
                        painter = painterResource(R.drawable.ic_baseline_close_24),
                        size = 40.dp,
                    )
                }

                // Top-anchored Glass Search Capsule (never floats mid-screen above keyboard)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .height(54.dp)
                        .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true, accentBorder = state.isPrivate)
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.search_icon),
                        contentDescription = stringResource(R.string.title_search),
                        tint = tokens.accent,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = ::submitAndDismissKeyboard),
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (state.query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.foregroundDim,
                            )
                        }
                        BasicTextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = tokens.foreground,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(tokens.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitAndDismissKeyboard() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    if (state.query.isNotEmpty()) {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_close_24),
                            contentDescription = "Clear",
                            tint = tokens.foregroundMuted,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onQueryChange("") },
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_visibility_off_24),
                        contentDescription = stringResource(R.string.search_private_mode_toggle),
                        tint = if (state.isPrivate) tokens.accent else tokens.foregroundMuted,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onTogglePrivate),
                    )
                }

                // Category Glass Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    items(SearchCategoryFilter.entries, key = { it.name }) { filter ->
                        GlassChip(
                            label = filter.label,
                            selected = state.filter == filter,
                            onClick = { onFilterSelect(filter) },
                        )
                    }
                }

                var viewMode by rememberSaveable { mutableStateOf(SearchResultViewMode.Compact) }
                var collapsedProviders by rememberSaveable { mutableStateOf(setOf<String>()) }

                // View mode + Collapse/Expand All bar
                if (state.groups.isNotEmpty()) {
                    val allCollapsed = state.groups.all { it.providerName in collapsedProviders }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(GlassShapes.Pill)
                                .background(tokens.backgroundElevated.copy(alpha = 0.72f), GlassShapes.Pill)
                                .border(0.8.dp, tokens.rimMid, GlassShapes.Pill)
                                .padding(3.dp),
                        ) {
                            SearchResultViewMode.entries.forEach { mode ->
                                val selected = viewMode == mode
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(GlassShapes.Pill)
                                        .background(if (selected) tokens.accent else tokens.backgroundElevated.copy(alpha = 0f))
                                        .clickable { viewMode = mode }
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) tokens.onAccent else tokens.foregroundMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (allCollapsed) "Expand all" else "Collapse all",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = tokens.accent,
                            modifier = Modifier
                                .clip(GlassShapes.Pill)
                                .clickable {
                                    collapsedProviders = if (allCollapsed) {
                                        emptySet()
                                    } else {
                                        state.groups.map { it.providerName }.toSet()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                // Grouped Provider Results
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.isSearching && state.groups.isEmpty() -> {
                            CircularProgressIndicator(
                                color = tokens.accent,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        state.groups.isEmpty() -> {
                            Text(
                                text = if (state.query.length < 2) {
                                    "Search movies, series, anime, and live sources."
                                } else {
                                    "No results found for \"${state.query}\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.foregroundMuted,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 24.dp),
                            )
                        }
                        else -> {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 20.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (state.isSearching) {
                                    item(key = "streaming_indicator") {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                        ) {
                                            CircularProgressIndicator(
                                                color = tokens.accent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = "Searching more providers…",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.foregroundMuted,
                                            )
                                        }
                                    }
                                }
                                items(
                                    count = state.groups.size,
                                    key = { gIdx -> "${gIdx}_${state.groups[gIdx].providerName}" },
                                ) { gIdx ->
                                    val group = state.groups[gIdx]
                                    val isCollapsed = group.providerName in collapsedProviders
                                    val chevronRotation by animateFloatAsState(
                                        targetValue = if (isCollapsed) 0f else 90f,
                                        label = "SearchProviderChevron",
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(GlassShapes.MiniThumb)
                                                .background(tokens.backgroundElevated.copy(alpha = 0.65f))
                                                .border(0.8.dp, tokens.rimMid.copy(alpha = 0.65f), GlassShapes.MiniThumb)
                                                .clickable {
                                                    collapsedProviders = if (isCollapsed) {
                                                        collapsedProviders - group.providerName
                                                    } else {
                                                        collapsedProviders + group.providerName
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_baseline_keyboard_arrow_right_24),
                                                    contentDescription = if (isCollapsed) "Expand" else "Collapse",
                                                    tint = tokens.foregroundMuted,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .rotate(chevronRotation),
                                                )
                                                Text(
                                                    text = group.providerName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = tokens.foreground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(GlassShapes.Pill)
                                                    .background(tokens.accent.copy(alpha = 0.16f))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "${group.items.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.accent,
                                                )
                                            }
                                        }

                                        AnimatedVisibility(
                                            visible = !isCollapsed,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut(),
                                        ) {
                                            when (viewMode) {
                                                SearchResultViewMode.Compact -> {
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        group.items.forEach { card ->
                                                            SearchResultRowCard(
                                                                card = card,
                                                                compact = true,
                                                                onClick = {
                                                                    hideKeyboard()
                                                                    onSelectResult(card)
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                                SearchResultViewMode.List -> {
                                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        group.items.forEach { card ->
                                                            SearchResultRowCard(
                                                                card = card,
                                                                compact = false,
                                                                onClick = {
                                                                    hideKeyboard()
                                                                    onSelectResult(card)
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                                SearchResultViewMode.Tile -> {
                                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                        group.items.chunked(3).forEach { rowCards ->
                                                            Row(
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                modifier = Modifier.fillMaxWidth(),
                                                            ) {
                                                                rowCards.forEach { card ->
                                                                    SearchResultTileCard(
                                                                        card = card,
                                                                        modifier = Modifier.weight(1f),
                                                                        onClick = {
                                                                            hideKeyboard()
                                                                            onSelectResult(card)
                                                                        },
                                                                    )
                                                                }
                                                                repeat(3 - rowCards.size) {
                                                                    Spacer(modifier = Modifier.weight(1f))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRowCard(
    card: MediaCardUi,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }
    val thumbW = if (compact) 36.dp else 48.dp
    val thumbH = if (compact) 52.dp else 68.dp
    val pad = if (compact) 7.dp else 10.dp

    GlassCard(
        shape = GlassShapes.Card,
        elevated = false,
        modifier = Modifier
            .fillMaxWidth()
            .glassPressScale(interaction, 0.98f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(pad),
        ) {
            if (!card.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = card.posterUrl,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(thumbW)
                        .height(thumbH)
                        .clip(GlassShapes.MiniThumb)
                        .background(tokens.backgroundElevated),
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(thumbW)
                        .height(thumbH)
                        .clip(GlassShapes.MiniThumb)
                        .background(tokens.backgroundElevated),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.title,
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = tokens.foreground,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = card.subtitle.orEmpty().ifBlank { card.apiName },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.foregroundMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SearchResultTileCard(
    card: MediaCardUi,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .glassPressScale(interaction, 0.96f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(GlassShapes.MiniThumb)
                .background(tokens.backgroundElevated)
                .border(0.7.dp, tokens.rimMid.copy(alpha = 0.5f), GlassShapes.MiniThumb),
        ) {
            if (!card.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = card.posterUrl,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = card.title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = tokens.foreground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
