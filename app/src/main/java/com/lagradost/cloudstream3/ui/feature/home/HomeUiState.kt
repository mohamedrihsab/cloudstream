package com.lagradost.cloudstream3.ui.feature.home

import androidx.compose.runtime.Immutable
import com.lagradost.cloudstream3.recommendations.ForYouCategory
import com.lagradost.cloudstream3.recommendations.RecommendationFeed
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class HomeFeedMode {
    Discover,
    ForYou,
}

@Immutable
data class MediaCardUi(
    val id: String,
    val title: String,
    val url: String,
    val apiName: String,
    val posterUrl: String?,
    val subtitle: String? = null,
    val badgeText: String? = null,
    val progressFraction: Float? = null,
    val year: Int? = null,
    val typeLabel: String = "",
)

@Immutable
data class HomeRowUi(
    val key: String,
    val title: String,
    val items: ImmutableList<MediaCardUi>,
)

@Immutable
data class ProviderUi(
    val name: String,
    val mainUrl: String,
    val language: String,
    val isActive: Boolean,
)

@Immutable
data class HomeUiState(
    val mode: HomeFeedMode = HomeFeedMode.Discover,
    val activeProviderName: String = "",
    val providers: ImmutableList<ProviderUi> = persistentListOf(),
    val showProviderSheet: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val hero: MediaCardUi? = null,
    val rows: ImmutableList<HomeRowUi> = persistentListOf(),
    val forYouLoading: Boolean = false,
    val forYouCategory: ForYouCategory = ForYouCategory.All,
    val forYouFeed: RecommendationFeed? = null,
    val forYouHero: MediaCardUi? = null,
    val forYouRows: ImmutableList<HomeRowUi> = persistentListOf(),
    val accountName: String = "",
    val accountInitial: String = "C",
)

sealed interface HomeEvent {
    data class SwitchMode(val mode: HomeFeedMode) : HomeEvent
    data class SelectProvider(val providerName: String) : HomeEvent
    data class SetProviderSheetVisible(val visible: Boolean) : HomeEvent
    data class SelectForYouCategory(val category: ForYouCategory) : HomeEvent
    data object Refresh : HomeEvent
    data object RefreshForYou : HomeEvent
    data class OpenDetail(val card: MediaCardUi) : HomeEvent
    data class QuickPlay(val card: MediaCardUi) : HomeEvent
}

sealed interface HomeEffect {
    data class NavigateToDetail(
        val apiName: String,
        val url: String,
        val title: String,
        val posterUrl: String?,
    ) : HomeEffect
    data class OpenSearchWithQuery(val query: String) : HomeEffect
    data class OpenToast(val message: String) : HomeEffect
}
