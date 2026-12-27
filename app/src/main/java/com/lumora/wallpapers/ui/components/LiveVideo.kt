package com.lumora.wallpapers.ui.components

import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache
import android.view.LayoutInflater
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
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
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "LiveTile"

private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v")

private fun String.isVideoUrl(): Boolean =
    substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

/** True when this is a live wallpaper whose real video file URL is known (not just the poster). */
val Wallpaper.hasVideoFile: Boolean
    get() = isLive && fileExtension.lowercase() in VIDEO_EXTENSIONS

/** The clip to play inside a grid tile: the small preview rendition if there is one, else the full video. */
val Wallpaper.tilePreviewUrl: String?
    get() {
        if (!isLive) return null
        val candidate = previewUrl.ifBlank { if (hasVideoFile) downloadUrl else "" }
        return candidate.takeIf(String::isNotBlank)
    }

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
fun LiveVideo(
    url: String,
    modifier: Modifier = Modifier,
    textureView: Boolean = false,
    mimeType: String? = null,
    onPlaybackError: (() -> Unit)? = null,
    onFirstFrame: (() -> Unit)? = null,
    onPreviewFrame: ((Bitmap) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var bypassCache by remember(url) { mutableStateOf(false) }
    val frameView = remember(url) { AtomicReference<PlayerView?>() }
    val exo = remember(url, bypassCache) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(LiveVideoCache.mediaSourceFactory(context, bypassCache))   // shared disk cache
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        onFirstFrame?.invoke()
                        if (onPreviewFrame != null) {
                            val surface = frameView.get()?.videoSurfaceView as? TextureView ?: return
                            surface.postOnAnimation {
                                if (surface.isAvailable && surface.width > 0 && surface.height > 0) {
                                    val height = (160 * surface.height.toFloat() / surface.width).toInt().coerceIn(1, 320)
                                    surface.getBitmap(160, height)?.let(onPreviewFrame)
                                }
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "playback error ${error.errorCodeName} for $url", error)
                        if (!bypassCache && error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED) {
                            bypassCache = true
                        } else {
                            onPlaybackError?.invoke()
                        }
                    }
                })
                val path = url.substringBefore('?').substringBefore('#')
                val inferredMime = mimeType?.takeIf { it.startsWith("video/") }
                    ?: if (path.endsWith("/video") || path.endsWith("/preview")) MimeTypes.VIDEO_MP4 else null
                val item = MediaItem.Builder().setUri(url).apply { inferredMime?.let { setMimeType(it) } }.build()
                setMediaItem(item)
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
        update = {
            it.player = exo
            frameView.set(it)
        },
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
    @Volatile var failed = false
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
fun LiveTilePreview(
    url: String,
    modifier: Modifier = Modifier,
    mimeType: String? = null,
    visible: Boolean = true,
    onUnavailable: (() -> Unit)? = null,
) {
    val holder = remember(url) { SlotHolder() }
    var playing by remember(url) { mutableStateOf(false) }
    var firstFrame by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url, visible) {
        if (!visible) return@LaunchedEffect
        delay(TILE_START_DELAY_MS)
        try {
            while (!holder.held && !holder.failed) {
                if (LivePreviewSlots.tryAcquire()) {
                    holder.held = true
                    firstFrame = false
                    playing = true
                    Log.d(TAG, "tile playing: $url")
                } else {
                    delay(TILE_RETRY_MS)
                }
            }
            if (holder.held) kotlinx.coroutines.awaitCancellation()
        } finally {
            if (holder.held) {
                holder.held = false
                LivePreviewSlots.release()
            }
            playing = false
        }
    }

    var frame by remember(url) { mutableStateOf(PreviewFrames.get(url)) }
    Box(modifier) {
        frame?.let { bitmap ->
            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (visible && playing) {
            LiveVideo(
                url = url,
                modifier = Modifier.fillMaxSize().alpha(if (firstFrame) 1f else 0f),
                textureView = true,
                mimeType = mimeType,
                onFirstFrame = { firstFrame = true },
                onPreviewFrame = { bitmap ->
                    PreviewFrames.put(url, bitmap)
                    frame = bitmap
                },
                onPlaybackError = {
                    holder.failed = true
                    onUnavailable?.invoke()
                    playing = false
                    if (holder.held) {
                        holder.held = false
                        LivePreviewSlots.release()
                    }
                },
            )
        }
    }
}

private object PreviewFrames : LruCache<String, Bitmap>(6 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
}
