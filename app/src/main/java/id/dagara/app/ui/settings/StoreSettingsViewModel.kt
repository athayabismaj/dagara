package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.formatValidationReasonIndonesian
import id.dagara.app.data.remote.toValidationErrorDetail
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class StoreSettingsUiState(
    val isLoading: Boolean = true,
    /** Selama belum termuat dari server, isian tidak tampil sehingga nilai kosong tidak bisa tersimpan. */
    val isLoaded: Boolean = false,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val isRenamingBusiness: Boolean = false,
    val form: StoreSettingsForm = StoreSettingsForm(),
    val saved: StoreSettingsForm = StoreSettingsForm(),
    val fieldErrors: Map<StoreSettingsField, String> = emptyMap(),
    val error: String? = null,
    val message: String? = null,
    val businessName: String = "",
    val timezone: String = "",
    val paperSize: String = "58mm",
) {
    val hasChanges: Boolean get() = form != saved
    val hasTaxChanges: Boolean get() = form.hasTaxChangesFrom(saved)
}

internal class StoreSettingsViewModel(
    private val page: StoreSettingsPage,
    private val repository: StoreSettingsRepository,
    private val localSettings: LocalAppSettingsDataSource,
) : ViewModel() {
    private val _uiState = MutableStateFlow(StoreSettingsUiState())
    val uiState: StateFlow<StoreSettingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            val paperSize = runSuspendCatching { localSettings.getDevicePreferences().paperSize }.getOrNull()
            when (val result = repository.getStoreSettings()) {
                is RepositoryResult.Success -> {
                    applySettings(result.data, message = null)
                    _uiState.update { it.copy(paperSize = paperSize ?: it.paperSize) }
                }
                else -> _uiState.update {
                    it.copy(isLoading = false, loadError = result.settingsError("Pengaturan gagal dimuat. Periksa koneksi lalu coba lagi."))
                }
            }
        }
    }

    fun edit(field: StoreSettingsField? = null, change: StoreSettingsForm.() -> StoreSettingsForm) {
        _uiState.update { state ->
            state.copy(form = state.form.change(), fieldErrors = if (field == null) state.fieldErrors else state.fieldErrors - field, error = null)
        }
    }

    fun save() {
        val state = _uiState.value
        if (!state.isLoaded || state.isSaving) return
        val fieldErrors = state.form.validate(page)
        if (fieldErrors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = fieldErrors, error = null, message = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, fieldErrors = emptyMap(), error = null, message = null) }
            when (val result = repository.updateStoreSettings(state.form.toCommand(page))) {
                is RepositoryResult.Success -> applySettings(result.data, message = SAVED_MESSAGE)
                else -> showSaveError(result)
            }
        }
    }

    fun renameBusiness(newName: String) {
        if (_uiState.value.isRenamingBusiness) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRenamingBusiness = true, error = null, message = null) }
            val result = repository.updateTenantProfile(newName)
            _uiState.update {
                if (result is RepositoryResult.Success) {
                    it.copy(
                        isRenamingBusiness = false,
                        businessName = result.data.name,
                        timezone = result.data.timezone.ifBlank { it.timezone },
                        message = "Nama usaha berhasil diperbarui.",
                    )
                } else {
                    it.copy(
                        isRenamingBusiness = false,
                        error = result.settingsError("Nama usaha gagal diperbarui karena koneksi bermasalah."),
                    )
                }
            }
        }
    }

    fun clearMessage() = _uiState.update { it.copy(message = null, error = null) }

    private fun showSaveError(result: RepositoryResult<*>) {
        val detail = (result as? RepositoryResult.Error)
            ?.takeIf { it.code.equals(ApiErrorCodes.VALIDATION_ERROR, ignoreCase = true) }
            ?.let { it.details ?: it.parsedError?.details }
            ?.toValidationErrorDetail()
        val field = detail?.let { StoreSettingsField.fromServer(it.field) }
        _uiState.update {
            if (detail != null && field != null) {
                val message = formatValidationReasonIndonesian(field.label, detail.reason, detail.index)
                it.copy(isSaving = false, error = null, fieldErrors = mapOf(field to message))
            } else {
                it.copy(isSaving = false, error = result.settingsError("Pengaturan gagal disimpan karena koneksi bermasalah."))
            }
        }
    }

    private suspend fun applySettings(settings: StoreSettings, message: String?) {
        runSuspendCatching { localSettings.setCachedStoreConfig(settings) }
        val form = settings.toForm()
        _uiState.update {
            it.copy(
                isLoading = false,
                isLoaded = true,
                loadError = null,
                isSaving = false,
                form = form,
                saved = form,
                fieldErrors = emptyMap(),
                error = null,
                message = message,
                businessName = settings.tenantName.ifBlank { settings.storeName },
                timezone = settings.timezone,
            )
        }
    }

    companion object {
        private const val SAVED_MESSAGE = "Pengaturan disimpan."

        fun factory(
            page: StoreSettingsPage,
            repository: StoreSettingsRepository,
            localSettings: LocalAppSettingsDataSource,
        ): ViewModelProvider.Factory = viewModelFactory { StoreSettingsViewModel(page, repository, localSettings) }
    }
}

/** Pesan server bila ada; gangguan koneksi memakai [fallback] karena pesan aslinya teknis. */
internal fun RepositoryResult<*>.settingsError(fallback: String): String =
    (this as? RepositoryResult.Error)?.message?.takeIf(String::isNotBlank) ?: fallback
