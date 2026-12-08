package com.lumora.wallpapers.ui.collections

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.withFilters
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.components.Badge
import com.lumora.wallpapers.ui.components.PixabayAttribution
import com.lumora.wallpapers.ui.components.ScreenHeader
import com.lumora.wallpapers.ui.components.WallpaperImage
import com.lumora.wallpapers.ui.components.bottomScrim
import com.lumora.wallpapers.ui.navigation.BrowseRoute
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Curated sets backed by keyword searches (Wallhaven and Pixabay). `query` is an API search term. */
enum class CuratedCollection(@StringRes val title: Int, @StringRes val description: Int, val query: String) {
    AMOLED(R.string.collection_amoled_title, R.string.collection_amoled_desc, "modern"),
    NATURE(R.string.collection_nature_title, R.string.collection_nature_desc, "nature"),
    SPACE(R.string.collection_space_title, R.string.collection_space_desc, "space"),
    ANIMALS(R.string.collection_animals_title,R.string.collection_animals_desc,"animals"),
    NEON(R.string.collection_neon_title, R.string.collection_neon_desc, "neon"),
    MINIMAL(R.string.collection_minimal_title, R.string.collection_minimal_desc, "minimalism"),
    CITY(R.string.collection_city_title, R.string.collection_city_desc, "cityscape"),
    MOUNTAINS(R.string.collection_mountains_title, R.string.collection_mountains_desc, "mountains"),
    ANIME(R.string.collection_anime_title,R.string.collection_anime_desc,"anime"),
    MOVIES(R.string.collection_movies_title,R.string.collection_movies_desc,"movies"),
    CARS(R.string.collection_cars_title,R.string.collection_cars_desc,"cars"),
    SUPERHERO(R.string.collection_superhero_title,R.string.collection_superhero_desc,"superhero")
}

private val FEATURED = CuratedCollection.AMOLED

class CollectionsViewModel(
    private val repository: WallpaperRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {

    /** Up to two cover images per collection. */
    private val _covers = MutableStateFlow<Map<CuratedCollection, List<Wallpaper>>>(emptyMap())
    val covers: StateFlow<Map<CuratedCollection, List<Wallpaper>>> = _covers.asStateFlow()

    init {
        viewModelScope.launch {
            val filters = preferences.filters.first()
            // Sequential on purpose: Wallhaven allows 45 calls per minute, Pixabay 100 per minute.
            CuratedCollection.entries.forEach { collection ->
                val query = SearchQuery(
                    query = collection.query,
                    sorting = Sorting.FAVORITES,
                    collectionKey = collection.query,
                ).withFilters(filters)
                repository.firstPage(query).onSuccess { list ->
                    _covers.update { it + (collection to list.take(2)) }
                }
            }
        }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, _ -> CollectionsViewModel(c.repository, c.preferences) }
    }
}

@Composable
fun CollectionsScreen(
    contentPadding: PaddingValues,
    onBrowse: (BrowseRoute) -> Unit,
    viewModel: CollectionsViewModel = viewModel(factory = CollectionsViewModel.Factory),
) {
    val covers by viewModel.covers.collectAsStateWithLifecycle()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val titles = CuratedCollection.entries.associateWith { stringResource(it.title) }
    val open: (CuratedCollection) -> Unit = { c ->
        onBrowse(
            BrowseRoute(
                title = titles.getValue(c),
                query = c.query,
                sorting = Sorting.FAVORITES.name,
                collectionKey = c.query,       // NEW
            )
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.screenPadding,
            end = Dimens.screenPadding,
            top = statusTop + Dimens.statusTop,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
                ScreenHeader(
                    caption = stringResource(R.string.collections_subtitle),
                    title = stringResource(R.string.collections_title),
                )
                PixabayAttribution()
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            FeaturedCollectionCard(
                collection = FEATURED,
                covers = covers[FEATURED].orEmpty(),
                onClick = { open(FEATURED) },
            )
        }
        items(CuratedCollection.entries.filter { it != FEATURED }, key = { it.name }) { collection ->
            CollectionCard(
                title = titles.getValue(collection),
                description = stringResource(collection.description),
                cover = covers[collection]?.firstOrNull(),
                onClick = { open(collection) },
            )
        }
    }
}

@Composable
private fun FeaturedCollectionCard(
    collection: CuratedCollection,
    covers: List<Wallpaper>,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(shape)
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(170.dp),
        ) {
            listOf(-10f to (-36).dp, 8f to 30.dp).forEachIndexed { i, (angle, x) ->
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .offset(x = x)
                        .rotate(angle)
                        .size(74.dp, 136.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .border(1.dp, LumoraTheme.colors.onImage.copy(alpha = 0.14f), MaterialTheme.shapes.medium),
                ) {
                    WallpaperImage(url = covers.getOrNull(i)?.thumbUrl.orEmpty(), contentDescription = null, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(180.dp)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Badge(stringResource(R.string.collections_featured).uppercase())
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                Text(stringResource(collection.title), style = MaterialTheme.typography.headlineSmall, color = scheme.onBackground)
                Text(stringResource(collection.description), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CollectionCard(
    title: String,
    description: String,
    cover: Wallpaper?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(MaterialTheme.shapes.large),
        ) {
            WallpaperImage(url = cover?.thumbUrl.orEmpty(), contentDescription = null, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().bottomScrim(LumoraTheme.colors.imageScrim.copy(alpha = 0.4f), 0.6f))
        }
        Column(Modifier.padding(horizontal = Dimens.spaceXs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}