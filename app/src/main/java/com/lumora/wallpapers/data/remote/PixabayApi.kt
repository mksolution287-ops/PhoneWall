package com.lumora.wallpapers.data.remote

import com.lumora.wallpapers.data.model.*
import kotlinx.serialization.Serializable
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface PixabayApi {

    @GET("api/")
    suspend fun images(
        @Query("q") query: String? = null,
        @Query("image_type") imageType: String = "photo",
        @Query("orientation") orientation: String? = null,   // horizontal | vertical
        @Query("category") category: String? = null,
        @Query("min_width") minWidth: Int? = null,
        @Query("min_height") minHeight: Int? = null,
        @Query("colors") colors: String? = null,
        @Query("editors_choice") editorsChoice: Boolean? = null,
        @Query("safesearch") safeSearch: Boolean = true,
        @Query("order") order: String = "popular",           // popular | latest
        @Query("id") id: Long? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = PER_PAGE,
    ): PixabayImagePageDto

    @GET("api/videos/")
    suspend fun videos(
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("min_width") minWidth: Int? = null,
        @Query("editors_choice") editorsChoice: Boolean? = null,
        @Query("safesearch") safeSearch: Boolean = true,
        @Query("order") order: String = "popular",
        @Query("id") id: Long? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = PER_PAGE,
    ): PixabayVideoPageDto

    companion object { const val PER_PAGE = 24 }
}

/** Pixabay takes the key as a `key` query parameter, so only attach it to the API host. */
class PixabayAuthInterceptor(private val apiKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (apiKey.isBlank() || request.url.host != HOST) return chain.proceed(request)
        val url = request.url.newBuilder().addQueryParameter("key", apiKey).build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
    private companion object { const val HOST = "pixabay.com" }
}

@Serializable
data class PixabayImagePageDto(
    val total: Int = 0, val totalHits: Int = 0, val hits: List<PixabayImageDto> = emptyList(),
)

@Serializable
data class PixabayImageDto(
    val id: Long,
    val pageURL: String = "",
    val tags: String = "",
    val previewURL: String = "",
    val webformatURL: String = "",
    val largeImageURL: String = "",
    val fullHDURL: String? = null,   // full API access only
    val imageURL: String? = null,    // full API access only
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val imageSize: Long = 0,
    val views: Int = 0,
    val likes: Int = 0,
    val user: String = "",
)

@Serializable
data class PixabayVideoPageDto(
    val total: Int = 0, val totalHits: Int = 0, val hits: List<PixabayVideoDto> = emptyList(),
)

@Serializable
data class PixabayVideoDto(
    val id: Long,
    val pageURL: String = "",
    val tags: String = "",
    val duration: Int = 0,
    val videos: PixabayVideoSizesDto = PixabayVideoSizesDto(),
    val views: Int = 0,
    val likes: Int = 0,
    val user: String = "",
)

@Serializable
data class PixabayVideoSizesDto(
    val large: PixabayVideoFileDto = PixabayVideoFileDto(),
    val medium: PixabayVideoFileDto = PixabayVideoFileDto(),
    val small: PixabayVideoFileDto = PixabayVideoFileDto(),
    val tiny: PixabayVideoFileDto = PixabayVideoFileDto(),
)

@Serializable
data class PixabayVideoFileDto(
    val url: String = "", val width: Int = 0, val height: Int = 0,
    val size: Long = 0, val thumbnail: String = "",
)

fun PixabayImageDto.toDomain(): Wallpaper {
    val applyUrl = fullHDURL?.takeIf { it.isNotBlank() } ?: largeImageURL
    val original = imageURL?.takeIf { it.isNotBlank() } ?: applyUrl
    return Wallpaper(
        id = "$PIXABAY_ID_PREFIX$id",
        imageUrl = applyUrl,
        downloadUrl = original,
        thumbUrl = webformatURL,
        smallThumbUrl = webformatURL.replace("_640", "_340"),
        width = imageWidth, height = imageHeight,
        resolution = "${imageWidth}x$imageHeight",
        fileType = "image/jpeg", fileSize = imageSize,
        views = views, favorites = likes,
        uploader = user.ifBlank { null },
        pageUrl = pageURL,
    )
}

fun PixabayVideoDto.toDomain(): Wallpaper {
    val file = listOf(videos.large, videos.medium, videos.small, videos.tiny).first { it.url.isNotBlank() }
    val thumb = listOf(videos.medium, videos.large, videos.small, videos.tiny)
        .firstNotNullOfOrNull { it.thumbnail.ifBlank { null } } ?: ""
    return Wallpaper(
        id = "$PIXABAY_VIDEO_PREFIX$id",
        imageUrl = thumb,
        downloadUrl = file.url,
        thumbUrl = thumb,
        smallThumbUrl = videos.small.thumbnail.ifBlank { thumb },
        width = file.width, height = file.height,
        resolution = "${file.width}x${file.height}",
        fileType = "video/mp4", fileSize = file.size,
        views = views, favorites = likes,
        uploader = user.ifBlank { null },
        pageUrl = pageURL,
    )
}

fun String.pixabayNumericId(): Long? =
    removePrefix(PIXABAY_VIDEO_PREFIX).removePrefix(PIXABAY_ID_PREFIX).toLongOrNull()