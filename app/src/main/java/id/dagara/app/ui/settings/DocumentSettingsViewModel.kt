package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.DocumentField
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.data.model.DocumentValidationResult
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.formatValidationReasonIndonesian
import id.dagara.app.data.remote.toValidationErrorDetail
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DocumentSettingsRepository
import id.dagara.app.ui.common.viewModelFactory
import java.util.Locale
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
    val invoiceTermsError: String? = null,
    val invoiceTermErrors: Map<Int, String> = emptyMap(),
    val invoiceFooterError: String? = null,
    val fleetOptionsError: String? = null,
    val fleetOptionErrors: Map<Int, String> = emptyMap(),
    val driverInstructionsError: String? = null,
    val driverInstructionErrors: Map<Int, String> = emptyMap(),
    val updatedAt: String? = null,
    /** Isi terakhir yang tersimpan di server. */
    val savedContent: List<List<String>>? = null,
) {
    private val content: List<List<String>>
        get() = listOf(invoiceTerms, listOf(invoiceFooter), fleetOptions, driverInstructions)

    val hasUnsavedChanges: Boolean get() = savedContent != null && savedContent != content

    fun markSaved(): DocumentSettingsUiState = copy(savedContent = content)

    val canSave: Boolean
        get() = isLoadedFromServer && !isLoading && !isSaving

    fun clearFieldErrors(): DocumentSettingsUiState = copy(
        invoiceTermsError = null,
        invoiceTermErrors = emptyMap(),
        invoiceFooterError = null,
        fleetOptionsError = null,
        fleetOptionErrors = emptyMap(),
        driverInstructionsError = null,
        driverInstructionErrors = emptyMap(),
    )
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
                it.clearFieldErrors().copy(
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
                        it.clearFieldErrors().copy(
                            isLoading = false,
                            isLoadedFromServer = true,
                            loadError = null,
                            invoiceTerms = data.invoiceTerms,
                            invoiceFooter = data.invoiceFooter.orEmpty(),
                            fleetOptions = data.fleetOptions,
                            driverInstructions = data.driverInstructions,
                            updatedAt = data.updatedAt,
                        ).markSaved()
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
        _uiState.update {
            it.copy(invoiceFooter = value, invoiceFooterError = null, saveError = null, saveMessage = null)
        }
    }

    fun addInvoiceTerm() {
        _uiState.update { state ->
            if (state.invoiceTerms.size >= DocumentSettingsValidator.MAX_INVOICE_TERMS) state
            else state.copy(
                invoiceTerms = state.invoiceTerms + "",
                invoiceTermsError = null,
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun updateInvoiceTerm(index: Int, value: String) {
        _uiState.update { state ->
            if (index !in state.invoiceTerms.indices) state
            else state.copy(
                invoiceTerms = state.invoiceTerms.toMutableList().apply { set(index, value) },
                invoiceTermsError = null,
                invoiceTermErrors = state.invoiceTermErrors - index,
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
                invoiceTermsError = null,
                invoiceTermErrors = state.invoiceTermErrors.shiftAfterRemoval(index),
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun addFleetOption() {
        _uiState.update { state ->
            if (state.fleetOptions.size >= DocumentSettingsValidator.MAX_FLEET_OPTIONS) state
            else state.copy(
                fleetOptions = state.fleetOptions + "",
                fleetOptionsError = null,
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun updateFleetOption(index: Int, value: String) {
        _uiState.update { state ->
            if (index !in state.fleetOptions.indices) state
            else state.copy(
                fleetOptions = state.fleetOptions.toMutableList().apply { set(index, value) },
                fleetOptionsError = null,
                fleetOptionErrors = state.fleetOptionErrors - index,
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
                fleetOptionsError = null,
                fleetOptionErrors = state.fleetOptionErrors.shiftAfterRemoval(index),
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun addDriverInstruction() {
        _uiState.update { state ->
            if (state.driverInstructions.size >= DocumentSettingsValidator.MAX_DRIVER_INSTRUCTIONS) state
            else state.copy(
                driverInstructions = state.driverInstructions + "",
                driverInstructionsError = null,
                saveError = null,
                saveMessage = null,
            )
        }
    }

    fun updateDriverInstruction(index: Int, value: String) {
        _uiState.update { state ->
            if (index !in state.driverInstructions.indices) state
            else state.copy(
                driverInstructions = state.driverInstructions.toMutableList().apply { set(index, value) },
                driverInstructionsError = null,
                driverInstructionErrors = state.driverInstructionErrors - index,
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
                driverInstructionsError = null,
                driverInstructionErrors = state.driverInstructionErrors.shiftAfterRemoval(index),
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
                _uiState.update { current ->
                    current.clearFieldErrors().applyFieldError(
                        field = result.field,
                        index = result.index,
                        message = result.message,
                    ).copy(saveError = null, saveMessage = null)
                }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.clearFieldErrors().copy(isSaving = true, saveError = null, saveMessage = null) }
            when (val result = repository.updateDocumentSettings(validated)) {
                is RepositoryResult.Success -> {
                    val saved = result.data
                    _uiState.update {
                        it.clearFieldErrors().copy(
                            isSaving = false,
                            isLoadedFromServer = true,
                            saveError = null,
                            saveMessage = "Pengaturan dokumen berhasil disimpan.",
                            invoiceTerms = saved.invoiceTerms,
                            invoiceFooter = saved.invoiceFooter.orEmpty(),
                            fleetOptions = saved.fleetOptions,
                            driverInstructions = saved.driverInstructions,
                            updatedAt = saved.updatedAt,
                        ).markSaved()
                    }
                }
                is RepositoryResult.Error -> {
                    val detail = if (result.code.equals(ApiErrorCodes.VALIDATION_ERROR, ignoreCase = true)) {
                        (result.details ?: result.parsedError?.details)?.toValidationErrorDetail()
                    } else null
                    val mappedField = detail?.field?.let(::mapDocumentFieldName)
                    if (detail != null && mappedField != null) {
                        val fieldLabel = when (mappedField) {
                            DocumentField.INVOICE_TERMS -> "Ketentuan faktur"
                            DocumentField.INVOICE_FOOTER -> "Catatan kaki faktur"
                            DocumentField.FLEET_OPTIONS -> "Pilihan armada"
                            DocumentField.DRIVER_INSTRUCTIONS -> "Instruksi cepat sopir"
                            DocumentField.BRANCH_LABEL -> "Label cabang"
                        }
                        val msg = formatValidationReasonIndonesian(
                            fieldLabel = fieldLabel,
                            reason = detail.reason,
                            index = detail.index,
                        )
                        _uiState.update { current ->
                            current.clearFieldErrors().applyFieldError(
                                field = mappedField,
                                index = detail.index,
                                message = msg,
                            ).copy(
                                isSaving = false,
                                saveError = null,
                                saveMessage = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.clearFieldErrors().copy(isSaving = false, saveError = result.message, saveMessage = null)
                        }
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

    private fun DocumentSettingsUiState.applyFieldError(
        field: DocumentField,
        index: Int?,
        message: String,
    ): DocumentSettingsUiState = when (field) {
        DocumentField.INVOICE_TERMS -> if (index != null && index in invoiceTerms.indices) {
            copy(invoiceTermErrors = invoiceTermErrors + (index to message))
        } else {
            copy(invoiceTermsError = message)
        }
        DocumentField.INVOICE_FOOTER -> copy(invoiceFooterError = message)
        DocumentField.FLEET_OPTIONS -> if (index != null && index in fleetOptions.indices) {
            copy(fleetOptionErrors = fleetOptionErrors + (index to message))
        } else {
            copy(fleetOptionsError = message)
        }
        DocumentField.DRIVER_INSTRUCTIONS -> if (index != null && index in driverInstructions.indices) {
            copy(driverInstructionErrors = driverInstructionErrors + (index to message))
        } else {
            copy(driverInstructionsError = message)
        }
        DocumentField.BRANCH_LABEL -> copy(saveError = message)
    }

    private fun mapDocumentFieldName(rawField: String): DocumentField? =
        when (rawField.trim().lowercase(Locale.ROOT).replace("_", "")) {
            "invoiceterms", "invoiceterm" -> DocumentField.INVOICE_TERMS
            "invoicefooter" -> DocumentField.INVOICE_FOOTER
            "fleetoptions", "fleetoption" -> DocumentField.FLEET_OPTIONS
            "driverinstructions", "driverinstruction" -> DocumentField.DRIVER_INSTRUCTIONS
            else -> null
        }

    private fun Map<Int, String>.shiftAfterRemoval(removedIndex: Int): Map<Int, String> =
        buildMap {
            for ((k, v) in this@shiftAfterRemoval) {
                when {
                    k < removedIndex -> put(k, v)
                    k > removedIndex -> put(k - 1, v)
                }
            }
        }

    companion object {
        fun factory(repository: DocumentSettingsRepository) = viewModelFactory {
            DocumentSettingsViewModel(repository = repository)
        }
    }
}
