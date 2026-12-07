package com.kritarth.clarity.ui.screens.goals

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.components.BackHeader
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.GlassSwitch
import com.kritarth.clarity.ui.components.GlassToastHost
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.NotificationStatus
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.ValueStepper
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.rememberNotificationAccess
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.components.switchRow
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import kotlin.math.roundToInt

private const val SCREEN_MIN_INDEX = 1
private const val SCREEN_MAX_INDEX = 64 // 16 h in 15 min steps
private const val UNLOCK_MIN_INDEX = 1
private const val UNLOCK_MAX_INDEX = 100 // 500 unlocks in steps of 5

/** Daily goals editor: off by default, stepper + slider per goal, one status line for the calm reminder. */
@Composable
fun GoalsScreen(
    viewModel: GoalsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val formatters = rememberFormatters()
    val access = rememberNotificationAccess()

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = screenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", contentType = "header") {
                BackHeader(stringResource(R.string.goals_title), onBack, Modifier.contentWidth())
            }
            item(key = "intro", contentType = "intro") {
                Text(
                    stringResource(R.string.goals_subtitle),
                    style = ClarityType.body,
                    color = c.inkSecondary,
                    modifier = Modifier.contentWidth().padding(horizontal = 4.dp),
                )
            }
            when (ui.phase) {
                LoadPhase.Failed -> item(key = "error", contentType = "error") {
                    ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
                }
                LoadPhase.Loading -> items(2, key = { "skeleton-$it" }) {
                    GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(Dim.cardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ShimmerBox(Modifier.size(24.dp))
                            ShimmerBox(Modifier.size(160.dp, 18.dp))
                        }
                    }
                }
                LoadPhase.Content -> {
                    item(key = "screen-time", contentType = "goal") {
                        val limit = ui.screenLimitMs
                        GoalCard(
                            icon = CIcon.Longest,
                            title = stringResource(R.string.goals_screen_time_limit),
                            enabled = limit != null,
                            onToggle = { on ->
                                haptics.toggle(on)
                                if (on) {
                                    access.requestInContext()
                                    viewModel.setScreenTimeLimit(GoalsViewModel.DEFAULT_SCREEN_LIMIT_MS)
                                } else {
                                    viewModel.setScreenTimeLimit(null)
                                }
                            },
                            modifier = Modifier.contentWidth(),
                        ) {
                            val value = limit ?: GoalsViewModel.DEFAULT_SCREEN_LIMIT_MS
                            val text = formatters.duration(value)
                            val index = (value / GoalsViewModel.SCREEN_STEP_MS).toInt().coerceIn(SCREEN_MIN_INDEX, SCREEN_MAX_INDEX)
                            ValueStepper(
                                valueText = stringResource(R.string.goals_value_screen_time, text),
                                minusDescription = stringResource(R.string.goals_decrease_screen_time, text),
                                plusDescription = stringResource(R.string.goals_increase_screen_time, text),
                                canMinus = index > SCREEN_MIN_INDEX,
                                canPlus = index < SCREEN_MAX_INDEX,
                                onMinus = {
                                    if (index > SCREEN_MIN_INDEX) {
                                        haptics.scrub()
                                        viewModel.setScreenTimeLimit((index - 1) * GoalsViewModel.SCREEN_STEP_MS)
                                    }
                                },
                                onPlus = {
                                    if (index < SCREEN_MAX_INDEX) {
                                        haptics.scrub()
                                        viewModel.setScreenTimeLimit((index + 1) * GoalsViewModel.SCREEN_STEP_MS)
                                    }
                                },
                            )
                            GoalSlider(
                                index = index,
                                minIndex = SCREEN_MIN_INDEX,
                                maxIndex = SCREEN_MAX_INDEX,
                                description = stringResource(R.string.goals_screen_time_limit),
                                onDetent = haptics::scrub,
                                onCommit = { viewModel.setScreenTimeLimit(it * GoalsViewModel.SCREEN_STEP_MS) },
                            )
                        }
                    }
                    item(key = "unlocks", contentType = "goal") {
                        val limit = ui.unlockLimit
                        GoalCard(
                            icon = CIcon.Unlocks,
                            title = stringResource(R.string.goals_unlock_limit),
                            enabled = limit != null,
                            onToggle = { on ->
                                haptics.toggle(on)
                                if (on) {
                                    access.requestInContext()
                                    viewModel.setUnlockLimit(GoalsViewModel.DEFAULT_UNLOCK_LIMIT)
                                } else {
                                    viewModel.setUnlockLimit(null)
                                }
                            },
                            modifier = Modifier.contentWidth(),
                        ) {
                            val value = limit ?: GoalsViewModel.DEFAULT_UNLOCK_LIMIT
                            val index = (value / GoalsViewModel.UNLOCK_STEP).coerceIn(UNLOCK_MIN_INDEX, UNLOCK_MAX_INDEX)
                            ValueStepper(
                                valueText = pluralStringResource(R.plurals.goals_value_unlocks, value, value),
                                minusDescription = stringResource(R.string.goals_decrease_unlocks, value),
                                plusDescription = stringResource(R.string.goals_increase_unlocks, value),
                                canMinus = index > UNLOCK_MIN_INDEX,
                                canPlus = index < UNLOCK_MAX_INDEX,
                                onMinus = {
                                    if (index > UNLOCK_MIN_INDEX) {
                                        haptics.scrub()
                                        viewModel.setUnlockLimit((index - 1) * GoalsViewModel.UNLOCK_STEP)
                                    }
                                },
                                onPlus = {
                                    if (index < UNLOCK_MAX_INDEX) {
                                        haptics.scrub()
                                        viewModel.setUnlockLimit((index + 1) * GoalsViewModel.UNLOCK_STEP)
                                    }
                                },
                            )
                            GoalSlider(
                                index = index,
                                minIndex = UNLOCK_MIN_INDEX,
                                maxIndex = UNLOCK_MAX_INDEX,
                                description = stringResource(R.string.goals_unlock_limit),
                                onDetent = haptics::scrub,
                                onCommit = { viewModel.setUnlockLimit(it * GoalsViewModel.UNLOCK_STEP) },
                            )
                        }
                    }
                    if (ui.screenLimitMs != null || ui.unlockLimit != null) {
                        item(key = "reminders", contentType = "reminders") {
                            GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                                Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ClarityIcon(CIcon.Notifications, c.accent, size = 20.dp)
                                        Text(
                                            stringResource(R.string.goals_reminders_title),
                                            style = ClarityType.title,
                                            color = c.ink,
                                            modifier = Modifier.semantics { heading() },
                                        )
                                    }
                                    Text(stringResource(R.string.goals_notification_hint), style = ClarityType.body, color = c.inkSecondary)
                                    NotificationStatus(access)
                                }
                            }
                        }
                    }
                }
            }
        }

        GlassToastHost(
            toast = toast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Dim.bottomClearance + 24.dp),
        )
    }
}

/** A goal card: switch row on top; the controls fade in below when the goal is on (the card is laid out once per state). */
@Composable
private fun GoalCard(
    icon: CIcon,
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    controls: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalClarityColors.current
    GlassSurface(modifier, radius = Dim.radiusL) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .switchRow(enabled, true, onToggle)
                    .padding(horizontal = Dim.cardPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ClarityIcon(icon, c.accent, size = 24.dp)
                Text(title, style = ClarityType.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
                GlassSwitch(checked = enabled, enabled = true)
            }
            Crossfade(
                targetState = enabled,
                animationSpec = tween(250, easing = ClarityEasing.Standard),
                label = "goalControls",
            ) { on ->
                if (on) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = Dim.cardPadding, end = Dim.cardPadding, bottom = Dim.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = controls,
                    )
                } else {
                    Spacer(Modifier.height(0.dp))
                }
            }
        }
    }
}

/** Material slider over integer detents. Drags are shown immediately and committed when the finger lifts. */
@Composable
private fun GoalSlider(
    index: Int,
    minIndex: Int,
    maxIndex: Int,
    description: String,
    onDetent: () -> Unit,
    onCommit: (Int) -> Unit,
) {
    val c = LocalClarityColors.current
    var drag by remember { mutableStateOf<Float?>(null) }
    Slider(
        value = drag ?: index.toFloat(),
        onValueChange = { v ->
            if (v.roundToInt() != (drag ?: index.toFloat()).roundToInt()) onDetent()
            drag = v
        },
        valueRange = minIndex.toFloat()..maxIndex.toFloat(),
        steps = maxIndex - minIndex - 1,
        onValueChangeFinished = {
            drag?.let { onCommit(it.roundToInt().coerceIn(minIndex, maxIndex)) }
            drag = null
        },
        colors = SliderDefaults.colors(
            thumbColor = c.accent,
            activeTrackColor = c.accent,
            inactiveTrackColor = c.ink.copy(alpha = 0.14f),
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
    )
}
