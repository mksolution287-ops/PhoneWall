package com.lumora.wallpapers.live

import android.content.Context
import android.net.Uri
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class VideoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = VideoEngine()

    inner class VideoEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var player: ExoPlayer? = null
        private var holder: SurfaceHolder? = null
        private var visible = false

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            scope.launch { version.collect { load() } }   // reload when a new video is applied
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            this.holder = holder
            load()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            this.holder = null
            release()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            player?.playWhenReady = visible     // pause when hidden to save battery
        }

        override fun onDestroy() {
            scope.cancel()
            release()
            super.onDestroy()
        }

        @OptIn(UnstableApi::class)
        private fun load() {
            val h = holder ?: return
            val file = videoFile(this@VideoWallpaperService)
            if (!file.exists()) return
            release()
            player = ExoPlayer.Builder(this@VideoWallpaperService).build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                setVideoSurfaceHolder(h)
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                playWhenReady = visible
            }
        }

        private fun release() { player?.release(); player = null }
    }

    companion object {
        val version = MutableStateFlow(0)
        fun videoFile(context: Context) = File(context.filesDir, "live_wallpaper.mp4")
    }
}