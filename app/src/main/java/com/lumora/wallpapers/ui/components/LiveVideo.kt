package com.lumora.wallpapers.ui.components

import android.util.Log
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.Wallpaper
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "LiveTile"

private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v")

private fun String.isVideoUrl(): Boolean =
    substringBefore('?').substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

/** True when this is a live wallpaper whose real video file URL is known (not just the poster). */
val Wallpaper.hasVideoFile: Boolean
    get() = isLive && fileExtension.lowercase() in VIDEO_EXTENSIONS

/** The clip to play inside a grid tile: the small preview rendition if there is one, else the full video. */
val Wallpaper.tilePreviewUrl: String?
    get() = if (!isLive) null else previewUrl.ifBlank { downloadUrl }.takeIf { it.isVideoUrl() }

/**
 * Muted, looping, full-bleed video. Pauses when the screen goes to the background and releases
 * the player when it leaves the composition. Draw the poster image underneath it so there is
 * something to see while the first frames buffer.
 *
 * [textureView] = true renders on a TextureView, which scrolls cleanly inside lazy grids and
 * lets Compose content draw over it. Use it for tiles; the default SurfaceView is fine full-screen.
 */
@OptIn(UnstableApi::class)
@Composable
fun LiveVideo(url: String, modifier: Modifier = Modifier, textureView: Boolean = false) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val exo = remember(url) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(LiveVideoCache.mediaSourceFactory(context))   // shared disk cache
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "playback error ${error.errorCodeName} for $url", error)
                    }
                })
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(exo, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> exo.pause()
                Lifecycle.Event.ON_RESUME -> exo.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exo.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            val view = if (textureView) {
                LayoutInflater.from(ctx).inflate(R.layout.live_player_texture, null) as PlayerView
            } else {
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM   // fill the area, crop the sides
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            }
            view.player = exo
            view
        },
        update = { it.player = exo },
        modifier = modifier,
    )
}

/** How many grid tiles may play video at once. Phones have only a few hardware decoders. */
private object LivePreviewSlots {
    private const val MAX = 3
    private val active = AtomicInteger(0)

    fun tryAcquire(): Boolean {
        while (true) {
            val current = active.get()
            if (current >= MAX) return false
            if (active.compareAndSet(current, current + 1)) return true
        }
    }

    fun release() {
        active.decrementAndGet()
    }
}

private class SlotHolder {
    @Volatile var held = false
}

private const val TILE_START_DELAY_MS = 400L
private const val TILE_RETRY_MS = 1_000L

/**
 * Plays [url] inside a grid tile, but only while the tile is on screen, only after it has been
 * visible for a moment (so fast flings don't start a player per tile), and only for a few tiles
 * at a time. Tiles that don't get a slot keep showing their still thumbnail and retry as others
 * scroll away.
 */
@Composable
fun LiveTilePreview(url: String, modifier: Modifier = Modifier) {
    val holder = remember(url) { SlotHolder() }
    var playing by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        delay(TILE_START_DELAY_MS)
        while (!holder.held) {
            if (LivePreviewSlots.tryAcquire()) {
                Log.d(TAG, "tile playing: $url")
                holder.held = true
                playing = true
            } else {
                delay(TILE_RETRY_MS)
            }
        }
    }
    DisposableEffect(url) {
        onDispose {
            if (holder.held) {
                holder.held = false
                LivePreviewSlots.release()
            }
        }
    }

    if (playing) LiveVideo(url = url, modifier = modifier, textureView = true)
}