package com.lumora.wallpapers.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import com.lumora.wallpapers.BuildConfig
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperSource
import com.lumora.wallpapers.ui.theme.Dimens

/** True when a Pexels key is configured, i.e. feeds may contain Pexels photos. */
val pixabayEnabled: Boolean get() = BuildConfig.PIXABAY_API_KEY.isNotBlank()

/**
 * Pexels' guidelines ask for a prominent link to Pexels wherever its photos appear.
 * Shown under the header of every mixed feed.
 */
@Composable
fun PixabayAttribution(modifier: Modifier = Modifier) {
    if (!pixabayEnabled) return
    val uriHandler = LocalUriHandler.current
    val url = stringResource(R.string.pixabay_url)
    Text(
        text = stringResource(R.string.pixabay_attribution),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
        modifier = modifier
            .clickable(role = Role.Button) { uriHandler.safeOpen(url) }
            .padding(vertical = Dimens.spaceXs),
    )
}


/**
 * Credit line for one wallpaper: "Photo by Jane on Pexels" (links to the photo page, as Pexels asks)
 * or "by uploader" for Wallhaven. Null when there's nobody to credit yet.
 */
@Composable
fun WallpaperCredit(
    wallpaper: Wallpaper,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val name = wallpaper.uploader ?: return
    val uriHandler = LocalUriHandler.current
    val pixabayUrl = stringResource(R.string.pixabay_url)
    when (wallpaper.source) {

        WallpaperSource.PIXABAY -> Text(
            text = stringResource(
                if (wallpaper.isLive) R.string.detail_video_by_pixabay else R.string.detail_photo_by_pixabay,
                name,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            textDecoration = TextDecoration.Underline,
            modifier = modifier.clickable(role = Role.Button) {
                uriHandler.safeOpen(wallpaper.pageUrl.ifBlank { pixabayUrl })
            },
        )

        WallpaperSource.WALLHAVEN, WallpaperSource.OWN, WallpaperSource.WALLI, WallpaperSource.PHONEWALL -> Text(
            text = stringResource(R.string.detail_uploader, name),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = modifier,
        )
    }
}

fun UriHandler.safeOpen(url: String) {
    try {
        openUri(url)
    } catch (_: Exception) {
        // No browser available; nothing sensible to do.
    }
}
