package com.tbterminal.app.ui.csvimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.csv.CsvDecodeResult
import com.tbterminal.app.data.csv.CsvEncodingDecoder
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.CsvImportCommitResult
import com.tbterminal.app.data.repository.v1.CsvImportPreviewData
import com.tbterminal.app.data.repository.v1.CsvImportType
import com.tbterminal.app.data.repository.v1.ImportRepository
import com.tbterminal.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CsvImportUiState(
    val selectedType: CsvImportType = CsvImportType.PRODUCTS,
    val outlets: List<OutletSummary> = emptyList(),
    val selectedOutletId: String? = null,
    val selectedFileName: String? = null,
    val detectedEncoding: String? = null,
    val preparedCsv: String? = null,
    val preview: CsvImportPreviewData? = null,
    val commitResult: CsvImportCommitResult? = null,
    val isDownloadingTemplate: Boolean = false,
    val isPreviewing: Boolean = false,
    val isCommitting: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
) {
    val canCommit: Boolean
        get() = preparedCsv != null &&
            preview != null &&
            preview.invalidRows == 0 &&
            preview.validRows > 0 &&
            !isPreviewing &&
            !isCommitting
}

class CsvImportViewModel(
    private val importRepository: ImportRepository,
    private val inventoryRepository: InventoryRepository,
    private val onProductsCommitted: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(CsvImportUiState())
    val uiState: StateFlow<CsvImportUiState> = _uiState.asStateFlow()

    init {
        loadOutlets()
    }

    private fun loadOutlets() {
        viewModelScope.launch {
            when (val res = inventoryRepository.getOutlets()) {
                is RepositoryResult.Success -> {
                    val active = res.data.filter { it.isActive }.ifEmpty { res.data }
                    _uiState.update { state ->
                        val chosen = state.selectedOutletId?.takeIf { id -> active.any { it.id == id } }
                            ?: active.firstOrNull()?.id
                        state.copy(outlets = active, selectedOutletId = chosen)
                    }
                }
                else -> Unit
            }
        }
    }

    fun selectType(type: CsvImportType) {
        if (_uiState.value.selectedType == type) return
        _uiState.update {
            it.copy(
                selectedType = type,
                selectedFileName = null,
                detectedEncoding = null,
                preparedCsv = null,
                preview = null,
                commitResult = null,
                errorMessage = null,
                successMessage = null,
            )
        }
    }

    fun selectOutlet(outletId: String) {
        if (_uiState.value.selectedOutletId == outletId) return
        _uiState.update { it.copy(selectedOutletId = outletId) }
        val existingCsv = _uiState.value.preparedCsv
        if (_uiState.value.selectedType == CsvImportType.PRODUCTS && existingCsv != null) {
            runPreview(existingCsv)
        }
    }

    fun downloadTemplateBytes(onTemplateReady: (ByteArray, String) -> Unit) {
        if (_uiState.value.isDownloadingTemplate) return
        val type = _uiState.value.selectedType
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingTemplate = true, errorMessage = null, successMessage = null) }
            when (val res = importRepository.downloadTemplate(type)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isDownloadingTemplate = false,
                            successMessage = "Template siap disimpan.",
                        )
                    }
                    onTemplateReady(res.data, type.defaultTemplateFilename)
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isDownloadingTemplate = false, errorMessage = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isDownloadingTemplate = false,
                        errorMessage = "Template CSV gagal diunduh karena koneksi bermasalah.",
                    )
                }
            }
        }
    }

    fun onCsvFilePicked(fileName: String?, bytes: ByteArray) {
        when (val decoded = CsvEncodingDecoder.decode(bytes)) {
            is CsvDecodeResult.Success -> {
                _uiState.update {
                    it.copy(
                        selectedFileName = fileName?.takeIf(String::isNotBlank) ?: "berkas.csv",
                        detectedEncoding = decoded.detectedEncoding,
                        preparedCsv = decoded.csv,
                        preview = null,
                        commitResult = null,
                        errorMessage = null,
                        successMessage = null,
                    )
                }
                runPreview(decoded.csv)
            }
            is CsvDecodeResult.TooLarge -> {
                _uiState.update {
                    it.copy(
                        selectedFileName = fileName,
                        preparedCsv = null,
                        preview = null,
                        errorMessage = decoded.message,
                    )
                }
            }
            is CsvDecodeResult.Invalid -> {
                _uiState.update {
                    it.copy(
                        selectedFileName = fileName,
                        preparedCsv = null,
                        preview = null,
                        errorMessage = decoded.message,
                    )
                }
            }
        }
    }

    fun reportFileReadError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun commitImport() {
        val state = _uiState.value
        val csv = state.preparedCsv ?: return
        if (!state.canCommit) return
        val outletId = if (state.selectedType == CsvImportType.PRODUCTS) state.selectedOutletId else null
        viewModelScope.launch {
            _uiState.update { it.copy(isCommitting = true, errorMessage = null, successMessage = null) }
            when (val res = importRepository.commitCsv(state.selectedType, csv, outletId)) {
                is RepositoryResult.Success -> {
                    val data = res.data
                    if (state.selectedType == CsvImportType.PRODUCTS) {
                        onProductsCommitted()
                    }
                    _uiState.update {
                        it.copy(
                            isCommitting = false,
                            commitResult = data,
                            preparedCsv = null,
                            successMessage = buildCommitSummary(state.selectedType, data),
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isCommitting = false, errorMessage = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isCommitting = false,
                        errorMessage = "Impor CSV gagal karena koneksi bermasalah.",
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    private fun runPreview(csv: String) {
        val state = _uiState.value
        val outletId = if (state.selectedType == CsvImportType.PRODUCTS) state.selectedOutletId else null
        viewModelScope.launch {
            _uiState.update { it.copy(isPreviewing = true, errorMessage = null) }
            when (val res = importRepository.previewCsv(state.selectedType, csv, outletId)) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(isPreviewing = false, preview = res.data)
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isPreviewing = false, preview = null, errorMessage = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isPreviewing = false,
                        preview = null,
                        errorMessage = "Pratinjau CSV gagal karena koneksi bermasalah.",
                    )
                }
            }
        }
    }

    private fun buildCommitSummary(type: CsvImportType, result: CsvImportCommitResult): String {
        return when (type) {
            CsvImportType.PRODUCTS ->
                "${result.importedCount} produk, ${result.restoredCount} dipulihkan, ${result.openingBalancesCount} saldo awal berhasil diimpor."
            CsvImportType.CUSTOMERS -> "${result.importedCount} pelanggan berhasil diimpor."
            CsvImportType.SUPPLIERS -> "${result.importedCount} supplier berhasil diimpor."
            CsvImportType.RECEIVABLES_OPENING -> "${result.importedCount} saldo awal piutang berhasil diimpor."
            CsvImportType.PAYABLES_OPENING -> "${result.importedCount} saldo awal hutang berhasil diimpor."
        }
    }

    companion object {
        fun factory(
            importRepository: ImportRepository,
            inventoryRepository: InventoryRepository,
            onProductsCommitted: () -> Unit = {},
        ): ViewModelProvider.Factory = viewModelFactory {
            CsvImportViewModel(
                importRepository = importRepository,
                inventoryRepository = inventoryRepository,
                onProductsCommitted = onProductsCommitted,
            )
        }
    }
}
