package com.kritarth.clarity.ui.screens.sleep

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.RootUi
import com.kritarth.clarity.ui.components.AfterBedtimeCard
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.SleepInsightsSection
import com.kritarth.clarity.ui.components.rememberNotificationAccess
import com.kritarth.clarity.ui.components.EmptyState
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GlassBanner
import com.kritarth.clarity.ui.components.GlassDialog
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.GlassToastHost
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.MiniCapsule
import com.kritarth.clarity.ui.components.NightTimeline
import com.kritarth.clarity.ui.components.PillButton
import com.kritarth.clarity.ui.components.RollingText
import com.kritarth.clarity.ui.components.SharedGlassState
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.glassClickable
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.components.sharedDestination
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SleepScreen(
    viewModel: SleepViewModel,
    root: RootUi,
    shared: SharedGlassState,
    onOpenUsageSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val windDown by viewModel.windDown.collectAsStateWithLifecycle()
    val afterBedtime by viewModel.afterBedtime.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess()
    val c = LocalClarityColors.current
    val formatters = rememberFormatters()
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()) }
    var editing by remember { mutableStateOf(false) }
    val dim = if (root.hasUsageAccess) 1f else 0.6f
    val hasWindow = ui.windowStartMs != null && ui.windowEndMs != null
    val nightLabel = dateFormat.format(ui.night)
    val dash = stringResource(R.string.today_empty_value)

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = screenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", contentType = "header") {
                Text(
                    stringResource(R.string.sleep_title),
                    style = ClarityType.headlineLarge,
                    color = c.ink,
                    modifier = Modifier.contentWidth().padding(bottom = 4.dp).semantics { heading() },
                )
            }
            if (!root.hasUsageAccess) {
                item(key = "banner", contentType = "banner") {
                    Box(Modifier.contentWidth()) {
                        GlassBanner(
                            icon = CIcon.Key,
                            text = stringResource(R.string.usage_access_missing_banner),
                            tone = c.warning,
                            actionLabel = stringResource(R.string.usage_access_open_settings),
                            onAction = onOpenUsageSettings,
                        )
                    }
                }
            }

            item(key = "hero", contentType = "hero") {
                if (ui.phase == SleepPhase.Failed) {
                    ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
                } else {
                    GlassSurface(
                        Modifier.contentWidth().alpha(dim).sharedDestination(shared),
                        radius = Dim.radiusXl,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(Dim.heroPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val title = if (ui.isLastNight) {
                                stringResource(R.string.sleep_last_night)
                            } else {
                                stringResource(R.string.sleep_night_ending, nightLabel)
                            }
                            Text(title, style = ClarityType.label, color = c.inkSecondary)
                            if (ui.phase == SleepPhase.Loading) {
                                ShimmerBox(Modifier.size(160.dp, 44.dp))
                                ShimmerBox(Modifier.fillMaxWidth().height(96.dp), radius = 20.dp)
                            } else {
                                val start = ui.windowStartMs
                                val end = ui.windowEndMs
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (start != null && end != null) {
                                        RollingText(formatters.duration(end - start), ClarityType.display, c.ink)
                                        SourceChip(corrected = ui.corrected)
                                    } else {
                                        ClarityIcon(CIcon.Sleep, c.inkTertiary, size = 56.dp)
                                    }
                                }
                                val description = if (start != null && end != null) {
                                    stringResource(
                                        R.string.sleep_summary,
                                        formatters.clock(start),
                                        formatters.clock(end),
                                        formatters.duration(end - start),
                                    )
                                } else {
                                    stringResource(R.string.sleep_timeline_empty)
                                }
                                NightTimeline(
                                    axisStartMs = ui.axisStartMs,
                                    axisEndMs = ui.axisEndMs,
                                    windowStartMs = start,
                                    windowEndMs = end,
                                    sessions = ui.sessions,
                                    description = description,
                                )
                                Text(
                                    stringResource(R.string.sleep_axis_hint),
                                    style = ClarityType.label,
                                    color = c.inkTertiary,
                                )
                                if (start != null && end != null) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Fact(stringResource(R.string.sleep_bedtime), formatters.clock(start))
                                        Fact(stringResource(R.string.sleep_wake), formatters.clock(end))
                                        Fact(stringResource(R.string.sleep_duration), formatters.duration(end - start))
                                    }
                                } else {
                                    EmptyState(CIcon.Sleep, stringResource(R.string.sleep_no_data))
                                }
                            }
                        }
                    }
                }
            }

            item(key = "actions", contentType = "actions") {
                Row(
                    Modifier.contentWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PillButton(
                        text = stringResource(R.string.sleep_edit),
                        onClick = { editing = true },
                        filled = false,
                        icon = CIcon.Edit,
                        enabled = ui.phase == SleepPhase.Content,
                    )
                    if (ui.corrected) {
                        PillButton(
                            text = stringResource(R.string.sleep_reset),
                            onClick = viewModel::reset,
                            filled = false,
                            icon = CIcon.Reset,
                        )
                    }
                }
            }

            item(key = "after-bedtime", contentType = "after-bedtime") {
                AfterBedtimeCard(
                    ui = afterBedtime,
                    formatters = formatters,
                    dateFormat = dateFormat,
                    onTurnOn = { viewModel.setBedtime(windDown.settings.copy(enabled = true)); notificationAccess.requestInContext() },
                    modifier = Modifier.contentWidth().alpha(dim),
                )
            }

            item(key = "wind-down", contentType = "wind-down") {
                WindDownSettingsCard(
                    settings = windDown.settings,
                    loaded = windDown.loaded,
                    access = notificationAccess,
                    formatters = formatters,
                    onChange = viewModel::setBedtime,
                    modifier = Modifier.contentWidth(),
                )
            }

            item(key = "sleep-insights", contentType = "sleep-insights") {
                SleepInsightsSection(
                    ui = insights,
                    formatters = formatters,
                    onTargetChange = viewModel::setSleepTarget,
                    onRetry = viewModel::retryInsights,
                    modifier = Modifier.contentWidth().alpha(dim),
                )
            }

            if (ui.previous.isNotEmpty()) {
                item(key = "previous-title", contentType = "section-title") {
                    Text(
                        stringResource(R.string.sleep_previous_nights),
                        style = ClarityType.title,
                        color = c.ink,
                        modifier = Modifier.contentWidth().padding(top = 8.dp).semantics { heading() },
                    )
                }
                item(key = "previous", contentType = "previous") {
                    GlassSurface(Modifier.contentWidth().alpha(dim), radius = Dim.radiusL) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            ui.previous.forEach { row ->
                                key(row.night) {
                                    PreviousNightRow(
                                        row = row,
                                        label = dateFormat.format(row.night),
                                        selected = row.night == ui.night,
                                        axisStartMs = SleepViewModel.axisStart(row.night, java.time.ZoneId.systemDefault()),
                                        axisEndMs = SleepViewModel.axisEnd(row.night, java.time.ZoneId.systemDefault()),
                                        duration = formatters.duration(row.durationMs),
                                        range = "${formatters.clock(row.startMs)} – ${formatters.clock(row.endMs)}",
                                        onClick = { viewModel.selectNight(row.night) },
                                    )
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

    if (editing) {
        SleepEditorDialog(
            night = ui.night,
            initialStartMs = ui.windowStartMs,
            initialEndMs = ui.windowEndMs,
            axisStartMs = ui.axisStartMs,
            axisEndMs = ui.axisEndMs,
            saving = saving,
            onDismiss = { editing = false },
            onSave = { startMs, endMs -> viewModel.save(startMs, endMs) { editing = false } },
        )
    }
}

@Composable
private fun SourceChip(corrected: Boolean) {
    val c = LocalClarityColors.current
    Text(
        text = stringResource(if (corrected) R.string.sleep_corrected else R.string.sleep_estimated),
        style = ClarityType.label,
        color = c.sleep,
        modifier = Modifier
            .background(c.sleep.copy(alpha = 0.16f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun Fact(label: String, value: String) {
    val c = LocalClarityColors.current
    Column {
        Text(value, style = ClarityType.title, color = c.ink, maxLines = 1)
        Text(label, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
    }
}

@Composable
private fun PreviousNightRow(
    row: NightRow,
    label: String,
    selected: Boolean,
    axisStartMs: Long,
    axisEndMs: Long,
    duration: String,
    range: String,
    onClick: () -> Unit,
) {
    val c = LocalClarityColors.current
    val spoken = "$label, $duration, $range"
    val selectedText = stringResource(R.string.sleep_selected_night)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp)
            .glassClickable(role = Role.Button, onClick = onClick)
            .clip(RoundedCornerShape(Dim.radiusS))
            .background(if (selected) c.accent.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                if (selected) stateDescription = selectedText
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = ClarityType.bodyLarge, color = c.ink, maxLines = 1)
            Text(duration, style = ClarityType.title, color = c.sleep, maxLines = 1)
        }
        MiniCapsule(
            axisStartMs = axisStartMs,
            axisEndMs = axisEndMs,
            startMs = row.startMs,
            endMs = row.endMs,
            barHeightDp = 6,
            modifier = Modifier.width(120.dp),
        )
        if (row.corrected) {
            Box(Modifier.size(8.dp).background(c.accent, CircleShape))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepEditorDialog(
    night: LocalDate,
    initialStartMs: Long?,
    initialEndMs: Long?,
    axisStartMs: Long,
    axisEndMs: Long,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit,
) {
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(context) }
    val (bedH, bedM) = remember { initialStartMs?.let { SleepViewModel.clockOf(it) } ?: (23 to 0) }
    val (wakeH, wakeM) = remember { initialEndMs?.let { SleepViewModel.clockOf(it) } ?: (7 to 0) }
    val bed = rememberTimePickerState(initialHour = bedH, initialMinute = bedM, is24Hour = is24)
    val wake = rememberTimePickerState(initialHour = wakeH, initialMinute = wakeM, is24Hour = is24)
    val range = SleepViewModel.resolveRange(night, bed.hour, bed.minute, wake.hour, wake.minute)
    val valid = range != null
    val invalidNow = !valid
    LaunchedEffect(invalidNow) { if (invalidNow) haptics.reject() }

    GlassDialog(onDismissRequest = onDismiss, dismissible = !saving) {
        Text(
            stringResource(R.string.sleep_editor_title),
            style = ClarityType.headline,
            color = c.ink,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.sleep_bedtime), style = ClarityType.label, color = c.inkSecondary)
        TimeInput(state = bed)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.sleep_wake), style = ClarityType.label, color = c.inkSecondary)
        TimeInput(state = wake)
        Spacer(Modifier.height(12.dp))
        NightTimeline(
            axisStartMs = axisStartMs,
            axisEndMs = axisEndMs,
            windowStartMs = range?.first,
            windowEndMs = range?.second,
            sessions = emptyList(),
            description = stringResource(R.string.sleep_axis_hint),
        )
        if (!valid) {
            Text(
                stringResource(R.string.sleep_invalid_range),
                style = ClarityType.body,
                color = c.error,
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            PillButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                filled = false,
                enabled = !saving,
            )
            PillButton(
                text = stringResource(R.string.sleep_save),
                onClick = {
                    if (range != null) {
                        haptics.confirm()
                        onSave(range.first, range.second)
                    }
                },
                enabled = valid,
                loading = saving,
            )
        }
    }
}
