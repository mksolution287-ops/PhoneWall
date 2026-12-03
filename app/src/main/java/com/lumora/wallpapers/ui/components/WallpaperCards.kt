package com.lumora.wallpapers.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.VideoFrameDecoder
import coil3.video.videoFrameMillis
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme

private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v")

private fun String.isVideoUrl(): Boolean =
    substringBefore('?').substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

/**
 * Image source for [WallpaperImage]. A plain URL for pictures. For a video URL (a live wallpaper
 * with no poster image) it asks Coil to decode one frame of the clip, using the video decoder
 * explicitly so it works whatever the app-wide ImageLoader is configured with.
 */
@Composable
private fun rememberImageModel(url: String): Any {
    if (!url.isVideoUrl()) return url
    val context = LocalContext.current
    return remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .decoderFactory(VideoFrameDecoder.Factory())
            .videoFrameMillis(1_000)   // 1 s in, to skip the black first frame many clips start with
            .build()
    }
}

/**
 * Shows [url] (a small thumbnail) immediately. When [fullUrl] is given, the full-size image is
 * layered on top and fades in, so large cards stay sharp instead of showing an upscaled thumb.
 * Coil downsamples the full image to the view's size, so memory stays bounded.
 * Either URL may point at a video; a frame of it is shown.
 */
@Composable
fun WallpaperImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fullUrl: String? = null,
) {
    Box(modifier.background(LumoraTheme.colors.surfaceHigh)) {
        AsyncImage(
            model = rememberImageModel(url),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.matchParentSize(),
        )
        if (fullUrl != null && fullUrl != url) {
            AsyncImage(
                model = rememberImageModel(fullUrl),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** Fades the bottom of an image into the scrim colour so overlaid text stays legible. */
fun Modifier.bottomScrim(color: Color, startFraction: Float = 0.4f) = this.background(
    Brush.verticalGradient(startFraction to Color.Transparent, 1f to color),
)

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LumoraTheme.colors.onImage,
    size: Dp = 36.dp,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(maxOf(size, Dimens.touchTarget)),
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Transparent),
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(MaterialTheme.shapes.small)
                .background(LumoraTheme.colors.glass),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size / 2))
        }
    }
}

@Composable
fun FavoriteButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    GlassIconButton(
        icon = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        contentDescription = stringResource(if (isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add),
        onClick = onToggle,
        tint = if (isFavorite) LumoraTheme.colors.favorite else LumoraTheme.colors.onImage,
        modifier = modifier,
        size = size,
    )
}

/** A wallpaper tile: image, optional label, favourite toggle, and a play badge for live wallpapers. */
@Composable
fun WallpaperCard(
    wallpaper: Wallpaper,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    shape: Shape = MaterialTheme.shapes.large,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        WallpaperImage(
            url = wallpaper.thumbUrl,
            contentDescription = stringResource(R.string.cd_wallpaper, wallpaper.resolution),
            modifier = Modifier.fillMaxSize(),
        )
        // Live wallpapers play inside the tile, over the still thumbnail.
        val tilePreview = wallpaper.tilePreviewUrl
        if (wallpaper.isLive) {
            LaunchedEffect(wallpaper.id) {
                Log.d("LiveTile", "${wallpaper.id} tilePreview=$tilePreview download=${wallpaper.downloadUrl} preview=${wallpaper.previewUrl}")
            }
        }
        tilePreview?.let { LiveTilePreview(url = it, modifier = Modifier.fillMaxSize()) }
        if (label != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .bottomScrim(LumoraTheme.colors.imageScrim, startFraction = 0.55f),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = LumoraTheme.colors.onImage,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(Dimens.spaceMd),
            )
        }
        if (wallpaper.isLive) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(Dimens.spaceSm)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(LumoraTheme.colors.glass),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = LumoraTheme.colors.onImage, modifier = Modifier.size(18.dp))
            }
        }
        FavoriteButton(
            isFavorite = isFavorite,
            onToggle = onToggleFavorite,
            modifier = Modifier.align(Alignment.TopEnd).padding(Dimens.spaceXs),
        )
        overlay()
    }
}

/** Small pill badge (e.g. "4K", "Featured"). */
@Composable
fun Badge(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = MaterialTheme.colorScheme.onPrimary,
    leading: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(container)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = content, modifier = Modifier.size(12.dp))
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = content)
    }
}

@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}