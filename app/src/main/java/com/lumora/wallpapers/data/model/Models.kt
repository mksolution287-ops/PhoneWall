package com.lumora.wallpapers.data.model

import com.google.firebase.firestore.FirebaseFirestoreException
import com.lumora.wallpapers.data.remote.WallpaperDto
import retrofit2.HttpException
import java.io.IOException

data class Wallpaper(
    val id: String,
    val imageUrl: String,
    val thumbUrl: String,
    val smallThumbUrl: String = thumbUrl,
    val width: Int,
    val height: Int,
    val resolution: String,
    val category: String = "",
    val fileType: String = "",
    val fileSize: Long = 0,
    val views: Int = 0,
    val favorites: Int = 0,
    val colors: List<String> = emptyList(),
    val uploader: String? = null,
    val tags: List<Tag> = emptyList(),
    val pageUrl: String = "",
    /** Full-quality file for downloads. Defaults to [imageUrl]; Pexels uses the untouched original. */
    val downloadUrl: String = imageUrl,
    val title: String = "",
    val previewUrl: String = "",
) {
//    val source: WallpaperSource
//        get() = if (id.startsWith(PEXELS_ID_PREFIX)) WallpaperSource.PEXELS else WallpaperSource.WALLHAVEN

    /** Width / height, for Modifier.aspectRatio in staggered grids. Falls back to a phone ratio. */

// inside Wallpaper
    val source: WallpaperSource
        get() = when {
            id.isOwnId() -> WallpaperSource.OWN
            id.startsWith(PIXABAY_ID_PREFIX) -> WallpaperSource.PIXABAY
            id.startsWith(WALLI_ID_PREFIX) -> WallpaperSource.WALLI
            id.isPhoneWallId() -> WallpaperSource.PHONEWALL
            else -> WallpaperSource.WALLHAVEN
        }

    val isLive: Boolean
        get() = id.startsWith(PIXABAY_VIDEO_PREFIX) || id.startsWith(OWN_VIDEO_PREFIX) || id.startsWith(PHONEWALL_VIDEO_PREFIX)

    val aspectRatio: Float get() = if (width > 0 && height > 0) width.toFloat() / height else PHONE_RATIO

    val fileExtension: String
        get() {
            val path = downloadUrl.substringBefore('?').substringBefore('#')
            val lastSegment = path.substringAfterLast('/')
            val fromPath = lastSegment.substringAfterLast('.', "").lowercase()
                .takeIf { it.length in 2..5 && it != lastSegment.lowercase() }
            if (fromPath != null) return fromPath
            return when (fileType.substringBefore(';').lowercase()) {
                "video/mp4" -> "mp4"
                "video/webm" -> "webm"
                "video/quicktime" -> "mov"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/avif" -> "avif"
                "image/gif" -> "gif"
                else -> fileType.substringAfterLast('/').takeIf { it.length in 2..5 } ?: if (isLive) "mp4" else "jpg"
            }
        }

    private companion object {
        const val PHONE_RATIO = 9f / 19.5f
    }
}

data class Tag(val id: Long, val name: String)

/** Where wallpapers come from. Pexels IDs are prefixed so they never clash with Wallhaven IDs. */
//enum class WallpaperSource { WALLHAVEN, PEXELS }

const val PEXELS_ID_PREFIX = "pexels-"

const val PIXABAY_ID_PREFIX = "pixabay-"
const val PIXABAY_VIDEO_PREFIX = "pixabay-v-"

const val OWN_ID_PREFIX = "own-"
const val OWN_VIDEO_PREFIX = "ownlive-"
fun String.isOwnId() = startsWith(OWN_ID_PREFIX) || startsWith(OWN_VIDEO_PREFIX)
const val PHONEWALL_ID_PREFIX = "phonewall-"
const val PHONEWALL_VIDEO_PREFIX = "phonewall-v-"
fun String.isPhoneWallId() = startsWith(PHONEWALL_ID_PREFIX) || startsWith(PHONEWALL_VIDEO_PREFIX)

// add next to the other prefixes
const val WALLI_ID_PREFIX = "walli-"

// add WALLI
enum class WallpaperSource { WALLHAVEN, PIXABAY, OWN, WALLI, PHONEWALL }

fun WallpaperDto.toDomain() = Wallpaper(

    id = id,
    imageUrl = path,
    // `large`/`small` are fixed 3:2 landscape crops; `original` keeps the real aspect ratio,
    // so portrait wallpapers are not zoomed in when shown in tall tiles.
    thumbUrl = thumbs.original.ifBlank { thumbs.large },
    smallThumbUrl = thumbs.small.ifBlank { thumbs.large },
    width = width,
    height = height,
    resolution = resolution,
    category = category,
    fileType = fileType,
    fileSize = fileSize,
    views = views,
    favorites = favorites,
    colors = colors,
    uploader = uploader?.username,
    tags = tags.map { Tag(it.id, it.name) },
    pageUrl = url,

)

/** Wallhaven query values (`sorting`, `topRange`, ...). These are API tokens, not UI text. */
enum class Sorting(val apiValue: String) {
    DATE_ADDED("date_added"), RELEVANCE("relevance"), RANDOM("random"),
    VIEWS("views"), FAVORITES("favorites"), TOPLIST("toplist"),
}

enum class TopRange(val apiValue: String) {
    DAY("1d"), WEEK("1w"), MONTH("1M"), YEAR("1y"),
}

enum class ContentCategory { GENERAL, ANIME, PEOPLE }

enum class MinResolution(val apiValue: String?) {
    ANY(null), FHD("1920x1080"), QHD("2560x1440"), UHD("3840x2160"),
}

enum class WallpaperTarget { HOME, LOCK, BOTH }

/** `pixabay` is Pixabay's category token; `keyword` stands in for it on Wallhaven, which has no categories. */
enum class WallpaperCategory(val pixabay: String, val keyword: String) {
    NATURE("nature", "nature"),
    ANIMALS("animals", "Animals"),
    BACKGROUNDS("backgrounds", "abstract"),
    PLACES("places", "landscape"),
    TRAVEL("travel", "landscape"),
    BUILDINGS("buildings", "architecture"),
    FOOD("food", "food"),
    SPORTS("sports", "football"),
    TRANSPORTATION("transportation", "cars"),
    SCIENCE("science", "science fiction"),
    COMPUTER("computer", "technology"),
    MUSIC("music", "music"),
    FEELINGS("feelings", "love"),
    FASHION("fashion", "fashion"),
}

data class SearchQuery(
    val query: String? = null,
    val sorting: Sorting = Sorting.DATE_ADDED,
    val topRange: TopRange? = null,
    val colors: String? = null,
    val categories: Set<ContentCategory> = ContentCategory.entries.toSet(),
    val minResolution: MinResolution = MinResolution.ANY,
    val ratios: String? = null,
    val category: WallpaperCategory? = null,
    val live: Boolean = false,
    /** Sources to mix. Tag searches (`id:123`) are Wallhaven-only, so they narrow this. */
    val sources: Set<WallpaperSource> = WallpaperSource.entries.toSet(),
    val collectionKey: String? = null,
    val stillOnly: Boolean = false,
) {
    /** "111"-style flags in general/anime/people order. */
    val categoriesParam: String
        get() = ContentCategory.entries.joinToString("") { if (it in categories) "1" else "0" }

    val keyword: String?
        get() = query?.takeIf(String::isNotBlank) ?: category?.keyword

    fun normalized(): SearchQuery = copy(
        query = query?.trim()?.takeIf(String::isNotBlank),
        collectionKey = collectionKey?.trim()?.takeIf(String::isNotBlank),
    )

    fun acceptsMedia(wallpaper: Wallpaper): Boolean = when {
        live -> wallpaper.isLive
        stillOnly || (keyword == null && collectionKey == null) -> !wallpaper.isLive
        else -> true
    }

}

/** User-facing failure kinds; the UI maps each to a string resource. */

enum class AppError { NETWORK, RATE_LIMITED, UNAUTHORIZED, UNKNOWN }

fun Throwable.toAppError(): AppError = when (this) {
    is HttpException -> when (code()) {
        429 -> AppError.RATE_LIMITED
        401, 403 -> AppError.UNAUTHORIZED
        else -> AppError.UNKNOWN
    }
    is IOException -> AppError.NETWORK
    is FirebaseFirestoreException -> when (code) {
        FirebaseFirestoreException.Code.UNAVAILABLE -> AppError.NETWORK
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> AppError.UNAUTHORIZED
        else -> AppError.UNKNOWN
    }
    else -> AppError.UNKNOWN
}

class AppException(val error: AppError, cause: Throwable? = null) : Exception(cause)
