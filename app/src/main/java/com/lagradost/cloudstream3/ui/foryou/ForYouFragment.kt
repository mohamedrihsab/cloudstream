package com.lagradost.cloudstream3.ui.foryou

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.CommonActivity.activity
import com.lagradost.cloudstream3.CommonActivity.showToast
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine
import com.lagradost.cloudstream3.recommendations.AndroidTasteStore
import com.lagradost.cloudstream3.recommendations.ComputedTasteProfile
import com.lagradost.cloudstream3.recommendations.ForYouCategory
import com.lagradost.cloudstream3.recommendations.RecommendationCandidate
import com.lagradost.cloudstream3.recommendations.RecommendationReason
import com.lagradost.cloudstream3.recommendations.RecommendationSection
import com.lagradost.cloudstream3.recommendations.RecommendationSectionKind
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.ui.theme.LiquidGlassCard
import com.lagradost.cloudstream3.ui.theme.LiquidGlassIconButton
import com.lagradost.cloudstream3.ui.theme.liquidPressScale
import com.lagradost.cloudstream3.ui.theme.liquidSpecularRim
import com.lagradost.cloudstream3.ui.theme.rememberLiquidGlassPalette
import com.lagradost.cloudstream3.ui.theme.rememberReducedMotion
import com.lagradost.cloudstream3.utils.AppContextUtils.loadSearchResult
import com.lagradost.cloudstream3.utils.BaseComposeFragment
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.icuStringResource
import com.lagradost.cloudstream4.compose.Screen
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap

class ForYouFragment : BaseComposeFragment(), Screen by ForYouScreen

object ForYouScreen : Screen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        RenderContent(embeddedInHome = false)
    }

    @Composable
    fun EmbeddedContent() {
        RenderContent(embeddedInHome = true)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun RenderContent(embeddedInHome: Boolean) {
        val context = LocalContext.current
        val appContext = context.applicationContext
        val tasteStore = remember(appContext) { AndroidTasteStore.getInstance(appContext) }
        val tasteSnapshot by tasteStore.snapshot.collectAsStateWithLifecycle()
        val learningPaused by AndroidTasteStore.learningPausedFlow.collectAsStateWithLifecycle()

        val vm: ForYouViewModel = viewModel(
            factory = remember(appContext) {
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        ForYouViewModel(
                            feedLoader = { AndroidRecommendationEngine.generateFeed(appContext) },
                            dismissedIdsProvider = { tasteStore.snapshot.value.dismissedIds },
                            onDismissPersist = { id -> tasteStore.dismissCandidate(id) },
                            onRestorePersist = { id -> tasteStore.restoreCandidate(id) },
                        ) as T
                }
            }
        )

        val uiState by vm.state.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        val dismissedMsg = stringResource(R.string.for_you_dismissed_toast)
        val undoLabel = stringResource(R.string.for_you_undo)
        val resetDoneMsg = stringResource(R.string.for_you_reset_done)
        val bookmarkedMsg = stringResource(R.string.for_you_bookmarked_toast)

        LaunchedEffect(vm) {
            vm.effects.collect { effect ->
                when (effect) {
                    is ForYouEffect.DismissedWithUndo -> {
                        val res = snackbarHostState.showSnackbar(
                            message = dismissedMsg,
                            actionLabel = undoLabel,
                            duration = SnackbarDuration.Short,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            vm.onEvent(ForYouEvent.UndoDismiss(effect.candidate))
                        }
                    }
                    is ForYouEffect.Bookmarked -> {
                        snackbarHostState.showSnackbar(
                            message = "$bookmarkedMsg: ${effect.title}",
                            duration = SnackbarDuration.Short,
                        )
                    }
                    ForYouEffect.ProfileReset -> {
                        snackbarHostState.showSnackbar(
                            message = resetDoneMsg,
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            }
        }

        val readyData = (uiState as? ForYouUiState.Ready)?.data
        if (readyData?.showResetDialog == true) {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surface,
                onDismissRequest = { vm.onEvent(ForYouEvent.SetResetDialogVisible(false)) },
                title = { Text(stringResource(R.string.for_you_reset_title)) },
                text = {
                    Text(
                        text = stringResource(R.string.for_you_reset_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { vm.onEvent(ForYouEvent.ConfirmReset { tasteStore.clearAll() }) },
                    ) {
                        Text(stringResource(R.string.for_you_reset_action))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.onEvent(ForYouEvent.SetResetDialogVisible(false)) }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }

        readyData?.actionTarget?.let { target ->
            CandidateActionSheet(
                candidate = target,
                onDismiss = { vm.onEvent(ForYouEvent.SetActionTarget(null)) },
                onOpen = {
                    vm.onEvent(ForYouEvent.SetActionTarget(null))
                    openCandidate(target)
                },
                onBookmark = {
                    vm.onEvent(ForYouEvent.SetActionTarget(null))
                    quickBookmarkCandidate(target)
                    showToast(R.string.for_you_bookmarked_toast, Toast.LENGTH_SHORT)
                },
                onNotInterested = {
                    vm.onEvent(ForYouEvent.DismissCandidate(target))
                },
            )
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (embeddedInHome) {
                            Modifier.statusBarsPadding().padding(top = 62.dp)
                        } else {
                            Modifier
                        }
                    )
                    .padding(innerPadding),
            ) {
                ForYouTopBar(
                    embeddedInHome = embeddedInHome,
                    learningPaused = learningPaused,
                    showTasteStudio = readyData?.showTasteStudio == true,
                    onBack = { (activity as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() },
                    onToggleLearning = {
                        val next = !learningPaused
                        AndroidTasteStore.setLearningPaused(appContext, next)
                        showToast(
                            if (next) R.string.for_you_learning_paused_toast else R.string.for_you_learning_resumed_toast,
                            Toast.LENGTH_SHORT,
                        )
                    },
                    onToggleStudio = { vm.onEvent(ForYouEvent.ToggleTasteStudio) },
                    onRefresh = { vm.onEvent(ForYouEvent.Refresh) },
                )

                AnimatedVisibility(
                    visible = readyData?.isRefreshing == true,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }

                Crossfade(
                    targetState = uiState,
                    animationSpec = tween(220),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "ForYouStateTransition",
                ) { state ->
                    when (state) {
                        ForYouUiState.Loading -> ForYouLoadingSkeleton()
                        is ForYouUiState.Error -> ForYouErrorState(
                            message = state.message ?: stringResource(R.string.for_you_error_default),
                            onRetry = { vm.onEvent(ForYouEvent.Refresh) },
                        )
                        is ForYouUiState.Ready -> {
                            val data = state.data
                            Column(modifier = Modifier.fillMaxSize()) {
                                SafeCategoryStrip(
                                    selected = data.selectedCategory,
                                    categoryCounts = data.categoryCounts,
                                    onSelect = { vm.onEvent(ForYouEvent.SelectCategory(it)) },
                                )

                                AnimatedVisibility(
                                    visible = data.showTasteStudio,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically(),
                                ) {
                                    TasteStudioPanel(
                                        profile = data.feed.profile,
                                        providerCount = data.feed.usedProviderCount,
                                        mutedGenres = tasteSnapshot.mutedGenres,
                                        mutedActors = tasteSnapshot.mutedActors,
                                        mutedLanguages = tasteSnapshot.mutedLanguages,
                                        onToggleMuteGenre = { g ->
                                            vm.onEvent(ForYouEvent.ToggleMuteGenre(g) { tasteStore.toggleMutedGenre(g) })
                                        },
                                        onToggleMuteActor = { a ->
                                            vm.onEvent(ForYouEvent.ToggleMuteActor(a) { tasteStore.toggleMutedActor(a) })
                                        },
                                        onToggleMuteLanguage = { l ->
                                            vm.onEvent(ForYouEvent.ToggleMuteLanguage(l) { tasteStore.toggleMutedLanguage(l) })
                                        },
                                        onReset = { vm.onEvent(ForYouEvent.SetResetDialogVisible(true)) },
                                    )
                                }

                                if (data.visibleSections.isEmpty()) {
                                    ForYouEmptyState(
                                        filtered = data.selectedCategory != ForYouCategory.All,
                                        onPrimaryAction = {
                                            if (data.selectedCategory != ForYouCategory.All) {
                                                vm.onEvent(ForYouEvent.SelectCategory(ForYouCategory.All))
                                            } else {
                                                vm.onEvent(ForYouEvent.Refresh)
                                            }
                                        },
                                    )
                                } else {
                                    ForYouFeedList(
                                        heroCandidate = data.heroCandidate,
                                        sections = data.visibleSections,
                                        onOpen = ::openCandidate,
                                        onDismiss = { vm.onEvent(ForYouEvent.DismissCandidate(it)) },
                                        onShowActions = { vm.onEvent(ForYouEvent.SetActionTarget(it)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openCandidate(candidate: RecommendationCandidate) {
        val resp = candidate.searchResponse ?: run {
            val provider = APIHolder.getApiFromNameNull(candidate.apiName)
                ?: object : MainAPI() {
                    override var name = candidate.apiName
                }
            val tvType = runCatching { TvType.valueOf(candidate.type) }.getOrDefault(TvType.Movie)
            with(provider) {
                newMovieSearchResponse(candidate.title, candidate.url, tvType) {
                    this.posterUrl = candidate.posterUrl
                }
            }
        }
        activity?.loadSearchResult(resp)
    }

    private fun quickBookmarkCandidate(candidate: RecommendationCandidate) {
        val id = candidate.url.hashCode()
        val tvType = runCatching { TvType.valueOf(candidate.type) }.getOrDefault(TvType.Movie)
        val now = System.currentTimeMillis()
        runCatching {
            DataStoreHelper.setBookmarkedData(
                id,
                DataStoreHelper.BookmarkedData(
                    bookmarkedTime = now,
                    id = id,
                    latestUpdatedTime = now,
                    name = candidate.title,
                    url = candidate.url,
                    apiName = candidate.apiName,
                    type = tvType,
                    posterUrl = candidate.posterUrl,
                    year = candidate.year,
                    tags = candidate.genres,
                ),
            )
            DataStoreHelper.setResultWatchState(id, WatchType.PLANTOWATCH.internalId)
        }
    }
}

@Composable
private fun ForYouTopBar(
    embeddedInHome: Boolean,
    learningPaused: Boolean,
    showTasteStudio: Boolean,
    onBack: () -> Unit,
    onToggleLearning: () -> Unit,
    onToggleStudio: () -> Unit,
    onRefresh: () -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val learningDesc = stringResource(
        if (learningPaused) R.string.for_you_learning_paused else R.string.for_you_learning_active
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!embeddedInHome) {
            LiquidGlassIconButton(
                icon = painterResource(R.drawable.ic_baseline_arrow_back_24),
                contentDescription = stringResource(R.string.for_you_back),
                onClick = onBack,
                modifier = Modifier.graphicsLayer { scaleX = if (isRtl) -1f else 1f },
            )
        }

        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.for_you_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.for_you_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LiquidGlassIconButton(
            icon = painterResource(
                if (learningPaused) R.drawable.ic_baseline_visibility_off_24 else R.drawable.encrypted_24px
            ),
            contentDescription = learningDesc,
            onClick = onToggleLearning,
            active = !learningPaused,
            tint = if (learningPaused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { stateDescription = learningDesc },
        )

        LiquidGlassIconButton(
            icon = painterResource(R.drawable.ic_baseline_tune_24),
            contentDescription = stringResource(R.string.for_you_taste_studio),
            onClick = onToggleStudio,
            active = showTasteStudio,
        )

        LiquidGlassIconButton(
            icon = painterResource(R.drawable.ic_refresh),
            contentDescription = stringResource(R.string.for_you_refresh),
            onClick = onRefresh,
        )
    }
}

@Composable
private fun SafeCategoryStrip(
    selected: ForYouCategory,
    categoryCounts: ImmutableMap<ForYouCategory, Int>,
    onSelect: (ForYouCategory) -> Unit,
) {
    val visibleCategories = remember(categoryCounts) {
        ForYouCategory.entries.filter { it == ForYouCategory.All || (categoryCounts[it] ?: 0) > 0 }
    }
    val glassPalette = rememberLiquidGlassPalette()
    val reducedMotion = rememberReducedMotion()
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleCategories, key = { it.name }, contentType = { "category_chip" }) { category ->
            val isSelected = selected == category
            val count = categoryCounts[category]
            val label = if (count != null && category != ForYouCategory.All) {
                "${stringResource(category.labelRes)} ($count)"
            } else {
                stringResource(category.labelRes)
            }
            val interactionSource = remember { MutableInteractionSource() }
            val containerTop by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else glassPalette.fillTop,
                animationSpec = if (reducedMotion) tween(0) else tween(220, easing = FastOutSlowInEasing),
                label = "CategoryChipTop",
            )
            val containerBottom by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.86f)
                } else {
                    glassPalette.fillBottom
                },
                animationSpec = if (reducedMotion) tween(0) else tween(220, easing = FastOutSlowInEasing),
                label = "CategoryChipBottom",
            )
            val labelColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else glassPalette.content,
                animationSpec = if (reducedMotion) tween(0) else tween(200),
                label = "CategoryChipLabel",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .liquidPressScale(interactionSource, pressedScale = 0.94f)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(category) },
                    )
                    .semantics {
                        this.selected = isSelected
                        this.role = Role.Tab
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.verticalGradient(listOf(containerTop, containerBottom)),
                            shape = CircleShape,
                        )
                        .liquidSpecularRim(
                            shape = CircleShape,
                            topLeftColor = if (isSelected) Color.White.copy(alpha = 0.45f) else glassPalette.borderTopLeft,
                            bottomRightColor = glassPalette.borderBottomRight,
                        )
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ForYouFeedList(
    heroCandidate: RecommendationCandidate?,
    sections: ImmutableList<RecommendationSection>,
    onOpen: (RecommendationCandidate) -> Unit,
    onDismiss: (RecommendationCandidate) -> Unit,
    onShowActions: (RecommendationCandidate) -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    LazyColumn(
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (heroCandidate != null) {
            item(key = "hero_spotlight", contentType = "hero") {
                val enter = remember(heroCandidate.itemId, reducedMotion) {
                    Animatable(if (reducedMotion) 1f else 0f)
                }
                LaunchedEffect(heroCandidate.itemId, reducedMotion) {
                    if (!reducedMotion) {
                        enter.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
                    }
                }
                Box(
                    modifier = Modifier.graphicsLayer {
                        val p = enter.value
                        alpha = p
                        translationY = (1f - p) * 20.dp.toPx()
                        scaleX = 0.97f + 0.03f * p
                        scaleY = 0.97f + 0.03f * p
                    }
                ) {
                    HeroSpotlightCard(
                        candidate = heroCandidate,
                        onOpen = { onOpen(heroCandidate) },
                        onNotInterested = { onDismiss(heroCandidate) },
                        onMoreActions = { onShowActions(heroCandidate) },
                    )
                }
            }
        }
        items(sections, key = { it.key }, contentType = { "section_row" }) { section ->
            val enter = remember(section.key, reducedMotion) {
                Animatable(if (reducedMotion) 1f else 0f)
            }
            LaunchedEffect(section.key, reducedMotion) {
                if (!reducedMotion) {
                    enter.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
                }
            }
            Box(
                modifier = Modifier.graphicsLayer {
                    val p = enter.value
                    alpha = p
                    translationY = (1f - p) * 16.dp.toPx()
                }
            ) {
                RecommendationSectionRow(
                    section = section,
                    onOpen = onOpen,
                    onShowActions = onShowActions,
                )
            }
        }
    }
}

@Composable
private fun HeroSpotlightCard(
    candidate: RecommendationCandidate,
    onOpen: () -> Unit,
    onNotInterested: () -> Unit,
    onMoreActions: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        val ratio = if (maxWidth >= 600.dp) 2.2f else 1.45f
        val scrimColor = MaterialTheme.colorScheme.background
        val glassPalette = rememberLiquidGlassPalette(prominent = true)
        val interactionSource = remember { MutableInteractionSource() }
        val heroShape = RoundedCornerShape(24.dp)

        Surface(
            shape = heroShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .liquidPressScale(interactionSource, pressedScale = 0.975f)
                .clip(heroShape)
                .liquidSpecularRim(
                    shape = heroShape,
                    topLeftColor = glassPalette.borderTopLeft,
                    bottomRightColor = glassPalette.borderBottomRight,
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onOpen,
                ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!candidate.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = candidate.posterUrl,
                        contentDescription = candidate.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.35f to scrimColor.copy(alpha = 0.28f),
                                0.72f to scrimColor.copy(alpha = 0.85f),
                                1.0f to scrimColor.copy(alpha = 0.96f),
                            )
                        )
                )

                LiquidGlassIconButton(
                    icon = painterResource(R.drawable.ic_baseline_more_vert_24),
                    contentDescription = stringResource(R.string.for_you_card_actions),
                    onClick = onMoreActions,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = stringResource(R.string.for_you_match_percent, candidate.matchPercent),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = buildString {
                                append(candidate.apiName)
                                candidate.year?.let { append("  ").append(it) }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = candidate.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = resolveReasonText(candidate.reason),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onOpen,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_play_arrow_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.for_you_open),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = onNotInterested,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.for_you_not_interested),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecommendationSectionRow(
    section: RecommendationSection,
    onOpen: (RecommendationCandidate) -> Unit,
    onShowActions: (RecommendationCandidate) -> Unit,
) {
    val (title, subtitle) = resolveSectionStrings(section.kind)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(section.items, key = { "${section.key}_${it.itemId}" }, contentType = { "poster_card" }) { item ->
                val moreDesc = stringResource(R.string.for_you_card_actions)
                val interactionSource = remember { MutableInteractionSource() }
                val cardShape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .width(136.dp)
                        .liquidPressScale(interactionSource, pressedScale = 0.95f)
                        .clip(cardShape)
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onOpen(item) },
                            onLongClick = { onShowActions(item) },
                            onLongClickLabel = moreDesc,
                        ),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(cardShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .liquidSpecularRim(
                                shape = cardShape,
                                topLeftColor = Color.White.copy(alpha = 0.24f),
                                bottomRightColor = Color.White.copy(alpha = 0.05f),
                            ),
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

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.72f),
                                    )
                                )
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .liquidSpecularRim(
                                    shape = CircleShape,
                                    topLeftColor = Color.White.copy(alpha = 0.35f),
                                    bottomRightColor = Color.Transparent,
                                ),
                        ) {
                            Text(
                                text = "${item.matchPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = resolveReasonText(item.reason),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.apiName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteStudioPanel(
    profile: ComputedTasteProfile,
    providerCount: Int,
    mutedGenres: Set<String>,
    mutedActors: Set<String>,
    mutedLanguages: Set<String>,
    onToggleMuteGenre: (String) -> Unit,
    onToggleMuteActor: (String) -> Unit,
    onToggleMuteLanguage: (String) -> Unit,
    onReset: () -> Unit,
) {
    LiquidGlassCard(
        shape = RoundedCornerShape(22.dp),
        prominent = true,
        elevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.for_you_taste_studio),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    val signalSummary = icuStringResource(R.string.for_you_signal_count, "count" to profile.totalSignals)
                    val providerSummary = icuStringResource(R.string.for_you_provider_count, "count" to providerCount)
                    Text(
                        text = "$signalSummary  •  $providerSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_delete_outline_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.for_you_reset_action))
                }
            }

            if (profile.topGenres.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.for_you_top_genres),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    profile.topGenres.forEach { g ->
                        val muted = g.label.lowercase() in mutedGenres
                        FilterChip(
                            selected = muted,
                            onClick = { onToggleMuteGenre(g.label) },
                            label = { Text(g.label, maxLines = 1) },
                        )
                    }
                }
            }

            if (profile.topActors.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.for_you_frequent_cast),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    profile.topActors.take(6).forEach { actor ->
                        val muted = actor.label.lowercase() in mutedActors
                        FilterChip(
                            selected = muted,
                            onClick = { onToggleMuteActor(actor.label) },
                            label = { Text(actor.label, maxLines = 1) },
                        )
                    }
                }
            }

            if (profile.topLanguages.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.for_you_languages),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    profile.topLanguages.forEach { lang ->
                        val muted = lang.label.lowercase() in mutedLanguages
                        FilterChip(
                            selected = muted,
                            onClick = { onToggleMuteLanguage(lang.label) },
                            label = { Text(lang.label, maxLines = 1) },
                        )
                    }
                }
            }

            if (profile.topDecades.isNotEmpty() || profile.topKeywords.isNotEmpty()) {
                val meta = buildString {
                    if (profile.topDecades.isNotEmpty()) {
                        append(profile.topDecades.joinToString(", ") { it.label })
                    }
                    if (profile.topKeywords.isNotEmpty()) {
                        if (isNotEmpty()) append("  •  ")
                        append(profile.topKeywords.take(5).joinToString(", "))
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = stringResource(R.string.for_you_nsfw_safe_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CandidateActionSheet(
    candidate: RecommendationCandidate,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onBookmark: () -> Unit,
    onNotInterested: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${stringResource(R.string.for_you_match_percent, candidate.matchPercent)}  •  ${candidate.apiName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.for_you_open)) },
                leadingContent = {
                    Icon(painterResource(R.drawable.ic_baseline_play_arrow_24), contentDescription = null)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onOpen),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.for_you_bookmark)) },
                leadingContent = {
                    Icon(painterResource(R.drawable.outline_bookmark_add_24), contentDescription = null)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onBookmark),
            )
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.for_you_not_interested),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                leadingContent = {
                    Icon(
                        painterResource(R.drawable.ic_baseline_close_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onNotInterested),
            )
        }
    }
}

@Composable
private fun ForYouLoadingSkeleton() {
    val transition = rememberInfiniteTransition(label = "ForYouSkeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "SkeletonAlpha",
    )
    val placeholder = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulse)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.55f)
                .clip(RoundedCornerShape(18.dp))
                .background(placeholder),
        )
        Text(
            text = stringResource(R.string.for_you_analyzing),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(placeholder),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(placeholder),
                    )
                }
            }
        }
    }
}

@Composable
private fun ForYouErrorState(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            Button(onClick = onRetry, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.for_you_retry))
            }
        }
    }
}

@Composable
private fun ForYouEmptyState(filtered: Boolean, onPrimaryAction: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(
                    if (filtered) R.string.for_you_empty_filter_title else R.string.for_you_empty_title
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(
                    if (filtered) R.string.for_you_empty_filter_desc else R.string.for_you_empty_desc
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onPrimaryAction, modifier = Modifier.height(48.dp)) {
                Text(stringResource(if (filtered) R.string.for_you_show_all else R.string.for_you_refresh))
            }
        }
    }
}

@Composable
private fun resolveSectionStrings(kind: RecommendationSectionKind): Pair<String, String> = when (kind) {
    RecommendationSectionKind.Popular ->
        stringResource(R.string.for_you_section_popular) to stringResource(R.string.for_you_section_popular_sub)
    RecommendationSectionKind.TopPicks ->
        stringResource(R.string.for_you_section_top_picks) to stringResource(R.string.for_you_section_top_picks_sub)
    is RecommendationSectionKind.BecauseViewed -> {
        val title = if (!kind.anchorTitle.isNullOrBlank()) {
            stringResource(R.string.for_you_section_because_viewed, kind.anchorTitle)
        } else {
            stringResource(R.string.for_you_section_similar)
        }
        title to stringResource(R.string.for_you_section_similar_sub)
    }
    is RecommendationSectionKind.MoreGenre ->
        stringResource(R.string.for_you_section_more_genre, kind.genre) to
            stringResource(R.string.for_you_section_more_genre_sub, kind.genre)
    is RecommendationSectionKind.ProviderHighlights ->
        stringResource(R.string.for_you_section_provider, kind.providerName) to
            stringResource(R.string.for_you_section_provider_sub, kind.providerName)
}

@Composable
private fun resolveReasonText(reason: RecommendationReason): String = when (reason) {
    is RecommendationReason.MatchedSignals -> reason.summary
    is RecommendationReason.WithActor -> stringResource(R.string.for_you_reason_with_actor, reason.actor)
    is RecommendationReason.KeywordMatch -> stringResource(R.string.for_you_reason_keyword, reason.keyword)
    is RecommendationReason.SimilarTo -> stringResource(R.string.for_you_reason_similar, reason.sourceTitle)
    is RecommendationReason.TopRated -> stringResource(R.string.for_you_reason_top_rated, reason.scoreFormatted)
    is RecommendationReason.Trending -> stringResource(R.string.for_you_reason_trending, reason.apiName)
}
