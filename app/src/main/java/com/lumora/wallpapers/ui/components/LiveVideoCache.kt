package com.lumora.wallpapers.ui.components

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import java.io.File

/**
 * Disk cache shared by every ExoPlayer in the app (grid tiles, detail screen, preview).
 * A clip streamed once is stored on disk, so scrolling back or reopening it plays from storage
 * instead of downloading again. Least-recently-used clips are evicted past [MAX_BYTES].
 *
 * SimpleCache must be a single instance per folder, hence the singleton.
 */
@OptIn(UnstableApi::class)
object LiveVideoCache {

    private const val MAX_BYTES = 200L * 1024 * 1024   // 200 MB
    private const val FOLDER = "exo_live"

    @Volatile
    private var cache: SimpleCache? = null

    private fun cache(context: Context): SimpleCache {
        val app = context.applicationContext
        return cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(app.cacheDir, FOLDER),
                LeastRecentlyUsedCacheEvictor(MAX_BYTES),
                StandaloneDatabaseProvider(app),
            ).also { cache = it }
        }
    }

    /** Pass to `ExoPlayer.Builder(...).setMediaSourceFactory(...)`. */
    fun mediaSourceFactory(context: Context, bypassCache: Boolean = false): MediaSource.Factory {
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        if (bypassCache) return DefaultMediaSourceFactory(http)
        val cached = CacheDataSource.Factory()
            .setCache(cache(context))
            .setUpstreamDataSourceFactory(http)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)   // a corrupt entry falls back to the network
        return DefaultMediaSourceFactory(cached)
    }
}