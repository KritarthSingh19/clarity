package com.kritarth.clarity.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kritarth.clarity.ui.theme.ClarityColors
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import com.kritarth.clarity.ui.theme.LocalGlassFull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The recorded backdrop. Its origin is [marginPx] left/above the window origin (oversized for the drift). */
@Stable
class BackdropState(val layer: GraphicsLayer, val marginPx: Float)

val LocalBackdrop = staticCompositionLocalOf<BackdropState?> { null }

/** Caps the number of simultaneously blurred glass surfaces (design: at most 4, the rest fall back to frosted). */
@Stable
class GlassBudget(private val max: Int = 4) {
    private var used = 0

    fun claim(): Boolean {
        if (used >= max) return false
        used++
        return true
    }

    fun release() {
        if (used > 0) used--
    }
}

val LocalGlassBudget = staticCompositionLocalOf { GlassBudget() }

/** Monochrome 128 px grain tile, generated once off the main thread. Null until ready (grain is skipped). */
val LocalNoise = staticCompositionLocalOf<ImageBitmap?> { null }

@Composable
fun rememberNoiseTile(): ImageBitmap? {
    var tile by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) { tile = withContext(Dispatchers.Default) { createNoiseTile() } }
    return tile
}

private fun createNoiseTile(): ImageBitmap {
    val size = 128
    val random = java.util.Random(20251127L)
    val pixels = IntArray(size * size) {
        val v = random.nextInt(256)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

enum class GlassKind { Card, Dialog }

/**
 * Frosted glass container. Layers: blurred copy of the backdrop (RenderEffect, API 31+), tint, grain,
 * content, 1 dp gradient hairline, specular line, tinted shadow. When the blur budget is used up, or in
 * power-save mode, the denser frosted tint is used instead (same material, no RenderEffect).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    radius: Dp = Dim.radiusL,
    kind: GlassKind = GlassKind.Card,
    elevation: Dp = Dim.e2,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = LocalClarityColors.current
    val backdrop = LocalBackdrop.current
    val noise = LocalNoise.current
    val full = LocalGlassFull.current
    val budget = LocalGlassBudget.current
    val density = LocalDensity.current
    val shape = remember(radius) { RoundedCornerShape(radius) }

    val wantsBlur = kind == GlassKind.Card && full && backdrop != null
    val claimed = remember(wantsBlur, budget) { wantsBlur && budget.claim() }
    DisposableEffect(claimed, budget) { onDispose { if (claimed) budget.release() } }

    val frost = rememberGraphicsLayer()
    SideEffect {
        val r = with(density) { 24.dp.toPx() }
        frost.renderEffect = BlurEffect(r, r, TileMode.Clamp)
    }
    var posX by remember { mutableFloatStateOf(0f) }
    var posY by remember { mutableFloatStateOf(0f) }

    val tint = when {
        kind == GlassKind.Dialog -> c.dialogTint
        claimed -> c.glassTint
        else -> c.frostedTint
    }

    Box(
        modifier = modifier
            .shadow(elevation, shape, clip = false, ambientColor = c.shadowAmbient, spotColor = c.shadowSpot)
            .clip(shape)
            .onGloballyPositioned {
                if (claimed) {
                    val p = it.positionInRoot()
                    posX = p.x
                    posY = p.y
                }
            }
            .drawWithCache {
                // Everything allocated here is created once per size/theme change, never per frame.
                val strokeW = 1.dp.toPx()
                val inset = 20.dp.toPx()
                val corner = CornerRadius((radius.toPx() - strokeW / 2f).coerceAtLeast(0f))
                val borderBrush = Brush.linearGradient(
                    colors = listOf(c.borderStart, c.borderEnd),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val noiseBrush = noise?.let { ShaderBrush(ImageShader(it, TileMode.Repeated, TileMode.Repeated)) }
                val borderSize = Size(size.width - strokeW, size.height - strokeW)
                val blurSource = if (claimed) backdrop else null
                // Detached Density: never hand the draw scope itself to GraphicsLayer.record.
                val recordDensity = Density(this.density, this.fontScale)
                val recordDirection = layoutDirection
                val recordSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                onDrawWithContent {
                    if (blurSource != null) {
                        frost.record(recordDensity, recordDirection, recordSize) {
                            translate(-(posX + blurSource.marginPx), -(posY + blurSource.marginPx)) {
                                drawLayer(blurSource.layer)
                            }
                        }
                        drawLayer(frost)
                    }
                    drawRect(tint)
                    if (noiseBrush != null) drawRect(noiseBrush, alpha = c.noiseAlpha)
                    drawContent()
                    drawRoundRect(
                        brush = borderBrush,
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = borderSize,
                        cornerRadius = corner,
                        style = Stroke(strokeW),
                    )
                    drawLine(
                        c.specular,
                        Offset(inset, strokeW / 2f),
                        Offset(size.width - inset, strokeW / 2f),
                        strokeW,
                    )
                }
            },
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Full-screen vibrant gradient (4-stop gradient at 160 degrees + three soft blobs). Drawn once into
 * [BackdropState.layer] (re-recorded only on size/theme change) and then only translated: a 40 s drift of
 * +-24 dp / +-16 dp that runs only while the lifecycle is STARTED and animations are not removed.
 */
@Composable
fun ClarityBackdrop(state: BackdropState, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val drift = remember { Animatable(0.5f) }
    LaunchedEffect(motion.reduced, lifecycleOwner) {
        if (!motion.reduced) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                drift.animateTo(
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Reverse),
                )
            }
        }
    }
    val margin = state.marginPx.roundToInt()
    val driftX = with(density) { 24.dp.toPx() }
    val driftY = with(density) { 16.dp.toPx() }
    Box(modifier.fillMaxSize().clipToBounds()) {
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth + 2 * margin, constraints.maxHeight + 2 * margin),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-margin, -margin) }
                }
                .graphicsLayer {
                    val t = drift.value * 2f - 1f
                    translationX = t * driftX
                    translationY = t * driftY
                }
                .drawWithCache {
                    // Recorded here, in the backdrop's own node (not inside any other layer's recording),
                    // with a detached Density so the draw scope is never its own Density.
                    val recordDensity = Density(this.density, this.fontScale)
                    val recordDirection = layoutDirection
                    val recordSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    state.layer.record(recordDensity, recordDirection, recordSize) { drawBackdropContent(c) }
                    onDrawBehind { drawLayer(state.layer) }
                },
        )
    }
}

private fun DrawScope.drawBackdropContent(c: ClarityColors) {
    val w = size.width
    val h = size.height
    val rad = Math.toRadians(160.0)
    val dx = sin(rad).toFloat()
    val dy = (-cos(rad)).toFloat()
    val half = (abs(w * dx) + abs(h * dy)) / 2f
    val cx = w / 2f
    val cy = h / 2f
    drawRect(
        Brush.linearGradient(
            colors = listOf(c.bg0, c.bg1, c.bg2, c.bg3),
            start = Offset(cx - dx * half, cy - dy * half),
            end = Offset(cx + dx * half, cy + dy * half),
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(c.blob1, Color.Transparent),
            center = Offset(0.15f * w, 0.10f * h),
            radius = 360.dp.toPx(),
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(c.blob2, Color.Transparent),
            center = Offset(0.95f * w, 0.40f * h),
            radius = 340.dp.toPx(),
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(c.blob3, Color.Transparent),
            center = Offset(0.30f * w, 0.95f * h),
            radius = 380.dp.toPx(),
        ),
    )
}
