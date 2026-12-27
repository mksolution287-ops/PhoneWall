package com.lumora.wallpapers

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import okio.Path.Companion.toOkioPath
import com.google.firebase.firestore.FirebaseFirestore
import com.lumora.wallpapers.data.local.LumoraDatabase
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.userPreferencesStore
import com.lumora.wallpapers.data.remote.ApiKeyInterceptor
import com.lumora.wallpapers.data.remote.OwnWallpaperSource
import com.lumora.wallpapers.data.remote.PixabayApi
import com.lumora.wallpapers.data.remote.PixabayAuthInterceptor
import com.lumora.wallpapers.data.remote.WallhavenApi
import com.lumora.wallpapers.data.remote.WalliSource
import com.lumora.wallpapers.data.remote.PhoneWallSource
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.live.LiveWallpaperApplier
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
import coil3.video.VideoFrameDecoder
import com.lumora.wallpapers.ads.AdsManager
import com.lumora.wallpapers.ads.RemoteConfigManager
import com.lumora.wallpapers.analytics.AppAnalytics


/** Hand-rolled dependency container. Swap for Hilt/Koin if the app grows. */
class AppContainer(context: Context) {

    // inside the class
    val remoteConfig = RemoteConfigManager()
    val analytics = AppAnalytics(context)
    val ads =
        AdsManager(context.applicationContext as Application, remoteConfig.adConfig, analytics)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val apiClient: OkHttpClient = baseClient.newBuilder()
        .apply {
            // Logging first: it then sees the request BEFORE the Pixabay key is appended to the URL.
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
            }
        }
        .addInterceptor(ApiKeyInterceptor(BuildConfig.WALLHAVEN_API_KEY))
        .addInterceptor(PixabayAuthInterceptor(BuildConfig.PIXABAY_API_KEY))
        .build()

    private val converter = json.asConverterFactory("application/json".toMediaType())

    private val api: WallhavenApi = Retrofit.Builder()
        .baseUrl(BuildConfig.WALLHAVEN_BASE_URL)
        .client(apiClient)
        .addConverterFactory(converter)
        .build()
        .create(WallhavenApi::class.java)

    private val pixabayApi: PixabayApi = Retrofit.Builder()
        .baseUrl(BuildConfig.PIXABAY_BASE_URL)   // "https://pixabay.com/"
        .client(apiClient)
        .addConverterFactory(converter)
        .build()
        .create(PixabayApi::class.java)

    private val database: LumoraDatabase =
        Room.databaseBuilder(context, LumoraDatabase::class.java, "lumora.db")
            // .addMigrations(MIGRATION_1_2)   // see the Room step from the earlier list
            .build()

    val imageLoader: ImageLoader = ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { baseClient }))
            add(VideoFrameDecoder.Factory())
        }
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, 0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("coil_wallpapers").toOkioPath())
                .maxSizeBytes(256L * 1024L * 1024L)
                .build()
        }
        .crossfade(true)
        .build()

    val preferences = UserPreferencesRepository(context.userPreferencesStore)
    private val ownSource = OwnWallpaperSource(FirebaseFirestore.getInstance())

    // Plain client on purpose: apiClient's interceptors add the Wallhaven/Pixabay keys,
    // and those must not be sent to the Walli host.
    private val walliSource = WalliSource(baseClient)   // defaults to https://walli-api-ruddy.vercel.app/
    private val phoneWallSource = PhoneWallSource(baseClient)

    val repository = WallpaperRepository(
        wallhaven = api,
        pixabay = pixabayApi,
        own = ownSource,
        walli = walliSource,
        phoneWall = phoneWallSource,
        favoritesDao = database.favoritesDao(),
        pixabayEnabled = BuildConfig.PIXABAY_API_KEY.isNotBlank(),
    )
    val wallpaperApplier = WallpaperApplier(context, imageLoader)
    val liveWallpaperApplier = LiveWallpaperApplier(context, baseClient)   // new
    val downloader = WallpaperDownloader(context)
    val autoWallpaperScheduler = AutoWallpaperScheduler(context)
}
