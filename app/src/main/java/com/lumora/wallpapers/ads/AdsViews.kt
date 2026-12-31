package com.lumora.wallpapers.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import com.lumora.wallpapers.R
import kotlinx.coroutines.delay
import java.util.UUID

val LocalAds = staticCompositionLocalOf<AdsManager?> { null }

enum class NativeAdSize { STANDARD, LARGE }

private fun Context.activity(): Activity? =
    this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

/** Asks the store to load while the screen is resumed. Leaving cancels pending retries. */
@Composable
private fun LoadWhileVisible(vararg keys: Any?, maxRetries: Int, load: () -> Long?) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, maxRetries, *keys) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var pending = false
            var failures = 0
            while (true) {
                val wait = load() ?: break
                // 1000 ms means a request is in flight (ours or a shared one); longer means cooling down.
                if (wait > 1_000) {
                    if (pending && ++failures > maxRetries) break
                    pending = false
                } else pending = true
                delay(wait)
            }
        }
    }
}

/** Adaptive anchored banner. Give every screen its own stable [placement]. */
@Composable
fun BannerAd(
    modifier: Modifier = Modifier,
    placement: String = rememberSaveable { "auto_${UUID.randomUUID()}" },
) {
    val ads = LocalAds.current ?: return
    val cfg by ads.config.collectAsState()
    val ready by ads.ready.collectAsState()
    if (!ready || !cfg.isResolved || !cfg.adsEnabled || !cfg.bannerEnabled) return

    val activity = LocalContext.current.activity() ?: return
    val owner = LocalLifecycleOwner.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthDp = maxWidth.value.toInt()
        LoadWhileVisible(placement, cfg.bannerId, widthDp, maxRetries = cfg.bannerPolicy.maxRetries) {
            ads.views.loadBanner(placement, activity, widthDp)
        }
        val banner = ads.views.banners[placement] ?: return@BoxWithConstraints
        DisposableEffect(banner, owner) {
            val observer = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_RESUME) banner.view.resume()
                if (e == Lifecycle.Event.ON_PAUSE) banner.view.pause()
            }
            owner.lifecycle.addObserver(observer)
            onDispose {
                owner.lifecycle.removeObserver(observer)
                banner.view.pause()
                ads.views.hideBanner(placement)
            }
        }
        val height = if (banner.loaded) (banner.view.adSize?.height ?: 50).dp else 0.dp
        key(banner) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (banner.view.parent as? ViewGroup)?.removeView(banner.view)
                        addView(banner.view)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(height),
            )
        }
    }
}

/** Native ad card. [placement] must be stable and unique per on-screen slot, e.g. "home_feed_8". */
@Composable
fun NativeAdSlot(
    size: NativeAdSize,
    modifier: Modifier = Modifier,
    placement: String = rememberSaveable { "auto_${UUID.randomUUID()}" },
) {
    val ads = LocalAds.current ?: return
    val cfg by ads.config.collectAsState()
    val ready by ads.ready.collectAsState()
    val large = size == NativeAdSize.LARGE
    val enabled = ready && cfg.isResolved && cfg.adsEnabled && if (large) cfg.nativeLargeEnabled else cfg.nativeStandardEnabled
    if (!enabled) return

    val unitId = if (large) cfg.nativeLargeId else cfg.nativeStandardId
    DisposableEffect(placement) { ads.views.showNative(placement); onDispose { ads.views.hideNative(placement) } }
    LoadWhileVisible(placement, unitId, maxRetries = cfg.nativePolicy(size).maxRetries) { ads.views.loadNative(size, placement) }

    val ad = ads.views.natives[placement]?.takeIf { it.unit == unitId }?.ad ?: return
    val scheme = MaterialTheme.colorScheme
    val colors = AdColors(scheme.onSurface.toArgb(), scheme.onSurfaceVariant.toArgb(), scheme.primary.toArgb(), scheme.onPrimary.toArgb())

    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        key(ad) {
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
}

private class AdColors(val text: Int, val subText: Int, val button: Int, val buttonText: Int)

private fun populate(view: NativeAdView, ad: NativeAd, large: Boolean, c: AdColors) {
    view.findViewById<TextView>(R.id.ad_headline).apply { text = ad.headline; setTextColor(c.text); view.headlineView = this }
    view.findViewById<TextView>(R.id.ad_body).apply {
        visibility = if (ad.body == null) View.GONE else View.VISIBLE
        text = ad.body; setTextColor(c.subText); view.bodyView = this
    }
    view.findViewById<Button>(R.id.ad_cta).apply {
        visibility = if (ad.callToAction == null) View.GONE else View.VISIBLE
        text = ad.callToAction
        backgroundTintList = ColorStateList.valueOf(c.button); setTextColor(c.buttonText)
        view.callToActionView = this
    }
    view.findViewById<ImageView>(R.id.ad_icon).apply {
        visibility = if (ad.icon == null) View.GONE else View.VISIBLE
        setImageDrawable(ad.icon?.drawable); view.iconView = this
    }
    if (large) view.mediaView = view.findViewById<MediaView>(R.id.ad_media)
    view.setNativeAd(ad)
}