package com.kritarth.clarity.ui.screens.settings

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.AppSettings
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.ui.components.ToastUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

@Immutable
data class SettingsUi(
    val lockEnabled: Boolean,
    val retentionDays: Int,
    val exporting: Boolean,
    val deleting: Boolean,
    val loadFailed: Boolean,
)

/** Settings: app lock, retention, CSV export (Storage Access Framework) and delete-all. */
class SettingsViewModel(private val graph: AppGraph) : ViewModel() {

    private val exporting = MutableStateFlow(false)
    private val deleting = MutableStateFlow(false)
    private val retryTrigger = MutableStateFlow(0)
    private val _toast = MutableStateFlow<ToastUi?>(null)
    val toast: StateFlow<ToastUi?> = _toast.asStateFlow()
    private var toastCounter = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<SettingsUi> = retryTrigger
        .flatMapLatest { settingsFlow() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SettingsUi(
                lockEnabled = false,
                retentionDays = AppSettings.DEFAULT_RETENTION_DAYS,
                exporting = false,
                deleting = false,
                loadFailed = false,
            ),
        )

    private fun settingsFlow(): Flow<SettingsUi> = combine(
        graph.settingsRepository.settings,
        exporting,
        deleting,
    ) { settings, isExporting, isDeleting ->
        SettingsUi(
            lockEnabled = settings.appLockEnabled,
            retentionDays = settings.retentionDays,
            exporting = isExporting,
            deleting = isDeleting,
            loadFailed = false,
        )
    }.catch { e ->
        Log.e(TAG, "settings flow failed: ${e.javaClass.simpleName}")
        emit(
            SettingsUi(
                lockEnabled = false,
                retentionDays = AppSettings.DEFAULT_RETENTION_DAYS,
                exporting = false,
                deleting = false,
                loadFailed = true,
            ),
        )
    }

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    fun setLockEnabled(enabled: Boolean) {
        launchReporting("set lock") { graph.settingsRepository.setAppLockEnabled(enabled) }
    }

    fun setRetentionDays(days: Int) {
        launchReporting("set retention") { graph.settingsRepository.setRetentionDays(days) }
    }

    fun suggestedFileName(): String = "clarity-export-${LocalDate.now()}.csv"

    /** Writes the CSV to [uri] (picked through the system file picker). */
    fun export(resolver: ContentResolver, uri: Uri) {
        if (exporting.value) return
        viewModelScope.launch {
            exporting.value = true
            try {
                val rows = withContext(Dispatchers.IO) {
                    val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream")
                    stream.use { graph.dataRepository.exportCsv(it) }
                }
                showToast(R.string.settings_export_done, rows)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "export failed: ${e.javaClass.simpleName}")
                showToast(R.string.settings_export_failed)
            } finally {
                exporting.value = false
            }
        }
    }

    /** Deletes every stored row; [onFinished] runs afterwards whether or not it succeeded. */
    fun deleteAll(onFinished: () -> Unit) {
        if (deleting.value) return
        viewModelScope.launch {
            deleting.value = true
            try {
                graph.dataRepository.deleteAll()
                showToast(R.string.settings_deleted)
                try {
                    graph.widgetRefresher.updateAll()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "widget refresh failed: ${e.javaClass.simpleName}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "delete failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            } finally {
                deleting.value = false
                onFinished()
            }
        }
    }

    private fun launchReporting(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$what failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            }
        }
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
        private const val TAG = "ClaritySettings"
        private const val TOAST_MS = 2_500L

        fun factory(graph: AppGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(graph) }
        }
    }
}
