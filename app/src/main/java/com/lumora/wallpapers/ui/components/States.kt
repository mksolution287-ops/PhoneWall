package com.lumora.wallpapers.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.layout.height
import com.lumora.wallpapers.data.model.WallpaperSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.lumora.wallpapers.R
import com.lumora.wallpapers.ads.LocalAds
import com.lumora.wallpapers.ads.NativeAdSize
import com.lumora.wallpapers.ads.NativeAdSlot
import com.lumora.wallpapers.data.model.AppError
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.ui.common.asAppError
import com.lumora.wallpapers.ui.common.messageRes
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme

@Composable
fun Skeleton(modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.large) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Box(
        modifier
            .clip(shape)
            .alpha(alpha)
            .background(LumoraTheme.colors.surfaceHigh),
    )
}

@Composable
fun MessageState(
    icon: ImageVector,
    title: String,
    body: String? = null,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spaceXxl, horizontal = Dimens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spaceMd),
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        if (body != null) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (actionText != null && onAction != null) {
            PrimaryButton(text = actionText, onClick = onAction, trailingIcon = null)
        }
    }
}

@Composable
fun ErrorState(error: AppError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    MessageState(
        icon = Icons.Outlined.CloudOff,
        title = stringResource(error.messageRes()),
        actionText = stringResource(R.string.action_retry),
        onAction = onRetry,
        modifier = modifier,
    )
}

/** Placeholder shapes while the first page loads. */
private val skeletonRatios = listOf(0.56f, 0.75f, 0.75f, 0.56f)

private fun skeletonRatio(index: Int): Float = skeletonRatios[index % skeletonRatios.size]

/**
 * Tiles take the wallpaper's real shape, so nothing is cropped or zoomed. Extremes are clamped
 * (very tall phone shots / ultra-wide panoramas) to keep the grid tidy.
 */
fun Wallpaper.tileRatio(): Float = aspectRatio.coerceIn(MIN_TILE_RATIO, MAX_TILE_RATIO)

private const val MIN_TILE_RATIO = 0.46f
private const val MAX_TILE_RATIO = 1.78f

/**
 * Native ads are mixed into the feed as full-width rows. Frequency and which sizes are allowed
 * come from Remote Config (native_every_n_items, native_*_enabled); standard and large alternate.
 * Set [showNativeAds] = false for screens that must stay ad-free (e.g. Favorites).
 */

@Composable
fun PagedWallpaperGrid(
    wallpapers: LazyPagingItems<Wallpaper>,
    favoriteIds: Set<String>,
    onOpen: (Wallpaper) -> Unit,
    onToggleFavorite: (Wallpaper) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(Dimens.screenPadding),
    showNativeAds: Boolean = true,
    guideFirstTile: Boolean = true,
    emptyBody: String = stringResource(R.string.empty_results_body),
    emptyAction: (() -> Unit)? = null,
    header: (LazyStaggeredGridScope.() -> Unit)? = null,
) {
    // --- native ad plan from Remote Config ---
    val ads = LocalAds.current
    val adConfig = ads?.config?.collectAsState()?.value
    val adsReady = ads?.ready?.collectAsState()?.value ?: false
    val adTypes = if (showNativeAds && adConfig != null && adsReady && adConfig.adsEnabled) {
        listOfNotNull(
            NativeAdSize.STANDARD.takeIf { adConfig.nativeStandardEnabled },
            NativeAdSize.LARGE.takeIf { adConfig.nativeLargeEnabled },
        )
    } else emptyList()
    val every = (adConfig?.nativeEveryNItems ?: 0L).toInt().coerceAtLeast(2)
    val adsActive = adTypes.isNotEmpty()
    val unavailable = remember(wallpapers) { mutableStateMapOf<String, Boolean>() }

    val visibleKeys by remember(state) {
        derivedStateOf { state.layoutInfo.visibleItemsInfo.map { it.key }.toSet() }
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        state = state,
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gridGap),
        verticalItemSpacing = Dimens.gridGap,
    ) {
        header?.invoke(this)

        val refresh = wallpapers.loadState.refresh
        if (wallpapers.itemCount == 0) {
            when (refresh) {
                is LoadState.Loading -> {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Text(
                            stringResource(R.string.loading_wallpapers),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = Dimens.spaceSm),
                        )
                    }
                    items(count = 6) { index ->
                        Skeleton(Modifier.fillMaxWidth().aspectRatio(skeletonRatio(index)))
                    }
                }
                is LoadState.Error -> item(span = StaggeredGridItemSpan.FullLine) {
                    ErrorState(refresh.error.asAppError(), onRetry = wallpapers::retry)
                }
                is LoadState.NotLoading -> if (wallpapers.loadState.append.endOfPaginationReached) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        MessageState(
                            icon = Icons.Outlined.ImageSearch,
                            title = stringResource(R.string.empty_results_title),
                            body = emptyBody,
                            actionText = if (emptyAction != null) stringResource(R.string.action_show_all_wallpapers) else null,
                            onAction = emptyAction,
                        )
                    }
                }
            }
        }

        // One ad after every `every` wallpapers, never trailing at the very end of the list.
        val count = wallpapers.itemCount
        val total = if (adsActive && count > 0) count + (count - 1) / every else count
        val isAd: (Int) -> Boolean = { pos -> adsActive && pos % (every + 1) == every }

        items(
            count = total,
            key = { pos ->
                if (isAd(pos)) "native-ad-$pos"
                else {
                    val wallpaperIndex = if (adsActive) pos - pos / (every + 1) else pos
                    wallpapers.peek(wallpaperIndex)?.let { "wallpaper-${it.id}" } ?: "wallpaper-loading-$wallpaperIndex"
                }
            },
            span = { pos -> if (isAd(pos)) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane },
            contentType = { pos -> if (isAd(pos)) "native_ad" else "wallpaper" },
        ) { pos ->
            if (isAd(pos)) {
                val adNumber = pos / (every + 1)
                NativeAdSlot(
                    size = adTypes[adNumber % adTypes.size],
                    modifier = Modifier.padding(vertical = Dimens.spaceXs),
                )
            } else {
                val wallpaperIndex = if (adsActive) pos - pos / (every + 1) else pos
                val wallpaper = wallpapers[wallpaperIndex]
                if (wallpaper != null && unavailable[wallpaper.id] != true) {
                    WallpaperCard(
                        wallpaper = wallpaper,
                        isFavorite = wallpaper.id in favoriteIds,
                        onClick = { onOpen(wallpaper) },
                        onToggleFavorite = { onToggleFavorite(wallpaper) },
                        modifier = Modifier.fillMaxWidth().aspectRatio(wallpaper.tileRatio()).then(if (guideFirstTile && wallpaperIndex == 0) Modifier.guideTarget(GuideStep.SELECT) else Modifier),
                        previewVisible = "wallpaper-${wallpaper.id}" in visibleKeys,
                        onUnavailable = if (wallpaper.source == WallpaperSource.PHONEWALL) { { unavailable[wallpaper.id] = true } } else null,
                    )
                }
            }
        }

        when (val append = wallpapers.loadState.append) {
            is LoadState.Loading -> item(span = StaggeredGridItemSpan.FullLine) {
                Box(Modifier.fillMaxWidth().padding(Dimens.spaceLg), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
            }
            is LoadState.Error -> item(span = StaggeredGridItemSpan.FullLine) {
                ErrorState(append.error.asAppError(), onRetry = wallpapers::retry)
            }
            else -> Unit
        }
    }
}
