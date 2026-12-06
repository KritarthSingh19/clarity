package com.kritarth.clarity.ui.components

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/**
 * Haptics via View.performHapticFeedback (no permission, honours the system touch-feedback setting).
 * At most one haptic per 40 ms. Constants newer than minSdk 31 are guarded.
 */
@Stable
class Haptics(private val view: View) {
    private var lastMs = 0L

    private fun fire(constant: Int) {
        val now = SystemClock.uptimeMillis()
        if (now - lastMs < MIN_GAP_MS) return
        lastMs = now
        view.performHapticFeedback(constant)
    }

    fun tabSelect() = fire(HapticFeedbackConstants.CLOCK_TICK)

    fun segment() = fire(
        if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
    )

    fun scrub() = fire(
        if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        },
    )

    fun toggle(on: Boolean) = fire(
        if (Build.VERSION.SDK_INT >= 34) {
            if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            if (on) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK
        },
    )

    fun confirm() = fire(HapticFeedbackConstants.CONFIRM)

    fun reject() = fire(HapticFeedbackConstants.REJECT)

    fun longPress() = fire(HapticFeedbackConstants.LONG_PRESS)

    fun gestureStart() = fire(HapticFeedbackConstants.GESTURE_START)

    private companion object {
        const val MIN_GAP_MS = 40L
    }
}

val LocalHaptics = staticCompositionLocalOf<Haptics> { error("Haptics not provided") }

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
