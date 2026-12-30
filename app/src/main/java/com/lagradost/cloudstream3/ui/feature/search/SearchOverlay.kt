package com.lagradost.cloudstream3.ui.feature.search

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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

    LaunchedEffect(visible) {
        if (visible) {
            delay(140)
            runCatching { focusRequester.requestFocus() }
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
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    items(SearchCategoryFilter.entries, key = { it.name }) { filter ->
                        GlassChip(
                            label = filter.label,
                            selected = state.filter == filter,
                            onClick = { onFilterSelect(filter) },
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
                                    "Search movies, series, anime, and live sources across all active providers."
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
                                verticalArrangement = Arrangement.spacedBy(16.dp),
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
                                items(state.groups, key = { it.providerName }) { group ->
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                        ) {
                                            Text(
                                                text = group.providerName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.foreground,
                                            )
                                            Text(
                                                text = "${group.items.size}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.foregroundMuted,
                                            )
                                        }
                                        group.items.forEach { card ->
                                            val interaction = remember { MutableInteractionSource() }
                                            GlassCard(
                                                shape = GlassShapes.Card,
                                                elevated = false,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .glassPressScale(interaction, 0.975f)
                                                    .clickable(
                                                        interactionSource = interaction,
                                                        indication = null,
                                                        onClick = {
                                                            hideKeyboard()
                                                            onSelectResult(card)
                                                        },
                                                    ),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(10.dp),
                                                ) {
                                                    AsyncImage(
                                                        model = card.posterUrl,
                                                        contentDescription = card.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .width(46.dp)
                                                            .height(66.dp)
                                                            .clip(GlassShapes.MiniThumb)
                                                            .background(tokens.backgroundElevated),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = card.title,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = tokens.foreground,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = card.subtitle.orEmpty().ifBlank { card.apiName },
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = tokens.foregroundMuted,
                                                            maxLines = 1,
                                                        )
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
