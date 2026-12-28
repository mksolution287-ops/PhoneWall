package com.lumora.wallpapers.ui.trending

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.lumora.wallpapers.ads.LocalAds
import com.lumora.wallpapers.ads.NativeAdSize
import com.lumora.wallpapers.ads.NativeAdSlot
import androidx.compose.runtime.collectAsState
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.TopRange
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.withFilters
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.ui.common.asAppError
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.common.metaLine
import com.lumora.wallpapers.ui.common.displayTitle
import com.lumora.wallpapers.ui.components.Badge
import com.lumora.wallpapers.ui.components.ChipRow
import com.lumora.wallpapers.ui.components.ErrorState
import com.lumora.wallpapers.ui.components.FavoriteButton
import com.lumora.wallpapers.ui.components.PixabayAttribution
import com.lumora.wallpapers.ui.components.ScreenHeader
import com.lumora.wallpapers.ui.components.Skeleton
import com.lumora.wallpapers.ui.components.WallpaperImage
import com.lumora.wallpapers.ui.components.bottomScrim
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TrendingRange(@StringRes val label: Int, val topRange: TopRange) {
    TODAY(R.string.trending_today, TopRange.DAY),
    WEEK(R.string.trending_week, TopRange.WEEK),
    MONTH(R.string.trending_month, TopRange.MONTH),
    YEAR(R.string.trending_year, TopRange.YEAR),
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrendingViewModel(
    private val repository: WallpaperRepository,
    private val savedState: SavedStateHandle,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {

    data class Feed(val range: TrendingRange, val pages: Flow<PagingData<Wallpaper>>)
    private var feedJob = SupervisorJob(viewModelScope.coroutineContext[Job])
    private val currentFeed = MutableStateFlow(createFeed(savedState["rangeKey"] ?: TrendingRange.TODAY))
    val feed = currentFeed.asStateFlow()

    val favoriteIds: StateFlow<Set<String>> =
        repository.favoriteIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private fun createFeed(range: TrendingRange): Feed {
        val scope = CoroutineScope(viewModelScope.coroutineContext + feedJob)
        return Feed(range, preferences.filters.flatMapLatest { filters ->
            repository.pager(SearchQuery(sorting = Sorting.TOPLIST, topRange = range.topRange).withFilters(filters))
        }.cachedIn(scope))
    }

    fun selectRange(range: TrendingRange) {
        if (currentFeed.value.range == range) return
        savedState["rangeKey"] = range
        feedJob.cancel()
        feedJob = SupervisorJob(viewModelScope.coroutineContext[Job])
        currentFeed.value = createFeed(range)
    }

    fun toggleFavorite(wallpaper: Wallpaper) {
        viewModelScope.launch { repository.setFavorite(wallpaper, wallpaper.id !in favoriteIds.value) }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, state -> TrendingViewModel(c.repository, state, c.preferences) }
    }
}

@Composable
fun TrendingScreen(
    contentPadding: PaddingValues,
    onOpenWallpaper: (Wallpaper) -> Unit,
    viewModel: TrendingViewModel = viewModel(factory = TrendingViewModel.Factory),
) {
    val activeFeed by viewModel.feed.collectAsStateWithLifecycle()
    val trending = activeFeed.pages.collectAsLazyPagingItems()
    val favorites by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val range = activeFeed.range
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()
    val ads = LocalAds.current
    val config = ads?.config?.collectAsState()?.value
    val ready = ads?.ready?.collectAsState()?.value == true
    val adSizes = if (ready && config?.adsEnabled == true) listOfNotNull(
        NativeAdSize.STANDARD.takeIf { config.nativeStandardEnabled },
        NativeAdSize.LARGE.takeIf { config.nativeLargeEnabled },
    ) else emptyList()
    val every = (config?.nativeEveryNItems ?: 8L).coerceIn(2L, Int.MAX_VALUE.toLong() - 1).toInt()
    val adCount = if (adSizes.isNotEmpty() && trending.itemCount > 0) (trending.itemCount - 1) / every else 0
    fun isAd(position: Int) = adCount > 0 && position % (every + 1) == every
    fun wallpaperIndex(position: Int) = if (adCount == 0) position else position - position / (every + 1)


    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.screenPadding,
            end = Dimens.screenPadding,
            top = statusTop + Dimens.statusTop,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceLg), modifier = Modifier.padding(bottom = Dimens.spaceSm)) {
                ScreenHeader(caption = stringResource(R.string.trending_subtitle), title = stringResource(R.string.trending_title))
                PixabayAttribution()
                ChipRow(
                    items = TrendingRange.entries,
                    selected = range,
                    label = { stringResource(it.label) },
                    onSelect = { selected ->
                        if (selected != range) {
                            viewModel.selectRange(selected)
                            listState.requestScrollToItem(0)
                        }
                    },
                    contentPadding = PaddingValues(0.dp),
                )
            }
        }

        if (trending.itemCount == 0) {
            when (val refresh = trending.loadState.refresh) {
                is LoadState.Loading -> {
                    item { Skeleton(Modifier.fillMaxWidth().height(236.dp), MaterialTheme.shapes.extraLarge) }
                    items(4) { Skeleton(Modifier.fillMaxWidth().height(76.dp), MaterialTheme.shapes.large) }
                }
                is LoadState.Error -> item { ErrorState(refresh.error.asAppError(), onRetry = trending::retry) }
                else -> Unit
            }
        }

        items(
            count = trending.itemCount + adCount,
            key = { position ->
                if (isAd(position)) "trending-ad-$position"
                else {
                    val index = wallpaperIndex(position)
                    trending.peek(index)?.id?.let { "trending-wallpaper-$it" } ?: "trending-placeholder-$index"
                }
            },
            contentType = { position -> if (isAd(position)) "native-ad" else "wallpaper" },
        ) { position ->
            if (isAd(position)) {
                NativeAdSlot(size = adSizes[position / (every + 1) % adSizes.size])
                return@items
            }
            val index = wallpaperIndex(position)
            val wallpaper = trending[index] ?: return@items
            val isFavorite = wallpaper.id in favorites
            if (index == 0) {
                TopTrendingCard(wallpaper, onOpen = { onOpenWallpaper(wallpaper) })
            } else {
                TrendingRow(
                    rank = index + 1,
                    wallpaper = wallpaper,
                    isFavorite = isFavorite,
                    onOpen = { onOpenWallpaper(wallpaper) },
                    onToggleFavorite = { viewModel.toggleFavorite(wallpaper) },
                )
            }
        }

        when (val append = trending.loadState.append) {
            is LoadState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(Dimens.spaceLg), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
            }
            is LoadState.Error -> item {
                ErrorState(append.error.asAppError(), onRetry = trending::retry)
            }
            is LoadState.NotLoading -> Unit
        }
    }
}

@Composable
private fun TopTrendingCard(wallpaper: Wallpaper, onOpen: () -> Unit) {
    val onImage = LumoraTheme.colors.onImage
    Box(
        Modifier
            .fillMaxWidth()
            .height(236.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onOpen),
    ) {
        WallpaperImage(
            url = wallpaper.thumbUrl,
            fallbackUrl = wallpaper.imageUrl,
            contentDescription = stringResource(R.string.cd_wallpaper, wallpaper.resolution),
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().bottomScrim(LumoraTheme.colors.imageScrim, 0.4f))
        Text(
            text = stringResource(R.string.trending_rank, 1),
            style = MaterialTheme.typography.displaySmall,
            color = onImage,
            modifier = Modifier.padding(Dimens.spaceLg),
        )
        Badge(
            text = stringResource(R.string.trending_hot),
            leading = Icons.AutoMirrored.Filled.TrendingUp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Dimens.spaceLg),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                Text(wallpaper.displayTitle(), style = MaterialTheme.typography.headlineSmall, color = onImage)
                Text(wallpaper.metaLine(), style = MaterialTheme.typography.bodySmall, color = LumoraTheme.colors.onImageMuted)
            }
            Button(
                onClick = onOpen,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = onImage, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) {
                Text(stringResource(R.string.trending_set_now), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TrendingRow(
    rank: Int,
    wallpaper: Wallpaper,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.trending_rank, rank),
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.width(36.dp),
            )
            WallpaperImage(
                url = wallpaper.smallThumbUrl,
                fallbackUrl = wallpaper.thumbUrl,
                backupUrl = wallpaper.imageUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(wallpaper.displayTitle(), style = MaterialTheme.typography.titleSmall, color = scheme.onBackground)
                Text(wallpaper.metaLine(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            FavoriteButton(isFavorite = isFavorite, onToggle = onToggleFavorite)
        }
    }
}