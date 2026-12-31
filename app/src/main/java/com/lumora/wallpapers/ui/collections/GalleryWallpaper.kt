package com.lumora.wallpapers.ui.collections

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumora.wallpapers.R
import com.lumora.wallpapers.ui.navigation.DetailRoute
import com.lumora.wallpapers.ui.theme.Dimens

private const val GALLERY_ID_PREFIX = "gallery_"

/** True for ids of photos picked from the device, which have no server data. */
fun isGalleryId(id: String) = id.startsWith(GALLERY_ID_PREFIX)

private fun galleryDetailRoute(uri: String, title: String) = DetailRoute(
    id = GALLERY_ID_PREFIX + uri.hashCode(),
    imageUrl = uri,
    thumbUrl = uri,
    width = 0,
    height = 0,
    resolution = "",
    category = "",
    downloadUrl = uri,
    title = title,
)

@Composable
fun GalleryWallpaperCard(onPicked: (DetailRoute) -> Unit) {
    val title = stringResource(R.string.gallery_photo_title)
    // The system photo picker needs no storage permission.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(galleryDetailRoute(uri.toString(), title))
    }

    OutlinedButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Icon(Icons.Outlined.Wallpaper, contentDescription = null)
        Text(stringResource(R.string.gallery_set_wallpaper), Modifier.padding(start = Dimens.spaceSm))
    }
}