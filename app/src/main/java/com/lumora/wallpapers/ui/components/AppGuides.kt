package com.lumora.wallpapers.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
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
    return onGloballyPositioned { guide.position(step, it.boundsInRoot()) }
}

@Composable
fun GuideOverlay(guide: GuideState) {
    val step = guide.step ?: return
    val target = guide.target
    val density = LocalDensity.current
    val animation = rememberInfiniteTransition(label = "pointing hand")
    val bounce by animation.animateFloat(
        initialValue = 0f, targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "hand movement",
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        val cardWidth = with(density) { 250.dp.toPx() }
        val cardHeight = with(density) { 112.dp.toPx() }
        val handSize = with(density) { 44.dp.toPx() }
        val bounds = target ?: Rect(width / 2, height * 0.3f, width / 2, height * 0.3f)
        val below = bounds.center.y < height * 0.55f
        val left = (bounds.center.x - cardWidth / 2).coerceIn(0f, (width - cardWidth).coerceAtLeast(0f))
        val top = if (below) bounds.bottom + handSize else bounds.top - cardHeight - handSize
        val cardTop = top.coerceIn(0f, (height - cardHeight).coerceAtLeast(0f))
        if (target != null) Icon(
            Icons.Filled.TouchApp, null,
            Modifier.offset { IntOffset((bounds.center.x - handSize / 2).roundToInt(),
                (if (below) bounds.bottom - bounce else bounds.top - handSize + bounce).roundToInt()) }
                .size(44.dp).rotate(if (below) 0f else 180f),
            tint = MaterialTheme.colorScheme.primary,
        )
        Surface(
            modifier = Modifier.offset { IntOffset(left.roundToInt(), cardTop.roundToInt()) }.width(250.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(when(step) {
                    GuideStep.LANGUAGE -> R.string.coach_language
                    GuideStep.SELECT -> R.string.coach_select
                    GuideStep.PREVIEW -> R.string.coach_preview
                    GuideStep.APPLY -> R.string.coach_apply
                }), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { guide.go(null) }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.guide_skip))
                }
            }
        }
    }
}
