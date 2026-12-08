package com.lumora.wallpapers.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.AdActivity
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.lumora.wallpapers.analytics.AppAnalytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns consent (UMP), SDK init, interstitial + app-open lifecycle.
 * Every decision reads the latest [AdConfig] from Remote Config.
 */
class AdsManager(
    private val app: Application,
    val config: StateFlow<AdConfig>,
    val analytics: AppAnalytics,
) : Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ready = MutableStateFlow(false)
    /** True once consent is resolved and the Mobile Ads SDK is initialised. Banner/native wait on this. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val cfg get() = config.value
    private var currentActivity: Activity? = null
    private var consentStarted = false
    private var sdkStarted = false

    private var interstitial: InterstitialAd? = null
    private var interstitialLoading = false
    private var appOpen: AppOpenAd? = null
    private var appOpenLoading = false
    private var appOpenLoadedAt = 0L

    private var lastInterstitialAt = Long.MIN_VALUE / 2
    private var lastAppOpenAt = Long.MIN_VALUE / 2
    private var actionCount = 0
    private var fullScreenShowing = false

    fun start() {
        app.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        // Re-evaluate preloading whenever Remote Config changes (e.g. an ad type is switched on).
        scope.launch { config.collect { if (_ready.value) preload() } }
    }

    // ---------- consent + init ----------
    private fun requestConsent(activity: Activity) {
        if (consentStarted) return
        consentStarted = true
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (info.canRequestAds()) startSdk()
                }
            },
            { if (info.canRequestAds()) startSdk() },
        )
    }

    private fun startSdk() {
        if (sdkStarted) return
        sdkStarted = true
        MobileAds.initialize(app) {
            _ready.value = true
            preload()
        }
    }

    private fun canServe(formatEnabled: Boolean) = _ready.value && cfg.adsEnabled && formatEnabled
    private fun now() = SystemClock.elapsedRealtime()

    private fun preload() { loadInterstitial(); loadAppOpen() }

    // ---------- interstitial ----------
    private fun loadInterstitial() {
        if (!canServe(cfg.interstitialEnabled) || interstitial != null || interstitialLoading) return
        interstitialLoading = true
        InterstitialAd.load(app, cfg.interstitialId, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad; interstitialLoading = false; analytics.adLoaded("interstitial")
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitial = null; interstitialLoading = false; analytics.adFailed("interstitial", error.code)
                }
            })
    }

    /**
     * Call at natural transition points (e.g. opening a wallpaper). Runs [proceed] right away
     * when no ad is due, otherwise after the ad is dismissed. [proceed] is always called exactly once.
     */
    fun showInterstitialThen(placement: String, force: Boolean = false, proceed: () -> Unit) {
        actionCount++
        val activity = currentActivity
        val ad = interstitial
        val everyN = cfg.interstitialEveryNActions.coerceAtLeast(1)
        val due = force ||
                (actionCount % everyN == 0L && now() - lastInterstitialAt >= cfg.interstitialIntervalSec * 1000)

        if (!canServe(cfg.interstitialEnabled) || !due || ad == null || activity == null || fullScreenShowing) {
            if (ad == null) loadInterstitial()
            proceed(); return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                fullScreenShowing = true; lastInterstitialAt = now(); analytics.adShown("interstitial", placement)
            }
            override fun onAdClicked() = analytics.adClicked("interstitial")
            override fun onAdDismissedFullScreenContent() {
                fullScreenShowing = false; interstitial = null; loadInterstitial(); proceed()
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                fullScreenShowing = false; interstitial = null; loadInterstitial(); proceed()
            }
        }
        ad.show(activity)
    }

    // ---------- app open ----------
    private fun loadAppOpen() {
        if (!canServe(cfg.appOpenEnabled) || appOpenValid() || appOpenLoading) return
        appOpenLoading = true
        AppOpenAd.load(app, cfg.appOpenId, AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpen = ad; appOpenLoadedAt = now(); appOpenLoading = false; analytics.adLoaded("app_open")
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpen = null; appOpenLoading = false; analytics.adFailed("app_open", error.code)
                }
            })
    }

    private fun appOpenValid() = appOpen != null && now() - appOpenLoadedAt < 4 * 60 * 60 * 1000L

    /** Fires every time the app returns to the foreground. */
    override fun onStart(owner: LifecycleOwner) {
        val activity = currentActivity ?: return
        if (!canServe(cfg.appOpenEnabled) || fullScreenShowing) return
        if (now() - lastAppOpenAt < cfg.appOpenCooldownSec * 1000) return
        val ad = appOpen
        if (ad == null || !appOpenValid()) { loadAppOpen(); return }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                fullScreenShowing = true; lastAppOpenAt = now(); analytics.adShown("app_open", "foreground")
            }
            override fun onAdClicked() = analytics.adClicked("app_open")
            override fun onAdDismissedFullScreenContent() { fullScreenShowing = false; appOpen = null; loadAppOpen() }
            override fun onAdFailedToShowFullScreenContent(error: AdError) { fullScreenShowing = false; appOpen = null; loadAppOpen() }
        }
        ad.show(activity)
    }

    // ---------- activity tracking (needed to show full-screen ads) ----------
    override fun onActivityCreated(a: Activity, s: Bundle?) { if (a !is AdActivity) { currentActivity = a; requestConsent(a) } }
    override fun onActivityStarted(a: Activity) { if (a !is AdActivity) currentActivity = a }
    override fun onActivityDestroyed(a: Activity) { if (currentActivity === a) currentActivity = null }
    override fun onActivityResumed(a: Activity) {}
    override fun onActivityPaused(a: Activity) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, o: Bundle) {}
}