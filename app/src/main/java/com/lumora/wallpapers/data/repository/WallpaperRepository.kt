package com.lumora.wallpapers.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.lumora.wallpapers.data.local.FavoritesDao
import com.lumora.wallpapers.data.local.toDomain
import com.lumora.wallpapers.data.local.toFavoriteEntity
import com.lumora.wallpapers.data.model.AppError
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.PEXELS_ID_PREFIX
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperSource
import com.lumora.wallpapers.data.model.toAppError
import com.lumora.wallpapers.data.model.toDomain
import com.lumora.wallpapers.data.paging.MixedPagingSource
import com.lumora.wallpapers.data.paging.fetch
import com.lumora.wallpapers.data.remote.PexelsApi
import com.lumora.wallpapers.data.remote.WallhavenApi
import com.lumora.wallpapers.data.remote.pexelsNumericId
import com.lumora.wallpapers.data.remote.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

/**
 * Single entry point for wallpapers. Every listing mixes Wallhaven and Pexels at random;
 * Pexels is skipped silently when no Pexels API key is configured.
 */
class WallpaperRepository(
    private val wallhaven: WallhavenApi,
    private val pexels: PexelsApi,
    private val favoritesDao: FavoritesDao,
    private val pexelsEnabled: Boolean,
) {

    /** Short-lived cache for first pages (heroes, covers). Saves quota, especially Pexels' 200/hour. */
    private val firstPageCache = ConcurrentHashMap<SearchQuery, Pair<Long, List<Wallpaper>>>()

    fun pager(query: SearchQuery): Flow<PagingData<Wallpaper>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PAGE_SIZE / 2, enablePlaceholders = false),
        pagingSourceFactory = { MixedPagingSource(wallhaven, pexels, query, availableSources(query)) },
    ).flow

    /** First page from every source, shuffled together. Cached for a few minutes. */
    suspend fun firstPage(query: SearchQuery): Result<List<Wallpaper>> {
        firstPageCache[query]?.let { (time, items) ->
            if (System.currentTimeMillis() - time < CACHE_MS) return Result.success(items)
        }
        val results = coroutineScope {
            availableSources(query).map { source -> async { safeCall { fetchFirst(source, query) } } }.map { it.await() }
        }
        val items = results.mapNotNull { it.getOrNull() }.flatten()
        if (items.isEmpty()) {
            return results.firstOrNull { it.isFailure } ?: Result.success(emptyList())
        }
        val shuffled = items.distinctBy { it.id }.shuffled()
        firstPageCache[query] = System.currentTimeMillis() to shuffled
        return Result.success(shuffled)
    }

    /** Full details. Wallhaven adds tags, uploader and palette; Pexels adds the photographer. */
    suspend fun details(id: String): Result<Wallpaper> = safeCall {
        val pexelsId = id.pexelsNumericId()
        if (id.startsWith(PEXELS_ID_PREFIX) && pexelsId != null) {
            if (!pexelsEnabled) throw AppException(AppError.UNAUTHORIZED)
            pexels.photo(pexelsId).toDomain()
        } else {
            wallhaven.wallpaper(id).data.toDomain()
        }
    }

    /** A random wallpaper from a random source, for the daily auto-change. */
    suspend fun randomWallpaper(query: SearchQuery): Result<Wallpaper> = safeCall {
        when (availableSources(query).random()) {
            WallpaperSource.WALLHAVEN ->
                wallhaven.fetch(query.copy(sorting = Sorting.RANDOM), page = 1).data.random().toDomain()
            WallpaperSource.PEXELS ->
                pexels.fetch(query, page = (1..RANDOM_PAGES).random()).photos.random().toDomain()
        }
    }

    val favorites: Flow<List<Wallpaper>> = favoritesDao.observeAll().map { list -> list.map { it.toDomain() } }

    val favoriteIds: Flow<Set<String>> = favoritesDao.observeIds().map { it.toSet() }

    suspend fun randomFavorite(): Wallpaper? = favoritesDao.random()?.toDomain()

    suspend fun setFavorite(wallpaper: Wallpaper, favorite: Boolean) {
        if (favorite) favoritesDao.insert(wallpaper.toFavoriteEntity()) else favoritesDao.delete(wallpaper.id)
    }

    private suspend fun fetchFirst(source: WallpaperSource, query: SearchQuery): List<Wallpaper> = when (source) {
        WallpaperSource.WALLHAVEN -> wallhaven.fetch(query, page = 1).data.map { it.toDomain() }
        WallpaperSource.PEXELS -> pexels.fetch(query, page = 1).photos.map { it.toDomain() }
    }

    /** The query's sources, minus Pexels when it has no key. Never empty: Wallhaven needs no key. */
    private fun availableSources(query: SearchQuery): Set<WallpaperSource> {
        val sources = if (pexelsEnabled) query.sources else query.sources - WallpaperSource.PEXELS
        return sources.ifEmpty { setOf(WallpaperSource.WALLHAVEN) }
    }

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: AppException) {
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(AppException(e.toAppError(), e))
    }

    private companion object {
        const val PAGE_SIZE = 24
        const val CACHE_MS = 5 * 60 * 1000L
        const val RANDOM_PAGES = 10
    }
}