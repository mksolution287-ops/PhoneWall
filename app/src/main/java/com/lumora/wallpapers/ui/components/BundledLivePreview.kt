package com.lumora.wallpapers.ui.components

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.view.View
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumora.wallpapers.data.model.OWN_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.PHONEWALL_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

private const val PREVIEW_FOLDER = "live_previews"

internal data class BundledLivePreview(val id: String) {
    val posterUrl: String get() = "file:///android_asset/$PREVIEW_FOLDER/$id.webp"
    val animationPath: String get() = "$PREVIEW_FOLDER/${id}_motion.webp"
}

private var bundledPreviewIds: Set<String>? = null

@Composable
internal fun rememberBundledLivePreview(wallpaper: Wallpaper): BundledLivePreview? {
    val assets = LocalContext.current.assets
    return remember(assets, wallpaper.id) {
        val id = when {
            wallpaper.id.startsWith(OWN_VIDEO_PREFIX) -> wallpaper.id.removePrefix(OWN_VIDEO_PREFIX)
            wallpaper.id.startsWith(PHONEWALL_VIDEO_PREFIX) -> wallpaper.id.removePrefix(PHONEWALL_VIDEO_PREFIX)
            else -> return@remember null
        }
        val available = bundledPreviewIds ?: try {
            assets.list(PREVIEW_FOLDER).orEmpty()
                .filter { it.endsWith("_motion.webp") }
                .map { it.removeSuffix("_motion.webp") }
                .toSet()
                .also { bundledPreviewIds = it }
        } catch (_: IOException) {
            emptySet()
        }
        if (id in available) BundledLivePreview(id) else null
    }
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
internal fun BundledLiveAnimation(preview: BundledLivePreview, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val drawable by produceState<AnimatedImageDrawable?>(null, preview.animationPath) {
        value = withContext(Dispatchers.IO) {
            try {
                val source = ImageDecoder.createSource(context.assets, preview.animationPath)
                ImageDecoder.decodeDrawable(source) as? AnimatedImageDrawable
            } catch (_: IOException) {
                null
            }
        }
    }
    val animation = drawable ?: return
    DisposableEffect(lifecycle, animation) {
        animation.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> animation.start()
                Lifecycle.Event.ON_PAUSE -> animation.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            animation.stop()
        }
    }
    AndroidView(
        factory = {
            ImageView(it).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        },
        update = { image ->
            if (image.drawable !== animation) image.setImageDrawable(animation)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !animation.isRunning) animation.start()
        },
        modifier = modifier,
    )
}
