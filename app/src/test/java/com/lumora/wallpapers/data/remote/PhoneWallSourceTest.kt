package com.lumora.wallpapers.data.remote

import com.lumora.wallpapers.data.model.MinResolution
import com.lumora.wallpapers.data.model.SearchQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class PhoneWallSourceTest {
    @Test
    fun interleavedFeedsUseOnlyTheirOwnCursorsAndFilters() = runBlocking {
        val requests = ConcurrentLinkedQueue<HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            requests.add(url)
            val cursor = when {
                url.queryParameter("cursor") != null -> "null"
                url.queryParameter("mediaType") == "video" -> "\"video-cursor\""
                else -> "\"image-cursor\""
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"items":[],"nextCursor":$cursor}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        try {
            val source = PhoneWallSource(client, "https://phonewall.test/api/v1/")
            val stills = SearchQuery(ratios = "portrait", minResolution = MinResolution.FHD)
            val live = SearchQuery(query = "space", live = true)
            val imageRequest = async { source.fetch(stills) }
            val liveRequest = async { source.fetch(live) }
            val imagePage = imageRequest.await()
            val livePage = liveRequest.await()
            assertEquals("image-cursor", imagePage.nextCursor)
            assertEquals("video-cursor", livePage.nextCursor)
            assertNull(source.fetch(live, livePage.nextCursor).nextCursor)
            assertNull(source.fetch(stills, imagePage.nextCursor).nextCursor)
            val images = requests.filter { it.queryParameter("mediaType") == "image" }
            val videos = requests.filter { it.queryParameter("mediaType") == "video" }
            assertEquals(listOf(null, "image-cursor"), images.map { it.queryParameter("cursor") })
            assertEquals(listOf(null, "video-cursor"), videos.map { it.queryParameter("cursor") })
            assertEquals(listOf("1920", "1920"), images.map { it.queryParameter("minLongEdge") })
            assertEquals(listOf("1080", "1080"), images.map { it.queryParameter("minShortEdge") })
            assertEquals(listOf("portrait", "portrait"), images.map { it.queryParameter("orientation") })
            assertEquals(listOf("space", "space"), videos.map { it.queryParameter("q") })
        } finally {
            client.dispatcher.executorService.shutdownNow()
        }
    }
}
