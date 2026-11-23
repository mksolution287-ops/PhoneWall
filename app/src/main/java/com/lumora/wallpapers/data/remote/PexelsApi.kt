package com.lumora.wallpapers.data.remote

import com.lumora.wallpapers.data.model.PEXELS_ID_PREFIX
import com.lumora.wallpapers.data.model.Wallpaper
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Pexels API v1 — https://www.pexels.com/api/documentation/ */
interface PexelsApi {

    @GET("search")
    suspend fun search(
        @Query("query") query: String,
        @Query("orientation") orientation: String? = null,
        @Query("size") size: String? = null,
        @Query("color") color: String? = null,
        @Query("locale") locale: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = PER_PAGE,
    ): PexelsPageDto

    /** Hand-picked by the Pexels team; refreshed at least hourly. */
    @GET("curated")
    suspend fun curated(
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = PER_PAGE,
    ): PexelsPageDto

    @GET("photos/{id}")
    suspend fun photo(@Path("id") id: Long): PexelsPhotoDto

    companion object {
        /** Matches Wallhaven's 24 so both sources contribute evenly to each mixed page. */
        const val PER_PAGE = 24
    }
}

/** Pexels expects the raw key in the Authorization header (no "Bearer" prefix). */
class PexelsAuthInterceptor(private val apiKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (apiKey.isBlank() || request.url.host != HOST) return chain.proceed(request)
        return chain.proceed(request.newBuilder().header("Authorization", apiKey).build())
    }

    private companion object {
        const val HOST = "api.pexels.com"
    }
}

@Serializable
data class PexelsPageDto(
    val page: Int = 1,
    @SerialName("per_page") val perPage: Int = 0,
    @SerialName("total_results") val totalResults: Int = 0,
    val photos: List<PexelsPhotoDto> = emptyList(),
    @SerialName("next_page") val nextPage: String? = null,
)

@Serializable
data class PexelsPhotoDto(
    val id: Long,
    val width: Int = 0,
    val height: Int = 0,
    val url: String = "",
    val photographer: String = "",
    @SerialName("photographer_url") val photographerUrl: String = "",
    @SerialName("avg_color") val avgColor: String? = null,
    val src: PexelsSrcDto = PexelsSrcDto(),
    val alt: String? = null,
)

@Serializable
data class PexelsSrcDto(
    val original: String = "",
    val large2x: String = "",
    val large: String = "",
    val medium: String = "",
    val small: String = "",
    val portrait: String = "",
    val tiny: String = "",
)

/**
 * `original` can be 6000px+ and 10 MB+, too heavy to set as a wallpaper. Pexels resizes on the fly
 * from query parameters, so we ask for a phone-friendly height while keeping the aspect ratio.
 */
private const val APPLY_PARAMS = "?auto=compress&cs=tinysrgb&h=2560"

fun PexelsPhotoDto.toDomain() = Wallpaper(
    id = "$PEXELS_ID_PREFIX$id",
    imageUrl = src.original + APPLY_PARAMS,
    downloadUrl = src.original,
    // `large` fits inside 940×650 without cropping, so tiles keep the photo's real shape.
    thumbUrl = src.large.ifBlank { src.medium },
    smallThumbUrl = src.small.ifBlank { src.tiny },
    width = width,
    height = height,
    resolution = "${width}x$height",
    fileType = "image/jpeg",
    colors = listOfNotNull(avgColor),
    uploader = photographer.ifBlank { null },
    pageUrl = url,
)

fun String.pexelsNumericId(): Long? = removePrefix(PEXELS_ID_PREFIX).toLongOrNull()