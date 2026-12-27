package com.lumora.wallpapers.ui.navigation

import com.lumora.wallpapers.data.model.PHONEWALL_VIDEO_PREFIX
import com.lumora.wallpapers.data.model.Wallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailRouteTest {
    @Test
    fun liveWallpaperKeepsPlayableMediaWhenOpenedFromTheFeed() {
        val feedItem = Wallpaper(
            id = PHONEWALL_VIDEO_PREFIX + "item",
            imageUrl = "https://example.test/poster",
            thumbUrl = "https://example.test/thumbnail",
            width = 1080,
            height = 1920,
            resolution = "FHD",
            title = "Night sky",
            fileType = "video/mp4",
            previewUrl = "https://example.test/video",
            downloadUrl = "https://example.test/original",
        )
        val detailItem = feedItem.toDetailRoute().toWallpaper()
        assertTrue(detailItem.isLive)
        assertEquals(feedItem.thumbUrl, detailItem.thumbUrl)
        assertEquals(feedItem.previewUrl, detailItem.previewUrl)
        assertEquals(feedItem.downloadUrl, detailItem.downloadUrl)
        assertEquals(feedItem.fileType, detailItem.fileType)
        assertEquals(feedItem.title, detailItem.title)
    }

    @Test
    fun olderRoutesStillHaveAnImageToDownload() {
        val restored = DetailRoute("123", "https://example.test/image", "", 1080, 1920, "FHD", "")
        assertEquals(restored.imageUrl, restored.toWallpaper().downloadUrl)
    }
}
