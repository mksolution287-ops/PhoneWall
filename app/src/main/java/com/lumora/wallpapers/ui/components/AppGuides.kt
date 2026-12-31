package com.lumora.wallpapers.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumora.wallpapers.R
import kotlin.math.roundToInt

enum class GuideStep { LANGUAGE, SELECT, PREVIEW, APPLY }

class GuideState(initial: GuideStep? = null) {
    var step by mutableStateOf(initial)
        private set
    var target by mutableStateOf<Rect?>(null)
        private set

    fun go(next: GuideStep?) {
        if (next == step) return
        target = null
        step = next
    }

    fun position(step: GuideStep, bounds: Rect) {
        if (this.step == step && bounds.width > 0 && bounds.height > 0) target = bounds
    }
}

val LocalGuide = compositionLocalOf { GuideState() }

@Composable
fun Modifier.guideTarget(step: GuideStep): Modifier {
    val guide = LocalGuide.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    // Also reports when the step starts after the item has already been laid out.
    LaunchedEffect(guide, guide.step, bounds) { bounds?.let { guide.position(step, it) } }
    return onGloballyPositioned { bounds = it.boundsInRoot() }
}

@Composable
fun GuideOverlay(guide: GuideState) {
    val step = guide.step ?: return
    val target = guide.target ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }

    val fade = remember(step) { Animatable(0f) }
    LaunchedEffect(step) { fade.animateTo(1f, tween(350)) }

    val pulse by rememberInfiniteTransition(label = "spotlight").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearOutSlowInEasing), RepeatMode.Restart),
        label = "pulse",
    )
    val accent = MaterialTheme.colorScheme.primary
    val skipLabel = stringResource(R.string.guide_skip)

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val hole = target.translate(-origin).inflate(with(density) { 6.dp.toPx() })

        Canvas(Modifier.fillMaxSize()) {
            // Grid tiles get rounded corners; rows and buttons get a pill shape.
            val radius = if (step == GuideStep.SELECT) 20.dp.toPx() else hole.height / 2
            val cutout = Path().apply { addRoundRect(RoundRect(hole, CornerRadius(radius))) }
            clipPath(cutout, ClipOp.Difference) {
                drawRect(Color.Black.copy(alpha = 0.72f * fade.value))
            }

            drawRoundRect(
                color = accent.copy(alpha = fade.value),
                topLeft = hole.topLeft,
                size = hole.size,
                cornerRadius = CornerRadius(radius),
                style = Stroke(2.dp.toPx()),
            )
            val spread = 14.dp.toPx() * pulse
            val ring = hole.inflate(spread)
            drawRoundRect(
                color = accent.copy(alpha = (1f - pulse) * fade.value),
                topLeft = ring.topLeft,
                size = ring.size,
                cornerRadius = CornerRadius(radius + spread),
                style = Stroke(3.dp.toPx()),
            )
        }

        // Tapping the dimmed area skips the guide. The cutout is left open,
        // so a tap on the highlighted item reaches the item itself.
        val top = hole.top.coerceIn(0f, height)
        val bottom = hole.bottom.coerceIn(0f, height)
        val left = hole.left.coerceIn(0f, width)
        val right = hole.right.coerceIn(0f, width)
        listOf(
            Rect(0f, 0f, width, top),
            Rect(0f, bottom, width, height),
            Rect(0f, top, left, bottom),
            Rect(right, top, width, bottom),
        ).forEach { area ->
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset(
                        x = with(density) { area.left.roundToInt().toDp() },
                        y = with(density) { area.top.roundToInt().toDp() },
                    )
                    .size(
                        width = with(density) { area.width.toDp() },
                        height = with(density) { area.height.toDp() },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = skipLabel,
                    ) { guide.go(null) },
            )
        }
    }
}