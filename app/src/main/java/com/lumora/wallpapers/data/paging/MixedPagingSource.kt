package com.lumora.wallpapers.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperSource
import com.lumora.wallpapers.data.model.toAppError
import com.lumora.wallpapers.data.model.toDomain
import com.lumora.wallpapers.data.remote.PexelsApi
import com.lumora.wallpapers.data.remote.WallhavenApi
import com.lumora.wallpapers.data.remote.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.random.Random

/**
 * Loads page N from every enabled source in parallel and shuffles the results together,
 * so users see one feed with no idea (or need to know) where each wallpaper came from.
 *
 * - A source that fails or runs out is dropped quietly; the other keeps the feed going.
 * - The page only fails if every source fails, using the first source's error.
 * - The shuffle is seeded per page, so a refresh of the same page gives the same order.
 */
class MixedPagingSource(
    private val wallhaven: WallhavenApi,
    private val pexels: PexelsApi,
    private val query: SearchQuery,
    sources: Set<WallpaperSource>,
) : PagingSource<Int, Wallpaper>() {

    private val active = sources.toMutableSet()
    private val seenIds = HashSet<String>()
    private var wallhavenSeed: String? = null
    private val shuffleSeed = Random.nextInt()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Wallpaper> {
        val page = params.key ?: 1
        if (active.isEmpty()) return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)

        val results: List<SourcePage> = coroutineScope {
            active.toList().map { source -> async { loadFrom(source, page) } }.map { it.await() }
        }

        val successes = results.filter { it.error == null }
        if (successes.isEmpty()) {
            val first = results.first().error!!
            return LoadResult.Error(first)
        }

        // Sources that errored or reported no further pages stop contributing.
        results.forEach { if (it.error != null || !it.hasMore) active.remove(it.source) }

        val merged = successes.flatMap { it.items }
            .filter { seenIds.add(it.id) }
            .shuffled(Random(shuffleSeed + page))

        return LoadResult.Page(
            data = merged,
            prevKey = null,
            nextKey = if (active.isNotEmpty()) page + 1 else null,
        )
    }

    private suspend fun loadFrom(source: WallpaperSource, page: Int): SourcePage = try {
        when (source) {
            WallpaperSource.WALLHAVEN -> {
                val response = wallhaven.fetch(query, page, wallhavenSeed)
                if (wallhavenSeed == null) wallhavenSeed = response.meta?.seed
                val lastPage = response.meta?.lastPage ?: page
                SourcePage(source, response.data.map { it.toDomain() }, hasMore = page < lastPage && response.data.isNotEmpty())
            }
            WallpaperSource.PEXELS -> {
                val response = pexels.fetch(query, page)
                SourcePage(source, response.photos.map { it.toDomain() }, hasMore = response.nextPage != null && response.photos.isNotEmpty())
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SourcePage(source, emptyList(), hasMore = false, error = AppException(e.toAppError(), e))
    }

    override fun getRefreshKey(state: PagingState<Int, Wallpaper>): Int? = null

    private data class SourcePage(
        val source: WallpaperSource,
        val items: List<Wallpaper>,
        val hasMore: Boolean,
        val error: AppException? = null,
    )
}