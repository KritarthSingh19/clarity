package com.kritarth.clarity.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.repository.AppInfoResolver
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "ClarityFeatureUi"

// ---------------------------------------------------------------------------------------------
// App icon
// ---------------------------------------------------------------------------------------------

/**
 * An app's own launcher icon in a fixed slot. The bitmap is decoded off the main thread by the resolver (cached
 * in its LruCache) and drawn with drawImage, fading in with an alpha spring, so its arrival never changes layout.
 * Until then (and for apps that are no longer installed) a tinted tile with the first letter is shown.
 * Icons are decorative: the row text names the app.
 */
@Composable
fun AppIcon(
    packageName: String,
    label: String,
    resolver: AppInfoResolver,
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp,
    installed: Boolean = true,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val sizePx = with(LocalDensity.current) { iconSize.roundToPx() }
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName, sizePx, installed) {
        value = if (!installed) {
            null
        } else {
            try {
                resolver.loadIcon(packageName, sizePx)?.asImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "icon load failed: ${e.javaClass.simpleName}")
                null
            }
        }
    }
    val reveal = remember(packageName) { Animatable(0f) }
    LaunchedEffect(icon) {
        if (icon != null) reveal.animateTo(1f, tween(motion.ms(150), easing = ClarityEasing.Standard))
    }
    val initial = remember(label) {
        label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    }
    Box(
        modifier
            .size(iconSize)
            .clip(RoundedCornerShape(Dim.radiusS))
            .background(c.accentVivid.copy(alpha = 0.16f))
            .drawWithContent {
                drawContent()
                val bitmap = icon
                if (bitmap != null) {
                    drawImage(
                        bitmap,
                        dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()),
                        alpha = reveal.value.coerceIn(0f, 1f),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            style = ClarityType.title,
            color = c.accent,
            modifier = Modifier.graphicsLayer { alpha = 1f - reveal.value.coerceIn(0f, 1f) },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Motion helpers
// ---------------------------------------------------------------------------------------------

/**
 * List item enter: alpha + 12 dp slide with a 24 ms stagger for the first 8 rows (later rows appear at once).
 * Only graphicsLayer properties animate.
 */
@Composable
fun Modifier.listEnter(index: Int, key: Any? = Unit): Modifier {
    val motion = LocalClarityMotion.current
    val animate = !motion.reduced && index < 8
    val progress = remember(key) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(key) {
        if (progress.value < 1f) {
            delay(index.coerceAtLeast(0) * 24L)
            progress.animateTo(1f, motion.listItemEnter)
        }
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 12.dp.toPx()
    }
}

/** Card enter used by the report and insights: alpha + translation (+ slight scale), staggered by [delayMs]. */
@Composable
fun Modifier.cardEnter(delayMs: Long, rise: Dp = 16.dp, scaleFrom: Float = 1f, key: Any? = Unit): Modifier {
    val motion = LocalClarityMotion.current
    val progress = remember(key) { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(key) {
        if (progress.value < 1f) {
            delay(delayMs)
            progress.animateTo(1f, motion.reportCardEnter)
        }
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * rise.toPx()
        val s = scaleFrom + (1f - scaleFrom) * p
        scaleX = s
        scaleY = s
    }
}

// ---------------------------------------------------------------------------------------------
// Small building blocks
// ---------------------------------------------------------------------------------------------

@Composable
fun SectionHeader(icon: CIcon, title: String, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    Row(
        modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ClarityIcon(icon, c.accent, size = 20.dp)
        Text(title, style = ClarityType.title, color = c.ink, modifier = Modifier.semantics { heading() })
    }
}

/** Text button with a 48 dp touch target. */
@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalClarityColors.current
    Text(
        text,
        style = ClarityType.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        color = c.accent,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

/** Round icon button (back, week arrows) with a 48 dp target; the icon is decorative, [description] is spoken. */
@Composable
fun IconAction(
    icon: CIcon,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalClarityColors.current
    Box(
        modifier
            .size(Dim.minTouch)
            .alpha(if (enabled) 1f else 0.38f)
            .glassClickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick)
            .clip(CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        ClarityIcon(icon, c.ink, size = 24.dp)
    }
}

/** Screen header with a back arrow. */
@Composable
fun BackHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconAction(CIcon.Back, stringResource(R.string.action_back), onBack)
        Text(
            title,
            style = ClarityType.headlineLarge,
            color = c.ink,
            modifier = Modifier.padding(start = 4.dp).semantics { heading() },
        )
    }
}

/** A thin progress bar for the "insights need more days" hint. */
@Composable
fun ThinProgress(fraction: Float, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(c.ink.copy(alpha = 0.14f))
                drawRect(c.accentVivid, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height))
            },
    )
}

/** Goal bar: 8 dp, gradient fill springing to [fraction]; once exceeded it crossfades (once) to the calm solid colour. */
@Composable
fun GoalBar(fraction: Float, exceeded: Boolean, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val fill = remember { Animatable(0f) }
    val calm = remember { Animatable(if (exceeded) 1f else 0f) }
    LaunchedEffect(fraction) { fill.animateTo(fraction.coerceIn(0f, 1f), motion.goalFill) }
    LaunchedEffect(exceeded) {
        calm.animateTo(if (exceeded) 1f else 0f, tween(motion.ms(400), easing = ClarityEasing.Standard))
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .drawWithCache {
                val track = c.ink.copy(alpha = 0.14f)
                val brush = Brush.horizontalGradient(listOf(c.ringStart, c.ringEnd), 0f, size.width)
                val corner = CornerRadius(size.height / 2f)
                onDrawBehind {
                    drawRect(track)
                    val w = size.width * fill.value
                    if (w > 0f) {
                        val k = calm.value.coerceIn(0f, 1f)
                        val barSize = Size(w, size.height)
                        drawRoundRect(brush, size = barSize, cornerRadius = corner, alpha = 1f - k)
                        if (k > 0f) drawRoundRect(c.accentSecondary, size = barSize, cornerRadius = corner, alpha = k)
                    }
                }
            },
    )
}

// ---------------------------------------------------------------------------------------------
// Stepper (goal limits, sleep target)
// ---------------------------------------------------------------------------------------------

/**
 * 48 dp round step button. Press = spring scale 0.94; holding repeats every 120 ms after 450 ms. Exposes a
 * normal click action to accessibility services (which cannot hold).
 */
@Composable
fun StepButton(
    icon: CIcon,
    description: String,
    enabled: Boolean,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val scale = remember { Animatable(1f) }
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) { scale.animateTo(if (pressed) 0.94f else 1f, motion.stepper) }
    val step by rememberUpdatedState(onStep)
    Box(
        modifier
            .size(Dim.minTouch)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .background(c.accent.copy(alpha = 0.14f))
            .semantics {
                role = Role.Button
                contentDescription = description
                if (enabled) {
                    onClick {
                        step()
                        true
                    }
                } else {
                    disabled()
                }
            }
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            step()
                            coroutineScope {
                                val repeat = launch {
                                    delay(450)
                                    while (true) {
                                        step()
                                        delay(120)
                                    }
                                }
                                tryAwaitRelease()
                                repeat.cancel()
                            }
                            pressed = false
                        },
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        ClarityIcon(icon, c.accent, size = 24.dp)
    }
}

/** minus / value / plus. */
@Composable
fun ValueStepper(
    valueText: String,
    minusDescription: String,
    plusDescription: String,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    valueStyle: androidx.compose.ui.text.TextStyle = ClarityType.statValue,
) {
    val c = LocalClarityColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(CIcon.Minus, minusDescription, canMinus, onMinus)
        RollingText(
            text = valueText,
            style = valueStyle,
            color = c.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        StepButton(CIcon.Plus, plusDescription, canPlus, onPlus)
    }
}

// ---------------------------------------------------------------------------------------------
// Day strip
// ---------------------------------------------------------------------------------------------

@Immutable
data class DayChipUi(val date: LocalDate, val hasData: Boolean)

/** Horizontally scrolling strip of day chips (newest at the right). The selected chip's pill springs in. */
@Composable
fun DayStrip(
    days: List<DayChipUi>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = remember { Locale.getDefault() }
    val listState = rememberLazyListState()
    val chipPx = with(LocalDensity.current) { 48.dp.roundToPx() }
    val selectedIndex = days.indexOfFirst { it.date == selected }
    LaunchedEffect(selectedIndex, days.size) {
        if (selectedIndex >= 0) {
            val viewport = listState.layoutInfo.viewportSize.width
            listState.animateScrollToItem(selectedIndex, scrollOffset = -(viewport / 2 - chipPx / 2))
        }
    }
    LazyRow(
        modifier = modifier.fillMaxWidth().height(56.dp),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(days, key = { it.date.toEpochDay() }, contentType = { "day-chip" }) { day ->
            DayChip(
                day = day,
                selected = day.date == selected,
                weekday = remember(day.date) { day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) },
                spokenDate = remember(day.date) {
                    java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", locale).format(day.date)
                },
                onClick = { onSelect(day.date) },
            )
        }
    }
}

@Composable
private fun DayChip(day: DayChipUi, selected: Boolean, weekday: String, spokenDate: String, onClick: () -> Unit) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val sel = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected) { sel.animateTo(if (selected) 1f else 0f, motion.dayChipSelect) }
    val noData = stringResource(R.string.today_empty_value)
    Box(
        Modifier
            .width(48.dp)
            .height(56.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = if (day.hasData) spokenDate else "$spokenDate, $noData" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .size(40.dp, 52.dp)
                .drawWithCache {
                    val corner = CornerRadius(20.dp.toPx())
                    val outline = Stroke(1.dp.toPx())
                    onDrawBehind {
                        val k = sel.value.coerceIn(0f, 1f)
                        if (k > 0f) drawRoundRect(c.accent.copy(alpha = 0.18f * k), cornerRadius = corner)
                        if (!day.hasData && k < 1f) {
                            drawRoundRect(c.ink.copy(alpha = 0.22f * (1f - k)), cornerRadius = corner, style = outline)
                        }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(weekday, style = ClarityType.label, color = if (selected) c.accent else c.inkTertiary, maxLines = 1)
            Text(
                day.date.dayOfMonth.toString(),
                style = ClarityType.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) c.accent else c.ink,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Notification permission (requested in context, never nagging)
// ---------------------------------------------------------------------------------------------

/**
 * State of the notification permission. [requestInContext] shows the explainer dialog (once per session) when a
 * feature that notifies is turned on; a denial is respected and never re-prompted, [openSettings] then offers the
 * system notification settings instead.
 */
@Stable
class NotificationAccess(
    val enabled: Boolean,
    val canAsk: Boolean,
    val requestInContext: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun rememberNotificationAccess(): NotificationAccess {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    var explain by remember { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val openSettings = remember(context) { { openNotificationSettings(context) } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val canAsk = !enabled && !asked && Build.VERSION.SDK_INT >= 33
    val request = remember(canAsk) { { if (canAsk) explain = true } }

    if (explain) {
        val c = LocalClarityColors.current
        GlassDialog(onDismissRequest = { explain = false; asked = true }) {
            Text(
                stringResource(R.string.notifications_permission_title),
                style = ClarityType.headline,
                color = c.ink,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.notifications_permission_body), style = ClarityType.bodyLarge, color = c.inkSecondary)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                PillButton(
                    text = stringResource(R.string.notifications_not_now),
                    onClick = { explain = false; asked = true },
                    filled = false,
                )
                PillButton(
                    text = stringResource(R.string.notifications_allow),
                    onClick = {
                        explain = false
                        asked = true
                        if (Build.VERSION.SDK_INT >= 33) launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            }
        }
    }
    return remember(enabled, canAsk, request, openSettings) { NotificationAccess(enabled, canAsk, request, openSettings) }
}

/** Opens the system notification settings for Clarity (the only place a denied permission can be changed). */
fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.e(TAG, "notification settings missing: ${e.javaClass.simpleName}")
        // Fall back to the app's details page, which every Android build has.
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * One quiet status line for features that notify: on, or off with the way to fix it (allow in context while that is
 * still possible, otherwise the system settings).
 */
@Composable
fun NotificationStatus(access: NotificationAccess, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClarityIcon(
                if (access.enabled) CIcon.Notifications else CIcon.NotificationsOff,
                if (access.enabled) c.good else c.warning,
                size = 20.dp,
            )
            Text(
                stringResource(if (access.enabled) R.string.notifications_on else R.string.notifications_denied_hint),
                style = ClarityType.label,
                color = if (access.enabled) c.inkSecondary else c.warning,
                modifier = Modifier.weight(1f),
            )
        }
        if (!access.enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (access.canAsk) LinkButton(stringResource(R.string.notifications_allow), access.requestInContext)
                LinkButton(stringResource(R.string.notifications_open_settings), access.openSettings)
            }
        }
    }
}
