package com.tbterminal.app.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.model.CsvDelimiterOption
import com.tbterminal.app.data.model.DataExportJob
import com.tbterminal.app.data.model.DataExportStatus
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.CsvExportFilter
import com.tbterminal.app.data.repository.v1.ExportRepository
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DataExportUiState(
    val startDate: String = LocalDate.now().minusDays(29).format(DateTimeFormatter.ISO_LOCAL_DATE),
    val endDate: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val delimiter: CsvDelimiterOption = CsvDelimiterOption.SEMICOLON,
    val exportingType: ExportCsvType? = null,
    val lastExportedType: ExportCsvType? = null,
    val dataExports: List<DataExportJob> = emptyList(),
    val isLoadingFullExports: Boolean = false,
    val isRequestingFullExport: Boolean = false,
    val downloadingExportId: String? = null,
    val isPollingStatus: Boolean = false,
    val fullExportFeatureDisabled: Boolean = false,
    val exportMessage: String? = null,
    val isError: Boolean = false,
) {
    val isExporting: Boolean
        get() = exportingType != null

    val activeInProgressJob: DataExportJob?
        get() = dataExports.firstOrNull { it.status.isInProgress }
}

/**
 * Coordinates date-range selection, delimiter choice, 12-type CSV downloads, and
 * full-business ZIP export requests + in-screen stepped polling.
 */
class DataExportViewModel(
    private val exportRepository: ExportRepository,
    autoLoad: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DataExportUiState())
    val uiState: StateFlow<DataExportUiState> = _uiState.asStateFlow()

    private var screenVisible: Boolean = false
    private var pollingJob: Job? = null

    init {
        if (autoLoad) {
            refreshDataExports()
        }
    }

    fun setScreenVisible(visible: Boolean) {
        if (screenVisible == visible) return
        screenVisible = visible
        if (visible) {
            startPollingIfNeeded()
        } else {
            stopPolling()
        }
    }

    fun setDateRange(start: LocalDate, end: LocalDate) {
        val (normalizedStart, normalizedEnd) = if (start.isAfter(end)) end to start else start to end
        _uiState.update {
            it.copy(
                startDate = normalizedStart.format(DateTimeFormatter.ISO_LOCAL_DATE),
                endDate = normalizedEnd.format(DateTimeFormatter.ISO_LOCAL_DATE),
                exportMessage = null,
                isError = false,
            )
        }
    }

    fun setDelimiter(delimiter: CsvDelimiterOption) {
        _uiState.update {
            it.copy(
                delimiter = delimiter,
                exportMessage = null,
                isError = false,
            )
        }
    }

    fun exportCsv(type: ExportCsvType, output: OutputStream) {
        if (_uiState.value.isExporting) {
            runCatching { output.close() }
            return
        }
        val state = _uiState.value
        _uiState.update {
            it.copy(
                exportingType = type,
                exportMessage = null,
                isError = false,
            )
        }
        viewModelScope.launch {
            val result = exportRepository.exportCsv(
                type = type,
                filter = CsvExportFilter(startDate = state.startDate, endDate = state.endDate),
                delimiter = state.delimiter,
                output = output,
            )
            when (result) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            exportingType = null,
                            lastExportedType = type,
                            exportMessage = "Ekspor ${type.label} (${state.delimiter.shortLabel}) berhasil disimpan",
                            isError = false,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            exportingType = null,
                            exportMessage = result.message,
                            isError = true,
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            exportingType = null,
                            exportMessage = result.throwable.message ?: "Ekspor gagal",
                            isError = true,
                        )
                    }
                }
            }
        }
    }

    fun refreshDataExports() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFullExports = true) }
            when (val res = exportRepository.listDataExports(page = 1, limit = 10)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingFullExports = false,
                            dataExports = res.data.items,
                            fullExportFeatureDisabled = false,
                        )
                    }
                    startPollingIfNeeded()
                }
                is RepositoryResult.Error -> {
                    val disabled = res.code == ApiErrorCodes.FEATURE_DISABLED
                    _uiState.update {
                        it.copy(
                            isLoadingFullExports = false,
                            fullExportFeatureDisabled = disabled || it.fullExportFeatureDisabled,
                            exportMessage = if (disabled) res.message else it.exportMessage,
                            isError = if (disabled) true else it.isError,
                        )
                    }
                    if (disabled) stopPolling()
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { it.copy(isLoadingFullExports = false) }
                }
            }
        }
    }

    fun requestFullExport() {
        val current = _uiState.value
        if (current.isRequestingFullExport || current.fullExportFeatureDisabled) return
        _uiState.update {
            it.copy(
                isRequestingFullExport = true,
                exportMessage = null,
                isError = false,
            )
        }
        viewModelScope.launch {
            when (val res = exportRepository.requestDataExport()) {
                is RepositoryResult.Success -> {
                    val created = res.data
                    _uiState.update { state ->
                        val merged = listOf(created) + state.dataExports.filterNot { it.id == created.id }
                        state.copy(
                            isRequestingFullExport = false,
                            dataExports = merged,
                            exportMessage = "Permintaan ekspor data lengkap dibuat",
                            isError = false,
                        )
                    }
                    startPollingIfNeeded()
                }
                is RepositoryResult.Error -> {
                    when (res.code) {
                        ApiErrorCodes.EXPORT_IN_PROGRESS -> {
                            _uiState.update {
                                it.copy(
                                    isRequestingFullExport = false,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                            refreshDataExports()
                        }
                        ApiErrorCodes.FEATURE_DISABLED -> {
                            stopPolling()
                            _uiState.update {
                                it.copy(
                                    isRequestingFullExport = false,
                                    fullExportFeatureDisabled = true,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isRequestingFullExport = false,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isRequestingFullExport = false,
                            exportMessage = res.throwable.message ?: "Gagal meminta ekspor data lengkap",
                            isError = true,
                        )
                    }
                }
            }
        }
    }

    fun refreshJobStatus(jobId: String) {
        viewModelScope.launch {
            when (val res = exportRepository.getDataExportStatus(jobId)) {
                is RepositoryResult.Success -> applyPolledJob(res.data)
                is RepositoryResult.Error -> {
                    if (res.code == ApiErrorCodes.FEATURE_DISABLED) {
                        stopPolling()
                        _uiState.update {
                            it.copy(
                                fullExportFeatureDisabled = true,
                                exportMessage = res.message,
                                isError = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(exportMessage = res.message, isError = true)
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            exportMessage = res.throwable.message ?: "Gagal memeriksa status ekspor",
                            isError = true,
                        )
                    }
                }
            }
        }
    }

    fun downloadFullExport(jobId: String, output: OutputStream) {
        if (_uiState.value.downloadingExportId != null) {
            runCatching { output.close() }
            return
        }
        _uiState.update {
            it.copy(
                downloadingExportId = jobId,
                exportMessage = null,
                isError = false,
            )
        }
        viewModelScope.launch {
            when (val res = exportRepository.downloadDataExport(jobId, output)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            downloadingExportId = null,
                            exportMessage = "Arsip ZIP data lengkap berhasil disimpan",
                            isError = false,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    when (res.code) {
                        ApiErrorCodes.DATA_EXPORT_EXPIRED -> {
                            markJobStatus(jobId, DataExportStatus.EXPIRED)
                            _uiState.update {
                                it.copy(
                                    downloadingExportId = null,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                        }
                        ApiErrorCodes.DATA_EXPORT_NOT_READY -> {
                            _uiState.update {
                                it.copy(
                                    downloadingExportId = null,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                            refreshJobStatus(jobId)
                        }
                        ApiErrorCodes.FEATURE_DISABLED -> {
                            stopPolling()
                            _uiState.update {
                                it.copy(
                                    downloadingExportId = null,
                                    fullExportFeatureDisabled = true,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    downloadingExportId = null,
                                    exportMessage = res.message,
                                    isError = true,
                                )
                            }
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            downloadingExportId = null,
                            exportMessage = res.throwable.message ?: "Gagal mengunduh arsip ekspor",
                            isError = true,
                        )
                    }
                }
            }
        }
    }

    private fun startPollingIfNeeded() {
        if (!screenVisible) return
        val inProgress = _uiState.value.activeInProgressJob ?: run {
            stopPolling()
            return
        }
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch {
            _uiState.update { it.copy(isPollingStatus = true) }
            var tick = 0
            var targetId = inProgress.id
            try {
                while (isActive && screenVisible) {
                    val delayMs = when {
                        tick < 3 -> POLL_FAST_MS
                        tick < 6 -> POLL_MEDIUM_MS
                        else -> POLL_SLOW_MS
                    }
                    delay(delayMs)
                    if (!screenVisible) break
                    tick++

                    when (val res = exportRepository.getDataExportStatus(targetId)) {
                        is RepositoryResult.Success -> {
                            val updated = res.data
                            applyPolledJob(updated)
                            if (!updated.status.isInProgress) {
                                val nextPending = _uiState.value.activeInProgressJob
                                if (nextPending == null) {
                                    break
                                } else {
                                    targetId = nextPending.id
                                    tick = 0
                                }
                            }
                        }
                        is RepositoryResult.Error -> {
                            if (res.code == ApiErrorCodes.FEATURE_DISABLED) {
                                _uiState.update {
                                    it.copy(
                                        fullExportFeatureDisabled = true,
                                        exportMessage = res.message,
                                        isError = true,
                                    )
                                }
                                break
                            } else if (res.code == ApiErrorCodes.DATA_EXPORT_EXPIRED) {
                                markJobStatus(targetId, DataExportStatus.EXPIRED)
                                break
                            }
                        }
                        is RepositoryResult.Exception -> {
                            // Biarkan loop mencoba lagi pada interval berikutnya selama layar terbuka.
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(isPollingStatus = false) }
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { it.copy(isPollingStatus = false) }
    }

    private fun applyPolledJob(updated: DataExportJob) {
        _uiState.update { state ->
            val exists = state.dataExports.any { it.id == updated.id }
            val nextList = if (exists) {
                state.dataExports.map { if (it.id == updated.id) updated else it }
            } else {
                listOf(updated) + state.dataExports
            }
            val terminalMessage = when (updated.status) {
                DataExportStatus.READY -> "Arsip ZIP data lengkap siap diunduh"
                DataExportStatus.FAILED -> updated.errorMessage ?: "Pembuatan arsip data lengkap gagal"
                DataExportStatus.EXPIRED -> "Tautan arsip data lengkap telah kedaluwarsa"
                else -> state.exportMessage
            }
            val terminalError = when (updated.status) {
                DataExportStatus.FAILED, DataExportStatus.EXPIRED -> true
                DataExportStatus.READY -> false
                else -> state.isError
            }
            state.copy(
                dataExports = nextList,
                exportMessage = terminalMessage,
                isError = terminalError,
            )
        }
    }

    private fun markJobStatus(jobId: String, status: DataExportStatus) {
        _uiState.update { state ->
            state.copy(
                dataExports = state.dataExports.map { job ->
                    if (job.id == jobId) job.copy(status = status) else job
                }
            )
        }
    }

    fun notifyExportOpenFailed() {
        _uiState.update {
            it.copy(
                exportMessage = "Lokasi penyimpanan berkas tidak bisa dibuka",
                isError = true,
            )
        }
    }

    fun clearFeedback() {
        _uiState.update {
            it.copy(
                exportMessage = null,
                isError = false,
            )
        }
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }

    companion object {
        const val POLL_FAST_MS = 2_000L
        const val POLL_MEDIUM_MS = 5_000L
        const val POLL_SLOW_MS = 10_000L

        fun factory(exportRepository: ExportRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DataExportViewModel(exportRepository = exportRepository) as T
                }
            }
    }
}
