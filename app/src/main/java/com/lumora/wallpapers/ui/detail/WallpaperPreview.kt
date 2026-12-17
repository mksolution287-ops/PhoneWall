package com.lumora.wallpapers.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumora.wallpapers.R
import com.lumora.wallpapers.ads.LocalAds
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperTarget
import com.lumora.wallpapers.ui.common.labelRes
import com.lumora.wallpapers.ui.components.GlassIconButton
import com.lumora.wallpapers.ui.components.LiveVideo
import com.lumora.wallpapers.ui.components.PrimaryButton
import com.lumora.wallpapers.ui.components.WallpaperImage
import com.lumora.wallpapers.ui.components.hasVideoFile
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The two screens the user can preview, in pager order. */
private val previewPages = listOf(WallpaperTarget.HOME, WallpaperTarget.LOCK)

/**
 * Full-screen preview of the wallpaper behind a mock launcher and lock screen.
 * Swipe or use the tabs to switch; tap anywhere to hide the controls and see it clean.
 * Live wallpapers play their video here; Android's own picker chooses home or lock afterwards.
 *
 * Tapping any "Set ..." button first shows the interstitial ad, then starts applying.
 */
@Composable
fun WallpaperPreview(
    wallpaper: Wallpaper,
    applying: Boolean,
    onApply: (WallpaperTarget) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val pagerState = rememberPagerState { previewPages.size }
    val scope = rememberCoroutineScope()
    var showControls by rememberSaveable { mutableStateOf(true) }
    val current = previewPages[pagerState.currentPage]
    val colors = LumoraTheme.colors

    // Ad first, then the real apply. adPending stops double taps while the ad is on screen.
    val ads = LocalAds.current
    var adPending by remember { mutableStateOf(false) }
    val applyAfterAd: (WallpaperTarget) -> Unit = { target ->
        if (!adPending && !applying) {
            if (ads != null) {
                adPending = true
                ads.showInterstitialThen("set_wallpaper_click", force = true) {
                    adPending = false
                    onApply(target)
                }
            } else {
                onApply(target)
            }
        }
    }
    val canTap = !applying && !adPending

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { showControls = !showControls },
    ) {
        // The wallpaper itself stays still; only the mock UI on top changes, like a real device.
        WallpaperImage(
            url = wallpaper.thumbUrl,
            fullUrl = wallpaper.imageUrl,
            contentDescription = stringResource(R.string.cd_wallpaper, wallpaper.resolution),
            modifier = Modifier.fillMaxSize(),
        )
        if (wallpaper.hasVideoFile) {
            LiveVideo(url = wallpaper.downloadUrl, modifier = Modifier.fillMaxSize())
        }

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            when (previewPages[page]) {
                WallpaperTarget.LOCK -> MockLockScreen()
                else -> MockHomeScreen(bottomSpace = if (showControls) CONTROLS_HEIGHT else 0.dp)
            }
        }

        AnimatedVisibility(visible = showControls, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // Top: close + Home/Lock tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = Dimens.spaceLg, vertical = Dimens.spaceSm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(Icons.Filled.Close, stringResource(R.string.cd_close_preview), onClose, size = Dimens.touchTarget)
                    Spacer(Modifier.weight(1f))
                    PreviewTabs(
                        selected = current,
                        onSelect = { target ->
                            scope.launch { pagerState.animateScrollToPage(previewPages.indexOf(target)) }
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(Dimens.touchTarget))
                }

                // Bottom: apply actions
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, colors.imageScrim)))
                        .navigationBarsPadding()
                        .padding(Dimens.screenPadding),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceMd),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!wallpaper.isLive) {
                        Text(
                            stringResource(R.string.preview_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onImageMuted,
                        )
                    }
                    PrimaryButton(
                        text = if (wallpaper.isLive) {
                            stringResource(R.string.preview_set_live)
                        } else {
                            stringResource(R.string.preview_set_on, stringResource(current.labelRes()))
                        },
                        // Android's live-wallpaper picker lets the user choose home/lock itself.
                        onClick = { applyAfterAd(if (wallpaper.isLive) WallpaperTarget.BOTH else current) },
                        enabled = canTap,
                        trailingIcon = null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!wallpaper.isLive) {
                        Surface(
                            onClick = { applyAfterAd(WallpaperTarget.BOTH) },
                            enabled = canTap,
                            shape = MaterialTheme.shapes.large,
                            color = colors.glass,
                            contentColor = colors.onImage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.buttonHeight),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.preview_set_both), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val CONTROLS_HEIGHT = 190.dp

@Composable
private fun PreviewTabs(selected: WallpaperTarget, onSelect: (WallpaperTarget) -> Unit) {
    val colors = LumoraTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.glass)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        previewPages.forEach { target ->
            val active = target == selected
            val bg by animateColorAsState(if (active) colors.onImage else Color.Transparent, label = "tab")
            val fg by animateColorAsState(if (active) MaterialTheme.colorScheme.onPrimary else colors.onImage, label = "tabText")
            Surface(
                selected = active,
                onClick = { onSelect(target) },
                shape = CircleShape,
                color = bg,
                contentColor = fg,
            ) {
                Text(
                    stringResource(target.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

// ---------- Mock lock screen ----------

@Composable
private fun MockLockScreen() {
    val colors = LumoraTheme.colors
    val now = remember { Date() }
    val time = remember { DateFormat.getTimeInstance(DateFormat.SHORT).format(now).substringBefore(' ') }
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now) }

    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceSm),
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.onImage, modifier = Modifier.size(18.dp))
            Text(date, style = MaterialTheme.typography.titleMedium, color = colors.onImage)
            Text(
                time,
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 96.sp, lineHeight = 96.sp, fontWeight = FontWeight.SemiBold),
                color = colors.onImage,
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 40.dp, vertical = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShortcutBubble(Icons.Outlined.FlashlightOn)
            Text(
                stringResource(R.string.preview_swipe_unlock),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onImageMuted,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            ShortcutBubble(Icons.Outlined.CameraAlt)
        }
    }
}

@Composable
private fun ShortcutBubble(icon: ImageVector) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(LumoraTheme.colors.glass),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = LumoraTheme.colors.onImage, modifier = Modifier.size(22.dp))
    }
}

// ---------- Mock home screen ----------

private val appGrid = listOf(
    Icons.Outlined.CalendarMonth, Icons.Outlined.Photo, Icons.Outlined.Map, Icons.Outlined.Schedule,
    Icons.Outlined.MusicNote, Icons.Outlined.Mail, Icons.Outlined.WbSunny, Icons.Outlined.Settings,
)
private val dock = listOf(Icons.Outlined.Call, Icons.AutoMirrored.Outlined.Chat, Icons.Outlined.Public, Icons.Outlined.CameraAlt)

@Composable
private fun MockHomeScreen(bottomSpace: androidx.compose.ui.unit.Dp) {
    val colors = LumoraTheme.colors
    val now = remember { Date() }
    val time = remember { DateFormat.getTimeInstance(DateFormat.SHORT).format(now) }
    val date = remember { SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Dimens.screenPadding)
            .padding(top = 88.dp, bottom = Dimens.spaceLg + bottomSpace),
    ) {
        // At-a-glance widget
        Text(time, style = MaterialTheme.typography.headlineLarge, color = colors.onImage)
        Text(date, style = MaterialTheme.typography.titleSmall, color = colors.onImageMuted)

        Spacer(Modifier.weight(1f))

        // Dock + search pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(colors.glass)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            dock.forEach { AppIcon(it) }
        }
        Spacer(Modifier.height(Dimens.spaceMd))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(colors.glass)
                .padding(horizontal = Dimens.spaceLg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.onImage, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.Mic, contentDescription = null, tint = colors.onImage, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun AppIcon(icon: ImageVector) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(LumoraTheme.colors.glass),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = LumoraTheme.colors.onImage, modifier = Modifier.size(26.dp))
    }
}