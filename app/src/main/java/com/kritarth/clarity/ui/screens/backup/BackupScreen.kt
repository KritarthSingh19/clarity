package com.kritarth.clarity.ui.screens.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.BackupFormat
import com.kritarth.clarity.domain.model.BackupSummary
import com.kritarth.clarity.ui.components.BackHeader
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.GlassDialog
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.GlassToastHost
import com.kritarth.clarity.ui.components.IconAction
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.PillButton
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private enum class DialogKey { ExportPassword, ExportWorking, RestorePassword, RestoreChecking, RestoreConfirm, RestoreWorking }

private fun BackupStep.dialogKey(): DialogKey? = when (this) {
    BackupStep.Idle -> null
    BackupStep.ExportPassword -> DialogKey.ExportPassword
    BackupStep.ExportWorking -> DialogKey.ExportWorking
    BackupStep.RestorePassword -> DialogKey.RestorePassword
    BackupStep.RestoreChecking -> DialogKey.RestoreChecking
    is BackupStep.RestoreConfirm -> DialogKey.RestoreConfirm
    BackupStep.RestoreWorking -> DialogKey.RestoreWorking
}

/** Encrypted backup and restore. The files are chosen with the system picker; nothing leaves the phone by itself. */
@Composable
fun BackupScreen(viewModel: BackupViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val busy = ui.step != BackupStep.Idle

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupFormat.MIME_TYPE)) { uri ->
        if (uri != null) viewModel.onExportFilePicked(uri)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onRestoreFilePicked(uri)
    }

    LaunchedEffect(toast?.id) {
        val t = toast ?: return@LaunchedEffect
        if (t.res == R.string.backup_export_done || t.res == R.string.backup_restore_done) haptics.confirm() else haptics.reject()
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = screenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", contentType = "header") {
                BackHeader(stringResource(R.string.backup_title), onBack, Modifier.contentWidth())
            }
            item(key = "intro", contentType = "intro") {
                Text(
                    stringResource(R.string.backup_desc),
                    style = ClarityType.body,
                    color = c.inkSecondary,
                    modifier = Modifier.contentWidth().padding(horizontal = 4.dp),
                )
            }
            item(key = "export", contentType = "card") {
                GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CardTitle(CIcon.Backup, stringResource(R.string.backup_export))
                        Text(stringResource(R.string.backup_export_desc), style = ClarityType.label, color = c.inkSecondary)
                        if (!ui.hasData) {
                            Text(stringResource(R.string.backup_nothing_to_export), style = ClarityType.label, color = c.warning)
                        }
                        PillButton(
                            text = stringResource(R.string.backup_export_action),
                            onClick = { exportPicker.launch(viewModel.suggestedFileName()) },
                            enabled = ui.hasData && !busy,
                            height = 56.dp,
                            icon = CIcon.Backup,
                        )
                    }
                }
            }
            item(key = "restore", contentType = "card") {
                GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CardTitle(CIcon.Restore, stringResource(R.string.backup_restore))
                        Text(stringResource(R.string.backup_restore_desc), style = ClarityType.label, color = c.inkSecondary)
                        PillButton(
                            text = stringResource(R.string.backup_restore_action),
                            onClick = { restorePicker.launch(arrayOf("*/*")) },
                            enabled = !busy,
                            filled = false,
                            height = 56.dp,
                            icon = CIcon.Restore,
                        )
                    }
                }
            }
            item(key = "note", contentType = "card") {
                GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                    Row(
                        Modifier.fillMaxWidth().padding(Dim.cardPadding),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ClarityIcon(CIcon.Privacy, c.accent, size = 24.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.backup_privacy_note), style = ClarityType.body, color = c.inkSecondary)
                            Text(stringResource(R.string.backup_note_settings), style = ClarityType.label, color = c.inkSecondary)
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

    val key = ui.step.dialogKey()
    if (key != null) {
        val working = key == DialogKey.ExportWorking || key == DialogKey.RestoreChecking || key == DialogKey.RestoreWorking
        GlassDialog(onDismissRequest = viewModel::cancel, dismissible = !working, secure = true) {
            val motion = LocalClarityMotion.current
            Crossfade(
                targetState = key,
                animationSpec = tween(motion.ms(250), easing = ClarityEasing.Standard),
                label = "backupStep",
            ) { shown ->
                Column {
                    when (shown) {
                        DialogKey.ExportPassword -> ExportPasswordStep(
                            error = ui.error,
                            onCancel = viewModel::cancel,
                            onSubmit = { chars -> viewModel.export(context.contentResolver, chars) },
                            onProblem = viewModel::reportError,
                            onEdited = viewModel::clearError,
                        )
                        DialogKey.RestorePassword -> RestorePasswordStep(
                            error = ui.error,
                            onCancel = viewModel::cancel,
                            onSubmit = { chars -> viewModel.inspect(context.contentResolver, chars) },
                            onEdited = viewModel::clearError,
                        )
                        DialogKey.ExportWorking -> WorkingStep(stringResource(R.string.backup_exporting))
                        DialogKey.RestoreChecking -> WorkingStep(stringResource(R.string.backup_checking))
                        DialogKey.RestoreWorking -> WorkingStep(stringResource(R.string.backup_restoring))
                        DialogKey.RestoreConfirm -> {
                            val summary = (ui.step as? BackupStep.RestoreConfirm)?.summary
                            if (summary != null) {
                                ConfirmStep(
                                    summary = summary,
                                    onCancel = viewModel::cancel,
                                    onConfirm = {
                                        haptics.longPress()
                                        viewModel.confirmRestore(context.contentResolver)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardTitle(icon: CIcon, title: String) {
    val c = LocalClarityColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ClarityIcon(icon, c.accent, size = 24.dp)
        Text(title, style = ClarityType.title, color = c.ink, modifier = Modifier.semantics { heading() })
    }
}

private fun TextFieldState.toChars(): CharArray {
    val t = text
    return CharArray(t.length) { t[it] }
}

@Composable
private fun ExportPasswordStep(
    error: Int?,
    onCancel: () -> Unit,
    onSubmit: (CharArray) -> Unit,
    onProblem: (Int) -> Unit,
    onEdited: () -> Unit,
) {
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            first.clearText()
            second.clearText()
        }
    }
    val long = first.text.length >= BackupFormat.MIN_PASSWORD_LENGTH
    val match = second.text.isNotEmpty() && first.text.toString() == second.text.toString()
    val differ = second.text.isNotEmpty() && !match
    LaunchedEffect(error) { if (error != null) haptics.reject() }

    Text(
        stringResource(R.string.backup_export),
        style = ClarityType.headline,
        color = c.ink,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(16.dp))
    PasswordField(first, stringResource(R.string.backup_password), visible, { visible = !visible }, isError = false, onEdited = onEdited)
    Spacer(Modifier.height(12.dp))
    PasswordField(second, stringResource(R.string.backup_password_repeat), visible, { visible = !visible }, isError = differ, onEdited = onEdited)
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.backup_password_hint, BackupFormat.MIN_PASSWORD_LENGTH),
        style = ClarityType.label,
        color = c.inkSecondary,
    )
    val status = when {
        error != null -> stringResource(error) to c.error
        differ -> stringResource(R.string.backup_password_mismatch) to c.error
        match && long -> stringResource(R.string.backup_password_match) to c.good
        first.text.isNotEmpty() && !long -> stringResource(R.string.backup_password_too_short, BackupFormat.MIN_PASSWORD_LENGTH) to c.inkSecondary
        else -> null
    }
    if (status != null) {
        Text(
            status.first,
            style = ClarityType.label,
            color = status.second,
            modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        PillButton(text = stringResource(R.string.action_cancel), onClick = onCancel, filled = false)
        PillButton(
            text = stringResource(R.string.backup_export_action),
            enabled = long && match,
            onClick = {
                if (!long) {
                    onProblem(R.string.backup_password_too_short)
                } else if (!match) {
                    onProblem(R.string.backup_password_mismatch)
                } else {
                    onSubmit(first.toChars())
                }
            },
        )
    }
}

@Composable
private fun RestorePasswordStep(
    error: Int?,
    onCancel: () -> Unit,
    onSubmit: (CharArray) -> Unit,
    onEdited: () -> Unit,
) {
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val field = remember { TextFieldState() }
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { field.clearText() } }
    LaunchedEffect(error) { if (error != null) haptics.reject() }

    Text(
        stringResource(R.string.backup_restore),
        style = ClarityType.headline,
        color = c.ink,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(16.dp))
    PasswordField(field, stringResource(R.string.backup_password), visible, { visible = !visible }, isError = error != null, onEdited = onEdited)
    if (error != null) {
        Text(
            stringResource(error),
            style = ClarityType.label,
            color = c.error,
            modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(stringResource(R.string.backup_restore_untouched), style = ClarityType.label, color = c.inkSecondary)
    }
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        PillButton(text = stringResource(R.string.action_cancel), onClick = onCancel, filled = false)
        PillButton(
            text = stringResource(R.string.backup_check_action),
            enabled = field.text.isNotEmpty(),
            onClick = { onSubmit(field.toChars()) },
        )
    }
}

@Composable
private fun WorkingStep(message: String) {
    val c = LocalClarityColors.current
    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite; contentDescription = message },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(message, style = ClarityType.title, color = c.ink)
        IndeterminateBar()
    }
}

@Composable
private fun ConfirmStep(summary: BackupSummary, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val c = LocalClarityColors.current
    val locale = remember { Locale.getDefault() }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val first = summary.firstDate?.let { dateFormat.format(it) } ?: stringResource(R.string.today_empty_value)
    val last = summary.lastDate?.let { dateFormat.format(it) } ?: stringResource(R.string.today_empty_value)
    val created = dateFormat.format(Instant.ofEpochMilli(summary.createdAtMs).atZone(ZoneId.systemDefault()).toLocalDate())
    Text(
        stringResource(R.string.backup_restore_confirm_title),
        style = ClarityType.headline,
        color = c.ink,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(12.dp))
    Text(
        stringResource(R.string.backup_restore_confirm_body, summary.dayCount, first, last, created),
        style = ClarityType.bodyLarge,
        color = c.inkSecondary,
    )
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        PillButton(text = stringResource(R.string.action_cancel), onClick = onCancel, filled = false)
        PillButton(text = stringResource(R.string.backup_restore_confirm_action), onClick = onConfirm)
    }
}

/** A masked text field (56 dp) with a show/hide toggle. The text lives in [state] and is cleared when the dialog goes. */
@Composable
private fun PasswordField(
    state: TextFieldState,
    label: String,
    visible: Boolean,
    onToggle: () -> Unit,
    isError: Boolean,
    onEdited: () -> Unit,
) {
    val c = LocalClarityColors.current
    val shape = RoundedCornerShape(Dim.radiusM)
    val textLength = state.text.length
    LaunchedEffect(textLength) { if (textLength > 0) onEdited() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = ClarityType.label, color = c.inkSecondary)
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(shape)
                .background(c.ink.copy(alpha = 0.06f))
                .border(1.dp, if (isError) c.error else c.ink.copy(alpha = 0.22f), shape)
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ClarityIcon(CIcon.Password, c.inkTertiary, size = 20.dp)
            BasicSecureTextField(
                state = state,
                textStyle = ClarityType.bodyLarge.copy(color = c.ink),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label },
            )
            IconAction(
                icon = if (visible) CIcon.Hidden else CIcon.Visible,
                description = stringResource(if (visible) R.string.backup_password_hide else R.string.backup_password_show),
                onClick = onToggle,
            )
        }
    }
}

/** Draw-only indeterminate bar: a segment sweeping across a track (linear 1200 ms loop). */
@Composable
private fun IndeterminateBar() {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val phase = if (motion.reduced) {
        remember { mutableStateOf(0.35f) }
    } else {
        rememberInfiniteTransition(label = "backupProgress").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
            label = "backupProgressPhase",
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .drawWithCache {
                val track = c.ink.copy(alpha = 0.14f)
                val segment = size.width * 0.35f
                val corner = CornerRadius(size.height / 2f)
                onDrawBehind {
                    drawRect(track)
                    val x = -segment + (size.width + segment) * phase.value
                    translate(left = x) { drawRoundRect(c.accentVivid, size = Size(segment, size.height), cornerRadius = corner) }
                }
            },
    )
}
