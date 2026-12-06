package com.kritarth.clarity.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import com.kritarth.clarity.ui.theme.LocalGlassFull

@Immutable
data class TabSpec(val route: String, @StringRes val label: Int, val icon: CIcon)

/**
 * Floating translucent bottom bar. It blurs the live screen content: the content is recorded into
 * [contentLayer] by the host and drawn again here through a RenderEffect blur, clipped to the capsule.
 * In power-save mode it falls back to a denser, unblurred tint.
 */
@Composable
fun GlassBottomBar(
    tabs: List<TabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    contentLayer: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val full = LocalGlassFull.current
    val density = LocalDensity.current
    val shape = remember { RoundedCornerShape(Dim.radiusXl) }
    val blurLayer = rememberGraphicsLayer()
    SideEffect {
        val r = with(density) { 32.dp.toPx() }
        blurLayer.renderEffect = BlurEffect(r, r, TileMode.Clamp)
    }
    var posX by remember { mutableFloatStateOf(0f) }
    var posY by remember { mutableFloatStateOf(0f) }
    var slotPx by remember { mutableFloatStateOf(0f) }
    val indicator = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) { indicator.animateTo(selectedIndex.toFloat(), motion.tabIndicator) }

    Box(
        modifier
            .fillMaxWidth()
            .height(Dim.barHeight)
            .shadow(Dim.e3, shape, clip = false, ambientColor = c.shadowAmbient, spotColor = c.shadowSpot)
            .clip(shape)
            .onGloballyPositioned {
                val p = it.positionInRoot()
                posX = p.x
                posY = p.y
            }
            .drawWithCache {
                val tint = if (full) c.barTint else c.frostedBarTint
                val strokeW = 1.dp.toPx()
                val borderBrush = Brush.linearGradient(
                    listOf(c.borderStart, c.borderEnd),
                    Offset.Zero,
                    Offset(size.width, size.height),
                )
                val corner = CornerRadius(Dim.radiusXl.toPx() - strokeW / 2f)
                // Detached Density: never hand the draw scope itself to GraphicsLayer.record.
                val recordDensity = Density(this.density, this.fontScale)
                val recordDirection = layoutDirection
                val recordSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                val borderSize = Size(size.width - strokeW, size.height - strokeW)
                onDrawWithContent {
                    if (full) {
                        blurLayer.record(recordDensity, recordDirection, recordSize) {
                            translate(-posX, -posY) { drawLayer(contentLayer) }
                        }
                        drawLayer(blurLayer)
                    }
                    drawRect(tint)
                    drawContent()
                    drawRoundRect(
                        brush = borderBrush,
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = borderSize,
                        cornerRadius = corner,
                        style = Stroke(strokeW),
                    )
                }
            },
    ) {
        // Selected-tab pill: translationX only (spring), read in graphicsLayer.
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(56.dp, 32.dp)
                .graphicsLayer { translationX = indicator.value * slotPx + (slotPx - size.width) / 2f }
                .background(c.accent.copy(alpha = 0.18f), CircleShape),
        )
        Row(
            Modifier
                .fillMaxSize()
                .onSizeChanged { slotPx = it.width / tabs.size.toFloat() },
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val color = if (selected) c.accent else c.inkTertiary
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    ClarityIcon(tab.icon, color, size = 24.dp, filled = selected)
                    Text(
                        stringResource(tab.label),
                        style = ClarityType.label,
                        color = color,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
