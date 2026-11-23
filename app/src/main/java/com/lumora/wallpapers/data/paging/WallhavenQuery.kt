package com.lumora.wallpapers.data.paging

import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.remote.SearchResponseDto
import com.lumora.wallpapers.data.remote.WallhavenApi

/** SFW only: general audiences, safe for a store listing. */
const val WALLHAVEN_SFW_ONLY = "100"

/** Maps our source-neutral query onto Wallhaven's search parameters. */
suspend fun WallhavenApi.fetch(query: SearchQuery, page: Int, seed: String? = null): SearchResponseDto = search(
    query = query.query?.takeIf { it.isNotBlank() },
    categories = query.categoriesParam,
    purity = WALLHAVEN_SFW_ONLY,
    sorting = query.sorting.apiValue,
    topRange = query.topRange?.takeIf { query.sorting == Sorting.TOPLIST }?.apiValue,
    atLeast = query.minResolution.apiValue,
    ratios = query.ratios,
    colors = query.colors,
    page = page,
    seed = seed,
)