package com.lumora.wallpapers.live

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** No screen on this device can set a live wallpaper (e.g. an emulator image without a live wallpaper picker). */
class LiveWallpaperUnsupportedException(message: String) : Exception(message)

/**
 * Downloads the mp4 into app storage, then opens the system live-wallpaper preview for
 * [VideoWallpaperService], trying several screens because phone makers handle this differently.
 * Filter Logcat at tag "LiveApply" to see which step fails.
 */
class LiveWallpaperApplier(context: Context, private val client: OkHttpClient) {

    private val context = context.applicationContext

    suspend fun apply(url: String): Result<Unit> = try {
        Log.d(TAG, "apply url=$url")
        withContext(Dispatchers.IO) { download(url) }
        VideoWallpaperService.version.value++
        withContext(Dispatchers.Main) { openPicker() }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "apply failed: ${e.message}", e)
        Result.failure(e)
    }

    private fun download(url: String) {
        val target = VideoWallpaperService.videoFile(context)
        val tmp = File(target.parentFile, "live_wallpaper.tmp")
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            val type = response.header("Content-Type").orEmpty()
            Log.d(TAG, "download http=${response.code} type=$type length=${response.header("Content-Length")}")
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            // A GitHub page link or an error page comes back as text/html, not a video.
            if (type.startsWith("text/")) throw IOException("Not a video file (Content-Type: $type). Check the URL")
            val body = response.body ?: throw IOException("Empty response body")
            body.byteStream().use { input -> tmp.outputStream().use { out -> input.copyTo(out) } }
        }
        if (tmp.length() == 0L) throw IOException("Downloaded file is empty")
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        Log.d(TAG, "saved ${target.length()} bytes to ${target.absolutePath}")
    }

    /**
     * Opens a screen where the user can confirm the live wallpaper. Tries, in order:
     * 1. the direct preview of our wallpaper (Android's standard way),
     * 2. the system live-wallpaper chooser,
     * 3. the AOSP live wallpaper picker app by name (some phones only ship this),
     * 4. the generic "set wallpaper" chooser, where our wallpaper is under Live wallpapers.
     * If nothing opens, the video is already saved, so the user can pick "Lumora" by hand.
     */
    private fun openPicker() {
        val hasFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_WALLPAPER)
        Log.d(TAG, "device reports live wallpaper support: $hasFeature")

        val attempts: List<Pair<String, Intent>> = listOf(
            "direct preview" to Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(context, VideoWallpaperService::class.java),
                ),
            "live wallpaper chooser" to Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER),
            "AOSP live picker" to Intent().setClassName(
                "com.android.wallpaper.livepicker",
                "com.android.wallpaper.livepicker.LiveWallpaperActivity",
            ),
            "set-wallpaper chooser" to Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null),
        )

        for ((name, intent) in attempts) {
            if (tryStart(name, intent)) return
        }
        throw LiveWallpaperUnsupportedException(
            "No screen on this device could open the live wallpaper picker (live wallpaper feature: $hasFeature)",
        )
    }

    private fun tryStart(name: String, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Log.d(TAG, "opened: $name")
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "$name: no activity to handle it")
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "$name: refused (${e.message})")
        false
    }

    private companion object {
        const val TAG = "LiveApply"
    }
}