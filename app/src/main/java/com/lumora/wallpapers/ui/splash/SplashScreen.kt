package com.lumora.wallpapers.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.navigation.HomeRoute
import com.lumora.wallpapers.ui.navigation.LanguageRoute
import com.lumora.wallpapers.ui.navigation.OnboardingRoute
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashViewModel(private val preferences: UserPreferencesRepository) : ViewModel() {
    suspend fun startDestination(): Any {
        val settings = preferences.current()
        return when {
            !settings.languageChosen -> LanguageRoute()
            !settings.onboardingDone -> OnboardingRoute
            else -> HomeRoute
        }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, _ -> SplashViewModel(c.preferences) }
    }
}

@Composable
fun SplashScreen(
    onFinished: (Any) -> Unit,
    viewModel: SplashViewModel = viewModel(factory = SplashViewModel.Factory),
) {
    val progress = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.8f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            val destination = async { viewModel.startDestination() }
            launch { logoScale.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
            progress.animateTo(1f, tween(SPLASH_MS, easing = FastOutSlowInEasing))
            delay(120)
            onFinished(destination.await())
        }
    }

    val colors = LumoraTheme.colors
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        // Soft colour glows behind the logo.
        Canvas(Modifier.fillMaxSize()) {
            fun glow(color: Color, center: Offset, radius: Float) = drawCircle(
                brush = Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), center, radius),
                radius = radius,
                center = center,
            )
            glow(colors.brandViolet, Offset(size.width * 0.18f, size.height * 0.22f), size.width * 0.7f)
            glow(colors.brandPink, Offset(size.width * 0.85f, size.height * 0.38f), size.width * 0.6f)
            glow(colors.brandTeal, Offset(size.width * 0.4f, size.height * 0.88f), size.width * 0.7f)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, scheme.background.copy(alpha = 0.95f))))
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Image(
                painterResource(R.drawable.app_logo),
                contentDescription = "App Logo",
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displayMedium, color = scheme.onBackground)
                Text(stringResource(R.string.splash_tagline), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
        }

        val loading = stringResource(R.string.splash_loading)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 64.dp)
                .width(132.dp)
                .height(4.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(scheme.onBackground.copy(alpha = 0.14f))
                .semantics { contentDescription = loading },
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.value)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(scheme.primary),
            )
        }
    }
}

/** Two overlapping, tilted wallpaper cards in a frosted tile. */
@Composable
fun LumoraLogo(modifier: Modifier = Modifier) {
    val colors = LumoraTheme.colors
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.cd_logo)
    Box(
        modifier = modifier
            .size(104.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(scheme.onBackground.copy(alpha = 0.08f))
            .border(1.dp, scheme.onBackground.copy(alpha = 0.18f), MaterialTheme.shapes.extraLarge)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .offset(x = (-10).dp)
                .rotate(-12f)
                .size(46.dp, 64.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(Brush.linearGradient(listOf(colors.brandViolet, colors.brandPink))),
        )
        Box(
            Modifier
                .offset(x = 10.dp)
                .rotate(10f)
                .graphicsLayer { shadowElevation = 12f }
                .size(46.dp, 64.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(Brush.linearGradient(listOf(scheme.primary, colors.primaryLight))),
        )
    }
}

private const val SPLASH_MS = 1100
