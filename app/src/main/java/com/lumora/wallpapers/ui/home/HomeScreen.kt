package com.lumora.wallpapers.ui.home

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
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.TextButton
import com.lumora.wallpapers.ui.components.LocalGuide
import com.lumora.wallpapers.ui.components.GuideStep
import com.lumora.wallpapers.ui.components.guideTarget
import com.lumora.wallpapers.ui.common.displayTitle
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.lumora.wallpapers.R
import com.lumora.wallpapers.analytics.AppAnalytics
import com.lumora.wallpapers.analytics.Ev
import com.lumora.wallpapers.analytics.Prm
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.TopRange
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperCategory
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.withFilters
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.ui.common.UiState
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.common.metaLine
import com.lumora.wallpapers.ui.common.toUiState
import com.lumora.wallpapers.ui.components.Badge
import com.lumora.wallpapers.ui.components.ChipRow
import com.lumora.wallpapers.ui.components.ErrorState
import com.lumora.wallpapers.ui.components.PagedWallpaperGrid
import com.lumora.wallpapers.ui.components.PixabayAttribution
import com.lumora.wallpapers.ui.components.ScreenHeader
import com.lumora.wallpapers.ui.components.SearchField
import com.lumora.wallpapers.ui.components.SectionHeader
import com.lumora.wallpapers.ui.components.Skeleton
import com.lumora.wallpapers.ui.components.WallpaperImage
import com.lumora.wallpapers.ui.components.bottomScrim
import com.lumora.wallpapers.ui.navigation.BrowseRoute
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Home filter chips. `query` is a search term, `category` is a Pixabay category (Wallhaven gets
 * its keyword instead), `live` switches to video wallpapers. None of these are UI text.
 */
enum class HomeCategory(
    @StringRes val label: Int,
    val query: String? = null,
    val category: WallpaperCategory? = null,
    val live: Boolean = false,
) {
    ALL(R.string.category_all),
    LIVE(R.string.category_live, live = true),
    ABSTRACT(R.string.category_abstract, query = "abstract"),
    AMOLED(R.string.category_amoled, query = "dark minimal"),
    NATURE(R.string.category_nature, category = WallpaperCategory.NATURE),
    SPACE(R.string.category_space, query = "space"),
    MINIMAL(R.string.category_minimal, query = "minimalism"),
    CITY(R.string.category_city, query = "city"),
    CARS(R.string.category_cars, query = "cars"),
    ANIME(R.string.category_anime, query = "anime"),
    ANIMALS(R.string.category_animals, "Animals"),
    TRAVEL(R.string.category_travel, category = WallpaperCategory.TRAVEL),
    ARCHITECTURE(R.string.category_architecture, category = WallpaperCategory.BUILDINGS),
    FOOD(R.string.category_food, category = WallpaperCategory.FOOD),
    SPORTS(R.string.category_sports, category = WallpaperCategory.SPORTS),
    SCIENCE(R.string.category_science, category = WallpaperCategory.SCIENCE),
    MUSIC(R.string.category_music, category = WallpaperCategory.MUSIC),
    FASHION(R.string.category_fashion, category = WallpaperCategory.FASHION);

    fun feedQuery() = SearchQuery(
        query = query,
        category = category,
        live = live,
        stillOnly = !live,
        colors = if (this == AMOLED) "000000" else null,
        sorting = if (this == ALL || live) Sorting.DATE_ADDED else Sorting.RELEVANCE,
    )
}

data class HomeFeed(val category: HomeCategory, val pages: Flow<PagingData<Wallpaper>>)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: WallpaperRepository,
    private val savedState: SavedStateHandle,
    private val preferences: UserPreferencesRepository,
    private val analytics: AppAnalytics,
) : ViewModel() {

    private var feedJob = SupervisorJob(viewModelScope.coroutineContext[Job])
    private val _feed = MutableStateFlow(createFeed(savedState["categoryKey"] ?: HomeCategory.ALL))
    val feed: StateFlow<HomeFeed> = _feed.asStateFlow()

    private val _wallpaperOfDay = MutableStateFlow<UiState<Wallpaper>>(UiState.Loading)
    val wallpaperOfDay: StateFlow<UiState<Wallpaper>> = _wallpaperOfDay.asStateFlow()

    val favoriteIds: StateFlow<Set<String>> =
        repository.favoriteIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private fun createFeed(category: HomeCategory): HomeFeed {
        val scope = CoroutineScope(viewModelScope.coroutineContext + feedJob)
        val pages = preferences.filters.flatMapLatest { filters ->
            repository.pager(category.feedQuery().withFilters(filters))
        }.cachedIn(scope)
        return HomeFeed(category, pages)
    }

    init {
        loadWallpaperOfDay()
    }

    fun selectCategory(category: HomeCategory) {
        if (_feed.value.category == category) return
        savedState["categoryKey"] = category
        feedJob.cancel()
        feedJob = SupervisorJob(viewModelScope.coroutineContext[Job])
        _feed.value = createFeed(category)
        analytics.log(Ev.CATEGORY_OPEN, Prm.CATEGORY to category.name.lowercase(), Prm.SOURCE to "home_chip")
    }

    fun onSearch(term: String) = analytics.search(term)

    fun loadWallpaperOfDay() {
        viewModelScope.launch {
            _wallpaperOfDay.value = UiState.Loading
            val query = SearchQuery(sorting = Sorting.TOPLIST, topRange = TopRange.DAY).withFilters(preferences.filters.first())
            _wallpaperOfDay.value = repository.firstPage(query)
                .mapCatching { it.first() }
                .toUiState()
        }
    }

    fun toggleFavorite(wallpaper: Wallpaper) {
        val add = wallpaper.id !in favoriteIds.value
        analytics.favorite(wallpaper.id, add)
        viewModelScope.launch { repository.setFavorite(wallpaper, add) }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, state -> HomeViewModel(c.repository, state, c.preferences, c.analytics) }
    }
}

@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    onOpenWallpaper: (Wallpaper) -> Unit,
    onBrowse: (BrowseRoute) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val activeFeed by viewModel.feed.collectAsStateWithLifecycle()
    val feed = activeFeed.pages.collectAsLazyPagingItems()
    val gridState = rememberLazyStaggeredGridState()
    val favorites by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val category = activeFeed.category
    val wotd by viewModel.wallpaperOfDay.collectAsStateWithLifecycle()
    var search by rememberSaveable { mutableStateOf("") }
    val guide = LocalGuide.current

    val resultsTitle = stringResource(R.string.browse_results_for, search.trim())
    val feedTitle = stringResource(if (category == HomeCategory.ALL) R.string.home_fresh_drops else category.label)
    val focusManager = LocalFocusManager.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    PagedWallpaperGrid(
        wallpapers = feed,
        state = gridState,
        favoriteIds = favorites,
        onOpen = onOpenWallpaper,
        onToggleFavorite = viewModel::toggleFavorite,
        guideFirstTile = category != HomeCategory.ALL || wotd !is UiState.Success,
        emptyBody = stringResource(R.string.empty_feed_body),
        emptyAction = if (category == HomeCategory.ALL) null else {
            {
                viewModel.selectCategory(HomeCategory.ALL)
                gridState.requestScrollToItem(0)
            }
        },
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.screenPadding,
            end = Dimens.screenPadding,
            top = statusTop + Dimens.statusTop,
            bottom = contentPadding.calculateBottomPadding(),
        ),
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceMd)) {
                ScreenHeader(caption = stringResource(greetingRes()), title = stringResource(R.string.home_title))
                TextButton(onClick = { guide.go(GuideStep.SELECT); gridState.requestScrollToItem(0) }) { Text(stringResource(R.string.guide_title)) }
                PixabayAttribution()
                SearchField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = stringResource(R.string.home_search_hint),
                    onSearch = {
                        if (search.isNotBlank()) {
                            focusManager.clearFocus()
                            viewModel.onSearch(search.trim())
                            onBrowse(BrowseRoute(title = resultsTitle, query = search.trim()))
                        }
                    },
                )
                ChipRow(
                    items = HomeCategory.entries,
                    selected = category,
                    label = { stringResource(it.label) },
                    onSelect = { selected ->
                        if (selected != category) {
                            viewModel.selectCategory(selected)
                            gridState.requestScrollToItem(0)
                        }
                    },
                    contentPadding = PaddingValues(0.dp),
                )
                if (category == HomeCategory.ALL) {
                    WallpaperOfDayCard(state = wotd, onOpen = onOpenWallpaper, onRetry = viewModel::loadWallpaperOfDay)
                }
                SectionHeader(title = feedTitle)
            }
        }
    }
}

@StringRes
private fun greetingRes(): Int = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> R.string.home_greeting_morning
    in 12..16 -> R.string.home_greeting_afternoon
    else -> R.string.home_greeting_evening
}

@Composable
private fun WallpaperOfDayCard(
    state: UiState<Wallpaper>,
    onOpen: (Wallpaper) -> Unit,
    onRetry: () -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    val modifier = Modifier
        .fillMaxWidth()
        .height(Dimens.heroHeight)
    when (state) {
        UiState.Loading -> Skeleton(modifier, shape)
        is UiState.Error -> Surface(modifier, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(contentAlignment = Alignment.Center) { ErrorState(state.error, onRetry) }
        }
        is UiState.Success -> {
            val wallpaper = state.data
            Box(
                modifier
                    .clip(shape)
                    .clickable { onOpen(wallpaper) }
                    .guideTarget(GuideStep.SELECT),
            ) {
                WallpaperImage(
                    url = wallpaper.thumbUrl,
                    fallbackUrl = wallpaper.imageUrl,
                    contentDescription = stringResource(R.string.home_wotd),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(Modifier.fillMaxSize().bottomScrim(LumoraTheme.colors.imageScrim, 0.35f))
                Badge(
                    text = stringResource(R.string.home_wotd).uppercase(),
                    container = LumoraTheme.colors.glass,
                    content = LumoraTheme.colors.onImage,
                    modifier = Modifier.padding(Dimens.spaceLg),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                        Text(wallpaper.displayTitle(), style = MaterialTheme.typography.headlineSmall, color = LumoraTheme.colors.onImage)
                        Text(wallpaper.metaLine(), style = MaterialTheme.typography.bodySmall, color = LumoraTheme.colors.onImageMuted)
                    }
                    Surface(
                        onClick = { onOpen(wallpaper) },
                        modifier = Modifier.size(48.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Wallpaper, contentDescription = stringResource(R.string.cd_set_wallpaper), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
