package com.lumora.wallpapers.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.lumora.wallpapers.data.local.FavoritesDao
import com.lumora.wallpapers.data.local.toDomain
import com.lumora.wallpapers.data.local.toFavoriteEntity
import com.lumora.wallpapers.data.model.AppError
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.MinResolution
import com.lumora.wallpapers.data.model.PIXABAY_ID_PREFIX
import com.lumora.wallpapers.data.model.PIXABAY_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.WALLI_ID_PREFIX
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperSource
import com.lumora.wallpapers.data.model.isOwnId
import com.lumora.wallpapers.data.model.toAppError
import com.lumora.wallpapers.data.model.toDomain
import com.lumora.wallpapers.data.paging.MixedPagingSource
import com.lumora.wallpapers.data.paging.fetch
import com.lumora.wallpapers.data.remote.OwnWallpaperSource
import com.lumora.wallpapers.data.remote.PixabayApi
import com.lumora.wallpapers.data.remote.WallhavenApi
import com.lumora.wallpapers.data.remote.WalliSource
import com.lumora.wallpapers.data.remote.PhoneWallSource
import com.lumora.wallpapers.data.model.isPhoneWallId
import com.lumora.wallpapers.data.remote.pixabayNumericId
import com.lumora.wallpapers.data.remote.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

/**
 * Single entry point for wallpapers. Every listing mixes Wallhaven, Pixabay, Walli and the app's
 * own hand-curated wallpapers (GitHub files described in Firestore) at random.
 * Pixabay is skipped silently when it isn't configured; live wallpapers come from Pixabay and
 * the own collection only.
 */
class WallpaperRepository(
    private val wallhaven: WallhavenApi,
    private val pixabay: PixabayApi,
    private val own: OwnWallpaperSource,
    private val walli: WalliSource,
    private val phoneWall: PhoneWallSource,
    private val favoritesDao: FavoritesDao,
    private val pixabayEnabled: Boolean,
) {

    /** Short-lived cache for first pages (heroes, covers). Saves quota; Pixabay asks for long caching. */
    private val firstPageCache = ConcurrentHashMap<SearchQuery, Pair<Long, List<Wallpaper>>>()

    fun pager(query: SearchQuery): Flow<PagingData<Wallpaper>> = flow {
        val q = query.normalized()
        coroutineScope {
            val scope = this
            emitAll(Pager(
                config = PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PAGE_SIZE / 2, enablePlaceholders = false),
                pagingSourceFactory = { MixedPagingSource(wallhaven, pixabay, own, walli, phoneWall, q, availableSources(q), scope) },
            ).flow)
        }
    }

    /** First page from every source, shuffled together. Cached for an hour. */
    suspend fun firstPage(rawQuery: SearchQuery): Result<List<Wallpaper>> {
        val query = rawQuery.normalized()
        if (availableSources(query).isEmpty()) return Result.failure(AppException(AppError.UNAUTHORIZED))
        firstPageCache[query]?.let { (time, items) ->
            if (System.currentTimeMillis() - time < CACHE_MS) return Result.success(items)
        }
        val results = coroutineScope {
            availableSources(query).map { source ->
                async {
                    withTimeoutOrNull(5_000L) { safeCall { fetchFirst(source, query) } }
                        ?: Result.failure(AppException(AppError.NETWORK))
                }
            }.map { it.await() }
        }
        val items = results.mapNotNull { it.getOrNull() }.flatten()
        if (items.isEmpty()) {
            return results.firstOrNull { it.isFailure } ?: Result.success(emptyList())
        }
        val shuffled = items.distinctBy { it.id }.shuffled()
        firstPageCache[query] = System.currentTimeMillis() to shuffled
        return Result.success(shuffled)
    }

    /**
     * Full details. Wallhaven adds tags, uploader and palette; Pixabay adds the uploader and the
     * real file URLs; own wallpapers come from the cached Firestore collection; Walli has no
     * get-by-id endpoint, so its wallpapers come from what was already loaded this session.
     */
    suspend fun details(id: String): Result<Wallpaper> = safeCall {
        when {
            id.isOwnId() -> own.details(id) ?: throw AppException(AppError.UNKNOWN)
            id.isPhoneWallId() -> phoneWall.details(id) ?: throw AppException(AppError.UNKNOWN)
            id.startsWith(WALLI_ID_PREFIX) -> walli.details(id) ?: throw AppException(AppError.UNKNOWN)
            id.startsWith(PIXABAY_ID_PREFIX) -> {
                if (!pixabayEnabled) throw AppException(AppError.UNAUTHORIZED)
                val numeric = id.pixabayNumericId() ?: throw AppException(AppError.UNKNOWN)
                if (id.startsWith(PIXABAY_VIDEO_PREFIX)) pixabay.videos(id = numeric).hits.first().toDomain()
                else pixabay.images(id = numeric).hits.first().toDomain()
            }
            else -> wallhaven.wallpaper(id).data.toDomain()
        }
    }

    /** Finds a static wallpaper for the daily change, trying other sources if one is unavailable. */
    suspend fun randomWallpaper(rawQuery: SearchQuery): Result<Wallpaper> = safeCall {
        val query = rawQuery.normalized().copy(live = false, stillOnly = true, sorting = Sorting.RANDOM)
        for (source in availableSources(query).shuffled()) {
            val items = safeCall { fetchFirst(source, query) }.getOrNull().orEmpty()
            items.filter(query::acceptsMedia).randomOrNull()?.let { return@safeCall it }
        }
        throw AppException(AppError.UNKNOWN)
    }

    private suspend fun fetchFirst(source: WallpaperSource, query: SearchQuery): List<Wallpaper> = when (source) {
        WallpaperSource.WALLHAVEN -> wallhaven.fetch(query, page = 1).data.map { it.toDomain() }
        WallpaperSource.PIXABAY -> pixabay.fetch(query, page = 1).items
        WallpaperSource.OWN -> own.fetch(query, page = 1).items
        WallpaperSource.WALLI -> walli.fetch(query, page = 1).items
        WallpaperSource.PHONEWALL -> phoneWall.fetch(query).items
    }

    /**
     * The query's sources, minus Pixabay when it isn't configured. Walli is left out when the
     * query uses resolution/colour/ratio filters it can't honour. Live queries drop Wallhaven and
     * Walli, which have no video. Otherwise never empty: Wallhaven needs no key.
     */
    private fun availableSources(query: SearchQuery): Set<WallpaperSource> {
        var base = if (pixabayEnabled) query.sources else query.sources - WallpaperSource.PIXABAY
        val walliUnsupported =
            query.minResolution != MinResolution.ANY || query.colors != null || query.ratios != null
        if (walliUnsupported || query.keyword != null) base = base - WallpaperSource.WALLI
        if (query.colors != null) base = base - WallpaperSource.PHONEWALL
        if (query.live) return base - WallpaperSource.WALLHAVEN - WallpaperSource.WALLI
        return base
    }

    val favorites: Flow<List<Wallpaper>> = favoritesDao.observeAll().map { list -> list.map { it.toDomain() } }

    val favoriteIds: Flow<Set<String>> = favoritesDao.observeIds().map { it.toSet() }

    suspend fun randomFavorite(): Wallpaper? = favoritesDao.random()?.toDomain()

    suspend fun setFavorite(wallpaper: Wallpaper, favorite: Boolean) {
        if (favorite) favoritesDao.insert(wallpaper.toFavoriteEntity()) else favoritesDao.delete(wallpaper.id)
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
        const val CACHE_MS = 60 * 60 * 1000L
    }
}
