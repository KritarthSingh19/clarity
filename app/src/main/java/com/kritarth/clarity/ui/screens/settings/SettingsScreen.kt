package com.kritarth.clarity.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.AppSettings
import com.kritarth.clarity.domain.model.WellbeingSettings
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.NotificationStatus
import com.kritarth.clarity.ui.components.ValueStepper
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.rememberNotificationAccess
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GlassDialog
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.GlassSwitch
import com.kritarth.clarity.ui.components.GlassToastHost
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.PillButton
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.glassClickable
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.components.switchRow
import com.kritarth.clarity.ui.screens.lock.Biometrics
import com.kritarth.clarity.ui.screens.lock.findFragmentActivity
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenGoals: () -> Unit,
    onOpenWindDown: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess()
    val formatters = rememberFormatters()
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    var lockAvailable by remember { mutableStateOf(Biometrics.isAvailable(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { lockAvailable = Biometrics.isAvailable(context) }
    var retentionOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.export(context.contentResolver, uri)
    }

    // Haptic feedback follows the outcome of the last export/delete (toast ids are unique per message).
    LaunchedEffect(toast?.id) {
        val t = toast ?: return@LaunchedEffect
        if (t.res == R.string.settings_export_done || t.res == R.string.settings_deleted) haptics.confirm() else haptics.reject()
    }

    val promptTitle = stringResource(R.string.lock_prompt_title)
    val promptSubtitle = stringResource(R.string.settings_lock_confirm_subtitle)
    val onLockChange: (Boolean) -> Unit = { wantEnabled ->
        if (!wantEnabled) {
            haptics.toggle(false)
            viewModel.setLockEnabled(false)
        } else if (activity != null) {
            // Prove the lock works before turning it on, so the user cannot lock themselves out.
            Biometrics.authenticate(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                onSuccess = {
                    haptics.toggle(true)
                    viewModel.setLockEnabled(true)
                },
                onFailedAttempt = { haptics.reject() },
                onError = { },
            )
        }
    }

    Box(modifier.fillMaxSize()) {
        // A plain scrolling Column (not LazyColumn): the screen has a handful of rows, and every row must stay in
        // the semantics tree so accessibility services and UI tests can find and scroll to off-screen rows.
        Column(
            verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(screenContentPadding()),
        ) {
            run {
                Text(
                    stringResource(R.string.settings_title),
                    style = ClarityType.headlineLarge,
                    color = c.ink,
                    modifier = Modifier.contentWidth().padding(bottom = 4.dp).semantics { heading() },
                )
            }

            if (ui.loadFailed) {
                run {
                    ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
                }
            } else {
                run {
                    GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                        Column(Modifier.fillMaxWidth()) {
                            val switchEnabled = lockAvailable || ui.lockEnabled
                            SettingRow(
                                icon = CIcon.Lock,
                                title = stringResource(R.string.settings_app_lock),
                                description = stringResource(R.string.settings_app_lock_desc),
                                modifier = Modifier.switchRow(ui.lockEnabled, switchEnabled, onLockChange),
                                trailing = { GlassSwitch(checked = ui.lockEnabled, enabled = switchEnabled) },
                            )
                            if (!lockAvailable) {
                                Text(
                                    stringResource(R.string.lock_unavailable),
                                    style = ClarityType.body,
                                    color = c.warning,
                                    modifier = Modifier.padding(start = 56.dp, end = 20.dp, bottom = 12.dp),
                                )
                            }
                        }
                    }
                }

                ui.wellbeing?.let { wellbeing ->
                    run {
                        GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                            Column(Modifier.fillMaxWidth()) {
                                val goalsOn = wellbeing.goals.isAnyActive
                                SettingRow(
                                    icon = CIcon.Goals,
                                    title = stringResource(R.string.settings_section_wellbeing),
                                    modifier = Modifier.glassClickable(role = Role.Button, onClick = onOpenGoals),
                                    trailing = {
                                        Text(
                                            stringResource(if (goalsOn) R.string.settings_value_on else R.string.action_off),
                                            style = ClarityType.body,
                                            color = c.inkSecondary,
                                        )
                                        ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp)
                                    },
                                )
                                Divider()
                                SettingRow(
                                    icon = CIcon.Sleep,
                                    title = stringResource(R.string.wind_down_title),
                                    modifier = Modifier.glassClickable(role = Role.Button, onClick = onOpenWindDown),
                                    trailing = {
                                        Text(
                                            if (wellbeing.bedtime.enabled) formatters.time(wellbeing.bedtime.bedtime) else stringResource(R.string.action_off),
                                            style = ClarityType.body,
                                            color = c.inkSecondary,
                                        )
                                        ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp)
                                    },
                                )
                                Divider()
                                SettingRow(
                                    icon = CIcon.Report,
                                    title = stringResource(R.string.report_notification_setting),
                                    description = stringResource(R.string.report_notification_setting_desc),
                                    modifier = Modifier.switchRow(wellbeing.weeklyReportNotificationEnabled, true) { on ->
                                        haptics.toggle(on)
                                        if (on) notificationAccess.requestInContext()
                                        viewModel.setWeeklyReportNotification(on)
                                    },
                                    trailing = { GlassSwitch(checked = wellbeing.weeklyReportNotificationEnabled, enabled = true) },
                                )
                                Divider()
                                SettingRow(
                                    icon = CIcon.Report,
                                    title = stringResource(R.string.report_open),
                                    modifier = Modifier.glassClickable(role = Role.Button, onClick = onOpenReport),
                                    trailing = { ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp) },
                                )
                                Divider()
                                val target = wellbeing.sleepTargetMs
                                val step = WellbeingSettings.SLEEP_TARGET_STEP_MS
                                val targetText = formatters.duration(target)
                                Column(Modifier.fillMaxWidth().padding(horizontal = Dim.cardPadding, vertical = 12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        ClarityIcon(CIcon.SleepDebt, c.accent, size = 24.dp)
                                        Text(stringResource(R.string.sleep_target_title), style = ClarityType.bodyLarge, color = c.ink)
                                    }
                                    ValueStepper(
                                        valueText = stringResource(R.string.sleep_target_value, targetText),
                                        minusDescription = stringResource(R.string.sleep_target_decrease, targetText),
                                        plusDescription = stringResource(R.string.sleep_target_increase, targetText),
                                        canMinus = target - step >= WellbeingSettings.MIN_SLEEP_TARGET_MS,
                                        canPlus = target + step <= WellbeingSettings.MAX_SLEEP_TARGET_MS,
                                        onMinus = {
                                            haptics.scrub()
                                            viewModel.setSleepTarget(target - step)
                                        },
                                        onPlus = {
                                            haptics.scrub()
                                            viewModel.setSleepTarget(target + step)
                                        },
                                        valueStyle = ClarityType.title,
                                    )
                                }
                                val anyNotifying = wellbeing.goals.isAnyActive || wellbeing.bedtime.enabled || wellbeing.weeklyReportNotificationEnabled
                                if (anyNotifying && !notificationAccess.enabled) {
                                    NotificationStatus(
                                        notificationAccess,
                                        Modifier.padding(horizontal = Dim.cardPadding).padding(bottom = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                run {
                    GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                        Column(Modifier.fillMaxWidth()) {
                            SettingRow(
                                icon = CIcon.Backup,
                                title = stringResource(R.string.backup_title),
                                description = stringResource(R.string.settings_backup_desc),
                                modifier = Modifier.glassClickable(role = Role.Button, onClick = onOpenBackup),
                                trailing = { ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp) },
                            )
                            Divider()
                            SettingRow(
                                icon = CIcon.Retention,
                                title = stringResource(R.string.settings_retention),
                                modifier = Modifier.glassClickable(role = Role.DropdownList) { retentionOpen = true },
                                trailing = {
                                    Box {
                                        Text(
                                            stringResource(R.string.settings_retention_days, ui.retentionDays),
                                            style = ClarityType.bodyLarge,
                                            color = c.accent,
                                            modifier = Modifier
                                                .background(c.accent.copy(alpha = 0.14f), CircleShape)
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                        )
                                        DropdownMenu(
                                            expanded = retentionOpen,
                                            onDismissRequest = { retentionOpen = false },
                                            shape = RoundedCornerShape(Dim.radiusM),
                                            containerColor = c.dialogTint.copy(alpha = 1f),
                                        ) {
                                            AppSettings.RETENTION_OPTIONS_DAYS.forEach { days ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            stringResource(R.string.settings_retention_days, days),
                                                            style = ClarityType.bodyLarge,
                                                            color = if (days == ui.retentionDays) c.accent else c.ink,
                                                        )
                                                    },
                                                    onClick = {
                                                        retentionOpen = false
                                                        if (days != ui.retentionDays) {
                                                            haptics.segment()
                                                            viewModel.setRetentionDays(days)
                                                        }
                                                    },
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                            Divider()
                            SettingRow(
                                icon = CIcon.Export,
                                title = stringResource(R.string.settings_export_csv),
                                description = stringResource(R.string.settings_export_csv_desc),
                                enabled = !ui.exporting,
                                modifier = Modifier.glassClickable(enabled = !ui.exporting, role = Role.Button) {
                                    exportLauncher.launch(viewModel.suggestedFileName())
                                },
                                trailing = {
                                    if (ui.exporting) {
                                        CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp)
                                    } else {
                                        ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp)
                                    }
                                },
                            )
                        }
                    }
                }

                run {
                    GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                        SettingRow(
                            icon = CIcon.DeleteAll,
                            title = stringResource(R.string.settings_delete_all),
                            description = stringResource(R.string.settings_delete_all_desc),
                            tone = c.error,
                            modifier = Modifier.glassClickable(role = Role.Button) { confirmDelete = true },
                        )
                    }
                }

                run {
                    GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                        Row(
                            Modifier.fillMaxWidth().padding(Dim.cardPadding),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ClarityIcon(CIcon.Privacy, c.accent, size = 24.dp)
                            Text(
                                stringResource(R.string.settings_privacy_note),
                                style = ClarityType.body,
                                color = c.inkSecondary,
                                modifier = Modifier.weight(1f),
                            )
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

    if (confirmDelete) {
        GlassDialog(onDismissRequest = { confirmDelete = false }, dismissible = !ui.deleting) {
            Text(
                stringResource(R.string.settings_delete_confirm_title),
                style = ClarityType.headline,
                color = c.ink,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.settings_delete_confirm_body), style = ClarityType.bodyLarge, color = c.inkSecondary)
            Spacer(Modifier.height(24.dp))
            if (ui.deleting) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = c.error, strokeWidth = 3.dp)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                    PillButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = { confirmDelete = false },
                        filled = false,
                    )
                    PillButton(
                        text = stringResource(R.string.settings_delete_confirm),
                        onClick = {
                            haptics.longPress()
                            viewModel.deleteAll { confirmDelete = false }
                        },
                        tone = c.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun Divider() {
    val c = LocalClarityColors.current
    Box(
        Modifier
            .padding(start = 56.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(c.ink.copy(alpha = 0.08f)),
    )
}

@Composable
private fun SettingRow(
    icon: CIcon,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    tone: Color? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalClarityColors.current
    val titleColor = tone ?: c.ink
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = Dim.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ClarityIcon(icon, tone ?: c.accent, size = 24.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = ClarityType.bodyLarge, color = titleColor)
            if (description != null) {
                Text(description, style = ClarityType.body, color = c.inkSecondary, textAlign = TextAlign.Start)
            }
        }
        if (trailing != null) trailing()
    }
}
