package com.lumora.wallpapers.system

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lumora.wallpapers.LumoraApp
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.prefs.withFilters
import java.util.concurrent.TimeUnit

/** Picks a wallpaper (a random favourite, or a random Wallhaven result) and applies it. */
class AutoWallpaperWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as LumoraApp).container
        val settings = container.preferences.current()
        if (!settings.autoChangeEnabled) return Result.success()

        val fromFavorites = if (settings.shuffleFavorites) container.repository.randomFavorite() else null
        val wallpaper = fromFavorites ?: container.repository.randomWallpaper(
            SearchQuery(sorting = Sorting.RANDOM).withFilters(settings.filters),
        ).getOrNull()
        ?: return Result.retry()

        return container.wallpaperApplier.apply(wallpaper.imageUrl, settings.autoChangeTarget)
            .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}

class AutoWallpaperScheduler(private val context: Context) {
    fun sync(enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoWallpaperWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private companion object {
        const val WORK_NAME = "auto_wallpaper"
        const val INTERVAL_HOURS = 24L
    }
}