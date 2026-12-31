package com.lumora.wallpapers.ui.detail

import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import com.lumora.wallpapers.ui.common.labelRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.lumora.wallpapers.R
import com.lumora.wallpapers.ads.AdsManager
import com.lumora.wallpapers.ads.LocalAds
import androidx.compose.runtime.rememberUpdatedState
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.Tag
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.model.WallpaperTarget
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.live.LiveWallpaperApplier
import com.lumora.wallpapers.system.WallpaperApplier
import com.lumora.wallpapers.system.WallpaperDownloader
import com.lumora.wallpapers.ui.collections.isGalleryId
import com.lumora.wallpapers.ui.common.displayTitle
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.common.metaLine
import com.lumora.wallpapers.ui.components.ColorDot
import com.lumora.wallpapers.ui.components.FavoriteButton
import com.lumora.wallpapers.ui.components.GlassIconButton
import com.lumora.wallpapers.ui.components.BundledLiveAnimation
import com.lumora.wallpapers.ui.components.LocalGuide
import com.lumora.wallpapers.ui.components.GuideStep
import com.lumora.wallpapers.ui.components.guideTarget
import com.lumora.wallpapers.ui.components.LiveVideo
import com.lumora.wallpapers.ui.components.rememberBundledLivePreview
import com.lumora.wallpapers.ui.components.PrimaryButton
import com.lumora.wallpapers.ui.components.SecondaryButton
import com.lumora.wallpapers.ui.components.WallpaperCredit
import com.lumora.wallpapers.ui.components.WallpaperImage
import com.lumora.wallpapers.ui.components.bottomScrim
import com.lumora.wallpapers.ui.components.tilePreviewUrl
import com.lumora.wallpapers.ui.navigation.BrowseRoute
import com.lumora.wallpapers.ui.navigation.DetailRoute
import com.lumora.wallpapers.ui.navigation.toWallpaper
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.NumberFormat

class DetailViewModel(
    route: DetailRoute,
    private val repository: WallpaperRepository,
    private val applier: WallpaperApplier,
    private val liveApplier: LiveWallpaperApplier,
    private val downloader: WallpaperDownloader,
) : ViewModel() {

    private val _wallpaper = MutableStateFlow(route.toWallpaper())
    val wallpaper: StateFlow<Wallpaper> = _wallpaper.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.favoriteIds.map { route.id in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _applying = MutableStateFlow(false)
    val applying: StateFlow<Boolean> = _applying.asStateFlow()

    private val _applied = MutableStateFlow(false)
    val applied: StateFlow<Boolean> = _applied.asStateFlow()

    private val _messages = Channel<Int>(Channel.BUFFERED)
    /** One-off snackbar messages as string resource ids. */
    val messages: Flow<Int> = _messages.receiveAsFlow()

    init {
        if (!isGalleryId(route.id)) {
            viewModelScope.launch {
                repository.details(route.id).onSuccess { _wallpaper.value = it }
            }
        }
    }

    fun toggleFavorite() {
        viewModelScope.launch { repository.setFavorite(_wallpaper.value, !isFavorite.value) }
    }

    fun apply(target: WallpaperTarget) {
        if (_applying.value || _applied.value) return
        viewModelScope.launch {
            _applying.value = true
            _messages.send(R.string.msg_wallpaper_applying)
            val current = _wallpaper.value
            val success: Boolean
            val doneMessage: Int
            if (current.isLive) {
                // Refetch so we have the real mp4 URL even if we came from a lightweight route or a favorite.
                val fresh = repository.details(current.id).getOrNull() ?: current
                success = liveApplier.apply(fresh.downloadUrl).isSuccess
                doneMessage = R.string.msg_live_opened
            } else {
                success = applier.apply(current.downloadUrl.ifBlank { current.imageUrl }, target).isSuccess
                doneMessage = R.string.msg_wallpaper_set
            }
            // For live wallpapers, success only means the system picker opened.
            if (success && !current.isLive) _applied.value = true
            _applying.value = false
            _messages.send(if (success) doneMessage else R.string.msg_wallpaper_failed)
        }
    }

    fun download(title: String) {
        viewModelScope.launch {
            val result = downloader.download(_wallpaper.value, title)
            val id = result.getOrNull()
            if (id == null) {
                _messages.send(R.string.msg_download_failed)
                return@launch
            }
            _messages.send(R.string.msg_download_started)
            when (downloader.awaitDownload(id)) {
                true -> _messages.send(R.string.msg_download_complete)
                false -> _messages.send(R.string.msg_download_failed)
                null -> Unit
            }
        }
    }

    fun storagePermissionDenied() {
        _messages.trySend(R.string.msg_storage_permission)
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, handle ->
            DetailViewModel(
                handle.toRoute<DetailRoute>(),
                c.repository,
                c.wallpaperApplier,
                c.liveWallpaperApplier,
                c.downloader,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onBrowse: (BrowseRoute) -> Unit,
    viewModel: DetailViewModel = viewModel(factory = DetailViewModel.Factory),
) {
    val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
    var failedClip by remember(wallpaper.id) { mutableStateOf<String?>(null) }
    val clip = wallpaper.tilePreviewUrl
    val bundled = rememberBundledLivePreview(wallpaper)
    val fromGallery = isGalleryId(wallpaper.id)
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val applying by viewModel.applying.collectAsStateWithLifecycle()
    val applied by viewModel.applied.collectAsStateWithLifecycle()
    val guide = LocalGuide.current
    var showPreview by rememberSaveable { mutableStateOf(false) }
    var showTargets by rememberSaveable { mutableStateOf(false) }
    var selectedTarget by rememberSaveable { mutableStateOf(WallpaperTarget.HOME) }
    var failedTarget by rememberSaveable { mutableStateOf<WallpaperTarget?>(null) }
    var requestedTarget by rememberSaveable { mutableStateOf<WallpaperTarget?>(null) }
    val ads by rememberUpdatedState(LocalAds.current)
    val applyTo: (WallpaperTarget) -> Unit = { target ->
        guide.go(null)
        failedTarget = null
        requestedTarget = target
        val manager = ads
        if (wallpaper.isLive && manager != null) {
            // Ad first, so it doesn't cover the system's live wallpaper picker.
            manager.showInterstitialThen("live_wallpaper_apply", force = true) { viewModel.apply(target) }
        } else {
            viewModel.apply(target)
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val downloadTitle = wallpaper.displayTitle()

    // Close the sheet and preview as soon as the wallpaper is set.
    LaunchedEffect(applied) {
        if (applied) {
            showPreview = false
            showTargets = false
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { res ->
            when (res) {
                R.string.msg_wallpaper_set -> {
                    showPreview = false
                    showTargets = false
                    requestedTarget = null
                    ads?.showInterstitialThen("wallpaper_applied", force = true) {}
                }
                R.string.msg_download_started -> {
                    // The download carries on while the ad is showing.
                    ads?.showInterstitialThen("wallpaper_download", force = true) {}
                }
                R.string.msg_live_opened -> {
                    showPreview = false
                    showTargets = false
                    requestedTarget = null
                }
                R.string.msg_wallpaper_failed -> failedTarget = requestedTarget
            }
            snackbar.showSnackbar(context.getString(res))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.download(downloadTitle) else viewModel.storagePermissionDenied()
    }
    val onDownload: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else viewModel.download(downloadTitle)
    }

    val onImage = LumoraTheme.colors.onImage
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Thumbnail first for an instant preview; then the full image, or the looping video for live wallpapers.
        WallpaperImage(
            url = bundled?.posterUrl ?: wallpaper.thumbUrl,
            fallbackUrl = wallpaper.thumbUrl,
            fullUrl = wallpaper.imageUrl.takeUnless { wallpaper.isLive },
            backupUrl = wallpaper.downloadUrl.takeUnless { wallpaper.isLive },
            contentDescription = stringResource(R.string.cd_wallpaper, wallpaper.resolution),
            modifier = Modifier.fillMaxSize(),
            allowRetry = !wallpaper.isLive,
        )
        if (clip != null && !showPreview && failedClip != clip) {
            LiveVideo(
                url = clip,
                modifier = Modifier.fillMaxSize(),
                mimeType = wallpaper.fileType,
                onPlaybackError = { failedClip = clip },
            )
        } else if (bundled != null && !showPreview && Build.VERSION.SDK_INT >= 28) {
            BundledLiveAnimation(bundled, Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().bottomScrim(LumoraTheme.colors.imageScrim, 0.45f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Dimens.spaceLg, vertical = Dimens.spaceSm),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back), onBack, size = Dimens.touchTarget)
            if (!fromGallery) {
                FavoriteButton(isFavorite = isFavorite, onToggle = viewModel::toggleFavorite, size = Dimens.touchTarget)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceLg),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                Text(wallpaper.displayTitle(), style = MaterialTheme.typography.headlineMedium, color = onImage)
                if (fromGallery) {
                    // No credit or metadata for the person's own photo.
                } else if (wallpaper.uploader != null) {
                    WallpaperCredit(wallpaper, color = LumoraTheme.colors.onImageMuted)
                } else {
                    Text(wallpaper.metaLine(), style = MaterialTheme.typography.bodyMedium, color = LumoraTheme.colors.onImageMuted)
                }
            }

            if (!fromGallery) StatsRow(wallpaper)

//            if (wallpaper.colors.isNotEmpty()) {
//                PaletteRow(wallpaper.colors, onPick = { hex ->
//                    onBrowse(BrowseRoute(title = "#$hex", colors = hex, sorting = Sorting.FAVORITES.name))
//                })
//            }

//            if (wallpaper.tags.isNotEmpty()) {
//                TagsRow(wallpaper.tags.take(MAX_TAGS), onPick = { tag ->
//                    onBrowse(BrowseRoute(title = tag.name, query = "id:${tag.id}", sorting = Sorting.FAVORITES.name, wallhavenOnly = true))
//                })
//            }

            // com.lumora.wallpapers.ads.BannerAd(modifier = Modifier.fillMaxWidth())

            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
                if (!fromGallery) {
                    SecondaryButton(
                        text = stringResource(R.string.detail_download),
                        onClick = onDownload,
                        leadingIcon = Icons.Outlined.Download,
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                }
                PrimaryButton(
                    text = stringResource(
                        when {
                            applied -> R.string.msg_wallpaper_set
                            wallpaper.isLive -> R.string.preview_set_live
                            else -> R.string.detail_set_wallpaper
                        }
                    ),
                    onClick = {
                        if (guide.step == GuideStep.PREVIEW) guide.go(null)
                        showTargets = true
                    },
                    enabled = !applying && !applied,
                    trailingIcon = null,
                    modifier = Modifier.weight(1.65f).guideTarget(GuideStep.PREVIEW),
                    compact = true,
                )
            }
        }

        if (showTargets && !showPreview) {
            val scheme = MaterialTheme.colorScheme
            val target = if (wallpaper.isLive) WallpaperTarget.BOTH else selectedTarget
            ModalBottomSheet(
                onDismissRequest = { if (!applying) showTargets = false },
                containerColor = scheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = Dimens.screenPadding).padding(bottom = Dimens.spaceLg),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceMd),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceMd),
                    ) {
                        WallpaperImage(
                            url = bundled?.posterUrl ?: wallpaper.thumbUrl,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp, 72.dp).clip(MaterialTheme.shapes.medium),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                            Text(
                                stringResource(if (wallpaper.isLive) R.string.preview_set_live else R.string.detail_set_on),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                wallpaper.displayTitle(), style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (wallpaper.isLive) {
                        Text(stringResource(R.string.live_picker_hint), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
                            WallpaperTarget.entries.forEach { option ->
                                val selected = option == selectedTarget
                                val icon = when (option) {
                                    WallpaperTarget.HOME -> Icons.Outlined.Home
                                    WallpaperTarget.LOCK -> Icons.Outlined.Lock
                                    WallpaperTarget.BOTH -> Icons.Outlined.Wallpaper
                                }
                                Surface(
                                    selected = selected,
                                    enabled = !applying,
                                    onClick = { selectedTarget = option },
                                    modifier = Modifier.weight(1f),
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) scheme.primaryContainer else scheme.surface,
                                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                    border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant),
                                ) {
                                    Column(
                                        Modifier.padding(horizontal = 4.dp, vertical = Dimens.spaceMd),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
                                    ) {
                                        Icon(icon, contentDescription = null)
                                        Text(
                                            stringResource(option.labelRes()), style = MaterialTheme.typography.labelMedium,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (failedTarget == target && !applying) {
                        Text(stringResource(R.string.msg_wallpaper_failed), color = scheme.error)
                    }
                    PrimaryButton(
                        text = when {
                            applying -> stringResource(R.string.msg_wallpaper_applying)
                            failedTarget == target -> stringResource(R.string.action_retry)
                            wallpaper.isLive -> stringResource(R.string.preview_set_live)
                            target == WallpaperTarget.BOTH -> stringResource(R.string.preview_set_both)
                            else -> stringResource(R.string.preview_set_on, stringResource(target.labelRes()))
                        },
                        onClick = { applyTo(target) },
                        enabled = !applying && !applied,
                        trailingIcon = null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(onClick = { showPreview = true }, enabled = !applying, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.detail_optional_preview))
                    }
                }
            }
        }
        if (showPreview) {
            WallpaperPreview(
                wallpaper = wallpaper,
                applying = applying,
                onApply = { target -> selectedTarget = target; applyTo(target) },
                onClose = { showPreview = false },
            )
        }

        if (applying) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center))
        }

        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
        )
    }
}

private const val MAX_TAGS = 8

@Composable
private fun StatsRow(wallpaper: Wallpaper) {
    val context = LocalContext.current
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val stats = buildList {
        add(R.string.detail_resolution to wallpaper.resolution)
        if (wallpaper.fileSize > 0) add(R.string.detail_size to Formatter.formatShortFileSize(context, wallpaper.fileSize))
        if (wallpaper.views > 0) add(R.string.detail_views to numbers.format(wallpaper.views))
        if (wallpaper.favorites > 0) add(R.string.detail_saves to numbers.format(wallpaper.favorites))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(LumoraTheme.colors.glass)
            .padding(horizontal = Dimens.spaceLg, vertical = Dimens.spaceMd),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        stats.forEach { (label, value) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = LumoraTheme.colors.onImageMuted)
                Text(value, style = MaterialTheme.typography.titleSmall, color = LumoraTheme.colors.onImage)
            }
        }
    }
}

@Composable
private fun PaletteRow(hexColors: List<String>, onPick: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
        Text(stringResource(R.string.detail_palette), style = MaterialTheme.typography.labelMedium, color = LumoraTheme.colors.onImageMuted)
        hexColors.forEach { hex ->
            // Palette colours are data from the API, not theme colours.
            val color = remember(hex) { runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() }
            if (color != null) {
                ColorDot(
                    color = color,
                    modifier = Modifier
                        .border(2.dp, LumoraTheme.colors.onImage.copy(alpha = 0.3f), CircleShape)
                        .clip(CircleShape)
                        .clickable { onPick(hex.removePrefix("#")) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsRow(tags: List<Tag>, onPick: (Tag) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spaceSm),
    ) {
        tags.forEach { tag ->
            Surface(
                onClick = { onPick(tag) },
                shape = MaterialTheme.shapes.small,
                color = LumoraTheme.colors.glass,
                contentColor = LumoraTheme.colors.onImage,
            ) {
                Text(
                    tag.name,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Dimens.spaceMd, vertical = Dimens.spaceSm),
                )
            }
        }
    }
}