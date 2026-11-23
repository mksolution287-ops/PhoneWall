package com.lumora.wallpapers

import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.lumora.wallpapers.data.local.LumoraDatabase
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.userPreferencesStore
import com.lumora.wallpapers.data.remote.ApiKeyInterceptor
import com.lumora.wallpapers.data.remote.PexelsApi
import com.lumora.wallpapers.data.remote.PexelsAuthInterceptor
import com.lumora.wallpapers.data.remote.WallhavenApi
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.system.AutoWallpaperScheduler
import com.lumora.wallpapers.system.WallpaperApplier
import com.lumora.wallpapers.system.WallpaperDownloader
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Hand-rolled dependency container. Swap for Hilt/Koin if the app grows. */
class AppContainer(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val apiClient: OkHttpClient = baseClient.newBuilder()
        .addInterceptor(ApiKeyInterceptor(BuildConfig.WALLHAVEN_API_KEY))
        .addInterceptor(PexelsAuthInterceptor(BuildConfig.PEXELS_API_KEY))
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
            }
        }
        .build()

    private val converter = json.asConverterFactory("application/json".toMediaType())

    private val api: WallhavenApi = Retrofit.Builder()
        .baseUrl(BuildConfig.WALLHAVEN_BASE_URL)
        .client(apiClient)
        .addConverterFactory(converter)
        .build()
        .create(WallhavenApi::class.java)

    private val pexelsApi: PexelsApi = Retrofit.Builder()
        .baseUrl(BuildConfig.PEXELS_BASE_URL)
        .client(apiClient)
        .addConverterFactory(converter)
        .build()
        .create(PexelsApi::class.java)

    private val database: LumoraDatabase =
        Room.databaseBuilder(context, LumoraDatabase::class.java, "lumora.db").build()

    val imageLoader: ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { baseClient })) }
        .crossfade(true)
        .build()

    val preferences = UserPreferencesRepository(context.userPreferencesStore)
    val repository = WallpaperRepository(
        wallhaven = api,
        pexels = pexelsApi,
        favoritesDao = database.favoritesDao(),
        pexelsEnabled = BuildConfig.PEXELS_API_KEY.isNotBlank(),
    )
    val wallpaperApplier = WallpaperApplier(context, imageLoader)
    val downloader = WallpaperDownloader(context)
    val autoWallpaperScheduler = AutoWallpaperScheduler(context)
}