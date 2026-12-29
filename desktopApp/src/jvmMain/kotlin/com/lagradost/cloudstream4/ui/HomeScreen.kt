package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.WatchStatus
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_down
import com.lagradost.cloudstream4.desktop.generated.resources.ic_movie
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_home
import com.lagradost.cloudstream4.desktop.generated.resources.ic_play
import com.lagradost.cloudstream4.desktop.generated.resources.ic_refresh
import com.lagradost.cloudstream4.providers.DesktopProviderRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

@androidx.compose.runtime.Stable
class HomeUiStateHolder(initialProviderName: String) {
    var selectedProviderName by mutableStateOf(initialProviderName)
    var feedState by mutableStateOf<LoadState<List<HomePageList>>>(LoadState.Loading)
    var loadedProviderName by mutableStateOf<String?>(null)
    var lastRefreshToken by mutableStateOf(-1)
    var localRefresh by mutableStateOf(0)
    var sectionPages by mutableStateOf<Map<String, Int>>(emptyMap())
    var loadingMoreSection by mutableStateOf<String?>(null)
    val listState = androidx.compose.foundation.lazy.LazyListState()
}

@Composable
fun HomeScreen(
    registry: DesktopProviderRegistry,
    libraryStore: LibraryStore,
    settings: AppSettings,
    desktopPrefs: DesktopPreferences,
    refreshSignal: Int,
    uiState: HomeUiStateHolder = remember {
        HomeUiStateHolder(desktopPrefs.defaultProviderName.get().ifBlank { "TMDB Discovery" })
    },
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    onNotify: (String) -> Unit,
) {
    val allProviders by registry.providers.collectAsState()
    val preferredMedia by settings.provider.preferredMedia.changes()
        .collectAsState(initial = settings.provider.preferredMedia.get())
    val nsfwEnabled = remember(preferredMedia) {
        com.lagradost.cloudstream4.providers.ContentFilters.nsfwOrdinalKey in preferredMedia
    }
    val providers = remember(allProviders, nsfwEnabled) {
        com.lagradost.cloudstream4.providers.ContentFilters.filterVisibleProviders(allProviders, nsfwEnabled)
    }
    val librarySnapshot by libraryStore.snapshot.collectAsState()

    LaunchedEffect(providers) {
        val visibleNames = providers.map { it.name }
        if (uiState.selectedProviderName !in visibleNames) {
            desktopPrefs.resolveVisibleDefaultProvider(visibleNames)?.let { resolved ->
                uiState.selectedProviderName = resolved
            }
        }
    }

    val activeProvider: MainAPI = remember(providers, uiState.selectedProviderName) {
        providers.firstOrNull { it.name == uiState.selectedProviderName }?.api
            ?: providers.first().api
    }

    var providerMenuOpen by remember { mutableStateOf(false) }

    val showHero = desktopPrefs.showHeroBanner.get()
    val posterWidth = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp
    val showTitle = settings.ui.posterShowTitle.get()
    val showRating = settings.ui.posterShowRating.get()
    val refreshToken = refreshSignal + uiState.localRefresh

    LaunchedEffect(activeProvider, refreshToken) {
        if (uiState.loadedProviderName == activeProvider.name &&
            uiState.lastRefreshToken == refreshToken &&
            uiState.feedState is LoadState.Success
        ) {
            return@LaunchedEffect
        }
        if (!activeProvider.hasMainPage) {
            uiState.feedState = LoadState.Success(emptyList())
            uiState.loadedProviderName = activeProvider.name
            uiState.lastRefreshToken = refreshToken
            uiState.sectionPages = emptyMap()
            return@LaunchedEffect
        }
        uiState.feedState = LoadState.Loading
        val result = loadMainPageSections(activeProvider)
        uiState.feedState = result.fold(
            onSuccess = {
                uiState.loadedProviderName = activeProvider.name
                uiState.lastRefreshToken = refreshToken
                uiState.sectionPages = it.associate { s -> s.name to 1 }
                LoadState.Success(it)
            },
            onFailure = {
                uiState.loadedProviderName = null
                LoadState.Error(it.message ?: "Failed to load feed from ${activeProvider.name}")
            },
        )
    }

    val sections = (uiState.feedState as? LoadState.Success)?.data.orEmpty()
    val featuredItem: SearchResponse? = remember(sections) {
        sections.firstOrNull { it.list.isNotEmpty() }?.list?.firstOrNull()
    }
    val actionScope = rememberCoroutineScope()

    if (providerMenuOpen) {
        ProviderPickerDialog(
            title = "Switch Home Provider",
            providers = providers,
            selectedNames = setOf(activeProvider.name),
            multiSelect = false,
            onDismiss = { providerMenuOpen = false },
            onSelectSingle = { name ->
                uiState.selectedProviderName = name
                desktopPrefs.defaultProviderName.set(name)
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = "Home",
            subtitle = activeProvider.name,
            actions = {
                Box {
                    Surface(
                        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                            .clickable { providerMenuOpen = true },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = activeProvider.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                painter = painterResource(Res.drawable.ic_chevron_down),
                                contentDescription = "Switch provider",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (sections.any { it.list.isNotEmpty() }) {
                    BlackButton(
                        text = "Random Pick",
                        onClick = {
                            val pool = sections.flatMap { it.list }.distinctBy { "${it.apiName}::${it.url}" }
                            val chosen = pool.randomOrNull()
                            if (chosen != null) {
                                onNotify("Random pick: ${chosen.name}")
                                onOpenDetail(chosen.apiName, chosen.url, chosen.name, chosen.posterUrl)
                            }
                        },
                    )
                }
                SmallIconActionButton(
                    icon = Res.drawable.ic_refresh,
                    contentDescription = "Refresh home",
                    onClick = { uiState.localRefresh++ },
                )
            },
        )

        when (val state = uiState.feedState) {
            LoadState.Idle, LoadState.Loading -> {
                LoadingPosterGrid(posterWidth = posterWidth, modifier = Modifier.weight(1f))
            }

            is LoadState.Error -> {
                ErrorStateView(
                    message = state.message,
                    onRetry = { uiState.localRefresh++ },
                    modifier = Modifier.weight(1f),
                )
            }

            is LoadState.Success -> {
                val scope = rememberCoroutineScope()
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = uiState.listState,
                        modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                        contentPadding = PaddingValues(bottom = DesktopTokens.Space8),
                        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
                    ) {
                    if (showHero && featuredItem != null) {
                        item(key = "hero") {
                            FeaturedHeroCard(
                                item = featuredItem,
                                isSaved = libraryStore.getItem(
                                    libraryStore.itemId(featuredItem.apiName, featuredItem.url)
                                ) != null,
                                onViewDetails = {
                                    onOpenDetail(
                                        featuredItem.apiName,
                                        featuredItem.url,
                                        featuredItem.name,
                                        featuredItem.posterUrl,
                                    )
                                },
                                onToggleLibrary = {
                                    val id = libraryStore.itemId(featuredItem.apiName, featuredItem.url)
                                    if (libraryStore.getItem(id) != null) {
                                        libraryStore.removeItem(id)
                                        onNotify("Removed from Library")
                                    } else {
                                        libraryStore.setWatchStatus(
                                            apiName = featuredItem.apiName,
                                            url = featuredItem.url,
                                            title = featuredItem.name,
                                            type = featuredItem.type?.name ?: "Movie",
                                            posterUrl = featuredItem.posterUrl,
                                            year = null,
                                            score = featuredItem.score?.toDouble(10),
                                            status = WatchStatus.PlanToWatch,
                                        )
                                        onNotify("Added ${featuredItem.name} to Library")
                                    }
                                },
                            )
                        }
                    }

                    if (librarySnapshot.history.isNotEmpty()) {
                        item(key = "continue-watching") {
                            val continueRowState = androidx.compose.foundation.lazy.rememberLazyListState()
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Continue Watching",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                LazyRow(
                                    state = continueRowState,
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.desktopHorizontalWheelScroll(continueRowState, scope, captureVerticalWheel = false),
                                ) {
                                    itemsIndexed(
                                        librarySnapshot.history.take(12),
                                        key = { idx, entry -> "${idx}_${entry.itemId}::${entry.episodeKey.orEmpty()}" }
                                    ) { _, entry ->
                                        PosterCard(
                                            title = entry.title,
                                            posterUrl = entry.posterUrl,
                                            subtitle = entry.episodeLabel ?: entry.apiName,
                                            badge = "Resume",
                                            showTitle = showTitle,
                                            showRating = false,
                                            width = posterWidth,
                                            onClick = {
                                                onOpenDetail(entry.apiName, entry.url, entry.title, entry.posterUrl)
                                            },
                                        )
                                    }
                                }
                                if (librarySnapshot.history.size > 4) {
                                    Spacer(Modifier.height(6.dp))
                                    DesktopHorizontalScrollbar(
                                        listState = continueRowState,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (sections.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateView(
                                icon = Res.drawable.ic_nav_home,
                                title = "No feed items",
                                description = "${activeProvider.name} returned no home page sections.",
                                actionLabel = "Refresh",
                                onAction = { uiState.localRefresh++ },
                            )
                        }
                    } else {
                        val favoriteIds = librarySnapshot.items.filter { it.isFavorite }.mapTo(hashSetOf()) { it.id }
                        itemsIndexed(sections, key = { idx, it -> "${idx}_${it.name}" }) { _, section ->
                            val canPaginate = activeProvider.hasMainPage && activeProvider.mainPage.isNotEmpty()
                            SectionCarousel(
                                title = section.name,
                                items = section.list,
                                posterWidth = posterWidth,
                                showTitle = showTitle,
                                showRating = showRating,
                                favoriteIds = favoriteIds,
                                onToggleFavorite = { item ->
                                    val id = libraryStore.itemId(item.apiName, item.url)
                                    val wasFav = id in favoriteIds
                                    libraryStore.toggleFavorite(
                                        apiName = item.apiName,
                                        url = item.url,
                                        title = item.name,
                                        type = item.type?.name ?: "Movie",
                                        posterUrl = item.posterUrl,
                                        score = item.score?.toDouble(10),
                                    )
                                    onNotify(if (wasFav) "Removed from favorites" else "Added to favorites")
                                },
                                onItemClick = { item ->
                                    onOpenDetail(item.apiName, item.url, item.name, item.posterUrl)
                                },
                                onLoadMore = if (canPaginate) {
                                    {
                                        actionScope.launch {
                                            loadNextSectionPage(activeProvider, uiState, section, onNotify)
                                        }
                                    }
                                } else null,
                                isLoadingMore = uiState.loadingMoreSection == section.name,
                            )
                        }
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

@Composable
private fun FeaturedHeroCard(
    item: SearchResponse,
    isSaved: Boolean,
    onViewDetails: () -> Unit,
    onToggleLibrary: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        shape = RoundedCornerShape(DesktopTokens.RadiusCard),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(DesktopTokens.BorderWidth, MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DesktopTokens.Space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space6),
        ) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (!item.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.ic_movie),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp).align(Alignment.Center),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    formatTvTypeBadge(item.type)?.let { StatusPill(it) }
                    item.score?.toDouble(10)?.takeIf { it > 0.0 }?.let {
                        Surface(
                            shape = RoundedCornerShape(DesktopTokens.RadiusSmall),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            RatingLabel(
                                scoreText = "%.1f".format(it),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = item.apiName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(DesktopTokens.Space1))
                Row(horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2)) {
                    WhiteButton(text = "View Details", onClick = onViewDetails)
                    BlackButton(
                        text = if (isSaved) "In Library" else "Add to Library",
                        onClick = onToggleLibrary,
                    )
                }
            }
        }
    }
}

private suspend fun loadMainPageSections(provider: MainAPI): Result<List<HomePageList>> =
    withContext(Dispatchers.IO) {
        val pages = provider.mainPage.take(6).ifEmpty {
            listOf(com.lagradost.cloudstream3.MainPageData("", "", false))
        }
        val outcomes = if (provider.sequentialMainPage) {
            pages.map { fetchSinglePage(provider, it) }
        } else {
            kotlinx.coroutines.supervisorScope {
                pages.map { entry -> async(Dispatchers.IO) { fetchSinglePage(provider, entry) } }
                    .map { it.await() }
            }
        }
        val collected = outcomes.flatMap { it.getOrNull().orEmpty() }
        val failure = outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }
        if (collected.isEmpty() && failure != null) {
            Result.failure(failure)
        } else {
            Result.success(collected.filter { it.list.isNotEmpty() }.distinctBy { it.name })
        }
    }

private suspend fun fetchSinglePage(
    provider: MainAPI,
    entry: com.lagradost.cloudstream3.MainPageData,
): Result<List<HomePageList>> = try {
    val resp = provider.getMainPage(1, MainPageRequest(entry.name, entry.data, entry.horizontalImages))
    Result.success(resp?.items.orEmpty())
} catch (ce: kotlinx.coroutines.CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}

private suspend fun loadNextSectionPage(
    provider: MainAPI,
    uiState: HomeUiStateHolder,
    section: HomePageList,
    onNotify: (String) -> Unit,
) {
    if (uiState.loadingMoreSection != null) return
    val currentSuccess = uiState.feedState as? LoadState.Success ?: return
    val entry = provider.mainPage.firstOrNull { it.name.equals(section.name, ignoreCase = true) }
        ?: provider.mainPage.firstOrNull()
        ?: return
    val nextPage = (uiState.sectionPages[section.name] ?: 1) + 1
    uiState.loadingMoreSection = section.name
    try {
        val fetched = withContext(Dispatchers.IO) {
            val resp = provider.getMainPage(
                nextPage,
                MainPageRequest(entry.name, entry.data, entry.horizontalImages),
            )
            val items = resp?.items.orEmpty()
            items.firstOrNull { it.name.equals(section.name, ignoreCase = true) }?.list
                ?: items.flatMap { it.list }
        }
        val existingKeys = section.list.mapTo(hashSetOf()) { "${it.apiName}::${it.url}" }
        val newItems = fetched.filter { "${it.apiName}::${it.url}" !in existingKeys }
        if (newItems.isEmpty()) {
            onNotify("No more items in ${section.name}")
        } else {
            val updatedSections = currentSuccess.data.map { list ->
                if (list.name == section.name) {
                    HomePageList(list.name, list.list + newItems, list.isHorizontalImages)
                } else list
            }
            uiState.feedState = LoadState.Success(updatedSections)
            uiState.sectionPages = uiState.sectionPages + (section.name to nextPage)
        }
    } catch (ce: kotlinx.coroutines.CancellationException) {
        throw ce
    } catch (t: Throwable) {
        onNotify("Load more failed: ${t.message ?: "unknown error"}")
    } finally {
        uiState.loadingMoreSection = null
    }
}
