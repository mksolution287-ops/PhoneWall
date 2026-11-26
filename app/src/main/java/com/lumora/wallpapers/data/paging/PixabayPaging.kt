package com.lumora.wallpapers.data.paging

import com.lumora.wallpapers.data.model.*
import com.lumora.wallpapers.data.remote.*

data class PixabayPage(val items: List<Wallpaper>, val hasMore: Boolean)

suspend fun PixabayApi.fetch(query: SearchQuery, page: Int): PixabayPage {
    val keyword = query.query?.takeIf { it.isNotBlank() }
    val category = query.category?.pixabay
    val longSide = query.minResolution.longSide
    val unfiltered = keyword == null && category == null && query.colors == null
    val order = if (query.sorting == Sorting.DATE_ADDED) "latest" else "popular"

    if (query.live) {
        val r = videos(
            query = keyword, category = category, minWidth = longSide,
            editorsChoice = if (unfiltered) true else null, order = order, page = page,
        )
        return PixabayPage(r.hits.map { it.toDomain() }, r.hits.isNotEmpty() && page * PixabayApi.PER_PAGE < r.totalHits)
    }

    val portrait = query.ratios == "portrait"
    val r = images(
        query = keyword,
        orientation = if (portrait) "vertical" else null,
        category = category,
        minWidth = if (!portrait) longSide else null,
        minHeight = if (portrait) longSide else null,
        colors = query.colors?.toPixabayColor(),
        editorsChoice = if (unfiltered) true else null,
        order = order, page = page,
    )
    return PixabayPage(r.hits.map { it.toDomain() }, r.hits.isNotEmpty() && page * PixabayApi.PER_PAGE < r.totalHits)
}

private val MinResolution.longSide: Int?
    get() = when (this) {
        MinResolution.ANY -> null
        MinResolution.FHD -> 1920
        MinResolution.QHD -> 2560
        MinResolution.UHD -> 3840
    }

// Pixabay accepts only named colours, so map the hex to the nearest one.
private val PALETTE = mapOf(
    "red" to 0xE53935, "orange" to 0xFB8C00, "yellow" to 0xFDD835, "green" to 0x43A047,
    "turquoise" to 0x1ABC9C, "blue" to 0x1E88E5, "lilac" to 0x9575CD, "pink" to 0xEC407A,
    "white" to 0xFFFFFF, "gray" to 0x9E9E9E, "black" to 0x000000, "brown" to 0x795548,
)

private fun String.toPixabayColor(): String? {
    val rgb = removePrefix("#").toIntOrNull(16) ?: return null
    fun d(a: Int, b: Int): Int {
        val dr = (a shr 16 and 255) - (b shr 16 and 255)
        val dg = (a shr 8 and 255) - (b shr 8 and 255)
        val db = (a and 255) - (b and 255)
        return dr * dr + dg * dg + db * db
    }
    return PALETTE.minByOrNull { d(rgb, it.value) }?.key
}