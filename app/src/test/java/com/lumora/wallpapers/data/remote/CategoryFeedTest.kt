package com.lumora.wallpapers.data.remote

import com.lumora.wallpapers.data.model.OWN_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Tag
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperCategory
import com.lumora.wallpapers.ui.home.HomeCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryFeedTest {
    @Test
    fun natureKeepsItsStructuredCategoryAndSearchesByRelevance() {
        val nature = HomeCategory.NATURE.feedQuery().normalized()
        assertEquals(WallpaperCategory.NATURE, nature.category)
        assertEquals("nature", nature.keyword)
        assertNull(nature.query)
        assertEquals(Sorting.RELEVANCE, nature.sorting)
        assertFalse(nature.acceptsMedia(wallpaper("Rain clip", id = OWN_VIDEO_PREFIX + "clip")))
        assertTrue(nature.acceptsMedia(wallpaper("Forest")))
    }

    @Test
    fun catalogResultsMustMatchTheRequestedTopic() {
        assertFalse(wallpaper("A sports car").matchesCatalogText("nature"))
        assertTrue(wallpaper("Mountain valley", tags = listOf(Tag(1, "Nature"))).matchesCatalogText("nature"))
        assertFalse(wallpaper("Mountain valley", tags = listOf(Tag(1, "Nature"))).matchesCatalogText("winter nature"))
    }

    @Test
    fun liveAndStillFeedsStayDistinct() {
        val still = wallpaper("A forest")
        val clip = wallpaper("Rain clip", id = OWN_VIDEO_PREFIX + "clip")
        assertTrue(HomeCategory.LIVE.feedQuery().acceptsMedia(clip))
        assertFalse(HomeCategory.LIVE.feedQuery().acceptsMedia(still))
        assertTrue(HomeCategory.ALL.feedQuery().acceptsMedia(still))
        assertFalse(HomeCategory.ALL.feedQuery().acceptsMedia(clip))
    }

    private fun wallpaper(title: String, id: String = "item", tags: List<Tag> = emptyList()) = Wallpaper(
        id = id, title = title, tags = tags, imageUrl = "", thumbUrl = "", width = 1080, height = 1920,
        resolution = "1080x1920",
    )
}
