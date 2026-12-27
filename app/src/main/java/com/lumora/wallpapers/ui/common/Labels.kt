package com.lumora.wallpapers.ui.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.ContentCategory
import com.lumora.wallpapers.data.model.MinResolution
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperTarget
import com.lumora.wallpapers.data.prefs.ThemeMode

@StringRes
fun ContentCategory.labelRes(): Int = when (this) {
    ContentCategory.GENERAL -> R.string.content_general
    ContentCategory.ANIME -> R.string.content_anime
    ContentCategory.PEOPLE -> R.string.content_people
}

@StringRes
fun MinResolution.labelRes(): Int = when (this) {
    MinResolution.ANY -> R.string.resolution_any
    MinResolution.FHD -> R.string.resolution_fhd
    MinResolution.QHD -> R.string.resolution_qhd
    MinResolution.UHD -> R.string.resolution_uhd
}

@StringRes
fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.LIGHT -> R.string.theme_light
}

@StringRes
fun WallpaperTarget.labelRes(): Int = when (this) {
    WallpaperTarget.HOME -> R.string.target_home
    WallpaperTarget.LOCK -> R.string.target_lock
    WallpaperTarget.BOTH -> R.string.target_both
}

/** Maps Wallhaven's `category` value to a localized label. */
@Composable
fun categoryLabel(apiCategory: String): String? =
    ContentCategory.entries.firstOrNull { it.name.equals(apiCategory, ignoreCase = true) }
        ?.let { stringResource(it.labelRes()) }

/** "1920x1080 · General" */
@Composable
fun Wallpaper.metaLine(): String {
    val category = categoryLabel(category)
    return if (category == null) resolution else stringResource(R.string.meta_separator, resolution, category)
}

@Composable
fun Wallpaper.displayTitle(): String {
    val label = title.trim().takeIf(String::isNotEmpty)
        ?: tags.firstOrNull { it.name.isNotBlank() }?.name?.trim()
    return label?.replaceFirstChar { it.titlecase() } ?: stringResource(
        if (isLive) R.string.wallpaper_live_generic_title else R.string.wallpaper_generic_title,
    )
}
