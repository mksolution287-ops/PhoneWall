package com.lumora.wallpapers.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.*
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

/** Placement-level diagnostics (Logcat tag "Ads"). Each line is timestamped by Logcat. */
object AdLog {
    var firebase: FirebaseAnalytics? = null
    /** Current Compose destination, set by LumoraRoot. */
    var screen = "unknown"
    private val networks = HashMap<String, String>()
    // "request" and "suppressed" are too noisy for Analytics; they stay in Logcat.
    private val toFirebase = setOf("loaded", "failed", "impression", "paid")

    fun event(event: String, format: String, placement: String, unit: String, extra: String = "") {
        val network = networks["$format|$placement"] ?: networks[format] ?: "unknown"
        Log.d("Ads", "$event screen=$screen format=$format placement=$placement network=$network unit=$unit $extra")
        if (event !in toFirebase) return
        val params = Bundle().apply {
            putString("app_screen", screen)
            putString("ad_format", format)
            putString("placement", placement)
            putString("ad_unit", unit)
            if (event != "failed") putString("ad_network", network)
            extra.split(" ").map { it.split("=", limit = 2) }.filter { it.size == 2 }.forEach { (k, v) ->
                val number = v.toLongOrNull()
                if (number != null) putLong(k, number) else putString(k, v.take(100))
            }
        }
        // Not "ad_impression": the SDK logs that itself when AdMob is linked to Firebase.
        firebase?.logEvent("lumora_ad_$event", params)
    }

    fun activity(a: Activity, state: String) {
        firebase?.logEvent("lumora_activity", Bundle().apply {
            putString("activity_name", a.javaClass.simpleName)
            putString("state", state)
        })
    }
    fun failed(format: String, placement: String, unit: String, e: LoadAdError, startedAt: Long) = event(
        "failed", format, placement, unit,
        "code=${e.code} domain=${e.domain} responseId=${e.responseInfo?.responseId} ms=${SystemClock.elapsedRealtime() - startedAt}",
    )
    fun loaded(format: String, placement: String, unit: String, info: ResponseInfo?, startedAt: Long) {
        // Which mediation source filled: AdMob, Meta, AppLovin...
        val network = info?.loadedAdapterResponseInfo?.adSourceName ?: "unknown"
        networks["$format|$placement"] = network
        networks[format] = network
        event("loaded", format, placement, unit, "responseId=${info?.responseId} ms=${SystemClock.elapsedRealtime() - startedAt}")
    }
    fun paid(format: String, placement: String, unit: String, v: AdValue) =
        event("paid", format, placement, unit, "micros=${v.valueMicros} currency=${v.currencyCode}")
}

/** Owns consent (UMP), SDK init, the request gate, banner/native cache and full-screen ads. */
class AdsManager(
    private val app: Application,
    val config: StateFlow<AdConfig>,
    val analytics: AppAnalytics,
) : Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    val appContext get() = app.applicationContext
    private val cfg get() = config.value
    private var currentActivity: Activity? = null
    private var consentStarted = false
    private var sdkStarted = false

    val gate = RequestGate { SystemClock.elapsedRealtime() }
    val views = AdViewStore(this)

    private class Cached<T>(val ad: T, val unit: String, val at: Long)
    private var interstitial: Cached<InterstitialAd>? = null
    private var appOpen: Cached<AppOpenAd>? = null

    private var lastInterstitialAt = Long.MIN_VALUE / 2
    private var lastAppOpenAt = Long.MIN_VALUE / 2
    private var actionCount = 0L
    private var fullScreenShowing = false

    fun start() {
        AdLog.firebase = FirebaseAnalytics.getInstance(app)
        app.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch {
            config.collect { gate.unblock(); views.onConfig(it); if (_ready.value) preload() }
        }
    }

    // ---------- consent + init ----------
    private fun requestConsent(activity: Activity) {
        if (consentStarted) return
        consentStarted = true
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            { UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { if (info.canRequestAds()) startSdk() } },
            { if (info.canRequestAds()) startSdk() },
        )
    }

    private fun startSdk() {
        if (sdkStarted) return
        sdkStarted = true
        MobileAds.initialize(app) { scope.launch { _ready.value = true; preload() } }
    }

    fun canServe(formatEnabled: Boolean) = _ready.value && cfg.isResolved && cfg.adsEnabled && formatEnabled
    private fun now() = SystemClock.elapsedRealtime()
    private fun <T> valid(c: Cached<T>?, unit: String, p: PlacementPolicy) =
        c != null && c.unit == unit && now() - c.at < p.maxAgeSec * 1000

    private fun preload() {
        if (cfg.interstitialPolicy.loadMode == LoadMode.PRELOAD && nextActionIsDue()) loadInterstitial()
        if (cfg.appOpenPolicy.loadMode == LoadMode.PRELOAD) loadAppOpen()
    }

    private fun nextActionIsDue() = (actionCount + 1) % cfg.interstitialEveryNActions.coerceAtLeast(1) == 0L

    private fun allowed(format: String, unit: String, p: PlacementPolicy): Boolean {
        val d = gate.begin(format, unit, p)
        AdLog.event(if (d.allowed) "request" else "suppressed", format, format, unit, d.reason)
        return d.allowed
    }

    // ---------- interstitial ----------
    /** Call from a screen that leads to a forced placement. No-op unless load_mode is preload. */
    fun preloadInterstitial() {
        if (cfg.interstitialPolicy.loadMode == LoadMode.PRELOAD) loadInterstitial()
    }

    fun loadInterstitial() {
        val unit = cfg.interstitialId
        val p = cfg.interstitialPolicy
        if (!canServe(cfg.interstitialEnabled) || valid(interstitial, unit, p)) return
        interstitial = null
        if (!allowed("interstitial", unit, p)) return
        val started = now()
        InterstitialAd.load(app, unit, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
                gate.success(unit); interstitial = Cached(ad, unit, now()); analytics.adLoaded("interstitial")
                AdLog.loaded("interstitial", "interstitial", unit, ad.responseInfo, started)
                ad.setOnPaidEventListener { AdLog.paid("interstitial", "interstitial", unit, it) }
            }
            override fun onAdFailedToLoad(error: LoadAdError) {
                gate.failure(unit, error.code, p); analytics.adFailed("interstitial", error.code)
                AdLog.failed("interstitial", "interstitial", unit, error, started)
            }
        })
    }

    /**
     * Never waits for a load: runs [proceed] at once when no ad is ready, otherwise after dismissal.
     * [proceed] is always called exactly once.
     */
    fun showInterstitialThen(placement: String, force: Boolean = false, proceed: () -> Unit) {
        actionCount++
        val everyN = cfg.interstitialEveryNActions.coerceAtLeast(1)
        val due = force || (actionCount % everyN == 0L && now() - lastInterstitialAt >= cfg.interstitialIntervalSec * 1000)
        val unit = cfg.interstitialId
        val cached = interstitial.takeIf { valid(it, unit, cfg.interstitialPolicy) }
        val activity = currentActivity

        if (!canServe(cfg.interstitialEnabled) || !due || cached == null || activity == null || fullScreenShowing) {
            val preloadNext = cfg.interstitialPolicy.loadMode == LoadMode.PRELOAD && nextActionIsDue()
            if (due || preloadNext) loadInterstitial()
            proceed(); return
        }

        fullScreenShowing = true
        interstitial = null
        AdLog.event("cache_hit", "interstitial", placement, unit)
        fun finish() {
            fullScreenShowing = false
            if (force) preloadInterstitial() // another forced placement may follow on the same screen
            preload(); proceed()
        }
        cached.ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() { lastInterstitialAt = now(); analytics.adShown("interstitial", placement) }
            override fun onAdImpression() = AdLog.event("impression", "interstitial", placement, unit)
            override fun onAdClicked() = analytics.adClicked("interstitial")
            override fun onAdDismissedFullScreenContent() = finish()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = finish()
        }
        cached.ad.show(activity)
    }

    // ---------- app open ----------
    private fun loadAppOpen() {
        val unit = cfg.appOpenId
        val p = cfg.appOpenPolicy
        if (!canServe(cfg.appOpenEnabled) || valid(appOpen, unit, p)) return
        appOpen = null
        if (!allowed("app_open", unit, p)) return
        val started = now()
        AppOpenAd.load(app, unit, AdRequest.Builder().build(), object : AppOpenAd.AppOpenAdLoadCallback() {
            override fun onAdLoaded(ad: AppOpenAd) {
                gate.success(unit); appOpen = Cached(ad, unit, now()); analytics.adLoaded("app_open")
                AdLog.loaded("app_open", "app_open", unit, ad.responseInfo, started)
                ad.setOnPaidEventListener { AdLog.paid("app_open", "app_open", unit, it) }
            }
            override fun onAdFailedToLoad(error: LoadAdError) {
                gate.failure(unit, error.code, p); analytics.adFailed("app_open", error.code)
                AdLog.failed("app_open", "app_open", unit, error, started)
            }
        })
    }

    /** Fires every time the app returns to the foreground. */
    override fun onStart(owner: LifecycleOwner) {
        val activity = currentActivity ?: return
        if (!canServe(cfg.appOpenEnabled) || fullScreenShowing) return
        if (now() - lastAppOpenAt < cfg.appOpenCooldownSec * 1000) return
        val unit = cfg.appOpenId
        val cached = appOpen.takeIf { valid(it, unit, cfg.appOpenPolicy) } ?: run { loadAppOpen(); return }

        fullScreenShowing = true
        appOpen = null
        fun finish() { fullScreenShowing = false; preload() }
        cached.ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() { lastAppOpenAt = now(); analytics.adShown("app_open", "foreground") }
            override fun onAdImpression() = AdLog.event("impression", "app_open", "foreground", unit)
            override fun onAdClicked() = analytics.adClicked("app_open")
            override fun onAdDismissedFullScreenContent() = finish()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = finish()
        }
        cached.ad.show(activity)
    }

    // ---------- activity tracking ----------
    override fun onActivityCreated(a: Activity, s: Bundle?) { AdLog.activity(a, "created"); if (a !is AdActivity) { currentActivity = a; requestConsent(a) } }
    override fun onActivityStarted(a: Activity) { if (a !is AdActivity) currentActivity = a }
    override fun onActivityResumed(a: Activity) { AdLog.activity(a, "resumed"); if (a !is AdActivity) currentActivity = a }
    override fun onActivityDestroyed(a: Activity) { AdLog.activity(a, "destroyed"); views.releaseActivity(a); if (currentActivity === a) currentActivity = null }
    override fun onActivityPaused(a: Activity) { AdLog.activity(a, "paused") }
    override fun onActivityStopped(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, o: Bundle) {}
}