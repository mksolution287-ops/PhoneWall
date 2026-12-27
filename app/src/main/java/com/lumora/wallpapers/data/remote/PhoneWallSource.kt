package com.lumora.wallpapers.data.remote

import com.lumora.wallpapers.BuildConfig
import com.lumora.wallpapers.data.model.*
import android.util.LruCache
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.resumeWithException

/** Public PhoneWall catalog. Media URLs remain app-controlled backend URLs. */
class PhoneWallSource(
    private val client: OkHttpClient,
    baseUrl: String = BuildConfig.PHONEWALL_BASE_URL,
) {
    data class Page(val items: List<Wallpaper>, val nextCursor: String?)

    private val base = baseUrl.toHttpUrl()
    private val known by lazy { LruCache<String, Wallpaper>(256) }

    suspend fun fetch(query: SearchQuery, cursor: String? = null): Page {
        val url = base.newBuilder()
            .apply {
                query.collectionKey?.let { addPathSegment("collections").addPathSegment(it) }
                addPathSegment("wallpapers")
            }
            .addQueryParameter("limit", "24")
            .addQueryParameter("sort", when (query.sorting) {
                Sorting.DATE_ADDED, Sorting.RANDOM -> "latest"
                Sorting.VIEWS -> "popularity"
                Sorting.RELEVANCE -> "relevance"
                else -> "trending"
            })
            .apply {
                cursor?.let { addQueryParameter("cursor", it) }
                if (query.collectionKey == null) query.keyword?.let { addQueryParameter("q", it) }
                if (query.live) addQueryParameter("mediaType", "video")
                else if (query.stillOnly || (query.keyword == null && query.collectionKey == null)) addQueryParameter("mediaType", "image")
                if (query.ratios == "portrait") addQueryParameter("orientation", "portrait")
                query.minResolution.apiValue?.split('x')?.let { (longEdge, shortEdge) ->
                    addQueryParameter("minLongEdge", longEdge)
                    addQueryParameter("minShortEdge", shortEdge)
                }
            }.build()
        val json = requestJson(url) ?: throw IOException("Missing PhoneWall catalog")
        val rows = json.getJSONArray("items")
        val items = (0 until rows.length()).mapNotNull { index ->
            runCatching { rows.getJSONObject(index).toWallpaper() }.getOrNull()
        }.filter { item -> query.acceptsMedia(item) && (query.collectionKey != null || item.matchesCatalogText(query.keyword)) }
        items.forEach { known.put(it.id, it) }
        val next = json.optString("nextCursor").takeIf { it.isNotBlank() && it != "null" }
        if (next != null && next == cursor) throw IOException("PhoneWall returned a repeated pagination cursor")
        return Page(items, next)
    }

    suspend fun details(id: String): Wallpaper? {
        known.get(id)?.let { return it }
        val backendId = id.removePrefix(PHONEWALL_VIDEO_PREFIX).removePrefix(PHONEWALL_ID_PREFIX)
        val url = base.newBuilder().addPathSegment("wallpapers").addPathSegment(backendId).build()
        return requestJson(url)?.toWallpaper()?.also { known.put(it.id, it) }
    }

    private suspend fun requestJson(url: okhttp3.HttpUrl): JSONObject? =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(url).header("Accept", "application/json").build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            if (it.code == 404) null
                            else {
                                if (!it.isSuccessful) throw IOException("PhoneWall returned HTTP ${it.code}")
                                JSONObject(it.body?.string() ?: throw IOException("Empty PhoneWall response"))
                            }
                        }
                    }
                    continuation.resumeWith(result)
                }
            })
        }

    private fun JSONObject.mediaUrl(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.startsWith("https://") || it.startsWith("http://localhost:") }

    private fun JSONObject.toWallpaper(): Wallpaper {
        val live = optString("mediaType") == "video"
        val id = (if (live) PHONEWALL_VIDEO_PREFIX else PHONEWALL_ID_PREFIX) + getString("id")
        val media = getJSONObject("media")
        val thumbnail = media.mediaUrl("thumbnail").orEmpty()
        val preview = media.mediaUrl("preview").orEmpty()
        val original = media.mediaUrl("original").orEmpty()
        val video = media.mediaUrl("video")?.takeIf { live }
        val image = if (live) thumbnail else preview.ifBlank { thumbnail.ifBlank { original } }
        if ((!live && image.isBlank()) || (live && video.isNullOrBlank() && original.isBlank())) throw IOException("Missing PhoneWall media URL")
        val rawTags = optJSONArray("tags")
        val tags = (0 until (rawTags?.length() ?: 0)).map { Tag(it.toLong(), rawTags!!.optString(it)) }
        return Wallpaper(
            id=id, imageUrl=image, thumbUrl=thumbnail.ifBlank { image }, smallThumbUrl=thumbnail.ifBlank { image },
            width=optInt("width"), height=optInt("height"), resolution=optString("resolutionClass"),
            category=optString("category"), fileType=optString("mimeType"), fileSize=optLong("fileSize"),
            views=optJSONObject("stats")?.optInt("views") ?: 0, favorites=optJSONObject("stats")?.optInt("favourites") ?: 0,
            colors=(0 until (optJSONArray("dominantColors")?.length() ?: 0)).map { getJSONArray("dominantColors").optString(it) },
            tags=tags, title=optString("title"),
            previewUrl=if (live) video?.takeIf(String::isNotBlank) ?: original else preview.ifBlank { image },
            downloadUrl=if (live) original.ifBlank { video.orEmpty() } else original.ifBlank { image },
        )
    }
}


internal fun Wallpaper.matchesCatalogText(keyword: String?): Boolean {
    if (keyword.isNullOrBlank()) return true
    val separator = Regex("[^a-z0-9]+")
    val terms = keyword.lowercase().split(separator).filter(String::isNotBlank)
    val tokens = (listOf(title, category) + tags.map { it.name })
        .flatMap { it.lowercase().split(separator) }.toSet()
    return terms.all { term -> term in tokens || title.contains(term, ignoreCase = true) }
}
