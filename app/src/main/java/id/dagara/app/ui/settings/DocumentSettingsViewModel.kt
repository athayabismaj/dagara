package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.data.model.DocumentValidationResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DocumentSettingsRepository
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DocumentSettingsUiState(
    val isLoading: Boolean = false,
    /**
     * Koreksi 3: tombol Simpan dokumen wajib nonaktif sampai GET berhasil di sesi ini.
     * Offline, error, atau 404 = tampilkan "Coba lagi", bukan formulir kosong yang bisa disimpan.
     */
    val isLoadedFromServer: Boolean = false,
    val isSaving: Boolean = false,
    val loadError: String? = null,
    val saveError: String? = null,
    val saveMessage: String? = null,
    val invoiceTerms: List<String> = emptyList(),
    val invoiceFooter: String = "",
    val fleetOptions: List<String> = emptyList(),
    val driverInstructions: List<String> = emptyList(),
    val updatedAt: String? = null,
) {
    val canSave: Boolean
        get() = isLoadedFromServer && !isLoading && !isSaving
}

class DocumentSettingsViewModel(
    private val repository: DocumentSettingsRepository,
    autoLoad: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DocumentSettingsUiState(isLoading = autoLoad))
    val uiState: StateFlow<DocumentSettingsUiState> = _uiState.asStateFlow()

    init {
        if (autoLoad) {
            load()
        }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadedFromServer = false,
                    loadError = null,
                    saveError = null,
                    saveMessage = null,
                )
            }
            when (val result = repository.getDocumentSettings()) {
                is RepositoryResult.Success -> {
                    val data = result.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadedFromServer = true,
                            loadError = null,
                            invoiceTerms = data.invoiceTerms,
                            invoiceFooter = data.invoiceFooter.orEmpty(),
                            fleetOptions = data.fleetOptions,
                            driverInstructions = data.driverInstructions,
                            updatedAt = data.updatedAt,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadedFromServer = false,
                            loadError = result.message.ifBlank { "Pengaturan dokumen belum berhasil dimuat." },
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadedFromServer = false,
                            loadError = "Pengaturan dokumen belum bisa dimuat. Periksa koneksi lalu coba lagi.",
                        )
                    }
                }
            }
        }
    }

    fun onInvoiceFooterChanged(value: String) {
        _uiState.update { it.copy(invoiceFooter = value, saveError = null, saveMessage = null) }
    }

    fun addInvoiceTerm() {
        _uiState.update { state ->
            if (state.invoiceTerms.size >= DocumentSettingsValidator.MAX_INVOICE_TERMS) state
            else state.copy(invoiceTerms = state.invoiceTerms + "", saveError = null, saveMessage = null)
        }
    }

    fun updateInvoiceTerm(index: Int, value: String) {
        _uiState.update { state ->
            if (index !in state.invoiceTerms.indices) state
            else state.copy(
                invoiceTerms = state.invoiceTerms.toMutableList().apply { set(index, value) },
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun removeInvoiceTerm(index: Int) {
        _uiState.update { state ->
            if (index !in state.invoiceTerms.indices) state
            else state.copy(
                invoiceTerms = state.invoiceTerms.toMutableList().apply { removeAt(index) },
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun addFleetOption() {
        _uiState.update { state ->
            if (state.fleetOptions.size >= DocumentSettingsValidator.MAX_FLEET_OPTIONS) state
            else state.copy(fleetOptions = state.fleetOptions + "", saveError = null, saveMessage = null)
        }
    }

    fun updateFleetOption(index: Int, value: String) {
        _uiState.update { state ->
            if (index !in state.fleetOptions.indices) state
            else state.copy(
                fleetOptions = state.fleetOptions.toMutableList().apply { set(index, value) },
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun removeFleetOption(index: Int) {
        _uiState.update { state ->
            if (index !in state.fleetOptions.indices) state
            else state.copy(
                fleetOptions = state.fleetOptions.toMutableList().apply { removeAt(index) },
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun addDriverInstruction() {
        _uiState.update { state ->
            if (state.driverInstructions.size >= DocumentSettingsValidator.MAX_DRIVER_INSTRUCTIONS) state
            else state.copy(driverInstructions = state.driverInstructions + "", saveError = null, saveMessage = null)
        }
    }

    fun updateDriverInstruction(index: Int, value: String) {
        _uiState.update { state ->
            if (index !in state.driverInstructions.indices) state
            else state.copy(
                driverInstructions = state.driverInstructions.toMutableList().apply { set(index, value) },
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun removeDriverInstruction(index: Int) {
        _uiState.update { state ->
            if (index !in state.driverInstructions.indices) state
            else state.copy(
                driverInstructions = state.driverInstructions.toMutableList().apply { removeAt(index) },
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        val candidate = DocumentSettings(
            invoiceTerms = state.invoiceTerms,
            invoiceFooter = state.invoiceFooter.trim().takeIf(String::isNotEmpty),
            fleetOptions = state.fleetOptions,
            driverInstructions = state.driverInstructions,
            updatedAt = state.updatedAt,
        )
        val validated = when (val result = DocumentSettingsValidator.validate(candidate)) {
            is DocumentValidationResult.Valid -> result.settings
            is DocumentValidationResult.Invalid -> {
                _uiState.update { it.copy(saveError = result.message, saveMessage = null) }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveError = null, saveMessage = null) }
            when (val result = repository.updateDocumentSettings(validated)) {
                is RepositoryResult.Success -> {
                    val saved = result.data
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isLoadedFromServer = true,
                            saveError = null,
                            saveMessage = "Pengaturan dokumen berhasil disimpan.",
                            invoiceTerms = saved.invoiceTerms,
                            invoiceFooter = saved.invoiceFooter.orEmpty(),
                            fleetOptions = saved.fleetOptions,
                            driverInstructions = saved.driverInstructions,
                            updatedAt = saved.updatedAt,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(isSaving = false, saveError = result.message, saveMessage = null)
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            saveError = "Pengaturan dokumen gagal disimpan. Periksa koneksi.",
                            saveMessage = null,
                        )
                    }
                }
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(saveError = null, saveMessage = null) }
    }

    companion object {
        fun factory(repository: DocumentSettingsRepository) = viewModelFactory {
            DocumentSettingsViewModel(repository = repository)
        }
    }
}
