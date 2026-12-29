package com.lagradost.cloudstream4.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.desktop.generated.resources.Res
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_left
import com.lagradost.cloudstream4.desktop.generated.resources.ic_chevron_right
import com.lagradost.cloudstream4.desktop.generated.resources.ic_filter
import com.lagradost.cloudstream4.providers.ProviderEntry
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/**
 * Desktop-friendly horizontal chip strip with vertical-wheel-to-horizontal scrolling,
 * left/right step buttons, and a visible horizontal scrollbar.
 */
@Composable
fun DesktopProviderChipStrip(
    providers: List<ProviderEntry>,
    selectedProviders: Set<String>,
    availableTypes: List<TvType>,
    selectedType: TvType?,
    onClearProviders: () -> Unit,
    onToggleProvider: (String) -> Unit,
    onToggleType: (TvType) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = DesktopTokens.PageGutter),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
    ) {
        SmallIconActionButton(
            icon = Res.drawable.ic_chevron_left,
            contentDescription = "Scroll providers left",
            onClick = { scope.launch { listState.scrollBy(-280f) } },
        )
        Column(modifier = Modifier.weight(1f)) {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .desktopHorizontalWheelScroll(listState, scope, captureVerticalWheel = true),
                contentPadding = PaddingValues(horizontal = DesktopTokens.Space1),
                horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                item(key = "all-providers") {
                    WhiteFilterChip(
                        selected = selectedProviders.isEmpty(),
                        label = "All (${providers.size})",
                        onClick = onClearProviders,
                    )
                }
                items(providers, key = { "p_${it.name}" }) { entry ->
                    val label = if (entry.isNsfwOnly) "${entry.name} (18+)" else entry.name
                    WhiteFilterChip(
                        selected = entry.name in selectedProviders,
                        label = label,
                        onClick = { onToggleProvider(entry.name) },
                    )
                }
                item(key = "type-sep") { Spacer(Modifier.width(DesktopTokens.Space2)) }
                items(availableTypes, key = { "t_${it.name}" }) { type ->
                    WhiteFilterChip(
                        selected = selectedType == type,
                        label = formatTvTypeBadge(type) ?: type.name,
                        onClick = { onToggleType(type) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            DesktopHorizontalScrollbar(
                listState = listState,
                modifier = Modifier.fillMaxWidth().padding(horizontal = DesktopTokens.Space1),
            )
        }
        SmallIconActionButton(
            icon = Res.drawable.ic_chevron_right,
            contentDescription = "Scroll providers right",
            onClick = { scope.launch { listState.scrollBy(280f) } },
        )
        Surface(
            shape = RoundedCornerShape(DesktopTokens.RadiusControl),
            color = if (selectedProviders.isNotEmpty()) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            border = BorderStroke(
                DesktopTokens.BorderWidth,
                if (selectedProviders.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onOpenPicker),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_filter),
                    contentDescription = "Choose providers",
                    tint = if (selectedProviders.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onBackground
                    },
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (selectedProviders.isEmpty()) "Pick" else "${selectedProviders.size} selected",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = DesktopTokens.TabularNumerals,
                    ),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

/**
 * Searchable dialog for picking a single provider (Home) or multiple providers (Search)
 * with language and media-type quick filters.
 */
@Composable
fun ProviderPickerDialog(
    title: String,
    providers: List<ProviderEntry>,
    selectedNames: Set<String>,
    multiSelect: Boolean,
    onDismiss: () -> Unit,
    onSelectSingle: (String) -> Unit = {},
    onConfirmMulti: (Set<String>) -> Unit = {},
) {
    var filterQuery by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf<String?>(null) }
    var selectedType by remember { mutableStateOf<TvType?>(null) }
    var workingSelection by remember(selectedNames) { mutableStateOf(selectedNames) }

    val availableLangs = remember(providers) {
        providers.mapNotNull { it.lang.trim().lowercase().takeIf { lang -> lang.isNotEmpty() } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
    }
    val availableTypes = remember(providers) {
        listOf(
            TvType.Movie,
            TvType.TvSeries,
            TvType.Anime,
            TvType.AsianDrama,
            TvType.Cartoon,
            TvType.Documentary,
            TvType.Live,
            TvType.Music,
            TvType.Audio,
            TvType.Podcast,
            TvType.Torrent,
            TvType.NSFW,
        ).filter { type -> providers.any { type in it.api.supportedTypes } }
    }

    val filteredProviders = remember(providers, filterQuery, selectedLang, selectedType) {
        val q = filterQuery.trim()
        providers.filter { entry ->
            val matchesQuery = q.isEmpty() ||
                entry.name.contains(q, ignoreCase = true) ||
                entry.lang.contains(q, ignoreCase = true) ||
                entry.badge.contains(q, ignoreCase = true)
            val matchesLang = selectedLang == null || entry.lang.equals(selectedLang, ignoreCase = true)
            val matchesType = selectedType == null || selectedType in entry.api.supportedTypes
            matchesQuery && matchesLang && matchesType
        }
    }

    val filterRowState = rememberLazyListState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.width(500.dp),
                verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
            ) {
                BlackTextField(
                    value = filterQuery,
                    placeHolder = "Filter ${providers.size} providers by name or language...",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { filterQuery = it },
                )
                if (availableLangs.size > 1 || availableTypes.isNotEmpty()) {
                    LazyRow(
                        state = filterRowState,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .desktopHorizontalWheelScroll(filterRowState, scope, captureVerticalWheel = true),
                    ) {
                        item(key = "all-lang") {
                            WhiteFilterChip(
                                selected = selectedLang == null && selectedType == null,
                                label = "All",
                                onClick = {
                                    selectedLang = null
                                    selectedType = null
                                },
                            )
                        }
                        items(availableTypes, key = { "pt_${it.name}" }) { type ->
                            WhiteFilterChip(
                                selected = selectedType == type,
                                label = formatTvTypeBadge(type) ?: type.name,
                                onClick = { selectedType = if (selectedType == type) null else type },
                            )
                        }
                        items(availableLangs.take(10), key = { "pl_$it" }) { lang ->
                            WhiteFilterChip(
                                selected = selectedLang == lang,
                                label = lang.uppercase(),
                                onClick = { selectedLang = if (selectedLang == lang) null else lang },
                            )
                        }
                    }
                }
                if (multiSelect) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BlackButton(
                            text = "All (Default)",
                            onClick = { workingSelection = emptySet() },
                        )
                        BlackButton(
                            text = "Select Filtered",
                            onClick = { workingSelection = workingSelection + filteredProviders.map { it.name } },
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (workingSelection.isEmpty()) {
                                "Searching all"
                            } else {
                                "${workingSelection.size} selected"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = DesktopTokens.TabularNumerals,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (filteredProviders.isEmpty()) {
                    Text(
                        text = "No providers match the active filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = DesktopTokens.Space4),
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(DesktopTokens.Space1),
                        ) {
                            items(filteredProviders, key = { it.name }) { entry ->
                                val isSelected = entry.name in workingSelection
                                ProviderPickerRow(
                                    entry = entry,
                                    selected = isSelected,
                                    multiSelect = multiSelect,
                                    onClick = {
                                        if (multiSelect) {
                                            workingSelection = if (isSelected) {
                                                workingSelection - entry.name
                                            } else {
                                                workingSelection + entry.name
                                            }
                                        } else {
                                            onSelectSingle(entry.name)
                                            onDismiss()
                                        }
                                    },
                                )
                            }
                        }
                        DesktopVerticalScrollbar(
                            listState = listState,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (multiSelect) {
                WhiteButton(
                    text = if (workingSelection.isEmpty()) "Search All" else "Apply (${workingSelection.size})",
                    onClick = {
                        onConfirmMulti(workingSelection)
                        onDismiss()
                    },
                )
            }
        },
        dismissButton = {
            BlackButton(text = if (multiSelect) "Cancel" else "Close", onClick = onDismiss)
        },
    )
}

@Composable
private fun ProviderPickerRow(
    entry: ProviderEntry,
    selected: Boolean,
    multiSelect: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DesktopTokens.RadiusControl),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            DesktopTokens.BorderWidth,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopTokens.RadiusControl))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = if (multiSelect) Role.Checkbox else Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesktopTokens.Space2),
        ) {
            if (multiSelect) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val typesText = entry.api.supportedTypes.take(3).mapNotNull(::formatTvTypeBadge).joinToString(", ")
                val meta = listOfNotNull(entry.lang.uppercase().takeIf { it.isNotBlank() }, typesText.takeIf { it.isNotBlank() })
                    .joinToString(" | ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (entry.isNsfwOnly) {
                StatusPill(
                    text = "18+",
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.2f),
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                StatusPill(entry.badge)
            }
        }
    }
}
