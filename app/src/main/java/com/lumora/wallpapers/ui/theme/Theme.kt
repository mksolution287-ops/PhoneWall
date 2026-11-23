package com.lumora.wallpapers.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.prefs.ThemeMode

/** Colours Material 3 has no slot for. Every value comes from res/values/colors.xml. */
@Immutable
data class LumoraExtendedColors(
    val surfaceHigh: Color,
    val favorite: Color,
    val imageScrim: Color,
    val onImage: Color,
    val onImageMuted: Color,
    val glass: Color,
    val brandViolet: Color,
    val brandPink: Color,
    val brandTeal: Color,
    val primaryLight: Color,
)

val LocalLumoraColors = staticCompositionLocalOf<LumoraExtendedColors> {
    error("LumoraTheme is missing from the composition")
}

object LumoraTheme {
    val colors: LumoraExtendedColors
        @Composable @ReadOnlyComposable get() = LocalLumoraColors.current
}

@Composable
private fun darkScheme(): ColorScheme = darkColorScheme(
    primary = colorResource(R.color.brand_coral),
    onPrimary = colorResource(R.color.brand_on_coral),
    primaryContainer = colorResource(R.color.brand_coral).copy(alpha = 0.14f),
    onPrimaryContainer = colorResource(R.color.brand_coral),
    secondary = colorResource(R.color.brand_violet),
    tertiary = colorResource(R.color.brand_pink),
    background = colorResource(R.color.dark_background),
    onBackground = colorResource(R.color.dark_on_background),
    surface = colorResource(R.color.dark_background),
    onSurface = colorResource(R.color.dark_on_background),
    surfaceContainer = colorResource(R.color.dark_surface),
    surfaceContainerHigh = colorResource(R.color.dark_surface_high),
    surfaceContainerHighest = colorResource(R.color.dark_surface_high),
    surfaceVariant = colorResource(R.color.dark_surface),
    onSurfaceVariant = colorResource(R.color.dark_on_surface_variant),
    outline = colorResource(R.color.dark_outline),
    outlineVariant = colorResource(R.color.dark_outline_variant),
    error = colorResource(R.color.dark_error),
)

@Composable
private fun lightScheme(): ColorScheme = lightColorScheme(
    primary = colorResource(R.color.brand_coral),
    onPrimary = colorResource(R.color.brand_on_coral),
    primaryContainer = colorResource(R.color.brand_coral).copy(alpha = 0.14f),
    onPrimaryContainer = colorResource(R.color.light_on_background),
    secondary = colorResource(R.color.brand_violet),
    tertiary = colorResource(R.color.brand_pink),
    background = colorResource(R.color.light_background),
    onBackground = colorResource(R.color.light_on_background),
    surface = colorResource(R.color.light_background),
    onSurface = colorResource(R.color.light_on_background),
    surfaceContainer = colorResource(R.color.light_surface),
    surfaceContainerHigh = colorResource(R.color.light_surface_high),
    surfaceContainerHighest = colorResource(R.color.light_surface_high),
    surfaceVariant = colorResource(R.color.light_surface),
    onSurfaceVariant = colorResource(R.color.light_on_surface_variant),
    outline = colorResource(R.color.light_outline),
    outlineVariant = colorResource(R.color.light_outline_variant),
    error = colorResource(R.color.light_error),
)

@Composable
private fun extendedColors(dark: Boolean) = LumoraExtendedColors(
    surfaceHigh = colorResource(if (dark) R.color.dark_surface_high else R.color.light_surface_high),
    favorite = colorResource(R.color.favorite),
    imageScrim = colorResource(R.color.image_scrim),
    onImage = colorResource(R.color.on_image),
    onImageMuted = colorResource(R.color.on_image_muted),
    glass = colorResource(R.color.glass),
    brandViolet = colorResource(R.color.brand_violet),
    brandPink = colorResource(R.color.brand_pink),
    brandTeal = colorResource(R.color.brand_teal),
    primaryLight = colorResource(R.color.brand_coral_light),
)

@Composable
fun LumoraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    CompositionLocalProvider(LocalLumoraColors provides extendedColors(dark)) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme() else lightScheme(),
            typography = LumoraTypography,
            shapes = LumoraShapes,
            content = content,
        )
    }
}
