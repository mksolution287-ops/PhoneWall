package com.lumora.wallpapers.data.paging

import com.lumora.wallpapers.data.model.MinResolution
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.remote.PexelsApi
import com.lumora.wallpapers.data.remote.PexelsPageDto

/**
 * Maps our source-neutral query onto Pexels:
 * - no keyword, colour or filters → curated feed (Pexels' own hand-picked stream)
 * - filters or colour without a keyword → searches "wallpaper" (curated can't be filtered)
 * - portrait-only → orientation=portrait; minimum resolution → size=small|medium|large
 */
suspend fun PexelsApi.fetch(query: SearchQuery, page: Int): PexelsPageDto {
    val keyword = query.query?.takeIf { it.isNotBlank() }
    val color = query.colors?.let { if (it.startsWith("#")) it else "#$it" }
    val orientation = if (query.ratios == "portrait") "portrait" else null
    val size = query.minResolution.pexelsSize
    if (keyword == null && color == null && orientation == null && size == null) return curated(page = page)
    return search(
        query = keyword ?: FALLBACK_KEYWORD,
        orientation = orientation,
        size = size,
        color = color,
        page = page,
    )
}

private const val FALLBACK_KEYWORD = "wallpaper"

private val MinResolution.pexelsSize: String?
    get() = when (this) {
        MinResolution.ANY -> null
        MinResolution.FHD -> "small" // at least 4 MP
        MinResolution.QHD -> "medium" // at least 12 MP
        MinResolution.UHD -> "large" // at least 24 MP
    }