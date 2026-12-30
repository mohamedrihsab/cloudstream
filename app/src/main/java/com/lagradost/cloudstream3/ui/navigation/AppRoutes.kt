package com.lagradost.cloudstream3.ui.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe Compose Navigation routes for the Liquid Glass phone shell.
 * Replaces string-based routes and XML mobile_navigation.xml for phone UI.
 */
sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Library : AppRoute

    @Serializable
    data object Downloads : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data class Detail(
        val apiName: String,
        val url: String,
        val title: String,
        val posterUrl: String? = null,
    ) : AppRoute

    @Serializable
    data object Extensions : AppRoute

    @Serializable
    data object ThemeStudio : AppRoute

    @Serializable
    data class SettingsSub(
        val sectionId: String,
    ) : AppRoute
}

/**
 * Primary top-level destinations inside the floating iOS 26 Capsule Dock.
 */
enum class DockTab(
    val route: AppRoute,
    val label: String,
) {
    Home(AppRoute.Home, "Home"),
    Library(AppRoute.Library, "Library"),
    Downloads(AppRoute.Downloads, "Saves"),
    Settings(AppRoute.Settings, "Settings"),
}

/** Sub-setting section identifiers routed inside the pure Compose Settings flow. */
object SettingsSectionIds {
    const val GENERAL = "general"
    const val PLAYER = "player"
    const val UI = "ui"
    const val UPDATES = "updates"
    const val ACCOUNT = "account"
}
