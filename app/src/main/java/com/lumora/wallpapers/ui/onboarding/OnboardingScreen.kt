package com.lumora.wallpapers.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.Sorting
import com.lumora.wallpapers.data.model.TopRange
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.data.prefs.ContentFilters
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.withFilters
import com.lumora.wallpapers.data.repository.WallpaperRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.components.AccentIconButton
import com.lumora.wallpapers.ui.components.Badge
import com.lumora.wallpapers.ui.components.PrimaryButton
import com.lumora.wallpapers.ui.components.WallpaperImage
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class OnboardingViewModel(
    private val repository: WallpaperRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {

    private val _previews = MutableStateFlow<List<Wallpaper>>(emptyList())
    val previews: StateFlow<List<Wallpaper>> = _previews.asStateFlow()

    init {
        viewModelScope.launch {
            val query = SearchQuery(sorting = Sorting.TOPLIST, topRange = TopRange.MONTH).withFilters(ContentFilters())
            repository.firstPage(query).onSuccess { _previews.value = it }
        }
    }

    suspend fun complete() = preferences.setOnboardingDone()

    companion object {
        val Factory = lumoraViewModelFactory { c, _ -> OnboardingViewModel(c.repository, c.preferences) }
    }
}

private data class OnboardingPage(
    @StringRes val title: Int,
    @StringRes val highlight: Int,
    @StringRes val body: Int,
)

private val pages = listOf(
    OnboardingPage(R.string.onboarding_title_1, R.string.onboarding_highlight_1, R.string.onboarding_body_1),
    OnboardingPage(R.string.onboarding_title_2, R.string.onboarding_highlight_2, R.string.onboarding_body_2),
    OnboardingPage(R.string.onboarding_title_3, R.string.onboarding_highlight_3, R.string.onboarding_body_3),
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    onBackToLanguage: () -> Unit,
    viewModel: OnboardingViewModel = viewModel(factory = OnboardingViewModel.Factory),
) {
    val previews by viewModel.previews.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val finish: () -> Unit = { scope.launch { viewModel.complete(); onFinished() } }
    val isLast = pagerState.currentPage == pages.lastIndex
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.screenPadding, vertical = Dimens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = colors.onBackground, modifier = Modifier.weight(1f))
            if (!isLast) {
                TextButton(onClick = finish) {
                    Text(stringResource(R.string.action_skip), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
            val page = pages[index]
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    when (index) {
                        0 -> FanIllustration(previews.take(3))
                        1 -> OrbitIllustration(previews.drop(3).take(5))
                        else -> ApplyIllustration(previews.getOrNull(8) ?: previews.firstOrNull())
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = Dimens.spaceLg),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceMd),
                ) {
                    Text(
                        text = highlighted(stringResource(page.highlight), page.title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground,
                    )
                    Text(stringResource(page.body), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                }
            }
        }

        Column(
            modifier = Modifier.padding(start = 28.dp, end = 28.dp, bottom = Dimens.spaceXl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceXl),
        ) {
            PageIndicator(count = pages.size, current = pagerState.currentPage)
            if (isLast) {
                PrimaryButton(text = stringResource(R.string.action_get_started), onClick = finish, modifier = Modifier.fillMaxWidth())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (pagerState.currentPage == 0) onBackToLanguage()
                        else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    }) {
                        Text(stringResource(R.string.action_back), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    }
                    Spacer(Modifier.weight(1f))
                    AccentIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.action_next),
                        onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun highlighted(highlight: String, @StringRes template: Int): AnnotatedString {
    val full = stringResource(template, highlight)
    val accent = MaterialTheme.colorScheme.primary
    return remember(full, highlight, accent) {
        val start = full.indexOf(highlight)
        buildAnnotatedString {
            if (start < 0) {
                append(full)
            } else {
                append(full.substring(0, start))
                withStyle(SpanStyle(color = accent)) { append(highlight) }
                append(full.substring(start + highlight.length))
            }
        }
    }
}

@Composable
private fun PageIndicator(count: Int, current: Int) {
    val description = stringResource(R.string.onboarding_page_indicator, current + 1, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        repeat(count) { index ->
            val width by animateDpAsState(if (index == current) 28.dp else 6.dp, label = "dot")
            Box(
                Modifier
                    .width(width)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            )
        }
    }
}

@Composable
private fun Glow(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
    }
}

@Composable
private fun PreviewCard(wallpaper: Wallpaper?, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width, height)
            .clip(MaterialTheme.shapes.extraLarge)
            .border(1.dp, LumoraTheme.colors.onImage.copy(alpha = 0.16f), MaterialTheme.shapes.extraLarge),
    ) {
        WallpaperImage(url = wallpaper?.thumbUrl.orEmpty(), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun FanIllustration(items: List<Wallpaper>) {
    Box(contentAlignment = Alignment.Center) {
        Glow(MaterialTheme.colorScheme.primary, 300.dp)
        PreviewCard(items.getOrNull(1), 150.dp, 300.dp, Modifier.offset(x = (-86).dp, y = 20.dp).rotate(-14f))
        PreviewCard(items.getOrNull(2), 150.dp, 300.dp, Modifier.offset(x = 86.dp, y = 20.dp).rotate(14f))
        Box {
            PreviewCard(items.getOrNull(0), 176.dp, 360.dp)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Badge(stringResource(R.string.onboarding_badge_4k))
                Badge(
                    stringResource(R.string.onboarding_badge_hdr),
                    container = LumoraTheme.colors.glass,
                    content = LumoraTheme.colors.onImage,
                )
            }
        }
    }
}

@Composable
private fun OrbitIllustration(items: List<Wallpaper>) {
    val outline = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
    val labels = listOf(
        R.string.category_nature, R.string.category_abstract, R.string.category_amoled,
        R.string.category_space, R.string.category_minimal,
    )
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(320.dp)) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            drawCircle(outline, radius = size.minDimension / 2, style = Stroke(width = 2f, pathEffect = dash))
            drawCircle(outline, radius = size.minDimension / 3.2f, center = Offset(size.width / 2, size.height / 2), style = Stroke(width = 2f, pathEffect = dash))
        }
        // Centre tile
        Box(contentAlignment = Alignment.BottomStart) {
            PreviewCard(items.getOrNull(0), 120.dp, 120.dp)
            Text(
                stringResource(labels[0]),
                style = MaterialTheme.typography.titleSmall,
                color = LumoraTheme.colors.onImage,
                modifier = Modifier.padding(Dimens.spaceMd),
            )
        }
        val bubbles = listOf(
            Triple((-110).dp, (-120).dp, 76.dp),
            Triple(110.dp, (-140).dp, 64.dp),
            Triple(120.dp, 110.dp, 84.dp),
            Triple((-120).dp, 130.dp, 70.dp),
        )
        bubbles.forEachIndexed { i, (x, y, size) ->
            Column(
                modifier = Modifier.offset(x, y),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceSm),
            ) {
                Box(
                    Modifier
                        .size(size)
                        .clip(CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                ) {
                    WallpaperImage(url = items.getOrNull(i + 1)?.thumbUrl.orEmpty(), contentDescription = null, modifier = Modifier.fillMaxSize())
                }
                Text(stringResource(labels[i + 1]), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ApplyIllustration(wallpaper: Wallpaper?) {
    val colors = MaterialTheme.colorScheme
    val time = remember { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()) }
    val date = remember { DateFormat.getDateInstance(DateFormat.LONG).format(Date()) }
    Box(contentAlignment = Alignment.Center) {
        Glow(LumoraTheme.colors.brandTeal, 300.dp)
        Box(
            Modifier
                .size(190.dp, 400.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(colors.surfaceContainerHigh)
                .padding(6.dp)
                .clip(MaterialTheme.shapes.extraLarge),
        ) {
            WallpaperImage(url = wallpaper?.thumbUrl.orEmpty(), contentDescription = null, modifier = Modifier.fillMaxSize())
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(time, style = MaterialTheme.typography.displayMedium, color = LumoraTheme.colors.onImage)
                Text(date, style = MaterialTheme.typography.labelSmall, color = LumoraTheme.colors.onImageMuted)
            }
        }
        Column(
            modifier = Modifier
                .offset(y = 110.dp)
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.large)
                .padding(Dimens.spaceLg),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.detail_set_on), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
                listOf(R.string.target_home, R.string.target_lock, R.string.target_both).forEachIndexed { i, label ->
                    val active = i == 2
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (active) colors.primary else colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) colors.onPrimary else colors.onBackground,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
