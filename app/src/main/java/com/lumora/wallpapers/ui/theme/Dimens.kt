package com.lumora.wallpapers.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val LumoraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object Dimens {
    val screenPadding = 24.dp
    val spaceXs = 4.dp
    val spaceSm = 8.dp
    val spaceMd = 12.dp
    val spaceLg = 16.dp
    val spaceXl = 24.dp
    val spaceXxl = 32.dp
    val touchTarget = 44.dp
    val buttonHeight = 56.dp
    val fieldHeight = 48.dp
    val chipHeight = 38.dp
    val bottomBarHeight = 72.dp
    val bottomBarMargin = 16.dp
    val gridGap = 12.dp
    val heroHeight = 200.dp
    val statusTop = 16.dp
}
