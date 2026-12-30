package com.lagradost.cloudstream3.ui.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine
import com.lagradost.cloudstream3.recommendations.ForYouCategory
import com.lagradost.cloudstream3.recommendations.RecommendationCandidate
import com.lagradost.cloudstream3.recommendations.RecommendationSectionKind
import com.lagradost.cloudstream3.ui.APIRepository
import com.lagradost.cloudstream3.ui.home.HomeViewModel
import com.lagradost.cloudstream3.utils.DataStoreHelper
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Strict MVI ViewModel backing the cohesive Compose Home (Discover + For You) screen.
 * Reuses existing CloudStream repositories, plugins, DataStoreHelper, and on-device
 * recommendation engine without altering any :library plugin API.
 */
class HomeMviViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _effects = Channel<HomeEffect>(Channel.BUFFERED)
    val effects: Flow<HomeEffect> = _effects.receiveAsFlow()

    private var loadJob: Job? = null
    private var forYouJob: Job? = null

    private val onPluginsLoaded: (Boolean) -> Unit = { _ ->
        viewModelScope.launch {
            refreshProvidersList()
            val current = _state.value
            if (current.activeProviderName.isBlank() || (current.rows.isEmpty() && !current.isLoading)) {
                loadInitialProvider()
            }
        }
    }

    private val onAccountReloaded: (Boolean) -> Unit = { _ ->
        viewModelScope.launch {
            refreshAccount()
            refreshProvidersList()
            loadInitialProvider()
        }
    }

    init {
        MainActivity.afterPluginsLoadedEvent += onPluginsLoaded
        MainActivity.reloadAccountEvent += onAccountReloaded
        refreshAccount()
        loadInitialProvider()
    }

    override fun onCleared() {
        MainActivity.afterPluginsLoadedEvent -= onPluginsLoaded
        MainActivity.reloadAccountEvent -= onAccountReloaded
        super.onCleared()
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.SwitchMode -> {
                _state.update { it.copy(mode = event.mode) }
                if (event.mode == HomeFeedMode.ForYou && _state.value.forYouFeed == null) {
                    loadForYou()
                }
            }
            is HomeEvent.SetProviderSheetVisible -> {
                if (event.visible) refreshProvidersList()
                _state.update { it.copy(showProviderSheet = event.visible) }
            }
            is HomeEvent.SelectProvider -> {
                _state.update { it.copy(showProviderSheet = false, activeProviderName = event.providerName) }
                loadProvider(event.providerName)
            }
            is HomeEvent.SelectForYouCategory -> {
                _state.update { current ->
                    val feed = current.forYouFeed
                    val (hero, rows) = if (feed != null) buildForYouPresentation(feed, event.category) else null to persistentListOf()
                    current.copy(
                        forYouCategory = event.category,
                        forYouHero = hero,
                        forYouRows = rows,
                    )
                }
            }
            HomeEvent.Refresh -> {
                refreshAccount()
                refreshProvidersList()
                val active = _state.value.activeProviderName
                if (active.isNotBlank()) loadProvider(active) else loadInitialProvider()
            }
            HomeEvent.RefreshForYou -> loadForYou(forceRefresh = true)
            is HomeEvent.OpenDetail -> {
                if (_state.value.mode == HomeFeedMode.ForYou) {
                    val cleanTitle = com.lagradost.cloudstream3.recommendations.TitleSanitizer.cleanForSearch(event.card.title)
                    _effects.trySend(HomeEffect.OpenSearchWithQuery(cleanTitle))
                } else {
                    _effects.trySend(
                        HomeEffect.NavigateToDetail(
                            apiName = event.card.apiName,
                            url = event.card.url,
                            title = event.card.title,
                            posterUrl = event.card.posterUrl,
                        )
                    )
                }
            }
            is HomeEvent.QuickPlay -> {
                if (_state.value.mode == HomeFeedMode.ForYou) {
                    val cleanTitle = com.lagradost.cloudstream3.recommendations.TitleSanitizer.cleanForSearch(event.card.title)
                    _effects.trySend(HomeEffect.OpenSearchWithQuery(cleanTitle))
                } else {
                    _effects.trySend(
                        HomeEffect.NavigateToDetail(
                            apiName = event.card.apiName,
                            url = event.card.url,
                            title = event.card.title,
                            posterUrl = event.card.posterUrl,
                        )
                    )
                }
            }
        }
    }

    private fun refreshAccount() {
        val account = runCatching {
            DataStoreHelper.getCurrentAccount() ?: DataStoreHelper.getDefaultAccount(appContext)
        }.getOrNull()
        val name = account?.name.orEmpty()
        val initial = name.firstOrNull()?.uppercaseChar()?.toString() ?: "C"
        _state.update { it.copy(accountName = name, accountInitial = initial) }
    }

    private fun snapshotApis(): List<MainAPI> = runCatching {
        APIHolder.apis.withLock { APIHolder.apis.filter { it.hasMainPage } }
    }.getOrDefault(emptyList())

    fun refreshIfEmpty() {
        val current = _state.value
        if (current.providers.isEmpty() || (current.rows.isEmpty() && !current.isLoading)) {
            loadInitialProvider()
        }
    }

    private fun refreshProvidersList() {
        val currentName = _state.value.activeProviderName
        val items = snapshotApis().map { api ->
            ProviderUi(
                name = api.name,
                mainUrl = api.mainUrl,
                language = api.lang,
                isActive = api.name == currentName,
            )
        }.toImmutableList()
        _state.update { it.copy(providers = items) }
    }

    private fun loadInitialProvider() {
        val apis = snapshotApis()
        val saved = runCatching { DataStoreHelper.currentHomePage }.getOrNull()
        val chosen = apis.firstOrNull { it.name == saved } ?: apis.firstOrNull()
        if (chosen == null) {
            _state.update {
                it.copy(
                    isLoading = false,
                    providers = persistentListOf(),
                    errorMessage = "No active providers yet. Add repositories in Extensions to start streaming.",
                )
            }
            return
        }
        _state.update {
            it.copy(
                activeProviderName = chosen.name,
                providers = apis.map { api ->
                    ProviderUi(api.name, api.mainUrl, api.lang, api.name == chosen.name)
                }.toImmutableList(),
            )
        }
        loadProvider(chosen.name)
    }

    private fun loadProvider(apiName: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val api = withContext(Dispatchers.IO) {
                APIHolder.getApiFromNameNull(apiName) ?: snapshotApis().firstOrNull()
            }
            if (api == null) {
                _state.update { it.copy(isLoading = false, errorMessage = "Provider unavailable: $apiName") }
                return@launch
            }
            runCatching { DataStoreHelper.currentHomePage = api.name }

            val resumeRow = withContext(Dispatchers.IO) {
                runCatching { HomeViewModel.getResumeWatching() }
                    .getOrNull()
                    ?.take(16)
                    ?.map { r ->
                        val frac = r.watchPos?.let { pos ->
                            if (pos.duration > 0L) (pos.position.toFloat() / pos.duration.toFloat()).coerceIn(0f, 1f) else null
                        }
                        MediaCardUi(
                            id = "resume_${r.apiName}_${r.url}",
                            title = r.name,
                            url = r.url,
                            apiName = r.apiName,
                            posterUrl = r.posterUrl,
                            subtitle = r.episode?.let { ep -> "Ep $ep" },
                            progressFraction = frac,
                            typeLabel = r.type?.name.orEmpty(),
                        )
                    }.orEmpty()
            }

            val repo = APIRepository(api)
            val result = withContext(Dispatchers.IO) { repo.getMainPage(1, null) }

            when (result) {
                is Resource.Success -> {
                    val lists = result.value.filterNotNull().flatMap { it.items }
                    val apiRows = lists.map { homePageList ->
                        val cards = homePageList.list.map { it.toCardUi() }.toImmutableList()
                        HomeRowUi(
                            key = "${api.name}_${homePageList.name}_${cards.size}",
                            title = homePageList.name,
                            items = cards,
                        )
                    }.filter { it.items.isNotEmpty() }

                    val combinedRows = buildList {
                        if (resumeRow.isNotEmpty()) {
                            add(HomeRowUi("continue_watching", "Continue watching", resumeRow.toImmutableList()))
                        }
                        addAll(apiRows)
                    }.toImmutableList()

                    val heroCard = apiRows.firstOrNull()?.items?.firstOrNull() ?: resumeRow.firstOrNull()
                    _state.update { current ->
                        current.copy(
                            activeProviderName = api.name,
                            isLoading = false,
                            errorMessage = null,
                            hero = heroCard,
                            rows = combinedRows,
                            providers = snapshotApis().map { p ->
                                ProviderUi(p.name, p.mainUrl, p.lang, p.name == api.name)
                            }.toImmutableList(),
                        )
                    }
                }
                is Resource.Failure -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.errorString.ifBlank { "Unable to load ${api.name}" },
                            rows = if (resumeRow.isNotEmpty()) {
                                persistentListOf(HomeRowUi("continue_watching", "Continue watching", resumeRow.toImmutableList()))
                            } else {
                                persistentListOf()
                            },
                            hero = resumeRow.firstOrNull(),
                        )
                    }
                }
                is Resource.Loading -> Unit
            }
        }
    }

    private fun loadForYou(forceRefresh: Boolean = false) {
        forYouJob?.cancel()
        forYouJob = viewModelScope.launch {
            _state.update { it.copy(forYouLoading = true) }
            val feed = withContext(Dispatchers.IO) {
                runCatching {
                    AndroidRecommendationEngine.generateFeed(
                        context = appContext,
                        forceRefresh = forceRefresh,
                        onProgress = { partialFeed ->
                            _state.update { current ->
                                val (hero, rows) = buildForYouPresentation(partialFeed, current.forYouCategory)
                                current.copy(
                                    forYouLoading = false,
                                    forYouFeed = partialFeed,
                                    forYouHero = hero,
                                    forYouRows = rows,
                                )
                            }
                        },
                    )
                }.getOrNull()
            }
            _state.update { current ->
                val (hero, rows) = if (feed != null) {
                    buildForYouPresentation(feed, current.forYouCategory)
                } else {
                    null to persistentListOf()
                }
                current.copy(
                    forYouLoading = false,
                    forYouFeed = feed,
                    forYouHero = hero,
                    forYouRows = rows,
                )
            }
        }
    }

    private fun buildForYouPresentation(
        feed: com.lagradost.cloudstream3.recommendations.RecommendationFeed,
        category: ForYouCategory,
    ): Pair<MediaCardUi?, ImmutableList<HomeRowUi>> {
        val visibleSections = feed.sections.mapNotNull { section ->
            val filtered = section.items.filter { candidate ->
                category == ForYouCategory.All || candidateMatchesCategory(candidate, category)
            }
            if (filtered.isEmpty()) null else HomeRowUi(
                key = "fy_${section.key}",
                title = sectionKindTitle(section.kind),
                items = filtered.map { it.toCardUi() }.toImmutableList(),
            )
        }.toImmutableList()

        val hero = visibleSections.firstOrNull()?.items?.firstOrNull()
        return hero to visibleSections
    }

    private fun candidateMatchesCategory(candidate: RecommendationCandidate, category: ForYouCategory): Boolean {
        val t = candidate.type.lowercase()
        return when (category) {
            ForYouCategory.All -> true
            ForYouCategory.Movies -> t.contains("movie")
            ForYouCategory.Series -> t.contains("series") || t.contains("tv") || t.contains("drama")
            ForYouCategory.Anime -> t.contains("anime")
            ForYouCategory.Documentary -> t.contains("doc")
            ForYouCategory.Live -> t.contains("live")
            ForYouCategory.Sports -> t.contains("sport")
        }
    }

    private fun sectionKindTitle(kind: RecommendationSectionKind): String = when (kind) {
        RecommendationSectionKind.Popular -> "Trending right now"
        RecommendationSectionKind.TopPicks -> "Picked for you"
        is RecommendationSectionKind.BecauseViewed -> kind.anchorTitle?.let { "Because you watched $it" } ?: "Because you watched"
        is RecommendationSectionKind.MoreGenre -> "More in ${kind.genre}"
        is RecommendationSectionKind.ProviderHighlights -> "Discover more"
    }

    private fun SearchResponse.toCardUi(): MediaCardUi = MediaCardUi(
        id = "${apiName}_${url}",
        title = name,
        url = url,
        apiName = apiName,
        posterUrl = posterUrl,
        subtitle = type?.name,
        typeLabel = type?.name.orEmpty(),
    )

    private fun RecommendationCandidate.toCardUi(): MediaCardUi = MediaCardUi(
        id = "rec_${itemId}",
        title = title,
        url = url,
        apiName = "",
        posterUrl = posterUrl,
        subtitle = listOfNotNull(year?.toString(), type.takeIf { it.isNotBlank() }).joinToString(" · "),
        badgeText = "${matchPercent}%",
        year = year,
        typeLabel = type,
    )
}
