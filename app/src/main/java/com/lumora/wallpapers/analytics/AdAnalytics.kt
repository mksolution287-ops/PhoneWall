package com.lumora.wallpapers.analytics

import android.content.Context
import android.os.Bundle
import androidx.core.os.bundleOf
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.lumora.wallpapers.BuildConfig

/** Event names (<= 40 chars, letters/digits/underscore). Register custom params in the Firebase console if you want to report on them. */
object Ev {
    const val WALLPAPER_VIEW = "wallpaper_view"
    const val WALLPAPER_SET = "wallpaper_set"
    const val WALLPAPER_DOWNLOAD = "wallpaper_download"
    const val WALLPAPER_SHARE = "wallpaper_share"
    const val LIVE_WALLPAPER_SET = "live_wallpaper_set"
    const val FAVORITE_ADD = "favorite_add"
    const val FAVORITE_REMOVE = "favorite_remove"
    const val CATEGORY_OPEN = "category_open"
    const val COLLECTION_OPEN = "collection_open"
    const val LANGUAGE_CHANGE = "language_change"
    const val ONBOARDING_COMPLETE = "onboarding_complete"
    const val AUTO_WALLPAPER_TOGGLE = "auto_wallpaper_toggle"
    const val AD_LOADED = "ad_loaded_custom"
    const val AD_FAILED = "ad_failed_custom"
    const val AD_SHOWN = "ad_shown_custom"
    const val AD_CLICKED = "ad_clicked_custom"
}

object Prm {
    const val WALLPAPER_ID = "wallpaper_id"
    const val CATEGORY = "category"
    const val SOURCE = "source"
    const val TARGET = "target"        // home / lock / both
    const val AD_FORMAT = "ad_format"  // banner / interstitial / app_open / native_standard / native_large
    const val PLACEMENT = "placement"
    const val ERROR_CODE = "error_code"
}

class AppAnalytics(context: Context) {
    private val fa = FirebaseAnalytics.getInstance(context)
    private val crash = FirebaseCrashlytics.getInstance()

    init {
        // Keep debug crashes out of your Crashlytics dashboard.
        crash.isCrashlyticsCollectionEnabled = !BuildConfig.DEBUG
    }

    fun log(name: String, vararg params: Pair<String, Any?>) =
        fa.logEvent(name, if (params.isEmpty()) null else bundleOf(*params))

    fun screenView(screen: String) = fa.logEvent(
        FirebaseAnalytics.Event.SCREEN_VIEW,
        Bundle().apply {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screen)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, "MainActivity")
        },
    )

    fun search(term: String) = fa.logEvent(
        FirebaseAnalytics.Event.SEARCH, bundleOf(FirebaseAnalytics.Param.SEARCH_TERM to term)
    )

    fun wallpaperViewed(id: String, category: String) =
        log(Ev.WALLPAPER_VIEW, Prm.WALLPAPER_ID to id, Prm.CATEGORY to category)

    fun wallpaperSet(id: String, target: String) =
        log(Ev.WALLPAPER_SET, Prm.WALLPAPER_ID to id, Prm.TARGET to target)

    fun wallpaperDownloaded(id: String) = log(Ev.WALLPAPER_DOWNLOAD, Prm.WALLPAPER_ID to id)

    fun favorite(id: String, added: Boolean) =
        log(if (added) Ev.FAVORITE_ADD else Ev.FAVORITE_REMOVE, Prm.WALLPAPER_ID to id)

    // --- ads ---
    fun adLoaded(format: String) = log(Ev.AD_LOADED, Prm.AD_FORMAT to format)
    fun adFailed(format: String, code: Int) = log(Ev.AD_FAILED, Prm.AD_FORMAT to format, Prm.ERROR_CODE to code)
    fun adShown(format: String, placement: String = "") = log(Ev.AD_SHOWN, Prm.AD_FORMAT to format, Prm.PLACEMENT to placement)
    fun adClicked(format: String) = log(Ev.AD_CLICKED, Prm.AD_FORMAT to format)

    // --- crashlytics ---
    fun setUser(id: String) { fa.setUserId(id); crash.setUserId(id) }
    fun breadcrumb(msg: String) = crash.log(msg)
    fun recordError(t: Throwable) = crash.recordException(t)
}