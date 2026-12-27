package com.lumora.wallpapers.data.remote

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.lumora.wallpapers.data.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.net.URLEncoder

/**
 * Hand-curated wallpapers: files in a public GitHub repo, described by documents in the Firestore
 * `wallpapers` collection. The whole collection is loaded once and cached, then filtered here.
 * That suits a few hundred wallpapers. Past ~1,000, switch to server-side queries.
 *
 * Filter at Logcat tag "OwnSource" to see what was loaded and why a wallpaper was dropped.
 */
class OwnWallpaperSource(private val db: FirebaseFirestore) {

    data class Page(val items: List<Wallpaper>, val hasMore: Boolean)

    private class Entry(
        val wallpaper: Wallpaper,
        val haystack: String,
        val popularity: Long,
        val createdAt: Long,
        val collections: Set<String>,          // NEW
    )

    private val mutex = Mutex()
    private var cache: Pair<Long, List<Entry>>? = null

    suspend fun fetch(query: SearchQuery, page: Int): Page {
        // Colour searches use Wallhaven palettes; hand-curated items have none.
        if (query.colors != null) {
            Log.d(TAG, "fetch skipped: colour search")
            return Page(emptyList(), false)
        }

        val all = entries()
        val collectionKey = query.collectionKey?.trim()?.lowercase()
// In a collection, membership comes from the Firestore `collections` field.
// `query.query` is only the keyword sent to Wallhaven/Pixabay.
        val words = if (collectionKey != null) emptyList()
        else query.query.orEmpty().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val category = query.category?.pixabay
// Collections show photos AND live items, like a text search.

        val byKind = all.filter { query.acceptsMedia(it.wallpaper) }
        val byCollection = byKind.filter { collectionKey == null || collectionKey in it.collections }
        val byCategory = byCollection.filter { category == null || it.wallpaper.category == category }
        val byWords = byCategory.filter { e -> words.all { it in e.haystack } }
        val byShape = byWords.filter { it.wallpaper.matches(query) }

        Log.d(
            TAG,
            "fetch page=$page live=${query.live} query='${query.query}' collection=$collectionKey category=$category | " +
                    "total=${all.size} -> kind=${byKind.size} -> collection=${byCollection.size} " +
                    "-> category=${byCategory.size} -> words=${byWords.size} -> shape=${byShape.size}",
        )
        if (all.isNotEmpty() && byShape.isEmpty()) {
            Log.w(TAG, "documents exist but none match; the stage where the count drops to 0 is the filter responsible")
        }

        val sorted = byShape.sortedWith(
            compareByDescending<Entry> { if (query.sorting == Sorting.DATE_ADDED) it.createdAt else it.popularity }
                .thenByDescending { it.createdAt }
                .thenBy { it.wallpaper.id },
        )
        val from = (page - 1) * PAGE_SIZE
        return Page(
            items = sorted.drop(from).take(PAGE_SIZE).map { it.wallpaper },
            hasMore = sorted.size > from + PAGE_SIZE,
        )
    }

    suspend fun details(id: String): Wallpaper? {
        val found = entries().firstOrNull { it.wallpaper.id == id }?.wallpaper
        if (found == null) Log.w(TAG, "details: no wallpaper with id=$id")
        return found
    }

    private suspend fun entries(): List<Entry> = mutex.withLock {
        val cached = cache
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.first < CACHE_MS) return@withLock cached.second
        try {
            Log.d(TAG, "loading collection '$COLLECTION' from Firestore")
            val snapshot = db.collection(COLLECTION).get().await()
            val fresh = snapshot.documents.mapNotNull { it.toEntry() }
            Log.d(
                TAG,
                "loaded ${snapshot.size()} documents, ${fresh.size} usable, fromCache=${snapshot.metadata.isFromCache}",
            )
            cache = now to fresh
            fresh
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firestore load failed (PERMISSION_DENIED = rules not published; UNAVAILABLE = offline)", e)
            cached?.second ?: throw e   // offline: serve the stale copy if there is one
        }
    }

    /** Portrait-only and minimum resolution. Wallpapers without width/height are never excluded. */
    private fun Wallpaper.matches(q: SearchQuery): Boolean {
        if (isLive || width == 0 || height == 0) return true
        if (q.ratios == "portrait" && height <= width) return false
        val min = q.minResolution.apiValue?.split('x')?.mapNotNull { it.toIntOrNull() }?.maxOrNull()
        return min == null || maxOf(width, height) >= min
    }

    private fun DocumentSnapshot.toEntry(): Entry? {
        if (get("deletedAt") != null || getString("status")?.let { it != "published" } == true) return null
        val original = get("original") as? Map<*, *>
        if (!(original?.get("fileId") as? String).isNullOrBlank()) return null
        val image = getString("imageUrl")?.trim()?.takeIf { it.isNotEmpty() }?.toCdnUrl()
        if (image == null) {
            Log.w(TAG, "skip $id: missing imageUrl")
            return null
        }
        val live = getBoolean("isLive") == true
        val video = getString("videoUrl")?.trim()?.takeIf { it.isNotEmpty() }?.toCdnUrl()
        if (image.isLocalOnlyMediaUrl() || video?.isLocalOnlyMediaUrl() == true) {
            Log.w(TAG, "skip $id: media URL points to a local development host")
            return null
        }
        if (live && video == null) {
            Log.w(TAG, "skip $id: isLive is true but videoUrl is missing")
            return null
        }

        val imageIsVideo = image.substringBefore('?').substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
        if (imageIsVideo) {
            Log.w(TAG, "$id: imageUrl is a video file ($image). Use a jpg/png poster frame, or the tile will be blank")
        }

        val title = getString("title").orEmpty().trim()
        val category = getString("category").orEmpty().trim().lowercase()
        if (!live && category !in KNOWN_CATEGORIES) {
            Log.w(TAG, "$id: category '$category' is not one of $KNOWN_CATEGORIES, so category chips won't show it")
        }
        val tags = (get("tags") as? List<*>).orEmpty().mapNotNull { (it as? String)?.trim()?.lowercase() }
        val w = getLong("width")?.toInt() ?: 0
        val h = getLong("height")?.toInt() ?: 0
        val thumb = getString("thumbUrl")?.trim()?.takeIf { it.isNotEmpty() }?.toCdnUrl()
            ?: if (imageIsVideo) image else resized(image, 480)

        Log.d(TAG, "parsed $id title='$title' category='$category' live=$live ${w}x$h")

        val wallpaper = Wallpaper(
            id = (if (live) OWN_VIDEO_PREFIX else OWN_ID_PREFIX) + id,
            imageUrl = image,
            downloadUrl = if (live) video!! else image,
            thumbUrl = thumb,
            smallThumbUrl = if (thumb == image || imageIsVideo) thumb else resized(image, 240),
            width = w,
            height = h,
            resolution = if (w > 0 && h > 0) "${w}x$h" else "",
            category = category,
            fileType = if (live) "video/mp4" else "image/*",
            uploader = getString("credit")?.takeIf { it.isNotBlank() },
            title = title,
        )
        val collections = (get("collections") as? List<*>).orEmpty()
            .mapNotNull { (it as? String)?.trim()?.lowercase() }
            .toSet()

        return Entry(
            wallpaper = wallpaper,
            haystack = (listOf(title, category) + tags).joinToString(" ").lowercase(),
            popularity = getLong("popularity") ?: 0L,
            createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            collections = collections,
        )
    }

    /**
     * Turns a pasted GitHub page link (github.com/USER/REPO/blob/BRANCH/PATH) into the CDN URL
     * that serves the actual file. Any other URL is returned unchanged.
     */
    private fun String.toCdnUrl(): String {
        val normalized = replace("https://cdn.js.delivr.net/gh/", "https://cdn.jsdelivr.net/gh/")
            .replace("/gh/mksolution287-ops/phonewall/-wallpaper@", "/gh/mksolution287-ops/phonewall-wallpaper@")
        val match = GITHUB_FILE_URL.matchEntire(normalized) ?: return normalized
        val (user, repo, branch, path) = match.destructured
        return "https://cdn.jsdelivr.net/gh/$user/$repo@$branch/$path"
    }

    private fun String.isLocalOnlyMediaUrl(): Boolean {
        val host = runCatching { java.net.URI(this).host?.lowercase() }.getOrNull().orEmpty()
        return host == "localhost" || host == "127.0.0.1" || host == "0.0.0.0" || host == "10.0.2.2"
    }

    /**
     * Fallback thumbnail when a document has no `thumbUrl`: wsrv.nl, a free third-party image
     * resizer. Without it, grid tiles would download the full-size file. Set USE_RESIZER = false
     * to disable it, or add a `thumbUrl` to each document instead.
     */
    private fun resized(url: String, width: Int): String =
        if (USE_RESIZER) "https://wsrv.nl/?url=${URLEncoder.encode(url, "UTF-8")}&w=$width&output=webp&q=80" else url

    private companion object {
        const val TAG = "OwnSource"
        const val COLLECTION = "wallpapers"
        const val PAGE_SIZE = 24
        const val CACHE_MS = 30 * 60 * 1000L
        const val USE_RESIZER = true
        val GITHUB_FILE_URL = Regex("""https://github\.com/([^/]+)/([^/]+)/(?:blob|raw)/([^/]+)/(.+)""")
        val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v")
        val KNOWN_CATEGORIES = WallpaperCategory.entries.map { it.pixabay }.toSet()
    }
}
