package com.lumora.wallpapers.ui.components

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
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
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
    fallbackUrl: String? = null,
    backupUrl: String? = null,
    allowRetry: Boolean = false,
    onUnavailable: (() -> Unit)? = null,
) {
    val candidates = remember(url, fallbackUrl, backupUrl, fullUrl) {
        listOfNotNull(url, fallbackUrl, backupUrl, fullUrl).filter(String::isNotBlank).distinct()
    }
    var retry by remember(candidates) { mutableIntStateOf(0) }
    var candidateIndex by remember(candidates, retry) { mutableIntStateOf(0) }
    var loaded by remember(candidates, retry) { mutableStateOf(false) }
    var failed by remember(candidates, retry) { mutableStateOf(false) }
    val current = candidates.getOrNull(candidateIndex)
    Box(modifier.background(LumoraTheme.colors.surfaceHigh)) {
        if (current != null) {
            key(current, retry) {
                AsyncImage(
                    model = rememberImageModel(current),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.matchParentSize(),
                    onState = { state ->
                        when (state) {
                            is AsyncImagePainter.State.Success -> loaded = true
                            is AsyncImagePainter.State.Error -> {
                                if (candidateIndex < candidates.lastIndex) candidateIndex++
                                else { failed = true; onUnavailable?.invoke() }
                            }
                            else -> Unit
                        }
                    },
                )
            }
            if (loaded && !fullUrl.isNullOrBlank() && fullUrl != current) {
                AsyncImage(
                    model = rememberImageModel(fullUrl),
                    contentDescription = null,
                    contentScale = contentScale,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        if (current != null && !loaded && !failed) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(26.dp),
                color = LumoraTheme.colors.onImage.copy(alpha = 0.85f),
                strokeWidth = 2.dp,
            )
        }
        if (failed) {
            if (allowRetry) {
                TextButton(onClick = { retry++ }, modifier = Modifier.align(Alignment.Center)) {
                    Text(stringResource(R.string.action_retry))
                }
            } else {
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = stringResource(R.string.wallpaper_media_unavailable),
                    modifier = Modifier.align(Alignment.Center).size(28.dp),
                    tint = LumoraTheme.colors.onImage.copy(alpha = 0.75f),
                )
            }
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
    previewVisible: Boolean = true,
    onUnavailable: (() -> Unit)? = null,
) {
    val description = stringResource(
        if (wallpaper.isLive) R.string.cd_live_wallpaper else R.string.cd_wallpaper,
        wallpaper.resolution,
    )
    Box(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        val bundled = rememberBundledLivePreview(wallpaper)
        val clip = wallpaper.tilePreviewUrl
        var posterFailed by remember(wallpaper.id) { mutableStateOf(false) }
        var clipFailed by remember(wallpaper.id) { mutableStateOf(false) }
        WallpaperImage(
            url = bundled?.posterUrl ?: wallpaper.thumbUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            fallbackUrl = if (bundled != null) wallpaper.thumbUrl else wallpaper.imageUrl,
            backupUrl = wallpaper.downloadUrl.takeUnless { wallpaper.isLive },
            allowRetry = onUnavailable == null,
            onUnavailable = if (bundled == null) {{
                posterFailed = true
                if (!wallpaper.isLive || clip == null || clipFailed) onUnavailable?.invoke()
            }} else null,
        )
        if (bundled != null && previewVisible && android.os.Build.VERSION.SDK_INT >= 28) {
            BundledLiveAnimation(bundled, Modifier.fillMaxSize())
        } else if (clip != null && (bundled == null || android.os.Build.VERSION.SDK_INT < 28)) {
            LiveTilePreview(clip, Modifier.fillMaxSize(), wallpaper.fileType, previewVisible) {
                clipFailed = true
                if (posterFailed) onUnavailable?.invoke()
            }
        }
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
