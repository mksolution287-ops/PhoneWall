package com.lumora.wallpapers.system

import android.app.DownloadManager
import android.app.WallpaperManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.lumora.wallpapers.data.model.PEXELS_ID_PREFIX
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Downloads the full-size image and applies it with WallpaperManager. */
class WallpaperApplier(
    private val context: Context,
    private val imageLoader: ImageLoader,
) {
    suspend fun apply(imageUrl: String, target: WallpaperTarget): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val request = ImageRequest.Builder(context)
                .data(imageUrl)
                .size(Size.ORIGINAL)
                .allowHardware(false) // WallpaperManager needs a software bitmap
                .build()
            val result = imageLoader.execute(request) as? SuccessResult
                ?: return@withContext Result.failure(IllegalStateException("Image failed to load"))
            val bitmap = result.image.toBitmap()
            val flags = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            WallpaperManager.getInstance(context).setBitmap(bitmap, null, true, flags)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/** Saves the original file to Pictures/Lumora through the system DownloadManager. */
class WallpaperDownloader(private val context: Context) {
    fun download(wallpaper: Wallpaper, title: String): Result<Long> = runCatching {
        val fileName = "$FOLDER/${wallpaper.source.name.lowercase()}-${wallpaper.id.removePrefix(PEXELS_ID_PREFIX)}.${wallpaper.fileExtension}"
        val request = DownloadManager.Request(Uri.parse(wallpaper.downloadUrl))
            .setTitle(title)
            .setMimeType(wallpaper.fileType.ifBlank { "image/*" })
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, fileName)
        val manager = context.getSystemService(DownloadManager::class.java)
        manager.enqueue(request)
    }

    private companion object {
        const val FOLDER = "Lumora"
    }
}