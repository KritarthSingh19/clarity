package com.kritarth.clarity.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import kotlinx.coroutines.delay

/**
 * Layout-free shared-element transition (docs/design/DESIGN.md 8.4). The source and destination rects
 * are measured once; one progress spring drives translation and scale of a ghost surface in
 * graphicsLayer, while the destination card fades in. Nothing is re-measured per frame.
 */
@Stable
class SharedGlassState {
    var source by mutableStateOf<Rect?>(null)
        private set
    var dest by mutableStateOf<Rect?>(null)
        private set
    var active by mutableStateOf(false)
        private set
    val progress = Animatable(0f)

    fun begin(sourceRect: Rect) {
        source = sourceRect
        dest = null
        active = true
    }

    fun reportDest(rect: Rect) {
        if (active) dest = rect
    }

    fun finish() {
        active = false
    }

    /** Alpha of the destination card: hidden until the ghost is on its way, then fades in. */
    fun destAlpha(): Float = when {
        !active -> 1f
        dest == null -> 0f
        else -> ((progress.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
    }
}

fun Modifier.sharedDestination(state: SharedGlassState): Modifier = this
    .onGloballyPositioned { state.reportDest(it.boundsInRoot()) }
    .graphicsLayer { alpha = state.destAlpha() }

@Composable
fun SharedGlassOverlay(state: SharedGlassState, modifier: Modifier = Modifier) {
    val motion = LocalClarityMotion.current
    val c = LocalClarityColors.current
    val density = LocalDensity.current
    val hasDest = state.dest != null

    LaunchedEffect(state.active, hasDest) {
        if (state.active && hasDest) {
            state.progress.snapTo(0f)
            state.progress.animateTo(1f, motion.sharedElement)
            state.finish()
        }
    }
    // Safety net: never leave the destination hidden if it does not appear.
    LaunchedEffect(state.active) {
        if (state.active) {
            delay(1_000)
            if (state.dest == null) state.finish()
        }
    }

    val s = state.source
    val d = state.dest
    if (!state.active || s == null || d == null) return

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .size(with(density) { d.width.toDp() }, with(density) { d.height.toDp() })
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    val p = state.progress.value
                    translationX = lerp(s.left, d.left, p)
                    translationY = lerp(s.top, d.top, p)
                    scaleX = lerp(s.width / d.width, 1f, p)
                    scaleY = lerp(s.height / d.height, 1f, p)
                    alpha = (1f - (p - 0.4f) / 0.6f).coerceIn(0f, 1f)
                }
                .drawWithCache {
                    val r = CornerRadius(Dim.radiusL.toPx())
                    val stroke = Stroke(1.dp.toPx())
                    val border = Brush.linearGradient(
                        listOf(c.borderStart, c.borderEnd),
                        Offset.Zero,
                        Offset(size.width, size.height),
                    )
                    onDrawBehind {
                        drawRoundRect(c.frostedTint, Offset.Zero, size, r)
                        drawRoundRect(border, Offset.Zero, Size(size.width, size.height), r, style = stroke)
                    }
                },
        )
    }
}
