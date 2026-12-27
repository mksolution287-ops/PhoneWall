package com.lumora.wallpapers.ads

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.lumora.wallpapers.R

val LocalAds = staticCompositionLocalOf<AdsManager?> { null }

enum class NativeAdSize { STANDARD, LARGE }

/** Adaptive anchored banner. Renders nothing when disabled in Remote Config. */
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    val ads = LocalAds.current ?: return
    val cfg by ads.config.collectAsState()
    val ready by ads.ready.collectAsState()
    if (!ready || !cfg.adsEnabled || !cfg.bannerEnabled) return

    val context = LocalContext.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthDp = maxWidth.value.toInt()
        var loaded by remember(cfg.bannerId, widthDp) { mutableStateOf(false) }
        val adView = remember(cfg.bannerId, widthDp) {
            AdView(context).apply {
                adUnitId = cfg.bannerId
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
                adListener = object : AdListener() {
                    override fun onAdLoaded() { loaded = true; ads.analytics.adLoaded("banner") }
                    override fun onAdFailedToLoad(e: LoadAdError) { loaded = false; ads.analytics.adFailed("banner", e.code) }
                    override fun onAdClicked() = ads.analytics.adClicked("banner")
                }
                loadAd(AdRequest.Builder().build())
            }
        }
        DisposableEffect(adView) { onDispose { adView.destroy() } }
        AndroidView(factory = { adView }, modifier = Modifier.fillMaxWidth().height(if (loaded) adView.adSize?.height?.dp ?: 50.dp else 0.dp))
    }
}

/** Native ad in a Material card. STANDARD = compact row, LARGE = media + CTA. */
@Composable
fun NativeAdSlot(size: NativeAdSize, modifier: Modifier = Modifier) {
    val ads = LocalAds.current ?: return
    val cfg by ads.config.collectAsState()
    val ready by ads.ready.collectAsState()
    val large = size == NativeAdSize.LARGE
    val enabled = ready && cfg.adsEnabled && if (large) cfg.nativeLargeEnabled else cfg.nativeStandardEnabled
    if (!enabled) return

    val unitId = if (large) cfg.nativeLargeId else cfg.nativeStandardId
    val format = if (large) "native_large" else "native_standard"
    val context = LocalContext.current
    var nativeAd by remember(unitId) { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(unitId) {
        val loader = AdLoader.Builder(context, unitId)
            .forNativeAd { ad -> nativeAd?.destroy(); nativeAd = ad; ads.analytics.adLoaded(format) }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(e: LoadAdError) = ads.analytics.adFailed(format, e.code)
                override fun onAdClicked() = ads.analytics.adClicked(format)
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setMediaAspectRatio(NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_LANDSCAPE)
                    .build()
            )
            .build()
        loader.loadAd(AdRequest.Builder().build())
        onDispose { nativeAd?.destroy(); nativeAd = null }
    }

    val ad = nativeAd ?: return
    val scheme = MaterialTheme.colorScheme
    val colors = AdColors(scheme.onSurface.toArgb(), scheme.onSurfaceVariant.toArgb(), scheme.primary.toArgb(), scheme.onPrimary.toArgb())

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                LayoutInflater.from(ctx).inflate(
                    if (large) R.layout.native_ad_large else R.layout.native_ad_standard, null
                ) as NativeAdView
            },
            update = { populate(it, ad, large, colors) },
        )
    }
}

private class AdColors(val text: Int, val subText: Int, val button: Int, val buttonText: Int)

private fun populate(view: NativeAdView, ad: NativeAd, large: Boolean, c: AdColors) {
    view.findViewById<TextView>(R.id.ad_headline).apply { text = ad.headline; setTextColor(c.text); view.headlineView = this }

    view.findViewById<TextView>(R.id.ad_body).apply {
        if (ad.body == null) visibility = android.view.View.GONE
        else { visibility = android.view.View.VISIBLE; text = ad.body; setTextColor(c.subText); view.bodyView = this }
    }
    view.findViewById<Button>(R.id.ad_cta).apply {
        if (ad.callToAction == null) visibility = android.view.View.GONE
        else {
            visibility = android.view.View.VISIBLE; text = ad.callToAction
            backgroundTintList = ColorStateList.valueOf(c.button); setTextColor(c.buttonText)
            view.callToActionView = this
        }
    }
    view.findViewById<ImageView>(R.id.ad_icon).apply {
        val icon = ad.icon
        if (icon == null) visibility = android.view.View.GONE
        else { visibility = android.view.View.VISIBLE; setImageDrawable(icon.drawable); view.iconView = this }
    }
    if (large) view.mediaView = view.findViewById<MediaView>(R.id.ad_media)
    view.setNativeAd(ad)
}