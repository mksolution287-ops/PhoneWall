package com.lumora.wallpapers.live

import android.content.Context
import android.net.Uri
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * The live wallpaper itself: plays the downloaded mp4 muted and looping behind the launcher.
 * Filter Logcat at tag "LiveService" to see whether Android bound it, whether the file exists,
 * and whether the player started.
 */
class VideoWallpaperService : WallpaperService() {

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "service created")
    }

    override fun onCreateEngine(): Engine {
        Log.d(TAG, "engine requested by the system")
        return VideoEngine()
    }

    override fun onDestroy() {
        Log.d(TAG, "service destroyed")
        super.onDestroy()
    }

    inner class VideoEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var player: ExoPlayer? = null
        private var holder: SurfaceHolder? = null
        private var visible = false

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Log.d(TAG, "engine created, isPreview=$isPreview")
            scope.launch { version.collect { load("version changed to $it") } }   // reload when a new video is applied
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            Log.d(TAG, "surface created")
            this.holder = holder
            load("surface created")
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            Log.d(TAG, "surface changed ${width}x$height")
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            Log.d(TAG, "surface destroyed")
            this.holder = null
            release("surface destroyed")
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            Log.d(TAG, "visibility changed: visible=$visible, player=${player != null}")
            this.visible = visible
            player?.playWhenReady = visible     // pause when hidden to save battery
        }

        override fun onDestroy() {
            Log.d(TAG, "engine destroyed")
            scope.cancel()
            release("engine destroyed")
            super.onDestroy()
        }

        @OptIn(UnstableApi::class)
        private fun load(reason: String) {
            val h = holder
            val file = videoFile(this@VideoWallpaperService)
            Log.d(TAG, "load ($reason): surface=${h != null}, file exists=${file.exists()}, size=${file.length()}, visible=$visible")
            if (h == null) return                       // will run again when the surface is created
            if (!file.exists() || file.length() == 0L) {
                Log.w(TAG, "no video file to play yet at ${file.absolutePath}")
                return
            }
            release("reloading")
            player = ExoPlayer.Builder(this@VideoWallpaperService).build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        val name = when (state) {
                            Player.STATE_IDLE -> "IDLE"
                            Player.STATE_BUFFERING -> "BUFFERING"
                            Player.STATE_READY -> "READY"
                            Player.STATE_ENDED -> "ENDED"
                            else -> state.toString()
                        }
                        Log.d(TAG, "player state: $name")
                    }

                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        Log.d(TAG, "video size: ${videoSize.width}x${videoSize.height}")
                    }

                    override fun onRenderedFirstFrame() {
                        Log.d(TAG, "first frame rendered")
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "playback error ${error.errorCodeName}: ${error.message}", error)
                    }
                })
                setVideoSurfaceHolder(h)
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                playWhenReady = visible
            }
            Log.d(TAG, "player started")
        }

        private fun release(reason: String) {
            if (player != null) Log.d(TAG, "releasing player ($reason)")
            player?.release()
            player = null
        }
    }

    companion object {
        private const val TAG = "LiveService"

        val version = MutableStateFlow(0)
        fun videoFile(context: Context) = File(context.filesDir, "live_wallpaper.mp4")
    }
}