package com.lagradost.cloudstream3.ui.foryou

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine
import com.lagradost.cloudstream3.recommendations.ForYouCategory
import com.lagradost.cloudstream3.recommendations.RecommendationCandidate
import com.lagradost.cloudstream3.recommendations.RecommendationFeed
import com.lagradost.cloudstream3.recommendations.RecommendationSection
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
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

@Immutable
data class ForYouReadyState(
    val feed: RecommendationFeed,
    val selectedCategory: ForYouCategory = ForYouCategory.All,
    val visibleSections: ImmutableList<RecommendationSection> = persistentListOf(),
    val heroCandidate: RecommendationCandidate? = null,
    val categoryCounts: ImmutableMap<ForYouCategory, Int> = persistentMapOf(),
    val showTasteStudio: Boolean = false,
    val showResetDialog: Boolean = false,
    val isRefreshing: Boolean = false,
    val actionTarget: RecommendationCandidate? = null,
)

@Immutable
sealed interface ForYouUiState {
    data object Loading : ForYouUiState
    data class Ready(val data: ForYouReadyState) : ForYouUiState
    data class Error(val message: String?) : ForYouUiState
}

sealed interface ForYouEffect {
    data class DismissedWithUndo(val candidate: RecommendationCandidate) : ForYouEffect
    data class Bookmarked(val title: String) : ForYouEffect
    data object ProfileReset : ForYouEffect
}

sealed interface ForYouEvent {
    data object Refresh : ForYouEvent
    data class SelectCategory(val category: ForYouCategory) : ForYouEvent
    data object ToggleTasteStudio : ForYouEvent
    data class SetResetDialogVisible(val visible: Boolean) : ForYouEvent
    data class SetActionTarget(val candidate: RecommendationCandidate?) : ForYouEvent
    data class DismissCandidate(val candidate: RecommendationCandidate) : ForYouEvent
    data class UndoDismiss(val candidate: RecommendationCandidate) : ForYouEvent
    data class ConfirmReset(val clearTaste: () -> Unit) : ForYouEvent
    data class ToggleMuteGenre(val genre: String, val mutate: () -> Unit) : ForYouEvent
    data class ToggleMuteActor(val actor: String, val mutate: () -> Unit) : ForYouEvent
    data class ToggleMuteLanguage(val language: String, val mutate: () -> Unit) : ForYouEvent
}

/**
 * Strict MVI ViewModel for For You:
 * - All state transitions use atomic `_state.update { }`.
 * - One-shot notifications flow through a buffered [Channel].
 * - Feed loader and dispatcher are injectable for deterministic JVM unit tests.
 */
class ForYouViewModel(
    private val feedLoader: suspend () -> RecommendationFeed,
    private val dismissedIdsProvider: () -> Set<String>,
    private val onDismissPersist: (String) -> Unit,
    private val onRestorePersist: (String) -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow<ForYouUiState>(ForYouUiState.Loading)
    val state: StateFlow<ForYouUiState> = _state.asStateFlow()

    private val _effects = Channel<ForYouEffect>(Channel.BUFFERED)
    val effects: Flow<ForYouEffect> = _effects.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun onEvent(event: ForYouEvent) {
        when (event) {
            ForYouEvent.Refresh -> refresh()
            is ForYouEvent.SelectCategory -> selectCategory(event.category)
            ForYouEvent.ToggleTasteStudio -> updateReady { it.copy(showTasteStudio = !it.showTasteStudio) }
            is ForYouEvent.SetResetDialogVisible -> updateReady { it.copy(showResetDialog = event.visible) }
            is ForYouEvent.SetActionTarget -> updateReady { it.copy(actionTarget = event.candidate) }
            is ForYouEvent.DismissCandidate -> dismissCandidate(event.candidate)
            is ForYouEvent.UndoDismiss -> undoDismiss(event.candidate)
            is ForYouEvent.ConfirmReset -> {
                event.clearTaste()
                updateReady { it.copy(showResetDialog = false) }
                _effects.trySend(ForYouEffect.ProfileReset)
                refresh()
            }
            is ForYouEvent.ToggleMuteGenre -> {
                event.mutate()
                refresh()
            }
            is ForYouEvent.ToggleMuteActor -> {
                event.mutate()
                refresh()
            }
            is ForYouEvent.ToggleMuteLanguage -> {
                event.mutate()
                refresh()
            }
        }
    }

    private fun refresh() {
        loadJob?.cancel()
        val previousReady = (_state.value as? ForYouUiState.Ready)?.data
        if (previousReady != null) {
            _state.update { ForYouUiState.Ready(previousReady.copy(isRefreshing = true)) }
        } else {
            _state.update { ForYouUiState.Loading }
        }
        loadJob = viewModelScope.launch(ioDispatcher) {
            try {
                val feed = feedLoader()
                val category = previousReady?.selectedCategory ?: ForYouCategory.All
                val dismissed = dismissedIdsProvider()
                val visibleSections = AndroidRecommendationEngine.filterFeedByCategory(feed, category, dismissed)
                val hero = visibleSections.firstOrNull()?.items?.firstOrNull()
                _state.update { current ->
                    val preserved = (current as? ForYouUiState.Ready)?.data
                    ForYouUiState.Ready(
                        ForYouReadyState(
                            feed = feed,
                            selectedCategory = category,
                            visibleSections = visibleSections,
                            heroCandidate = hero,
                            categoryCounts = feed.categoryCounts,
                            showTasteStudio = preserved?.showTasteStudio ?: false,
                            showResetDialog = false,
                            isRefreshing = false,
                            actionTarget = null,
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { ForYouUiState.Error(t.message) }
            }
        }
    }

    private fun selectCategory(category: ForYouCategory) {
        updateReady { ready ->
            val dismissed = dismissedIdsProvider()
            val visibleSections = AndroidRecommendationEngine.filterFeedByCategory(ready.feed, category, dismissed)
            val hero = visibleSections.firstOrNull()?.items?.firstOrNull()
            ready.copy(
                selectedCategory = category,
                visibleSections = visibleSections,
                heroCandidate = hero,
            )
        }
    }

    private fun dismissCandidate(candidate: RecommendationCandidate) {
        onDismissPersist(candidate.itemId)
        updateReady { ready ->
            val dismissed = dismissedIdsProvider()
            val visibleSections = AndroidRecommendationEngine.filterFeedByCategory(ready.feed, ready.selectedCategory, dismissed)
            val hero = visibleSections.firstOrNull()?.items?.firstOrNull()
            ready.copy(
                visibleSections = visibleSections,
                heroCandidate = hero,
                actionTarget = null,
            )
        }
        _effects.trySend(ForYouEffect.DismissedWithUndo(candidate))
    }

    private fun undoDismiss(candidate: RecommendationCandidate) {
        onRestorePersist(candidate.itemId)
        updateReady { ready ->
            val dismissed = dismissedIdsProvider()
            val visibleSections = AndroidRecommendationEngine.filterFeedByCategory(ready.feed, ready.selectedCategory, dismissed)
            val hero = visibleSections.firstOrNull()?.items?.firstOrNull()
            ready.copy(
                visibleSections = visibleSections,
                heroCandidate = hero,
            )
        }
    }

    private inline fun updateReady(transform: (ForYouReadyState) -> ForYouReadyState) {
        _state.update { current ->
            when (current) {
                is ForYouUiState.Ready -> ForYouUiState.Ready(transform(current.data))
                else -> current
            }
        }
    }
}
