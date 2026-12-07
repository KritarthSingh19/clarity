package com.kritarth.clarity.ui.components

import android.content.Context
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import java.util.Date

/** Icons delivered as VectorDrawables (docs/design/DESIGN.md section 7). */
enum class CIcon(@DrawableRes val outlined: Int, @DrawableRes val filled: Int) {
    Today(R.drawable.ic_donut_large, R.drawable.ic_donut_large_filled),
    Trends(R.drawable.ic_monitoring, R.drawable.ic_monitoring_filled),
    Sleep(R.drawable.ic_bedtime, R.drawable.ic_bedtime_filled),
    Settings(R.drawable.ic_settings, R.drawable.ic_settings_filled),
    Unlocks(R.drawable.ic_lock_open, R.drawable.ic_lock_open),
    Sessions(R.drawable.ic_smartphone, R.drawable.ic_smartphone),
    Longest(R.drawable.ic_timer, R.drawable.ic_timer),
    Wake(R.drawable.ic_wb_twilight, R.drawable.ic_wb_twilight),
    EmptyDay(R.drawable.ic_hourglass_empty, R.drawable.ic_hourglass_empty),
    Error(R.drawable.ic_error, R.drawable.ic_error),
    Retry(R.drawable.ic_refresh, R.drawable.ic_refresh),
    Key(R.drawable.ic_key, R.drawable.ic_key),
    Lock(R.drawable.ic_lock, R.drawable.ic_lock),
    Fingerprint(R.drawable.ic_fingerprint, R.drawable.ic_fingerprint),
    Retention(R.drawable.ic_calendar_month, R.drawable.ic_calendar_month),
    Export(R.drawable.ic_download, R.drawable.ic_download),
    DeleteAll(R.drawable.ic_delete_forever, R.drawable.ic_delete_forever),
    Privacy(R.drawable.ic_shield_lock, R.drawable.ic_shield_lock),
    Edit(R.drawable.ic_edit, R.drawable.ic_edit),
    Reset(R.drawable.ic_restart_alt, R.drawable.ic_restart_alt),
    TrendUp(R.drawable.ic_trending_up, R.drawable.ic_trending_up),
    TrendDown(R.drawable.ic_trending_down, R.drawable.ic_trending_down),
    Chevron(R.drawable.ic_chevron_right, R.drawable.ic_chevron_right),
    Apps(R.drawable.ic_apps, R.drawable.ic_apps),
    Goals(R.drawable.ic_flag, R.drawable.ic_flag),
    Notifications(R.drawable.ic_notifications, R.drawable.ic_notifications),
    NotificationsOff(R.drawable.ic_notifications_off, R.drawable.ic_notifications_off),
    Alarm(R.drawable.ic_alarm, R.drawable.ic_alarm),
    AfterBedtime(R.drawable.ic_nightlight, R.drawable.ic_nightlight),
    Consistency(R.drawable.ic_event_repeat, R.drawable.ic_event_repeat),
    SleepDebt(R.drawable.ic_hourglass_bottom, R.drawable.ic_hourglass_bottom),
    Insight(R.drawable.ic_lightbulb, R.drawable.ic_lightbulb),
    Report(R.drawable.ic_summarize, R.drawable.ic_summarize),
    Backup(R.drawable.ic_upload_file, R.drawable.ic_upload_file),
    Restore(R.drawable.ic_settings_backup_restore, R.drawable.ic_settings_backup_restore),
    Password(R.drawable.ic_password, R.drawable.ic_password),
    Visible(R.drawable.ic_visibility, R.drawable.ic_visibility),
    Hidden(R.drawable.ic_visibility_off, R.drawable.ic_visibility_off),
    Back(R.drawable.ic_arrow_back, R.drawable.ic_arrow_back),
    ChevronLeft(R.drawable.ic_chevron_left, R.drawable.ic_chevron_left),
    Streak(R.drawable.ic_event_available, R.drawable.ic_event_available),
    Minus(R.drawable.ic_remove, R.drawable.ic_remove),
    Plus(R.drawable.ic_add, R.drawable.ic_add),
}

@Composable
fun ClarityIcon(
    icon: CIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    Icon(
        painter = painterResource(if (filled) icon.filled else icon.outlined),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

/** Content column: full width up to 560 dp, centred by the parent's horizontal alignment. */
fun Modifier.contentWidth(): Modifier = this.widthIn(max = Dim.contentMaxWidth).fillMaxWidth()

/** Insets-aware padding for scrolling screens: under the status bar, clear of the floating bar. */
@Composable
fun screenContentPadding(): PaddingValues {
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = Dim.screenH + insets.calculateStartPadding(layoutDirection),
        end = Dim.screenH + insets.calculateEndPadding(layoutDirection),
        top = insets.calculateTopPadding() + 8.dp,
        bottom = Dim.bottomClearance + insets.calculateBottomPadding(),
    )
}

/**
 * Spring press feedback (scale 1 to 0.97 and back with a small overshoot). The scale is read only
 * inside graphicsLayer, so pressing never triggers recomposition or layout.
 */
@Composable
fun Modifier.glassClickable(
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    val motion = LocalClarityMotion.current
    LaunchedEffect(pressed) {
        scale.animateTo(if (pressed) 0.97f else 1f, if (pressed) motion.pressDown else motion.pressRelease)
    }
    return this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick,
        )
}

/** Shared shimmer phase 0..1 (1400 ms linear loop); static when animations are removed. */
@Composable
fun rememberShimmerPhase(): State<Float> {
    val motion = LocalClarityMotion.current
    if (motion.reduced) return remember { mutableStateOf(0.5f) }
    val transition = rememberInfiniteTransition(label = "shimmer")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "shimmerPhase",
    )
}

/** Skeleton bar: the gradient is built once, only a translation is applied per frame. */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, radius: Dp = Dim.radiusS) {
    val c = LocalClarityColors.current
    val phase = rememberShimmerPhase()
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .drawWithCache {
                val base = c.ink.copy(alpha = 0.06f)
                val high = c.ink.copy(alpha = 0.14f)
                val brush = Brush.horizontalGradient(listOf(base, high, base), startX = 0f, endX = size.width)
                onDrawBehind {
                    drawRect(base)
                    translate(left = (phase.value * 2f - 1f) * size.width) { drawRect(brush) }
                }
            },
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    filled: Boolean = true,
    icon: CIcon? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    tone: Color? = null,
) {
    val c = LocalClarityColors.current
    val accent = tone ?: c.accent
    val fg = if (filled) c.onAccent else accent
    val bg = if (filled) accent else Color.Transparent
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .glassClickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .heightIn(min = height)
            .clip(CircleShape)
            .background(bg)
            .then(if (filled) Modifier else Modifier.border(1.dp, accent.copy(alpha = 0.55f), CircleShape))
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
        } else {
            if (icon != null) {
                ClarityIcon(icon, fg, size = 20.dp)
                Spacer(Modifier.size(8.dp))
            }
            Text(text, style = ClarityType.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = fg, maxLines = 1)
        }
    }
}

/** Visual switch only; wrap the row in `toggleable(role = Role.Switch)` for semantics and hit area. */
@Composable
fun GlassSwitch(checked: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val progress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) { progress.animateTo(if (checked) 1f else 0f, motion.switchThumb) }
    val trackOff = c.ink.copy(alpha = 0.14f)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.38f)
            .size(52.dp, 32.dp)
            .clip(CircleShape)
            .drawWithCache {
                val stroke = Stroke(2.dp.toPx())
                val corner = CornerRadius(size.height / 2f)
                onDrawBehind {
                    val p = progress.value.coerceIn(0f, 1f)
                    drawRect(lerp(trackOff, c.accent, p))
                    drawRoundRect(
                        color = c.inkTertiary.copy(alpha = 1f - p),
                        cornerRadius = corner,
                        style = stroke,
                    )
                }
            },
    ) {
        Box(
            Modifier
                .padding(4.dp)
                .size(24.dp)
                .graphicsLayer { translationX = progress.value * 20.dp.toPx() }
                .background(if (checked) c.onAccent else c.inkTertiary, CircleShape),
        )
    }
}

/** Two or more segments with a spring-driven sliding indicator. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val indicator = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) { indicator.animateTo(selectedIndex.toFloat(), motion.segmented) }
    GlassSurface(modifier = modifier.height(48.dp), radius = 24.dp, elevation = Dim.e1) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(1f / options.size)
                .padding(4.dp)
                .graphicsLayer { translationX = indicator.value * size.width }
                .clip(CircleShape)
                .background(c.accent.copy(alpha = 0.18f)),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = ClarityType.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        color = if (selected) c.accent else c.inkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Glass dialog; blurs the app behind it when cross-window blur is enabled (API 31+). */
@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true,
    /** FLAG_SECURE on the dialog window: no screenshots, no recents thumbnail (used while a password is typed). */
    secure: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = LocalClarityMotion.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            securePolicy = if (secure) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit,
            usePlatformDefaultWidth = false,
        ),
    ) {
        DialogBlurBehind()
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, motion.sheetEnter) }
        GlassSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 0.92f + 0.08f * enter.value
                    scaleX = s
                    scaleY = s
                    alpha = enter.value.coerceIn(0f, 1f)
                },
            radius = Dim.radiusXl,
            kind = GlassKind.Dialog,
            elevation = Dim.e4,
        ) {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(24.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun DialogBlurBehind() {
    val view = LocalView.current
    val context = LocalContext.current
    val radiusPx = with(LocalDensity.current) { 16.dp.roundToPx() }
    val window = (view.parent as? DialogWindowProvider)?.window
    androidx.compose.runtime.DisposableEffect(window, radiusPx) {
        val windowManager = context.getSystemService(WindowManager::class.java)
        if (window != null && windowManager.isCrossWindowBlurEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val attrs = window.attributes
            attrs.blurBehindRadius = radiusPx
            window.attributes = attrs
        }
        onDispose { }
    }
}

/** One-shot message shown by [GlassToastHost]. [id] makes repeated identical messages distinct. */
@Immutable
data class ToastUi(val id: Long, @StringRes val res: Int, val arg: Int? = null)

@Composable
fun GlassToastHost(toast: ToastUi?, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    var shown by remember { mutableStateOf<ToastUi?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(toast) {
        if (toast != null) {
            shown = toast
            progress.snapTo(0f)
            progress.animateTo(1f, motion.toast)
        } else if (shown != null) {
            progress.animateTo(0f, tween(motion.ms(150)))
            shown = null
        }
    }
    val current = shown ?: return
    val text = if (current.arg != null) stringResource(current.res, current.arg) else stringResource(current.res)
    GlassSurface(
        modifier = modifier
            .graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                translationY = (1f - progress.value) * 24.dp.toPx()
            }
            .semantics { liveRegion = LiveRegionMode.Polite },
        radius = 24.dp,
        elevation = Dim.e3,
    ) {
        Text(
            text,
            style = ClarityType.body,
            color = c.ink,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
}

/**
 * Text whose value change "rolls": the old text moves up and fades, the new one rises in. Both are laid
 * out once; only graphicsLayer properties animate (no per-frame measure, no counting-up text).
 */
@Composable
fun RollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val motion = LocalClarityMotion.current
    var shown by remember { mutableStateOf(text) }
    var previous by remember { mutableStateOf<String?>(null) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(text) {
        if (text != shown) {
            if (motion.reduced) {
                shown = text
            } else {
                previous = shown
                shown = text
                progress.snapTo(0f)
                progress.animateTo(1f, tween(220, easing = com.kritarth.clarity.ui.theme.ClarityEasing.Standard))
                previous = null
            }
        }
    }
    // Shrink-to-fit: if the text is wider than its box (large font scale), step the size down.
    var fit by remember(shown) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val fitted = style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit)
    Box(modifier) {
        Text(
            text = shown,
            style = fitted,
            color = color,
            maxLines = 1,
            softWrap = false,
            textAlign = textAlign,
            onTextLayout = { if (it.didOverflowWidth && fit > 0.5f) fit *= 0.9f },
            modifier = Modifier.graphicsLayer {
                if (previous != null) {
                    alpha = progress.value
                    translationY = (1f - progress.value) * 8.dp.toPx()
                }
            },
        )
        val old = previous
        if (old != null) {
            Text(
                text = old,
                style = fitted,
                color = color,
                maxLines = 1,
                textAlign = textAlign,
                modifier = Modifier.graphicsLayer {
                    alpha = 1f - progress.value
                    translationY = -progress.value * 8.dp.toPx()
                },
            )
        }
    }
}

@Composable
fun EmptyState(icon: CIcon, text: String, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    Column(
        modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ClarityIcon(icon, c.inkTertiary, size = 56.dp)
        Text(text, style = ClarityType.body, color = c.inkSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun ErrorCard(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    GlassSurface(modifier.fillMaxWidth(), radius = Dim.radiusXl) {
        Column(
            Modifier.fillMaxWidth().padding(Dim.heroPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ClarityIcon(CIcon.Error, c.error, size = 48.dp)
            Text(
                stringResource(R.string.error_generic),
                style = ClarityType.title,
                color = c.ink,
                textAlign = TextAlign.Center,
            )
            PillButton(stringResource(R.string.action_retry), onRetry, icon = CIcon.Retry)
        }
    }
}

/** Glass strip with a coloured leading bar, used for the permission and sync-failure banners. */
@Composable
fun GlassBanner(
    icon: CIcon,
    text: String,
    tone: Color,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalClarityColors.current
    GlassSurface(modifier.fillMaxWidth(), radius = Dim.radiusM) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(tone))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClarityIcon(icon, tone, size = 24.dp)
                    Text(text, style = ClarityType.body, color = c.ink)
                }
                if (actionLabel != null && onAction != null) {
                    Text(
                        actionLabel,
                        style = ClarityType.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        color = c.accent,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .minimumInteractiveComponentSize()
                            .clickable(role = Role.Button, onClick = onAction),
                    )
                }
            }
        }
    }
}

/** Title/value formatting that follows the system 12/24 h setting. Main thread only. */
@Stable
class Formatters(private val context: Context) {
    private val timeFormat: java.text.DateFormat = DateFormat.getTimeFormat(context)

    /** "42 min" below an hour, otherwise "3h 05m". */
    fun duration(ms: Long): String {
        val totalMinutes = (ms.coerceAtLeast(0L) / 60_000L).toInt()
        return if (totalMinutes < 60) {
            context.getString(R.string.duration_minutes, totalMinutes)
        } else {
            context.getString(R.string.duration_hours_minutes, totalMinutes / 60, totalMinutes % 60)
        }
    }

    fun clock(epochMs: Long): String = timeFormat.format(Date(epochMs))

    /** A wall-clock time (today's date in the default zone) in the system 12/24 h style. */
    fun time(time: java.time.LocalTime): String = clock(
        time.atDate(java.time.LocalDate.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
    )

    /** A minute of the day (0..1439) as a wall-clock time. */
    fun minuteOfDay(minute: Int): String =
        time(java.time.LocalTime.of((minute / 60).coerceIn(0, 23), (minute % 60).coerceIn(0, 59)))

    fun unlocks(count: Int): String = context.resources.getQuantityString(R.plurals.unlocks_count, count, count)
}

@Composable
fun rememberFormatters(): Formatters {
    val context = LocalContext.current
    return remember(context) { Formatters(context) }
}

/** Hit-testing helper: converts an x coordinate to a bucket index. */
fun bucketIndex(x: Float, width: Float, count: Int): Int {
    if (width <= 0f || count <= 0) return 0
    return (x / width * count).toInt().coerceIn(0, count - 1)
}

/** Tap toggles a selection, drag scrubs. [onSelect] gets the bucket index or -1 for "none". */
fun Modifier.scrubGestures(
    count: Int,
    selected: () -> Int,
    onSelect: (Int) -> Unit,
): Modifier = this
    .pointerInput(count) {
        detectTapGestures { offset ->
            val index = bucketIndex(offset.x, size.width.toFloat(), count)
            onSelect(if (index == selected()) -1 else index)
        }
    }
    .pointerInput(count) {
        detectHorizontalDragGestures { change, _ ->
            onSelect(bucketIndex(change.position.x, size.width.toFloat(), count))
        }
    }

/** Switch row semantics wrapper used by Settings. */
fun Modifier.switchRow(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit): Modifier =
    this.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
