package com.lagradost.cloudstream3.ui.foryou

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.CommonActivity.activity
import com.lagradost.cloudstream3.CommonActivity.showToast
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine
import com.lagradost.cloudstream3.recommendations.AndroidTasteStore
import com.lagradost.cloudstream3.recommendations.ComputedTasteProfile
import com.lagradost.cloudstream3.recommendations.RecommendationCandidate
import com.lagradost.cloudstream3.recommendations.RecommendationFeed
import com.lagradost.cloudstream3.recommendations.RecommendationSection
import com.lagradost.cloudstream3.utils.AppContextUtils.loadSearchResult
import com.lagradost.cloudstream3.utils.BaseComposeFragment
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip

class ForYouFragment : BaseComposeFragment(), Screen by ForYouScreen

object ForYouScreen : Screen {
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val tasteStore = remember(context) { AndroidTasteStore.getInstance(context) }
        val tasteSnapshot by tasteStore.snapshot.collectAsState()

        var learningPaused by remember { mutableStateOf(AndroidTasteStore.isLearningPaused(context)) }
        var showTasteDetails by remember { mutableStateOf(false) }
        var showResetDialog by remember { mutableStateOf(false) }
        var refreshNonce by remember { mutableStateOf(0) }
        var isLoading by remember { mutableStateOf(true) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var feed by remember { mutableStateOf<RecommendationFeed?>(null) }

        LaunchedEffect(refreshNonce) {
            isLoading = true
            errorMessage = null
            runCatching {
                AndroidRecommendationEngine.generateFeed(context)
            }.onSuccess {
                feed = it
                isLoading = false
            }.onFailure { err ->
                errorMessage = err.message ?: "Failed to generate local recommendations"
                isLoading = false
            }
        }

        if (showResetDialog) {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surface,
                onDismissRequest = { showResetDialog = false },
                title = { Text("Reset Local Taste Profile?") },
                text = {
                    Text(
                        "This clears locally learned genre, cast, language, and era weights stored on this device. Your bookmarks remain untouched.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    WhiteButton(
                        text = "Reset",
                        onClick = {
                            tasteStore.clearAll()
                            showResetDialog = false
                            refreshNonce++
                            showToast("Local taste profile cleared", Toast.LENGTH_SHORT)
                        },
                    )
                },
                dismissButton = {
                    BlackButton(text = "Cancel", onClick = { showResetDialog = false })
                },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "For You",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "100% On-Device • Zero cloud uploads",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WhiteFilterChip(
                        selected = learningPaused,
                        label = if (learningPaused) "Learning Paused" else "On-Device Active",
                        onClick = {
                            learningPaused = !learningPaused
                            AndroidTasteStore.setLearningPaused(context, learningPaused)
                            showToast(
                                if (learningPaused) "Taste learning paused" else "Taste learning resumed",
                                Toast.LENGTH_SHORT,
                            )
                        },
                    )
                    BlackButton(
                        text = if (showTasteDetails) "Hide Profile" else "Taste Profile",
                        onClick = { showTasteDetails = !showTasteDetails },
                    )
                    BlackButton(
                        text = "Refresh",
                        onClick = { refreshNonce++ },
                    )
                }
            }

            val currentFeed = feed
            AnimatedVisibility(
                visible = showTasteDetails && currentFeed != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                if (currentFeed != null) {
                    TasteProfilePanel(
                        profile = currentFeed.profile,
                        mutedGenres = tasteSnapshot.mutedGenres,
                        mutedActors = tasteSnapshot.mutedActors,
                        onToggleMuteGenre = { g ->
                            tasteStore.toggleMutedGenre(g)
                            refreshNonce++
                        },
                        onToggleMuteActor = { a ->
                            tasteStore.toggleMutedActor(a)
                            refreshNonce++
                        },
                        onResetProfile = { showResetDialog = true },
                    )
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Analyzing local watch history & bookmarks...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                errorMessage != null -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            WhiteButton(text = "Retry", onClick = { refreshNonce++ })
                        }
                    }
                }
                currentFeed == null || currentFeed.sections.isEmpty() -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "No recommendations yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Install extensions or browse a few titles so the local engine can match your taste.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            WhiteButton(text = "Refresh", onClick = { refreshNonce++ })
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(currentFeed.sections, key = { it.title }) { section ->
                            RecommendationSectionRow(
                                section = section,
                                onOpenCandidate = { candidate ->
                                    val resp = candidate.searchResponse ?: run {
                                        val provider = com.lagradost.cloudstream3.APIHolder.getApiFromNameNull(candidate.apiName)
                                            ?: object : com.lagradost.cloudstream3.MainAPI() {
                                                override var name = candidate.apiName
                                            }
                                        with(provider) {
                                            newMovieSearchResponse(
                                                candidate.title,
                                                candidate.url,
                                                TvType.Movie,
                                            ) {
                                                this.posterUrl = candidate.posterUrl
                                            }
                                        }
                                    }
                                    activity?.loadSearchResult(resp)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteProfilePanel(
    profile: ComputedTasteProfile,
    mutedGenres: Set<String>,
    mutedActors: Set<String>,
    onToggleMuteGenre: (String) -> Unit,
    onToggleMuteActor: (String) -> Unit,
    onResetProfile: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Local Taste Profile (${profile.totalSignals} signals)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                BlackButton(text = "Reset", onClick = onResetProfile)
            }
            if (profile.topGenres.isNotEmpty()) {
                Text(
                    text = "Top Genres (tap to mute)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    profile.topGenres.forEach { g ->
                        WhiteFilterChip(
                            selected = g.label.lowercase() in mutedGenres,
                            label = g.label,
                            onClick = { onToggleMuteGenre(g.label) },
                        )
                    }
                }
            }
            if (profile.topActors.isNotEmpty()) {
                Text(
                    text = "Frequent Cast (tap to mute)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    profile.topActors.take(6).forEach { actor ->
                        WhiteFilterChip(
                            selected = actor.label.lowercase() in mutedActors,
                            label = actor.label,
                            onClick = { onToggleMuteActor(actor.label) },
                        )
                    }
                }
            }
            if (profile.topLanguages.isNotEmpty() || profile.topDecades.isNotEmpty()) {
                val summary = buildString {
                    if (profile.topLanguages.isNotEmpty()) {
                        append("Languages: ${profile.topLanguages.joinToString { it.label }}")
                    }
                    if (profile.topDecades.isNotEmpty()) {
                        if (isNotEmpty()) append(" • ")
                        append("Eras: ${profile.topDecades.joinToString { it.label }}")
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecommendationSectionRow(
    section: RecommendationSection,
    onOpenCandidate: (RecommendationCandidate) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = section.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(section.items, key = { it.itemId }) { item ->
                Column(
                    modifier = Modifier
                        .width(128.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenCandidate(item) },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (!item.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.movie_edit_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp).align(Alignment.Center),
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                        ) {
                            Text(
                                text = item.apiName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
