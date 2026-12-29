package com.lagradost.cloudstream3.ui.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.integerArrayResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.CommonActivity.activity
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.SearchQuality
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.ui.clear
import com.lagradost.cloudstream3.ui.home.HomeChildItemAdapter
import com.lagradost.cloudstream3.ui.home.ParentItemAdapter
import com.lagradost.cloudstream3.ui.search.SearchAdapter
import com.lagradost.cloudstream3.ui.settings.Globals.updateTv
import com.lagradost.cloudstream3.utils.UIHelper.toPx
import com.lagradost.cloudstream4.compose.TV
import com.lagradost.cloudstream4.compose.isLayout
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.modeToTheme
import com.lagradost.cloudstream4.theme.perfToColor
import com.lagradost.cloudstream4.theme.perfToMode
import com.mihon.presentation.settings.Preference
import com.lagradost.cloudstream3.ui.theme.LiquidGlassCard
import com.lagradost.cloudstream3.ui.theme.liquidPressScale
import com.lagradost.cloudstream3.ui.theme.rememberReducedMotion
import com.mihon.presentation.settings.SearchableSettings
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentMap

object SettingsUIScreen : SearchableSettings {
    @Composable
    override fun getTitleRes(): String = stringResource(R.string.category_ui)

    fun SearchQuality.toStringRes() = when (this) {
        SearchQuality.BlueRay -> R.string.quality_blueray
        SearchQuality.Cam -> R.string.quality_cam
        SearchQuality.CamRip -> R.string.quality_cam_rip
        SearchQuality.DVD -> R.string.quality_dvd
        SearchQuality.HD -> R.string.quality_hd
        SearchQuality.HQ -> R.string.quality_hq
        SearchQuality.HdCam -> R.string.quality_cam_hd
        SearchQuality.Telecine -> R.string.quality_tc
        SearchQuality.Telesync -> R.string.quality_ts
        SearchQuality.WorkPrint -> R.string.quality_workprint
        SearchQuality.SD -> R.string.quality_sd
        SearchQuality.FourK -> R.string.quality_4k
        SearchQuality.UHD -> R.string.quality_uhd
        SearchQuality.SDR -> R.string.quality_sdr
        SearchQuality.HDR -> R.string.quality_hdr
        SearchQuality.WebRip -> R.string.quality_webrip
    }

    @Composable
    fun RoundColor(color: Color) {
        Box(
            modifier = Modifier
                .padding(start = 15.dp)
                .size(20.dp)
                .border(width = 1.5.dp, shape = CircleShape, color = MaterialTheme.colorScheme.onBackground)
                .background(color, CircleShape)
        )
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val settings = rememberAppSettings()

        return persistentListOf(
            Preference.PreferenceGroup(
                title = stringResource(R.string.pref_category_looks),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(
                        title = stringResource(R.string.quick_theme_title),
                        content = {
                            QuickThemePreviewStrip(
                                currentThemeKey = settings.ui.theme.get(),
                                currentPrimaryKey = settings.ui.primaryColor.get(),
                                onSelectTheme = { key ->
                                    settings.ui.theme.set(key)
                                    safe { (activity as? MainActivity)?.syncThemeChrome() }
                                },
                                onSelectPrimary = { key ->
                                    settings.ui.primaryColor.set(key)
                                    safe { (activity as? MainActivity)?.syncThemeChrome() }
                                },
                            )
                        },
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = settings.ui.primaryColor,
                        icon = painterResource(R.drawable.colors_24px),
                        title = stringResource(R.string.primary_color_settings),
                        entries = stringArrayResource(R.array.themes_overlay_names_values).zip(
                            stringArrayResource(R.array.themes_overlay_names)
                        ).toMap().toPersistentMap().mutate { map ->
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { // remove monet on android 11 and less
                                map.remove("Monet")
                                map.remove("Monet2")
                            }
                        },
                        iconProvider = { k, _ ->
                            val color = perfToColor(k)
                            RoundColor(color.color)
                        },
                        onValueChanged = { newValue ->
                            settings.ui.primaryColor.set(newValue)
                            safe {
                                (activity as? MainActivity)?.syncThemeChrome()
                            }
                            return@ListPreference false
                        }),
                    Preference.PreferenceItem.ListPreference(
                        preference = settings.ui.theme,
                        icon = painterResource(R.drawable.palette_24px),
                        title = stringResource(R.string.app_theme_settings),
                        entries = stringArrayResource(R.array.themes_names_values).zip(
                            stringArrayResource(R.array.themes_names)
                        ).toMap().toPersistentMap().mutate { map ->
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { // remove monet on android 11 and less
                                map.remove("Monet")
                            }
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) { // Remove system on android 9 and less
                                map.remove("System")
                            }
                        },
                        iconProvider = { k, _ ->
                            val theme = modeToTheme(perfToMode(k), CloudStreamPrimaryColor.NORMAL)
                            RoundColor(theme.background)
                        },
                        onValueChanged = { newValue ->
                            settings.ui.theme.set(newValue)
                            safe {
                                (activity as? MainActivity)?.syncThemeChrome()
                            }
                            return@ListPreference false
                        }),
                    Preference.PreferenceItem.ListPreference(
                        preference = settings.ui.layout,
                        icon = painterResource(R.drawable.responsive_layout_24px),
                        title = stringResource(R.string.app_layout),
                        entries = integerArrayResource(R.array.app_layout_values).zip(
                            stringArrayResource(R.array.app_layout)
                        ).toMap().toPersistentMap(),
                        onValueChanged = { newValue ->
                            settings.ui.layout.set(newValue) // We need to set before we recreate
                            safe {
                                activity?.updateTv()
                                activity?.recreate()
                            }
                            return@ListPreference false
                        }),
                )
            ),

            Preference.PreferenceGroup(
                title = stringResource(R.string.pref_category_ui_features),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SliderPreference(
                        preference = settings.ui.overscanDp,
                        title = stringResource(R.string.overscan_settings),
                        subtitle = stringResource(R.string.overscan_settings_des),
                        valueRange = 0..100,
                        icon = painterResource(R.drawable.arrows_input_24px),
                        enabled = isLayout(TV),
                        onValueChanged = { newValue ->
                            settings.ui.overscanDp.set(newValue)
                            val padding = newValue.toPx
                            (activity as? MainActivity)?.binding?.homeRoot?.setPadding(
                                padding, padding, padding, padding
                            )
                            return@SliderPreference false
                        }),

                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.advancedSearch,
                        title = stringResource(R.string.advanced_search),
                        subtitle = stringResource(R.string.advanced_search_des),
                        icon = painterResource(R.drawable.search_icon)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.searchSuggestions,
                        title = stringResource(R.string.search_suggestions),
                        subtitle = stringResource(R.string.search_suggestions_des),
                        icon = painterResource(R.drawable.tooltip_24px)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.trailersEnabled,
                        title = stringResource(R.string.show_trailers_settings),
                        icon = painterResource(R.drawable.baseline_theaters_24)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.kitsuPostersEnabled,
                        title = stringResource(R.string.kitsu_settings),
                        icon = painterResource(R.drawable.kitsu_icon)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.castEnabled,
                        title = stringResource(R.string.show_cast_in_details),
                        icon = painterResource(R.drawable.face_24px)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.fillersEnabled,
                        title = stringResource(R.string.show_fillers_settings),
                        icon = painterResource(R.drawable.skip_next_24px)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.showMetadataOverlay,
                        title = stringResource(R.string.show_player_metadata_overlay),
                        icon = painterResource(R.drawable.metadata_overlay_icon)
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.showClock,
                        title = stringResource(R.string.tv_layout_clock_settings),
                        subtitle = stringResource(R.string.tv_layout_clock_settings_des),
                        icon = painterResource(R.drawable.ic_baseline_clock_24),
                        enabled = isLayout(TV),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.randomButtonEnabled,
                        title = stringResource(R.string.random_button_settings),
                        subtitle = stringResource(R.string.random_button_settings_desc),
                        icon = painterResource(R.drawable.shuffle_24px)
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = settings.ui.confirmExit,
                        title = stringResource(R.string.confirm_before_exiting_title),
                        subtitle = stringResource(R.string.confirm_before_exiting_desc),
                        icon = painterResource(R.drawable.ic_baseline_exit_24),
                        entries = integerArrayResource(R.array.confirm_exit_values).zip(
                            stringArrayResource(R.array.confirm_exit)
                        ).toMap()
                    ),
                )
            ),

            Preference.PreferenceGroup(
                title = stringResource(R.string.search_poster_img_des),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.MultiSelectListPreference(
                        preference = settings.ui.filterQuality,
                        title = stringResource(R.string.pref_filter_search_quality),
                        icon = painterResource(R.drawable.filter_alt_24px),
                        entries = SearchQuality.entries.associateWith { stringResource(it.toStringRes()) }),
                    Preference.PreferenceItem.MultiSelectListPreference(
                        title = stringResource(R.string.display_subbed_dubbed_settings),
                        icon = painterResource(R.drawable.audio_capture_24px),
                        preference = settings.provider.displayDubSub,
                        entries = mapOf(
                            DubStatus.None.name to stringResource(R.string.none),
                            DubStatus.Dubbed.name to stringResource(R.string.app_dubbed_text),
                            DubStatus.Subbed.name to stringResource(R.string.app_subbed_text),
                        )),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.bottomTitle,
                        title = stringResource(R.string.bottom_title_settings),
                        subtitle = stringResource(R.string.bottom_title_settings_des),
                        icon = painterResource(R.drawable.title_24px)
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        preference = settings.ui.posterSize,
                        title = stringResource(R.string.poster_size_settings),
                        subtitle = stringResource(R.string.poster_size_settings_des),
                        valueRange = 0..15,
                        icon = painterResource(R.drawable.baseline_grid_view_24),
                        onValueChanged = { newValue ->
                            HomeChildItemAdapter.sharedPool.clear()
                            ParentItemAdapter.sharedPool.clear()
                            SearchAdapter.sharedPool.clear()
                            activity?.let { HomeChildItemAdapter.updatePosterSize(it, newValue) }
                            settings.ui.posterSize.set(newValue)
                            return@SliderPreference false
                        }),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(R.string.poster_ui_settings),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.posterShowRating,
                        title = stringResource(R.string.show_rating),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.posterShowEpisode,
                        title = stringResource(R.string.show_episode_text),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.posterShowTitle,
                        title = stringResource(R.string.show_title),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.posterShowHd,
                        title = stringResource(R.string.show_hd),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.posterShowDub,
                        title = stringResource(R.string.show_dub),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = settings.ui.posterShowSub,
                        title = stringResource(R.string.show_sub),
                    ),
                )
            )
        )
    }

    @Composable
    private fun QuickThemePreviewStrip(
        currentThemeKey: String,
        currentPrimaryKey: String,
        onSelectTheme: (String) -> Unit,
        onSelectPrimary: (String) -> Unit,
    ) {
        val themeValues = stringArrayResource(R.array.themes_names_values)
        val themeLabels = stringArrayResource(R.array.themes_names)
        val themeOptions = themeValues.zip(themeLabels).filter { (key, _) ->
            when (key) {
                "Monet" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                "System" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                else -> true
            }
        }

        val accentValues = stringArrayResource(R.array.themes_overlay_names_values)
        val accentLabels = stringArrayResource(R.array.themes_overlay_names)
        val curatedAccentKeys = listOf(
            "Normal", "Blue", "CoolBlue", "Green", "GreenApple",
            "Purple", "Lavender", "Red", "Party", "Orange", "DandelionYellow", "Monet",
        )
        val accentLookup = accentValues.zip(accentLabels).toMap()
        val accentOptions = curatedAccentKeys.mapNotNull { key ->
            if (key == "Monet" && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@mapNotNull null
            accentLookup[key]?.let { label -> key to label }
        }
        val activePrimary = perfToColor(currentPrimaryKey)
        val reducedMotion = rememberReducedMotion()

        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            prominent = true,
            elevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.quick_theme_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(themeOptions.size, key = { themeOptions[it].first }) { index ->
                        val (key, label) = themeOptions[index]
                        val selected = currentThemeKey.equals(key, ignoreCase = true)
                        val previewScheme = modeToTheme(perfToMode(key), activePrimary)
                        val interactionSource = androidx.compose.runtime.remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        }
                        val a11yLabel = if (selected) {
                            stringResource(R.string.quick_theme_selected, label)
                        } else {
                            label
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = previewScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier
                                .size(width = 92.dp, height = 88.dp)
                                .liquidPressScale(interactionSource, pressedScale = 0.94f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = androidx.compose.ui.semantics.Role.RadioButton,
                                    onClickLabel = label,
                                    onClick = { onSelectTheme(key) },
                                )
                                .semantics {
                                    contentDescription = a11yLabel
                                },
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(previewScheme.background)
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                        .padding(6.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.65f)
                                                .height(5.dp)
                                                .clip(CircleShape)
                                                .background(previewScheme.onBackground.copy(alpha = 0.85f)),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.45f)
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .background(previewScheme.primary),
                                        )
                                    }
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            androidx.compose.material3.Icon(
                                                painter = painterResource(R.drawable.ic_baseline_check_24),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = previewScheme.onBackground,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.quick_theme_accent_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(accentOptions.size, key = { accentOptions[it].first }) { index ->
                        val (key, label) = accentOptions[index]
                        val swatchColor = perfToColor(key).color
                        val selected = currentPrimaryKey.equals(key, ignoreCase = true)
                        val interactionSource = androidx.compose.runtime.remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        }
                        val swatchSize by androidx.compose.animation.core.animateDpAsState(
                            targetValue = if (selected) 34.dp else 28.dp,
                            animationSpec = if (reducedMotion) {
                                androidx.compose.animation.core.tween(0)
                            } else {
                                androidx.compose.animation.core.spring(
                                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                )
                            },
                            label = "AccentSwatchSize",
                        )
                        val a11yLabel = if (selected) {
                            stringResource(R.string.quick_theme_selected, label)
                        } else {
                            label
                        }
                        // 48dp minimum touch target wrapping each visual swatch circle.
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .liquidPressScale(interactionSource, pressedScale = 0.88f)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = androidx.compose.ui.semantics.Role.RadioButton,
                                    onClickLabel = label,
                                    onClick = { onSelectPrimary(key) },
                                )
                                .semantics {
                                    contentDescription = a11yLabel
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(swatchSize)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onBackground else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    val luminance = 0.2126f * swatchColor.red + 0.7152f * swatchColor.green + 0.0722f * swatchColor.blue
                                    androidx.compose.material3.Icon(
                                        painter = painterResource(R.drawable.ic_baseline_check_24),
                                        contentDescription = null,
                                        tint = if (luminance > 0.55f) Color(0xFF101218) else Color.White,
                                        modifier = Modifier.size(16.dp),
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