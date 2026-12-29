package com.opus.piano.ui

import androidx.navigation.NavHostController

internal object Routes {
    const val OVERVIEW = "OVERVIEW"
    const val PROFILE = "HOME" // Keep the persisted 0.6.0 route identity.
    const val REPERTOIRE = "REPERTOIRE"
    const val ACTIVITY = "ACTIVITY"
    const val PRACTICE = "PRACTICE"
    const val BADGES = "BADGES"
    const val SETTINGS = "settings"
    const val APPEARANCE = "appearance"
    const val APPEARANCE_SECTION = "appearance/section/{section}"
    const val COSMETICS = "COSMETICS"
    const val PIECE = "piece/{id}"
    const val RECORDINGS = "recordings/{key}"
    const val HISTORY = "history"
    const val PREVIOUS = "previous"
    const val HISTORY_PIECE = "history/piece/{id}"
    const val HISTORY_CATALOG = "history/catalog/{id}"
    const val BADGE = "badge/{id}"
    const val FAVORITE_COMPOSERS = "favorites/composers"
    const val DISCOVER_ENTITY = "discover/entity/{id}"
    const val BACH_WORK = "bach/work/{id}"
    const val BACH_COLLECTION = "bach/collection/{id}"
}

internal const val PROFILE_ROUTE = Routes.PROFILE
internal const val SETTINGS_ROUTE = Routes.SETTINGS

internal fun selectedTab(route: String): String = when {
    route == SETTINGS_ROUTE || route == PROFILE_ROUTE || route == Routes.APPEARANCE || route.startsWith("appearance/") -> PROFILE_ROUTE
    route == Routes.COSMETICS -> PROFILE_ROUTE
    // Persisted back stacks may still carry the retired Discover/catalog route ids.
    route == "DISCOVER" || route.startsWith("discover/") -> Routes.REPERTOIRE
    route.startsWith("catalog") || route.startsWith("piece/") || route.startsWith("recordings/") || route.startsWith("previous") -> Routes.REPERTOIRE
    route.startsWith("badge/") || route == Routes.BADGES -> PROFILE_ROUTE
    route == Routes.FAVORITE_COMPOSERS -> Routes.REPERTOIRE
    route.startsWith("history") -> PROFILE_ROUTE
    else -> route
}

internal fun NavHostController.selectTopLevel(route: String) {
    if (currentDestination?.route == route) return
    // A tab tap selects its root, never a saved Search/detail stack associated with that root.
    if (popBackStack(route, false)) return
    navigate(route) {
        popUpTo(graph.startDestinationId)
        launchSingleTop = true
    }
}
