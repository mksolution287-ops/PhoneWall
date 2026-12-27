package com.lumora.wallpapers.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperCategory
import com.lumora.wallpapers.data.model.WallpaperSource
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.withFilters
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.components.BackTopBar
import com.lumora.wallpapers.ui.components.PagedWallpaperGrid
import com.lumora.wallpapers.ui.components.PixabayAttribution
import com.lumora.wallpapers.ui.navigation.BrowseRoute
import com.lumora.wallpapers.ui.theme.Dimens
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseViewModel(
    val route: BrowseRoute,
    private val repository: WallpaperRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {

    private val baseQuery = SearchQuery(
        query = route.query,
        colors = route.colors,
        sorting = Sorting.entries.firstOrNull { it.name == route.sorting } ?: Sorting.RELEVANCE,
        category = route.category?.let { name -> WallpaperCategory.entries.firstOrNull { it.name == name } },
        live = route.live,
        stillOnly = route.stillOnly,
        sources = if (route.wallhavenOnly) setOf(WallpaperSource.WALLHAVEN) else WallpaperSource.entries.toSet(),
        collectionKey = route.collectionKey,
    )

    val wallpapers: Flow<PagingData<Wallpaper>> = preferences.filters
        .flatMapLatest { repository.pager(baseQuery.withFilters(it)) }
        .cachedIn(viewModelScope)

    val favoriteIds: StateFlow<Set<String>> =
        repository.favoriteIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleFavorite(wallpaper: Wallpaper) {
        viewModelScope.launch { repository.setFavorite(wallpaper, wallpaper.id !in favoriteIds.value) }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, handle ->
            BrowseViewModel(handle.toRoute<BrowseRoute>(), c.repository, c.preferences)
        }
    }
}

@Composable
fun BrowseScreen(
    onBack: () -> Unit,
    onOpenWallpaper: (Wallpaper) -> Unit,
    viewModel: BrowseViewModel = viewModel(factory = BrowseViewModel.Factory),
) {
    val items = viewModel.wallpapers.collectAsLazyPagingItems()
    val favorites by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        BackTopBar(
            title = viewModel.route.title,
            onBack = onBack,
            modifier = Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.spaceMd),
        )
        if (!viewModel.route.wallhavenOnly) {
            PixabayAttribution(Modifier.padding(horizontal = Dimens.screenPadding))
        }
        PagedWallpaperGrid(
            wallpapers = items,
            favoriteIds = favorites,
            onOpen = onOpenWallpaper,
            onToggleFavorite = viewModel::toggleFavorite,
            emptyBody = stringResource(
                if (viewModel.route.collectionKey == null) R.string.empty_results_body else R.string.empty_collection_body
            ),
            contentPadding = PaddingValues(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                top = Dimens.spaceSm,
                bottom = Dimens.screenPadding + bottomInset,
            ),
        )
    }
}