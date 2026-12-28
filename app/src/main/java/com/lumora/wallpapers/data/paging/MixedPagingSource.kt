package com.lumora.wallpapers.data.paging

import android.util.Log
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.OWN_ID_PREFIX
import com.lumora.wallpapers.data.model.OWN_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.PHONEWALL_ID_PREFIX
import com.lumora.wallpapers.data.model.PHONEWALL_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperSource
import com.lumora.wallpapers.data.model.toAppError
import com.lumora.wallpapers.data.model.toDomain
import com.lumora.wallpapers.data.remote.OwnWallpaperSource
import com.lumora.wallpapers.data.remote.PixabayApi
import com.lumora.wallpapers.data.remote.WallhavenApi
import com.lumora.wallpapers.data.remote.WalliSource
import com.lumora.wallpapers.data.remote.PhoneWallSource
import com.lumora.wallpapers.data.remote.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.random.Random
import com.lumora.wallpapers.data.model.Sorting
import kotlin.math.ln

/** Each provider advances independently so a temporary failure can retry its own page. */
class MixedPagingSource(
    private val wallhaven: WallhavenApi,
    private val pixabay: PixabayApi,
    private val own: OwnWallpaperSource,
    private val walli: WalliSource,
    private val phoneWall: PhoneWallSource,
    private val query: SearchQuery,
    sources: Set<WallpaperSource>,
    parentScope: CoroutineScope,
) : PagingSource<Int, Wallpaper>() {

    private val pages = sources.associateWith { 1 }.toMutableMap()
    private var phoneWallCursor: String? = null
    private val seenIds = HashSet<String>()
    private var wallhavenSeed: String? = null
    private val shuffleSeed = query.toString().hashCode()

    private val sourceJob = Job(parentScope.coroutineContext[Job])
    private val sourceScope = CoroutineScope(parentScope.coroutineContext + sourceJob)
    private val completed = Channel<SourcePage>(Channel.UNLIMITED)
    private val pending = mutableSetOf<WallpaperSource>()

    init {
        registerInvalidatedCallback { sourceJob.cancel() }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Wallpaper> {
        val page = params.key ?: 1
        if (pages.isEmpty()) return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)

        pages.forEach { (source, sourcePage) ->
            if (pending.add(source)) {
                sourceScope.launch {
                    val timeout = if (source == WallpaperSource.PHONEWALL) 45_000L else 12_000L
                    val result = withTimeoutOrNull(timeout) { loadFrom(source, sourcePage) }
                        ?: SourcePage(source, emptyList(), hasMore = false, error = IOException("Wallpaper provider timed out"))
                    completed.send(result)
                }
            }
        }

        val results = mutableListOf<SourcePage>()
        val merged = mutableListOf<Wallpaper>()
        val rankingDeadline = android.os.SystemClock.elapsedRealtime() + 1_500L
        while (pending.isNotEmpty()) {
            val first = if (merged.isEmpty()) {
                completed.receive()
            } else if (query.sorting == Sorting.TOPLIST) {
                val remaining = rankingDeadline - android.os.SystemClock.elapsedRealtime()
                withTimeoutOrNull(remaining) { completed.receive() } ?: break
            } else {
                break
            }
            val batch = mutableListOf(first)
            while (true) {
                batch.add(completed.tryReceive().getOrNull() ?: break)
            }
            for (result in batch.sortedBy { it.source != WallpaperSource.PHONEWALL }) {
                pending.remove(result.source)
                results.add(result)
                if (result.error != null) continue
                if (result.source == WallpaperSource.PHONEWALL) phoneWallCursor = result.nextCursor
                if (result.hasMore) pages[result.source] = pages.getValue(result.source) + 1
                else pages.remove(result.source)
                merged.addAll(result.items.filter { query.acceptsMedia(it) && seenIds.add(it.feedKey()) })
            }
        }

        val error = results.firstNotNullOfOrNull { it.error }
        if (merged.isEmpty() && results.none { it.error == null && it.hasMore } && error != null) {
            return LoadResult.Error(error)
        }
        return LoadResult.Page(
            data = if (query.sorting == Sorting.TOPLIST) merged.sortedWith(compareByDescending<Wallpaper> { trendingScore(it) }.thenBy { it.id }) else merged.shuffled(Random(shuffleSeed + page)),
            prevKey = null,
            nextKey = if (pages.isNotEmpty()) page + 1 else null,
        )
    }

    private fun Wallpaper.feedKey(): String = when (source) {
        WallpaperSource.OWN -> "curated:" + id.removePrefix(OWN_VIDEO_PREFIX).removePrefix(OWN_ID_PREFIX)
        WallpaperSource.PHONEWALL -> "curated:" + id.removePrefix(PHONEWALL_VIDEO_PREFIX).removePrefix(PHONEWALL_ID_PREFIX)
        else -> id
    }

    private suspend fun loadFrom(source: WallpaperSource, page: Int): SourcePage = try {
        when (source) {
            WallpaperSource.WALLHAVEN -> {
                val response = wallhaven.fetch(query, page, wallhavenSeed)
                if (wallhavenSeed == null) wallhavenSeed = response.meta?.seed
                val lastPage = response.meta?.lastPage ?: page
                SourcePage(source, response.data.map { it.toDomain() }, hasMore = page < lastPage && response.data.isNotEmpty())
            }
            WallpaperSource.PIXABAY -> {
                val r = pixabay.fetch(query, page)
                SourcePage(source, r.items, hasMore = r.hasMore)
            }
            WallpaperSource.OWN -> {
                val r = own.fetch(query, page)
                SourcePage(source, r.items, hasMore = r.hasMore)
            }
            WallpaperSource.WALLI -> {
                val r = walli.fetch(query, page)
                SourcePage(source, r.items, hasMore = r.hasMore)
            }
            WallpaperSource.PHONEWALL -> {
                val r = phoneWall.fetch(query, phoneWallCursor)
                SourcePage(source, r.items, hasMore = r.nextCursor != null, nextCursor = r.nextCursor)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "source $source failed on page $page", e)
        SourcePage(source, emptyList(), hasMore = false, error = AppException(e.toAppError(), e))
    }

    override fun getRefreshKey(state: PagingState<Int, Wallpaper>): Int? = null

    private data class SourcePage(
        val source: WallpaperSource,
        val items: List<Wallpaper>,
        val hasMore: Boolean,
        val error: Throwable? = null,
        val nextCursor: String? = null,
    )

    private companion object {
        const val TAG = "MixedPaging"
    }
}


internal fun trendingScore(wallpaper: Wallpaper): Double {
    val views = wallpaper.views.coerceAtLeast(0)
    val saves = wallpaper.favorites.coerceAtLeast(0)
    return ln(1.0 + views) + 2.0 * ln(1.0 + saves) + 4.0 * saves / (views + 100.0)
}
