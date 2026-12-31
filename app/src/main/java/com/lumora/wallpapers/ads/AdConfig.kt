package com.lumora.wallpapers.ads

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.lumora.wallpapers.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val FULL = PlacementPolicy(loadMode = LoadMode.PRELOAD)
// Banner retries default to 0 so the app does not compete with SDK refresh.
private val BANNER = PlacementPolicy(maxRetries = 0)
private val APP_OPEN = FULL.copy(maxAgeSec = 4 * 3600)
private val NATIVE = PlacementPolicy()

/** Defaults = Google TEST ad units. */
data class AdConfig(
    val adsEnabled: Boolean = true,
    val bannerEnabled: Boolean = true,
    val interstitialEnabled: Boolean = true,
    val appOpenEnabled: Boolean = true,
    val nativeStandardEnabled: Boolean = true,
    val nativeLargeEnabled: Boolean = true,

    val bannerId: String = "ca-app-pub-3940256099942544/9214589741",
    val interstitialId: String = "ca-app-pub-3940256099942544/1033173712",
    val appOpenId: String = "ca-app-pub-3940256099942544/9257395921",
    val nativeStandardId: String = "ca-app-pub-3940256099942544/2247696110",
    val nativeLargeId: String = "ca-app-pub-3940256099942544/2247696110",

    val interstitialIntervalSec: Long = 60,
    val interstitialEveryNActions: Long = 3,
    val appOpenCooldownSec: Long = 120,
    val nativeEveryNItems: Long = 8,

    val bannerPolicy: PlacementPolicy = BANNER,
    val interstitialPolicy: PlacementPolicy = FULL,
    val appOpenPolicy: PlacementPolicy = APP_OPEN,
    val nativeStandardPolicy: PlacementPolicy = NATIVE,
    val nativeLargePolicy: PlacementPolicy = NATIVE,
    /** False until Remote Config has been applied (or timed out). No ad is requested before that. */
    val isResolved: Boolean = false,
) {
    fun nativePolicy(size: NativeAdSize) = if (size == NativeAdSize.LARGE) nativeLargePolicy else nativeStandardPolicy

    object Keys {
        const val ADS_ENABLED = "ads_enabled"
        const val BANNER_ENABLED = "banner_enabled"
        const val INTERSTITIAL_ENABLED = "interstitial_enabled"
        const val APP_OPEN_ENABLED = "app_open_enabled"
        const val NATIVE_STANDARD_ENABLED = "native_standard_enabled"
        const val NATIVE_LARGE_ENABLED = "native_large_enabled"
        const val BANNER_ID = "banner_unit_id"
        const val INTERSTITIAL_ID = "interstitial_unit_id"
        const val APP_OPEN_ID = "app_open_unit_id"
        const val NATIVE_STANDARD_ID = "native_standard_unit_id"
        const val NATIVE_LARGE_ID = "native_large_unit_id"
        const val INTERSTITIAL_INTERVAL = "interstitial_interval_sec"
        const val INTERSTITIAL_EVERY_N = "interstitial_every_n_actions"
        const val APP_OPEN_COOLDOWN = "app_open_cooldown_sec"
        const val NATIVE_EVERY_N = "native_every_n_items"
    }

    private fun policies() = mapOf(
        "banner" to bannerPolicy, "interstitial" to interstitialPolicy, "app_open" to appOpenPolicy,
        "native_standard" to nativeStandardPolicy, "native_large" to nativeLargePolicy,
    )

    fun toDefaults(): Map<String, Any> = mapOf<String, Any>(
        Keys.ADS_ENABLED to adsEnabled, Keys.BANNER_ENABLED to bannerEnabled,
        Keys.INTERSTITIAL_ENABLED to interstitialEnabled, Keys.APP_OPEN_ENABLED to appOpenEnabled,
        Keys.NATIVE_STANDARD_ENABLED to nativeStandardEnabled, Keys.NATIVE_LARGE_ENABLED to nativeLargeEnabled,
        Keys.BANNER_ID to bannerId, Keys.INTERSTITIAL_ID to interstitialId, Keys.APP_OPEN_ID to appOpenId,
        Keys.NATIVE_STANDARD_ID to nativeStandardId, Keys.NATIVE_LARGE_ID to nativeLargeId,
        Keys.INTERSTITIAL_INTERVAL to interstitialIntervalSec, Keys.INTERSTITIAL_EVERY_N to interstitialEveryNActions,
        Keys.APP_OPEN_COOLDOWN to appOpenCooldownSec, Keys.NATIVE_EVERY_N to nativeEveryNItems,
    ) + policies().flatMap { (f, p) ->
        listOf<Pair<String, Any>>(
            "${f}_load_mode" to p.loadMode.name.lowercase(),
            "${f}_min_request_interval_seconds" to p.minIntervalSec,
            "${f}_retry_backoff_seconds" to p.backoffSec.joinToString(","),
            "${f}_max_retry_attempts" to p.maxRetries.toLong(),
            "${f}_cache_max_age_seconds" to p.maxAgeSec,
        )
    }
}

/** Create on the main thread. */
class RemoteConfigManager : DefaultLifecycleObserver {
    private val rc = FirebaseRemoteConfig.getInstance()
    private val _adConfig = MutableStateFlow(AdConfig())
    val adConfig: StateFlow<AdConfig> = _adConfig.asStateFlow()
    private var updatePending = false

    init {
        rc.setConfigSettingsAsync(
            FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 0 else 3600)
                .build()
        )
        rc.setDefaultsAsync(AdConfig().toDefaults()).addOnCompleteListener {
            rc.fetchAndActivate().addOnCompleteListener { publish() }
            // Offline or slow: fall back to the last activated values after 3 s.
            Handler(Looper.getMainLooper()).postDelayed({ if (!_adConfig.value.isResolved) publish() }, 3_000)
        }
        rc.addOnConfigUpdateListener(object : ConfigUpdateListener {
            override fun onUpdate(configUpdate: ConfigUpdate) { updatePending = true }
            override fun onError(error: FirebaseRemoteConfigException) {}
        })
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    /** Real-time updates are activated at the next foreground, not mid-screen. */
    override fun onStart(owner: LifecycleOwner) {
        if (!updatePending) return
        updatePending = false
        rc.activate().addOnCompleteListener { publish() }
    }

    private fun publish() { _adConfig.value = read() }

    private fun policy(f: String, d: PlacementPolicy) = PlacementPolicy(
        loadMode = when (rc.getString("${f}_load_mode")) {
            "preload" -> LoadMode.PRELOAD
            "on_demand" -> LoadMode.ON_DEMAND
            else -> d.loadMode
        },
        minIntervalSec = rc.getLong("${f}_min_request_interval_seconds").coerceAtLeast(10),
        backoffSec = rc.getString("${f}_retry_backoff_seconds").split(",")
            .mapNotNull { it.trim().toLongOrNull() }.filter { it >= 10 }.ifEmpty { d.backoffSec },
        maxRetries = rc.getLong("${f}_max_retry_attempts").toInt().coerceIn(0, 5),
        maxAgeSec = rc.getLong("${f}_cache_max_age_seconds").coerceIn(60, d.maxAgeSec),
    )

    private fun read(): AdConfig = AdConfig.Keys.let { k ->
        val d = AdConfig()
        AdConfig(
            adsEnabled = rc.getBoolean(k.ADS_ENABLED),
            bannerEnabled = rc.getBoolean(k.BANNER_ENABLED),
            interstitialEnabled = rc.getBoolean(k.INTERSTITIAL_ENABLED),
            appOpenEnabled = rc.getBoolean(k.APP_OPEN_ENABLED),
            nativeStandardEnabled = rc.getBoolean(k.NATIVE_STANDARD_ENABLED),
            nativeLargeEnabled = rc.getBoolean(k.NATIVE_LARGE_ENABLED),
            bannerId = rc.getString(k.BANNER_ID),
            interstitialId = rc.getString(k.INTERSTITIAL_ID),
            appOpenId = rc.getString(k.APP_OPEN_ID),
            nativeStandardId = rc.getString(k.NATIVE_STANDARD_ID),
            nativeLargeId = rc.getString(k.NATIVE_LARGE_ID),
            interstitialIntervalSec = rc.getLong(k.INTERSTITIAL_INTERVAL),
            interstitialEveryNActions = rc.getLong(k.INTERSTITIAL_EVERY_N),
            appOpenCooldownSec = rc.getLong(k.APP_OPEN_COOLDOWN),
            nativeEveryNItems = rc.getLong(k.NATIVE_EVERY_N),
            bannerPolicy = policy("banner", d.bannerPolicy),
            interstitialPolicy = policy("interstitial", d.interstitialPolicy),
            appOpenPolicy = policy("app_open", d.appOpenPolicy),
            nativeStandardPolicy = policy("native_standard", d.nativeStandardPolicy),
            nativeLargePolicy = policy("native_large", d.nativeLargePolicy),
            isResolved = true,
        )
    }
}