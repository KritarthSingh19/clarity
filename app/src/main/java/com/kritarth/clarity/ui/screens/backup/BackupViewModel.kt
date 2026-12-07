package com.kritarth.clarity.ui.screens.backup

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.BackupError
import com.kritarth.clarity.domain.model.BackupException
import com.kritarth.clarity.domain.model.BackupFormat
import com.kritarth.clarity.domain.model.BackupSummary
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.recoverable
import com.kritarth.clarity.ui.components.ToastUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/** Which step of the export/restore flow the dialogs are showing. */
sealed interface BackupStep {
    data object Idle : BackupStep

    /** Export: the file is chosen, asking for the passphrase twice. */
    data object ExportPassword : BackupStep

    /** Export: encrypting (indeterminate, not dismissable). */
    data object ExportWorking : BackupStep

    /** Restore: the file is chosen, asking for its passphrase. */
    data object RestorePassword : BackupStep

    /** Restore: validating passphrase and file; nothing is changed yet. */
    data object RestoreChecking : BackupStep

    /** Restore: validated; asks the user to confirm replacing the data. */
    @Immutable
    data class RestoreConfirm(val summary: BackupSummary) : BackupStep

    /** Restore: replacing the data (not dismissable). */
    data object RestoreWorking : BackupStep
}

@Immutable
data class BackupUi(
    val step: BackupStep,
    /** Message shown in the open dialog (wrong passphrase, damaged file, ...). */
    @param:StringRes val error: Int?,
    /** False while the database holds no history (export is then disabled). */
    val hasData: Boolean,
)

/**
 * Encrypted backup and restore. The passphrase arrives as a [CharArray], is copied only as long as a step needs it and
 * is wiped afterwards (the repository wipes the copy it is given). Nothing here is logged or saved.
 */
class BackupViewModel(private val graph: AppGraph, private val features: FeatureGraph) : ViewModel() {

    private val step = MutableStateFlow<BackupStep>(BackupStep.Idle)
    private val error = MutableStateFlow<Int?>(null)
    private val _toast = MutableStateFlow<ToastUi?>(null)
    val toast: StateFlow<ToastUi?> = _toast.asStateFlow()
    private var toastCounter = 0L

    private var exportUri: Uri? = null
    private var restoreUri: Uri? = null

    /** Kept between "checked" and "confirmed" so the restore can decrypt again; wiped on every exit path. */
    private var heldPhrase: CharArray? = null

    private val hasData: StateFlow<Boolean> = graph.usageRepository.observeEarliestDate()
        .map { it != null }
        .catch { e ->
            Log.e(TAG, "data check failed: ${e.javaClass.simpleName}")
            emit(true)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val state: StateFlow<BackupUi> = combine(step, error, hasData) { s, e, d -> BackupUi(s, e, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUi(BackupStep.Idle, null, true))

    fun suggestedFileName(): String = BackupFormat.suggestedFileName(LocalDate.now())

    /** The user picked a destination for the export. */
    fun onExportFilePicked(uri: Uri) {
        exportUri = uri
        error.value = null
        step.value = BackupStep.ExportPassword
    }

    /** The user picked a backup to restore. */
    fun onRestoreFilePicked(uri: Uri) {
        restoreUri = uri
        error.value = null
        step.value = BackupStep.RestorePassword
    }

    /** Encrypts and writes the backup. Takes ownership of [password] and wipes it. */
    fun export(resolver: ContentResolver, password: CharArray) {
        val uri = exportUri
        if (uri == null || step.value != BackupStep.ExportPassword) {
            password.fill('\u0000')
            return
        }
        step.value = BackupStep.ExportWorking
        viewModelScope.launch {
            try {
                recoverable {
                    val summary = withContext(Dispatchers.IO) {
                        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream")
                        stream.use { features.backupRepository.export(it, password) }
                    }
                    exportUri = null
                    step.value = BackupStep.Idle
                    showToast(R.string.backup_export_done, summary.dayCount)
                }.onFailure { e ->
                    Log.e(TAG, "export failed: ${e.javaClass.simpleName}")
                    exportUri = null
                    step.value = BackupStep.Idle
                    showToast(R.string.backup_export_failed)
                }
            } finally {
                password.fill('\u0000')
            }
        }
    }

    /** Validates the passphrase and the file without changing data. Takes ownership of [password]. */
    fun inspect(resolver: ContentResolver, password: CharArray) {
        val uri = restoreUri
        if (uri == null || step.value != BackupStep.RestorePassword) {
            password.fill('\u0000')
            return
        }
        error.value = null
        step.value = BackupStep.RestoreChecking
        viewModelScope.launch {
            val copy = password.copyOf()
            try {
                recoverable {
                    val summary = withContext(Dispatchers.IO) {
                        val stream = resolver.openInputStream(uri) ?: throw IOException("No input stream")
                        stream.use { features.backupRepository.inspect(it, copy) }
                    }
                    heldPhrase?.fill('\u0000')
                    heldPhrase = password
                    step.value = BackupStep.RestoreConfirm(summary)
                }.onFailure { e ->
                    Log.e(TAG, "inspect failed: ${e.javaClass.simpleName}")
                    password.fill('\u0000')
                    error.value = messageFor(e)
                    step.value = BackupStep.RestorePassword
                }
            } catch (e: CancellationException) {
                password.fill('\u0000')
                throw e
            } finally {
                copy.fill('\u0000')
            }
        }
    }

    /** The user confirmed: replaces all history in one transaction. */
    fun confirmRestore(resolver: ContentResolver) {
        val uri = restoreUri
        val held = heldPhrase
        if (uri == null || held == null || step.value !is BackupStep.RestoreConfirm) return
        step.value = BackupStep.RestoreWorking
        viewModelScope.launch {
            val copy = held.copyOf()
            try {
                recoverable {
                    val summary = withContext(Dispatchers.IO) {
                        val stream = resolver.openInputStream(uri) ?: throw IOException("No input stream")
                        stream.use { features.backupRepository.restore(it, copy) }
                    }
                    recoverable { graph.widgetRefresher.updateAll() }.onFailure { e ->
                        Log.e(TAG, "widget refresh failed: ${e.javaClass.simpleName}")
                    }
                    clearRestore()
                    step.value = BackupStep.Idle
                    showToast(R.string.backup_restore_done, summary.dayCount)
                }.onFailure { e ->
                    Log.e(TAG, "restore failed: ${e.javaClass.simpleName}")
                    clearRestore()
                    step.value = BackupStep.Idle
                    showToast(R.string.backup_restore_failed)
                }
            } finally {
                copy.fill('\u0000')
            }
        }
    }

    /** Closes whatever dialog is open (only possible while nothing is running). */
    fun cancel() {
        when (step.value) {
            BackupStep.ExportWorking, BackupStep.RestoreChecking, BackupStep.RestoreWorking -> return
            else -> Unit
        }
        exportUri = null
        clearRestore()
        error.value = null
        step.value = BackupStep.Idle
    }

    /** Reports a problem found by the dialog itself (entries differ, too short). */
    fun reportError(@StringRes message: Int) {
        error.value = message
    }

    fun clearError() {
        error.value = null
    }

    override fun onCleared() {
        clearRestore()
        super.onCleared()
    }

    private fun clearRestore() {
        heldPhrase?.fill('\u0000')
        heldPhrase = null
        restoreUri = null
    }

    @StringRes
    private fun messageFor(e: Throwable): Int = when ((e as? BackupException)?.error) {
        BackupError.NOT_A_BACKUP -> R.string.backup_error_not_backup
        BackupError.UNSUPPORTED_VERSION -> R.string.backup_error_unsupported
        BackupError.WRONG_PASSWORD_OR_CORRUPT -> R.string.backup_error_wrong_password
        BackupError.TRUNCATED_OR_MALFORMED -> R.string.backup_error_truncated
        BackupError.IO_FAILURE -> R.string.backup_error_io
        null -> if (e is IOException) R.string.backup_error_io else R.string.backup_restore_failed
    }

    private fun showToast(res: Int, arg: Int? = null) {
        val id = ++toastCounter
        _toast.value = ToastUi(id, res, arg)
        viewModelScope.launch {
            delay(TOAST_MS)
            if (_toast.value?.id == id) _toast.value = null
        }
    }

    companion object {
        private const val TAG = "ClarityBackup"
        private const val TOAST_MS = 2_500L

        fun factory(graph: AppGraph, features: FeatureGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { BackupViewModel(graph, features) }
        }
    }
}
