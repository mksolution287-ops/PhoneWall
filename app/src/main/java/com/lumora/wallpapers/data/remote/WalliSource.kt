package com.lumora.wallpapers.data.remote

import android.util.Log
import com.lumora.wallpapers.data.model.AppError
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Tag
import com.lumora.wallpapers.data.model.WALLI_ID_PREFIX
import com.lumora.wallpapers.data.model.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** Same shape as the Pixabay/own page results (`items` + `hasMore`). */
class WalliPage(val items: List<Wallpaper>, val hasMore: Boolean)

/**
 * Walli (unofficial API, https://github.com/sumitkolhe/walli-api).
 *
 * - /wallpaper?type=recent|popular&page=N  → 24 per page, real paging
 * - /random?count=N                        → no paging
 * - /search?query=X&count=N                → NO paging, only a count, so we ask for page*24 and drop the earlier pages
 *
 * Walli has no "get by id" endpoint, so every wallpaper we load is remembered for [details].
 *
 * Logging: everything uses the tag "Walli". Wallpaper ids from this source start with "walli-".
 */
class WalliSource(
    private val client: OkHttpClient,
    baseUrl: String = "https://walli-api-ruddy.vercel.app/",
) {
    private val base: HttpUrl = baseUrl.toHttpUrl()
    private val known = ConcurrentHashMap<String, Wallpaper>()

    suspend fun fetch(query: SearchQuery, page: Int): WalliPage {
        // Walli has no categories we can map to, so use the category's keyword as a search term.
        val term = query.query?.takeIf { it.isNotBlank() } ?: query.category?.keyword
        Log.d(TAG, "fetch(page=$page, term=$term, sorting=${query.sorting})")
        val result = if (term != null) search(term, page) else browse(query.sorting, page)
        Log.i(
            TAG,
            "fetch OK page=$page → ${result.items.size} wallpapers, hasMore=${result.hasMore}, " +
                    "first=${result.items.firstOrNull()?.id}",
        )
        return result
    }

    fun details(id: String): Wallpaper? {
        val hit = known[id]
        Log.d(TAG, "details($id) → ${if (hit != null) "found in memory" else "NOT found (never loaded this session)"}")
        return hit
    }

    private suspend fun browse(sorting: Sorting, page: Int): WalliPage {
        if (sorting == Sorting.RANDOM) {
            val items = parse(get(url("random") { addQueryParameter("count", PAGE_SIZE.toString()) }))
            return WalliPage(items, hasMore = page < MAX_PAGES)
        }
        val type = when (sorting) {
            Sorting.TOPLIST, Sorting.VIEWS, Sorting.FAVORITES -> "popular"
            else -> "recent"
        }
        val items = parse(
            get(url("wallpaper") {
                addQueryParameter("type", type)
                addQueryParameter("page", page.toString())
            }),
        )
        return WalliPage(items, hasMore = items.size >= PAGE_SIZE)
    }

    private suspend fun search(term: String, page: Int): WalliPage {
        if (page > MAX_SEARCH_PAGES) {
            Log.d(TAG, "search page=$page beyond limit ($MAX_SEARCH_PAGES), stopping")
            return WalliPage(emptyList(), hasMore = false)
        }
        val count = page * PAGE_SIZE
        val all = parse(get(url("search") {
            addQueryParameter("query", term)
            addQueryParameter("count", count.toString())
        }))
        return WalliPage(
            items = all.drop((page - 1) * PAGE_SIZE),
            hasMore = all.size >= count && page < MAX_SEARCH_PAGES,
        )
    }

    private fun url(path: String, params: HttpUrl.Builder.() -> Unit): HttpUrl =
        base.newBuilder().addPathSegment(path).apply(params).build()

    private suspend fun get(url: HttpUrl): JSONArray = withContext(Dispatchers.IO) {
        Log.d(TAG, "GET $url")
        val start = System.currentTimeMillis()
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val ms = System.currentTimeMillis() - start
                val body = response.body?.string()?.trim().orEmpty()
                Log.d(TAG, "← HTTP ${response.code} in ${ms}ms, ${body.length} chars")
                if (response.code == 429) throw AppException(AppError.RATE_LIMITED)
                if (!response.isSuccessful) {
                    Log.e(TAG, "Request failed: HTTP ${response.code}, body=${body.take(200)}")
                    throw AppException(AppError.UNKNOWN)
                }
                // Errors come back as {"message": "something went wrong"}
                if (!body.startsWith("[")) {
                    Log.e(TAG, "Expected a JSON array but got: ${body.take(200)}")
                    throw AppException(AppError.UNKNOWN)
                }
                JSONArray(body)
            }
        } catch (e: AppException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Request error for $url: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    private fun parse(array: JSONArray): List<Wallpaper> {
        val items = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.toWallpaper() }
        val skipped = array.length() - items.size
        if (skipped > 0) Log.w(TAG, "Skipped $skipped of ${array.length()} items (missing id or download links)")
        items.forEach { known[it.id] = it }
        Log.d(TAG, "Parsed ${items.size} wallpapers (${known.size} remembered in total)")
        return items
    }

    private fun JSONObject.toWallpaper(): Wallpaper? {
        val rawId = optString("id").ifBlank { return null }
        val links = optJSONObject("download_links") ?: return null
        val original = links.optString("original").secure().ifBlank { return null }
        val thumb = links.optString("thumbnail").secure().ifBlank { original }
        val title = optString("title").trim()
        val tagArray = optJSONArray("tags")
        val tags = if (tagArray == null) emptyList() else (0 until tagArray.length()).map { i ->
            val name = tagArray.optString(i)
            Tag(name.hashCode().toLong(), name)
        }
        return Wallpaper(
            id = WALLI_ID_PREFIX + rawId,
            imageUrl = original,
            thumbUrl = thumb,
            smallThumbUrl = thumb,
            // Walli's thumbnails are 800x800 squares and the API gives no real dimensions.
            width = 800,
            height = 800,
            // Real resolution isn't known; the home hero card shows this line, so use the title.
            resolution = title,
            fileType = original.substringBefore('?').substringAfterLast('.', "jpg"),
            favorites = optString("likes").toIntOrNull() ?: 0,
            views = optString("downloads").toIntOrNull() ?: 0,
            uploader = optString("artist_name").ifBlank { null },
            tags = tags,
            title = title,
            downloadUrl = original,
        )
    }

    /** Older responses use http://; Android blocks cleartext by default. */
    private fun String.secure() = if (startsWith("http://")) "https://" + removePrefix("http://") else this

    private companion object {
        const val TAG = "Walli"
        const val PAGE_SIZE = 24
        const val MAX_PAGES = 5
        const val MAX_SEARCH_PAGES = 4
    }
}