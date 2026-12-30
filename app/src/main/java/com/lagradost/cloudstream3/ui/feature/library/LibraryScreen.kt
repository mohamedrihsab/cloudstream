package com.lagradost.cloudstream3.ui.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.ui.designsystem.components.GlassChip
import com.lagradost.cloudstream3.ui.designsystem.components.PosterCard
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.feature.home.MediaCardUi
import com.lagradost.cloudstream3.utils.DataStoreHelper
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class LibraryUiState(
    val selectedFilter: WatchType = WatchType.WATCHING,
    val items: ImmutableList<MediaCardUi> = persistentListOf(),
)

class LibraryMviViewModel : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    val filters = listOf(
        WatchType.WATCHING,
        WatchType.PLANTOWATCH,
        WatchType.COMPLETED,
        WatchType.ONHOLD,
        WatchType.DROPPED,
    )

    init {
        refresh()
    }

    fun selectFilter(type: WatchType) {
        _state.update { it.copy(selectedFilter = type) }
        refresh(type)
    }

    fun refresh(type: WatchType = _state.value.selectedFilter) {
        viewModelScope.launch {
            val cards = withContext(Dispatchers.IO) {
                val ids = DataStoreHelper.getAllWatchStateIds().orEmpty()
                ids.mapNotNull { id ->
                    val status = DataStoreHelper.getResultWatchState(id)
                    if (status != type) return@mapNotNull null
                    val data = DataStoreHelper.getBookmarkedData(id) ?: return@mapNotNull null
                    MediaCardUi(
                        id = "lib_${data.id}",
                        title = data.name,
                        url = data.url,
                        apiName = data.apiName,
                        posterUrl = data.posterUrl,
                        subtitle = data.year?.toString() ?: data.apiName,
                        year = data.year,
                        typeLabel = data.type?.name.orEmpty(),
                    )
                }.toImmutableList()
            }
            _state.update { it.copy(items = cards) }
        }
    }
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    filters: List<WatchType>,
    onSelectFilter: (WatchType) -> Unit,
    onOpenDetail: (MediaCardUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = stringResource(R.string.library),
                style = MaterialTheme.typography.displaySmall,
                color = tokens.foreground,
            )
            Text(
                text = "${state.items.size} saved locally",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.foregroundMuted,
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            items(filters, key = { it.name }) { type ->
                GlassChip(
                    label = stringResource(type.stringRes),
                    selected = state.selectedFilter == type,
                    onClick = { onSelectFilter(type) },
                )
            }
        }

        if (state.items.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 32.dp),
            ) {
                Text(
                    text = "Nothing in ${stringResource(state.selectedFilter.stringRes)} yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.foregroundMuted,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(state.items, key = { it.id }) { card ->
                    PosterCard(
                        title = card.title,
                        posterUrl = card.posterUrl,
                        subtitle = card.subtitle,
                        cardWidth = null,
                        onClick = { onOpenDetail(card) },
                    )
                }
            }
        }
    }
}
