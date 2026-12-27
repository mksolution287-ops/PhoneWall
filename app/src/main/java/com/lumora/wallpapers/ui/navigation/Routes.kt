package com.lumora.wallpapers.ui.navigation

import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.ui.components.TopLevelTab
import kotlinx.serialization.Serializable

@Serializable data object SplashRoute
@Serializable data class LanguageRoute(val fromSettings: Boolean = false)
@Serializable data object OnboardingRoute

@Serializable data object HomeRoute
@Serializable data object CollectionsRoute
@Serializable data object TrendingRoute
@Serializable data object FavoritesRoute
@Serializable data object SettingsRoute

/** A search/listing screen. `sorting` is a [com.lumora.wallpapers.data.model.Sorting] name. */
@Serializable
data class BrowseRoute(
    val title: String,
    val query: String? = null,
    val colors: String? = null,
    val sorting: String = "RELEVANCE",
    val category: String? = null,
    val live: Boolean = false,
    /** Tag searches use Wallhaven tag IDs, so they skip Pexels. */
    val wallhavenOnly: Boolean = false,
    val collectionKey: String? = null,
    val stillOnly: Boolean = false,
)

/** Carries enough to render instantly; full details load in the background. */
@Serializable
data class DetailRoute(
    val id: String,
    val imageUrl: String,
    val thumbUrl: String,
    val width: Int,
    val height: Int,
    val resolution: String,
    val category: String,
    val downloadUrl: String = "",
    val previewUrl: String = "",
    val fileType: String = "",
    val title: String = "",
)

fun Wallpaper.toDetailRoute() = DetailRoute(
    id, imageUrl, thumbUrl, width, height, resolution, category,
    downloadUrl = downloadUrl, previewUrl = previewUrl, fileType = fileType, title = title,
)

fun DetailRoute.toWallpaper() = Wallpaper(
    id = id, imageUrl = imageUrl, thumbUrl = thumbUrl, width = width, height = height,
    resolution = resolution, category = category,
    downloadUrl = downloadUrl.ifBlank { imageUrl }, previewUrl = previewUrl, fileType = fileType, title = title,
)

val TopLevelTab.route: Any
    get() = when (this) {
        TopLevelTab.HOME -> HomeRoute
        TopLevelTab.COLLECTIONS -> CollectionsRoute
        TopLevelTab.TRENDING -> TrendingRoute
        TopLevelTab.FAVORITES -> FavoritesRoute
        TopLevelTab.SETTINGS -> SettingsRoute
    }