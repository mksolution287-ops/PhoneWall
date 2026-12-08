package com.lumora.wallpapers.ads

import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.lumora.wallpapers.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Every field maps 1:1 to a Remote Config key (see [Keys]). Defaults = Google TEST ad units. */
data class AdConfig(
    val adsEnabled: Boolean = true,              // master kill switch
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

    val interstitialIntervalSec: Long = 60,      // min gap between interstitials
    val interstitialEveryNActions: Long = 3,     // show on every Nth trigger
    val appOpenCooldownSec: Long = 120,          // min gap between app-open ads
    val nativeEveryNItems: Long = 8,             // list/grid spacing for native slots
) {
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

    fun toDefaults(): Map<String, Any> = mapOf(
        Keys.ADS_ENABLED to adsEnabled, Keys.BANNER_ENABLED to bannerEnabled,
        Keys.INTERSTITIAL_ENABLED to interstitialEnabled, Keys.APP_OPEN_ENABLED to appOpenEnabled,
        Keys.NATIVE_STANDARD_ENABLED to nativeStandardEnabled, Keys.NATIVE_LARGE_ENABLED to nativeLargeEnabled,
        Keys.BANNER_ID to bannerId, Keys.INTERSTITIAL_ID to interstitialId, Keys.APP_OPEN_ID to appOpenId,
        Keys.NATIVE_STANDARD_ID to nativeStandardId, Keys.NATIVE_LARGE_ID to nativeLargeId,
        Keys.INTERSTITIAL_INTERVAL to interstitialIntervalSec, Keys.INTERSTITIAL_EVERY_N to interstitialEveryNActions,
        Keys.APP_OPEN_COOLDOWN to appOpenCooldownSec, Keys.NATIVE_EVERY_N to nativeEveryNItems,
    )
}

class RemoteConfigManager {
    private val rc = FirebaseRemoteConfig.getInstance()
    private val _adConfig = MutableStateFlow(AdConfig())
    val adConfig: StateFlow<AdConfig> = _adConfig.asStateFlow()

    init {
        rc.setConfigSettingsAsync(
            FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 0 else 3600)
                .build()
        )
        rc.setDefaultsAsync(AdConfig().toDefaults())
        rc.fetchAndActivate().addOnCompleteListener { _adConfig.value = read() }

        // Real-time updates: publishing in the console applies without an app restart.
        rc.addOnConfigUpdateListener(object : ConfigUpdateListener {
            override fun onUpdate(configUpdate: ConfigUpdate) {
                rc.activate().addOnCompleteListener { _adConfig.value = read() }
            }
            override fun onError(error: FirebaseRemoteConfigException) { /* keep last good config */ }
        })
    }

    private fun read(): AdConfig = AdConfig.Keys.let { k ->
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
        )
    }
}