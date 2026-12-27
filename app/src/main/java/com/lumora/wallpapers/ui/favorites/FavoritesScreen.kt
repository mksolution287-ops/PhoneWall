package com.lumora.wallpapers.ui.favorites

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.components.LiveTilePreview
import com.lumora.wallpapers.ui.components.MessageState
import com.lumora.wallpapers.ui.components.ScreenHeader
import com.lumora.wallpapers.ui.components.WallpaperCard
import com.lumora.wallpapers.ui.components.lumoraSwitchColors
import com.lumora.wallpapers.ui.components.tilePreviewUrl
import com.lumora.wallpapers.ui.theme.Dimens
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoritesViewModel(
    private val repository: WallpaperRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {

    val favorites: StateFlow<List<Wallpaper>?> =
        repository.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val shuffle: StateFlow<Boolean> = preferences.settings.map { it.shuffleFavorites }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setShuffle(enabled: Boolean) {
        viewModelScope.launch { preferences.setShuffleFavorites(enabled) }
    }

    fun remove(wallpaper: Wallpaper) {
        viewModelScope.launch { repository.setFavorite(wallpaper, favorite = false) }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, _ -> FavoritesViewModel(c.repository, c.preferences) }
    }
}

@Composable
fun FavoritesScreen(
    contentPadding: PaddingValues,
    onOpenWallpaper: (Wallpaper) -> Unit,
    onBrowse: () -> Unit,
    viewModel: FavoritesViewModel = viewModel(factory = FavoritesViewModel.Factory),
) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffle.collectAsStateWithLifecycle()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val list = favorites.orEmpty()
    val gridState = rememberLazyGridState()
    val visibleKeys by remember(gridState) {
        derivedStateOf { gridState.layoutInfo.visibleItemsInfo.map { it.key }.toSet() }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.screenPadding,
            end = Dimens.screenPadding,
            top = statusTop + Dimens.statusTop,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(bottom = Dimens.spaceSm)) {
                ScreenHeader(
                    caption = pluralStringResource(R.plurals.favorites_count, list.size, list.size),
                    title = stringResource(R.string.favorites_title),
                )
                ShuffleCard(enabled = shuffle, onToggle = viewModel::setShuffle)
            }
        }

        if (favorites != null && list.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                MessageState(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = stringResource(R.string.favorites_empty_title),
                    body = stringResource(R.string.favorites_empty_body),
                    actionText = stringResource(R.string.action_browse),
                    onAction = onBrowse,
                )
            }
        }

        items(list, key = { it.id }) { wallpaper ->
            WallpaperCard(
                wallpaper = wallpaper,
                isFavorite = true,
                onClick = { onOpenWallpaper(wallpaper) },
                onToggleFavorite = { viewModel.remove(wallpaper) },
                shape = MaterialTheme.shapes.medium,
                previewVisible = wallpaper.id in visibleKeys,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.56f)
                    .animateItem(),
            )
        }
    }
}

@Composable
private fun ShuffleCard(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.primaryContainer,
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = scheme.primary, contentColor = scheme.onPrimary, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp)) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.favorites_shuffle_title), style = MaterialTheme.typography.titleSmall, color = scheme.onBackground)
                Text(stringResource(R.string.favorites_shuffle_body), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Switch(checked = enabled, onCheckedChange = onToggle, colors = lumoraSwitchColors())
        }
    }
}
