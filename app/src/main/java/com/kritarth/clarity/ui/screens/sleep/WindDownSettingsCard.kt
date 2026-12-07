package com.kritarth.clarity.ui.screens.sleep

import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.BedtimeSettings
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.Formatters
import com.kritarth.clarity.ui.components.GlassDialog
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.GlassSwitch
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.NotificationAccess
import com.kritarth.clarity.ui.components.NotificationStatus
import com.kritarth.clarity.ui.components.PillButton
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.glassClickable
import com.kritarth.clarity.ui.components.switchRow
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import java.time.LocalTime

/**
 * Bedtime wind-down: switch (off by default), bedtime and reminder rows. Changes are written at once through
 * [onChange]; turning the switch on asks for the notification permission in context (never nags after a denial).
 */
@Composable
fun WindDownSettingsCard(
    settings: BedtimeSettings,
    loaded: Boolean,
    access: NotificationAccess,
    formatters: Formatters,
    onChange: (BedtimeSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    var pickingBedtime by remember { mutableStateOf(false) }
    var pickingLead by remember { mutableStateOf(false) }

    GlassSurface(modifier, radius = Dim.radiusL) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .switchRow(settings.enabled, loaded) { on ->
                        haptics.toggle(on)
                        if (on) access.requestInContext()
                        onChange(settings.copy(enabled = on))
                    }
                    .padding(horizontal = Dim.cardPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ClarityIcon(CIcon.Sleep, c.sleep, size = 24.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.wind_down_title),
                        style = ClarityType.bodyLarge,
                        color = c.ink,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(R.string.wind_down_desc), style = ClarityType.body, color = c.inkSecondary)
                }
                if (loaded) GlassSwitch(checked = settings.enabled, enabled = true) else ShimmerBox(Modifier.size(52.dp, 32.dp), radius = 16.dp)
            }
            Crossfade(
                targetState = settings.enabled && loaded,
                animationSpec = tween(250, easing = ClarityEasing.Standard),
                label = "windDownRows",
            ) { on ->
                if (on) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        ValueRow(
                            icon = CIcon.Sleep,
                            title = stringResource(R.string.wind_down_bedtime),
                            value = formatters.time(settings.bedtime),
                            onClick = { pickingBedtime = true },
                        )
                        ValueRow(
                            icon = CIcon.Alarm,
                            title = stringResource(R.string.wind_down_reminder_lead),
                            value = formatters.time(settings.reminderTime),
                            onClick = { pickingLead = true },
                        )
                        NotificationStatus(
                            access,
                            Modifier.padding(horizontal = Dim.cardPadding).padding(top = 8.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.height(0.dp))
                }
            }
        }
    }

    if (pickingBedtime) {
        BedtimePickerDialog(
            initial = settings.bedtime,
            onDismiss = { pickingBedtime = false },
            onSave = { time ->
                pickingBedtime = false
                haptics.confirm()
                onChange(settings.copy(bedtime = time))
            },
        )
    }
    if (pickingLead) {
        LeadTimeDialog(
            settings = settings,
            formatters = formatters,
            onDismiss = { pickingLead = false },
            onSelect = { minutes ->
                pickingLead = false
                haptics.confirm()
                onChange(settings.copy(reminderLeadMinutes = minutes))
            },
        )
    }
}

@Composable
private fun ValueRow(icon: CIcon, title: String, value: String, onClick: () -> Unit) {
    val c = LocalClarityColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .glassClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dim.cardPadding, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $value" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ClarityIcon(icon, c.accent, size = 20.dp)
        Text(title, style = ClarityType.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
        Text(
            value,
            style = ClarityType.bodyLarge,
            color = c.accent,
            maxLines = 1,
            modifier = Modifier
                .background(c.accent.copy(alpha = 0.14f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BedtimePickerDialog(initial: LocalTime, onDismiss: () -> Unit, onSave: (LocalTime) -> Unit) {
    val c = LocalClarityColors.current
    val context = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(context) }
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = is24)
    GlassDialog(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.wind_down_bedtime),
            style = ClarityType.headline,
            color = c.ink,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(16.dp))
        TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            PillButton(text = stringResource(R.string.action_cancel), onClick = onDismiss, filled = false)
            PillButton(
                text = stringResource(R.string.action_save),
                onClick = { onSave(LocalTime.of(state.hour, state.minute)) },
            )
        }
    }
}

@Composable
private fun LeadTimeDialog(
    settings: BedtimeSettings,
    formatters: Formatters,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val c = LocalClarityColors.current
    GlassDialog(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.wind_down_reminder_lead),
            style = ClarityType.headline,
            color = c.ink,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(12.dp))
        BedtimeSettings.REMINDER_LEAD_OPTIONS_MINUTES.forEach { minutes ->
            val selected = minutes == settings.reminderLeadMinutes
            val at = formatters.time(settings.bedtime.minusMinutes(minutes.toLong()))
            val label = stringResource(R.string.wind_down_reminder_lead_value, minutes)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(minutes) })
                    .padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "$label, $at" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    label,
                    style = ClarityType.bodyLarge,
                    color = if (selected) c.accent else c.ink,
                    modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.wind_down_reminder_at, at), style = ClarityType.label, color = c.inkSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PillButton(text = stringResource(R.string.action_cancel), onClick = onDismiss, filled = false)
        }
    }
}
