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
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

/** Downloads the full-size image and applies it with WallpaperManager. (Live wallpapers use LiveWallpaperApplier.) */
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

/** Saves the original file through the system DownloadManager: photos to Pictures/Lumora, videos to Movies/Lumora. */
class WallpaperDownloader(private val context: Context) {
    fun download(wallpaper: Wallpaper, title: String): Result<Long> = runCatching {
        val safeId = wallpaper.id.replace(Regex("[^A-Za-z0-9_-]"), "")
        val fileName = "$FOLDER/$safeId-${System.currentTimeMillis()}.${wallpaper.fileExtension}"
        val directory = if (wallpaper.isLive) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val mime = if (wallpaper.isLive) "video/mp4" else wallpaper.fileType.ifBlank { "image/*" }
        val request = DownloadManager.Request(Uri.parse(wallpaper.downloadUrl))
            .setTitle(title)
            .setMimeType(mime)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(directory, fileName)
        val manager = context.getSystemService(DownloadManager::class.java)
        manager.enqueue(request)
    }

    suspend fun awaitDownload(id: Long): Boolean? = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(DownloadManager::class.java)
        withTimeoutOrNull(120_000L) {
            while (true) {
                val status = manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) return@withTimeoutOrNull true
                if (status == DownloadManager.STATUS_FAILED || status == null) return@withTimeoutOrNull false
                delay(1000)
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
    }

    private companion object {
        const val FOLDER = "Lumora"
    }
}