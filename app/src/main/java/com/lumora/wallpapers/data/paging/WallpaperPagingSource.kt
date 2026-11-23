package com.lumora.wallpapers.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.toAppError
import com.lumora.wallpapers.data.model.toDomain
import com.lumora.wallpapers.data.remote.WallhavenApi
import kotlinx.coroutines.CancellationException

class WallpaperPagingSource(
    private val api: WallhavenApi,
    private val query: SearchQuery,
    private val purity: String,
) : PagingSource<Int, Wallpaper>() {

    /** Wallhaven returns a seed for random sorting; reusing it avoids repeats across pages. */
    private var seed: String? = null

    /** Pages can overlap when new uploads land mid-scroll; drop anything already shown. */
    private val seenIds = HashSet<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Wallpaper> {
        val page = params.key ?: FIRST_PAGE
        return try {
            val response = api.search(
                query = query.query?.takeIf { it.isNotBlank() },
                categories = query.categoriesParam,
                purity = purity,
                sorting = query.sorting.apiValue,
                topRange = query.topRange?.takeIf { query.sorting == Sorting.TOPLIST }?.apiValue,
                atLeast = query.minResolution.apiValue,
                ratios = query.ratios,
                colors = query.colors,
                page = page,
                seed = seed,
            )
            if (seed == null) seed = response.meta?.seed
            val items = response.data.map { it.toDomain() }.filter { seenIds.add(it.id) }
            val lastPage = response.meta?.lastPage ?: page
            LoadResult.Page(
                data = items,
                prevKey = null,
                nextKey = if (page < lastPage && response.data.isNotEmpty()) page + 1 else null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(AppException(e.toAppError(), e))
        }
    }

    override fun getRefreshKey(state: PagingState<Int, Wallpaper>): Int? = null

    private companion object {
        const val FIRST_PAGE = 1
    }
}
