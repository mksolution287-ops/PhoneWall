package com.lumora.wallpapers.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Wallhaven API v1 — https://wallhaven.cc/help/api. Null query params are omitted by Retrofit. */
interface WallhavenApi {

    @GET("search")
    suspend fun search(
        @Query("q") query: String? = null,
        @Query("categories") categories: String? = null,
        @Query("purity") purity: String? = null,
        @Query("sorting") sorting: String? = null,
        @Query("order") order: String? = null,
        @Query("topRange") topRange: String? = null,
        @Query("atleast") atLeast: String? = null,
        @Query("ratios") ratios: String? = null,
        @Query("colors") colors: String? = null,
        @Query("page") page: Int = 1,
        @Query("seed") seed: String? = null,
    ): SearchResponseDto

    @GET("w/{id}")
    suspend fun wallpaper(@Path("id") id: String): WallpaperResponseDto

    @GET("tag/{id}")
    suspend fun tag(@Path("id") id: Long): TagResponseDto
}

/** Sends the optional API key as the X-API-Key header, only to the API host. */
class ApiKeyInterceptor(private val apiKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (apiKey.isBlank() || request.url.host != API_HOST) return chain.proceed(request)
        return chain.proceed(request.newBuilder().header("X-API-Key", apiKey).build())
    }

    private companion object {
        const val API_HOST = "wallhaven.cc"
    }
}
