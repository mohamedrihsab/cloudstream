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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.DesktopPreferences
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.WatchStatus
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_delete
import com.lagradost.cloudstream4.desktop.generated.resources.ic_history
import com.lagradost.cloudstream4.desktop.generated.resources.ic_nav_library
import org.jetbrains.compose.resources.painterResource

private enum class LibraryTab(val label: String) {
    All("All"),
    Watching("Watching"),
    PlanToWatch("Plan to Watch"),
    Completed("Completed"),
    OnHold("On Hold"),
    Dropped("Dropped"),
    Favorites("Favorites"),
    History("History"),
}

private enum class LibrarySort(val label: String) {
    Recent("Recently Updated"),
    Title("Title A–Z"),
    Year("Year"),
    Score("Rating"),
}

@Composable
fun LibraryScreen(
    libraryStore: LibraryStore,
    desktopPrefs: DesktopPreferences,
    onOpenDetail: (apiName: String, url: String, title: String, posterUrl: String?) -> Unit,
    onNotify: (String) -> Unit,
) {
    val snapshot by libraryStore.snapshot.collectAsState()
    var activeTab by remember { mutableStateOf(LibraryTab.All) }
    var sortBy by remember { mutableStateOf(LibrarySort.Recent) }
    var filterQuery by remember { mutableStateOf("") }
    val posterSize = desktopPrefs.gridPosterSizeDp.get().coerceIn(120, 240).dp

    val filteredItems = remember(snapshot.items, activeTab, sortBy, filterQuery) {
        filterAndSortLibraryItems(snapshot.items, activeTab, sortBy, filterQuery)
    }

    val scope = rememberCoroutineScope()
    val tabRowState = rememberLazyListState()
    val sortRowState = rememberLazyListState()
    val historyListState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = "Library",
            subtitle = "${snapshot.items.size} saved  ${snapshot.history.size} history",
            actions = {
                if (activeTab != LibraryTab.History && filteredItems.isNotEmpty()) {
                    BlackButton(
                        text = "Random Pick",
                        onClick = {
                            val chosen = filteredItems.randomOrNull()
                            if (chosen != null) {
                                onNotify("Random pick: ${chosen.title}")
                                onOpenDetail(chosen.apiName, chosen.url, chosen.title, chosen.posterUrl)
                            }
                        },
                    )
                }
                if (activeTab == LibraryTab.History && snapshot.history.isNotEmpty()) {
                    BlackButton(
                        text = "Clear History",
                        onClick = {
                            libraryStore.clearHistory()
                            onNotify("Cleared watch history")
                        },
                    )
                }
            },
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                state = tabRowState,
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .desktopHorizontalWheelScroll(tabRowState, scope, captureVerticalWheel = true),
            ) {
                items(LibraryTab.entries, key = { it.name }) { tab ->
                    WhiteFilterChip(
                        selected = activeTab == tab,
                        label = tab.label,
                        onClick = { activeTab = tab },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            DesktopHorizontalScrollbar(
                listState = tabRowState,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
        }

        Spacer(Modifier.height(10.dp))

        if (activeTab != LibraryTab.History) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BlackTextField(
                    value = filterQuery,
                    placeHolder = "Filter library...",
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    onValueChange = { filterQuery = it },
                )
                LazyRow(
                    state = sortRowState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.desktopHorizontalWheelScroll(sortRowState, scope, captureVerticalWheel = true),
                ) {
                    items(LibrarySort.entries, key = { it.name }) { s ->
                        WhiteFilterChip(
                            selected = sortBy == s,
                            label = s.label,
                            onClick = { sortBy = s },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (activeTab == LibraryTab.History) {
            if (snapshot.history.isEmpty()) {
                EmptyStateView(
                    icon = Res.drawable.ic_history,
                    title = "No watch history yet",
                    description = "Items you play will appear here so you can pick up right where you left off.",
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = historyListState,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                    ) {
                        itemsIndexed(snapshot.history, key = { idx, it -> "${idx}_${it.itemId}::${it.episodeKey.orEmpty()}" }) { _, entry ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onOpenDetail(entry.apiName, entry.url, entry.title, entry.posterUrl)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(84.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    ) {
                                        if (!entry.posterUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = entry.posterUrl,
                                                contentDescription = entry.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOfNotNull(entry.episodeLabel, entry.apiName).joinToString("  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    SmallIconActionButton(
                                        icon = Res.drawable.ic_delete,
                                        contentDescription = "Remove history entry",
                                        onClick = { libraryStore.removeHistoryEntry(entry.itemId, entry.episodeKey) },
                                    )
                                }
                            }
                        }
                    }
                    DesktopVerticalScrollbar(
                        listState = historyListState,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        } else {
            if (filteredItems.isEmpty()) {
                EmptyStateView(
                    icon = Res.drawable.ic_nav_library,
                    title = "Your library is empty",
                    description = "Add movies, series, or anime from Home or Search to track your progress.",
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = posterSize),
                        contentPadding = PaddingValues(horizontal = DesktopTokens.PageGutter, vertical = DesktopTokens.Space3),
                        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
                        verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space4),
                        modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                    ) {
                        gridItemsIndexed(filteredItems, key = { idx, item -> "${idx}_${item.id}" }) { _, item ->
                            val epProgress = if (item.watchedEpisodes.isNotEmpty()) {
                                if (item.totalEpisodes != null) "${item.watchedEpisodes.size}/${item.totalEpisodes} ep"
                                else "${item.watchedEpisodes.size} ep"
                            } else null
                            val statusMenuItems = listOf(
                                WatchStatus.Watching,
                                WatchStatus.PlanToWatch,
                                WatchStatus.Completed,
                                WatchStatus.OnHold,
                                WatchStatus.Dropped,
                            ).map { st ->
                                androidx.compose.foundation.ContextMenuItem(
                                    label = if (item.status == st) "✓ Tag: ${st.label}" else "Tag: ${st.label}",
                                    onClick = {
                                        libraryStore.setWatchStatus(
                                            apiName = item.apiName,
                                            url = item.url,
                                            title = item.title,
                                            type = item.type,
                                            posterUrl = item.posterUrl,
                                            status = st,
                                            year = item.year,
                                            score = item.score,
                                        )
                                        onNotify("Tagged \"${item.title}\" as ${st.label}")
                                    },
                                )
                            }
                            PosterCard(
                                title = item.title,
                                posterUrl = item.posterUrl,
                                subtitle = listOfNotNull(epProgress, item.apiName).joinToString("  "),
                                badge = item.status.label,
                                scoreText = item.score?.takeIf { it > 0.0 }?.let { "%.1f".format(it) },
                                width = null,
                                isFavorite = item.isFavorite,
                                onToggleFavorite = {
                                    val wasFav = item.isFavorite
                                    libraryStore.toggleFavorite(
                                        apiName = item.apiName,
                                        url = item.url,
                                        title = item.title,
                                        type = item.type,
                                        posterUrl = item.posterUrl,
                                        year = item.year,
                                        score = item.score,
                                    )
                                    onNotify(if (wasFav) "Removed from favorites" else "Added to favorites")
                                },
                                extraMenuItems = statusMenuItems,
                                onClick = { onOpenDetail(item.apiName, item.url, item.title, item.posterUrl) },
                            )
                        }
                    }
                    DesktopGridVerticalScrollbar(
                        gridState = gridState,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
    }
}

private fun filterAndSortLibraryItems(
    items: List<com.lagradost.cloudstream4.data.LibraryItem>,
    activeTab: LibraryTab,
    sortBy: LibrarySort,
    filterQuery: String,
): List<com.lagradost.cloudstream4.data.LibraryItem> {
    val base = items.filter { item -> matchesTab(item, activeTab) && matchesQuery(item, filterQuery) }
    return when (sortBy) {
        LibrarySort.Recent -> base.sortedByDescending { it.updatedAtMs }
        LibrarySort.Title -> base.sortedBy { it.title.lowercase() }
        LibrarySort.Year -> base.sortedByDescending { it.year ?: 0 }
        LibrarySort.Score -> base.sortedByDescending { it.score ?: 0.0 }
    }
}

private fun matchesTab(item: com.lagradost.cloudstream4.data.LibraryItem, tab: LibraryTab): Boolean = when (tab) {
    LibraryTab.All -> true
    LibraryTab.Watching -> item.status == WatchStatus.Watching
    LibraryTab.PlanToWatch -> item.status == WatchStatus.PlanToWatch
    LibraryTab.Completed -> item.status == WatchStatus.Completed
    LibraryTab.OnHold -> item.status == WatchStatus.OnHold
    LibraryTab.Dropped -> item.status == WatchStatus.Dropped
    LibraryTab.Favorites -> item.isFavorite
    LibraryTab.History -> false
}

private fun matchesQuery(item: com.lagradost.cloudstream4.data.LibraryItem, query: String): Boolean =
    query.isBlank() ||
        item.title.contains(query, ignoreCase = true) ||
        item.apiName.contains(query, ignoreCase = true)
