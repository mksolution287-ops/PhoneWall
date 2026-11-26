package com.lumora.wallpapers.live

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

class LiveWallpaperApplier(private val context: Context, private val client: OkHttpClient) {

    /** Downloads the mp4, then opens the system live-wallpaper preview. */
    suspend fun apply(url: String): Result<Unit> = try {
        withContext(Dispatchers.IO) {
            val target = VideoWallpaperService.videoFile(context)
            val tmp = File(target.parentFile, "live_wallpaper.tmp")
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty body")
                body.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            }
            if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
        }
        VideoWallpaperService.version.value++
        context.startActivity(
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(context, VideoWallpaperService::class.java),
                )
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}