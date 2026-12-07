package com.kritarth.clarity.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** All colours of the "Clarity Glass" design system (docs/design/tokens.json), resolved for one mode. */
@Immutable
class ClarityColors(
    val dark: Boolean,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val accent: Color,
    val accentVivid: Color,
    val accentSecondary: Color,
    val onAccent: Color,
    val sleep: Color,
    val good: Color,
    val warning: Color,
    val error: Color,
    val ringStart: Color,
    val ringEnd: Color,
    val ringOverlapStart: Color,
    val ringOverlapEnd: Color,
    val chartScreen: Color,
    val chartUnlocks: Color,
    val chartGrid: Color,
    val chartAverage: Color,
    val heat0: Color,
    val heat1: Color,
    val heat2: Color,
    val heat3: Color,
    val scrim: Color,
    val bg0: Color,
    val bg1: Color,
    val bg2: Color,
    val bg3: Color,
    val blob1: Color,
    val blob2: Color,
    val blob3: Color,
    val glassTint: Color,
    val frostedTint: Color,
    val barTint: Color,
    val frostedBarTint: Color,
    val dialogTint: Color,
    val borderStart: Color,
    val borderEnd: Color,
    val specular: Color,
    val noiseAlpha: Float,
    val shadowAmbient: Color,
    val shadowSpot: Color,
)

private val LightColors = ClarityColors(
    dark = false,
    ink = Color(0xFF15132B),
    inkSecondary = Color(0xFF4A4668),
    inkTertiary = Color(0xFF5B5778),
    accent = Color(0xFF4328C8),
    accentVivid = Color(0xFF5B3FF0),
    accentSecondary = Color(0xFF0A8FB8),
    onAccent = Color(0xFFFFFFFF),
    sleep = Color(0xFF3B3FB5),
    good = Color(0xFF0B6B4A),
    warning = Color(0xFF8A4B00),
    error = Color(0xFFB3261E),
    ringStart = Color(0xFF5B3FF0),
    ringEnd = Color(0xFF0A8FB8),
    ringOverlapStart = Color(0xFF8F7BFF),
    ringOverlapEnd = Color(0xFF5FD0EE),
    chartScreen = Color(0xFF5B3FF0),
    chartUnlocks = Color(0xFF0A8FB8),
    chartGrid = Color(0xFF15132B).copy(alpha = 0.12f),
    chartAverage = Color(0xFF15132B).copy(alpha = 0.45f),
    heat0 = Color(0xFFE3DCFF),
    heat1 = Color(0xFFBBA9FF),
    heat2 = Color(0xFF8F7BFF),
    heat3 = Color(0xFF5B3FF0),
    scrim = Color(0xFF15132B).copy(alpha = 0.40f),
    bg0 = Color(0xFFC9D3FF),
    bg1 = Color(0xFFDCCBFF),
    bg2 = Color(0xFFFFCDE0),
    bg3 = Color(0xFFFFDDBF),
    blob1 = Color(0xFFD2C4FF).copy(alpha = 0.55f),
    blob2 = Color(0xFFBFE6FF).copy(alpha = 0.55f),
    blob3 = Color(0xFFFFC4DA).copy(alpha = 0.55f),
    glassTint = Color.White.copy(alpha = 0.62f),
    frostedTint = Color.White.copy(alpha = 0.88f),
    barTint = Color.White.copy(alpha = 0.72f),
    frostedBarTint = Color.White.copy(alpha = 0.92f),
    dialogTint = Color.White.copy(alpha = 0.94f),
    borderStart = Color.White.copy(alpha = 0.90f),
    borderEnd = Color.White.copy(alpha = 0.25f),
    specular = Color.White.copy(alpha = 0.50f),
    noiseAlpha = 0.035f,
    shadowAmbient = Color(0xFF4328C8).copy(alpha = 0.06f),
    shadowSpot = Color(0xFF4328C8).copy(alpha = 0.16f),
)

private val DarkColors = ClarityColors(
    dark = true,
    ink = Color(0xFFF6F5FF),
    inkSecondary = Color(0xFFD6D3F0),
    inkTertiary = Color(0xFFBDB9DE),
    accent = Color(0xFFC0B5FF),
    accentVivid = Color(0xFFA090FF),
    accentSecondary = Color(0xFF3CD7F0),
    onAccent = Color(0xFF0A0A22),
    sleep = Color(0xFFB4C1FF),
    good = Color(0xFF6EE7B7),
    warning = Color(0xFFFFC266),
    error = Color(0xFFFFB0AA),
    ringStart = Color(0xFFA090FF),
    ringEnd = Color(0xFF3CD7F0),
    ringOverlapStart = Color(0xFFD9D2FF),
    ringOverlapEnd = Color(0xFFA8F0FF),
    chartScreen = Color(0xFFA090FF),
    chartUnlocks = Color(0xFF3CD7F0),
    chartGrid = Color.White.copy(alpha = 0.14f),
    chartAverage = Color.White.copy(alpha = 0.55f),
    heat0 = Color(0xFF3A3470),
    heat1 = Color(0xFF6A5CD0),
    heat2 = Color(0xFFA090FF),
    heat3 = Color(0xFFD9D2FF),
    scrim = Color.Black.copy(alpha = 0.55f),
    bg0 = Color(0xFF0A0A22),
    bg1 = Color(0xFF1B1050),
    bg2 = Color(0xFF3B1066),
    bg3 = Color(0xFF0C3A5E),
    blob1 = Color(0xFF5B3FF0).copy(alpha = 0.35f),
    blob2 = Color(0xFF1FB5D6).copy(alpha = 0.25f),
    blob3 = Color(0xFFC23AA0).copy(alpha = 0.15f),
    glassTint = Color.White.copy(alpha = 0.10f),
    frostedTint = Color(0xFF1C1A44).copy(alpha = 0.92f),
    barTint = Color(0xFF14123A).copy(alpha = 0.62f),
    frostedBarTint = Color(0xFF14123A).copy(alpha = 0.92f),
    dialogTint = Color(0xFF1C1A44).copy(alpha = 0.94f),
    borderStart = Color.White.copy(alpha = 0.28f),
    borderEnd = Color.White.copy(alpha = 0.06f),
    specular = Color.White.copy(alpha = 0.18f),
    noiseAlpha = 0.050f,
    shadowAmbient = Color.Black.copy(alpha = 0.20f),
    shadowSpot = Color.Black.copy(alpha = 0.45f),
)

/** Type scale from the design system. Numerals use tabular figures so digits never jitter. */
object ClarityType {
    private const val TNUM = "tnum"

    val displayHero = TextStyle(
        fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1.0).sp, fontFeatureSettings = TNUM,
    )
    val display = TextStyle(
        fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp, fontFeatureSettings = TNUM,
    )
    val headlineLarge = TextStyle(
        fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp, fontFeatureSettings = TNUM,
    )
    val headline = TextStyle(
        fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TNUM,
    )
    val statValue = TextStyle(
        fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp, fontFeatureSettings = TNUM,
    )
    val title = TextStyle(
        fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TNUM,
    )
    val bodyLarge = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp, fontFeatureSettings = TNUM,
    )
    val body = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp, fontFeatureSettings = TNUM,
    )
    val label = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp, fontFeatureSettings = TNUM,
    )
}

/** Spacing, radii, elevations and sizes (4 dp grid). */
object Dim {
    val screenH = 20.dp
    val cardPadding = 20.dp
    val heroPadding = 24.dp
    val cardGap = 12.dp
    val sectionGap = 24.dp
    val minTouch = 48.dp
    val contentMaxWidth = 560.dp

    val radiusXs = 8.dp
    val radiusS = 12.dp
    val radiusM = 20.dp
    val radiusL = 28.dp
    val radiusXl = 32.dp

    val e1 = 2.dp
    val e2 = 6.dp
    val e3 = 12.dp
    val e4 = 24.dp

    val barHeight = 64.dp
    val barMarginH = 16.dp
    val barMarginBottom = 12.dp
    val bottomClearance = 108.dp
    val ringDiameter = 232.dp
    val ringStroke = 20.dp
}

object ClarityEasing {
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}

/**
 * Springs per interaction (docs/design/DESIGN.md section 8.3). With system "Remove animations"
 * ([reduced]) every spring becomes a snap.
 */
@Immutable
class ClarityMotion(val reduced: Boolean) {
    private fun s(damping: Float, stiffness: Float): AnimationSpec<Float> =
        if (reduced) snap() else spring<Float>(dampingRatio = damping, stiffness = stiffness)

    val pressDown: AnimationSpec<Float> = s(0.80f, 1500f)
    val pressRelease: AnimationSpec<Float> = s(0.55f, 400f)
    val ringFirst: AnimationSpec<Float> = s(0.85f, 90f)
    val ringUpdate: AnimationSpec<Float> = s(0.80f, 120f)
    val barGrow: AnimationSpec<Float> = s(0.80f, 300f)
    val tabIndicator: AnimationSpec<Float> = s(0.75f, 500f)
    val segmented: AnimationSpec<Float> = s(0.80f, 600f)
    val switchThumb: AnimationSpec<Float> = s(0.70f, 800f)
    val sheetEnter: AnimationSpec<Float> = s(0.80f, 400f)
    val sleepTimelineEdit: AnimationSpec<Float> = s(0.85f, 350f)
    val sharedElement: AnimationSpec<Float> = s(0.82f, 380f)
    val unlockReveal: AnimationSpec<Float> = s(0.90f, 250f)
    val toast: AnimationSpec<Float> = s(0.75f, 500f)
    val shake: AnimationSpec<Float> = s(0.35f, 800f)

    // v1.1 (docs/design/DESIGN.md section 17.1)
    val goalFill: AnimationSpec<Float> = s(0.85f, 140f)
    val appBarGrow: AnimationSpec<Float> = s(0.80f, 300f)
    val listItemEnter: AnimationSpec<Float> = s(0.85f, 380f)
    val dayChipSelect: AnimationSpec<Float> = s(0.80f, 600f)
    val stepper: AnimationSpec<Float> = s(0.80f, 900f)
    val consistencyGauge: AnimationSpec<Float> = s(0.85f, 100f)
    val regularityReveal: AnimationSpec<Float> = s(0.80f, 260f)
    val reportCardEnter: AnimationSpec<Float> = s(0.85f, 320f)
    val reportWeekSwitch: AnimationSpec<Float> = s(0.90f, 400f)
    val insightEnter: AnimationSpec<Float> = s(0.85f, 320f)
    val backupStepSwap: AnimationSpec<Float> = s(0.85f, 420f)

    /** Duration helper: 0 when animations are removed, otherwise [ms]. */
    fun ms(ms: Int): Int = if (reduced) 0 else ms
}

val LocalClarityColors = staticCompositionLocalOf<ClarityColors> { LightColors }
val LocalClarityMotion = staticCompositionLocalOf { ClarityMotion(reduced = false) }

/** True while the full blur material may be used; false in power-save mode (frosted fallback). */
val LocalGlassFull = staticCompositionLocalOf { true }

private fun animationsRemoved(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

@Composable
private fun rememberGlassFull(): Boolean {
    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    var powerSave by remember { mutableStateOf(powerManager.isPowerSaveMode) }
    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                powerSave = powerManager.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { powerSave = powerManager.isPowerSaveMode }
    return !powerSave
}

@Composable
fun ClarityTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = if (darkTheme) DarkColors else LightColors
    var reduced by remember { mutableStateOf(animationsRemoved(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reduced = animationsRemoved(context) }
    val motion = remember(reduced) { ClarityMotion(reduced) }
    val glassFull = rememberGlassFull()

    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = Color(0xFF3A3470),
            onPrimaryContainer = colors.ink,
            secondary = colors.accentSecondary,
            background = colors.bg0,
            onBackground = colors.ink,
            surface = Color(0xFF1C1A44),
            onSurface = colors.ink,
            surfaceVariant = Color(0xFF2A2760),
            onSurfaceVariant = colors.inkSecondary,
            surfaceContainerHigh = Color(0xFF24215A),
            surfaceContainerHighest = Color(0xFF2E2B68),
            outline = colors.inkTertiary,
            error = colors.error,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = Color(0xFFE3DCFF),
            onPrimaryContainer = colors.ink,
            secondary = colors.accentSecondary,
            background = colors.bg0,
            onBackground = colors.ink,
            surface = Color(0xFFF7F4FF),
            onSurface = colors.ink,
            surfaceVariant = Color(0xFFE7E1FA),
            onSurfaceVariant = colors.inkSecondary,
            surfaceContainerHigh = Color(0xFFEDE8FB),
            surfaceContainerHighest = Color(0xFFE3DCF7),
            outline = colors.inkTertiary,
            error = colors.error,
        )
    }

    CompositionLocalProvider(
        LocalClarityColors provides colors,
        LocalClarityMotion provides motion,
        LocalGlassFull provides glassFull,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
