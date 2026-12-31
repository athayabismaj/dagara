package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.hours.BusinessHoursRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class BusinessHoursUiState(
    val isLoading: Boolean = true,
    /** Selama belum termuat dari server, isian tidak tampil sehingga jam bawaan tidak bisa menimpa jam toko. */
    val isLoaded: Boolean = false,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: String? = null,
    val form: BusinessHoursForm = BusinessHoursForm(),
    val saved: BusinessHoursForm = BusinessHoursForm(),
) {
    val hasChanges: Boolean get() = form != saved
}

/** Halaman "Jam buka toko" milik pemilik. */
internal class BusinessHoursViewModel(
    private val outletId: suspend () -> String?,
    private val repository: BusinessHoursRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BusinessHoursUiState())
    val uiState: StateFlow<BusinessHoursUiState> = _uiState.asStateFlow()
    private var loadedOutletId: String? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            val outlet = outletId()
            val result = outlet?.let { repository.load(it) }
            if (result is RepositoryResult.Success) {
                loadedOutletId = outlet
                applyHours(result.data, isSaved = false)
            } else {
                _uiState.update {
                    it.copy(isLoading = false, loadError = result?.settingsError(LOAD_FAILED) ?: LOAD_FAILED)
                }
            }
        }
    }

    fun edit(change: BusinessHoursForm.() -> BusinessHoursForm) =
        _uiState.update { it.copy(form = it.form.change(), error = null) }

    fun save() {
        val state = _uiState.value
        val outlet = loadedOutletId ?: return
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null, isSaved = false) }
        viewModelScope.launch {
            when (val result = repository.save(outlet, state.form.isEnabled, state.form.days)) {
                is RepositoryResult.Success -> applyHours(result.data, isSaved = true)
                else -> _uiState.update { it.copy(isSaving = false, error = result.settingsError(SAVE_FAILED)) }
            }
        }
    }

    fun consumeSaved() = _uiState.update { it.copy(isSaved = false) }

    private fun applyHours(hours: BusinessHours, isSaved: Boolean) {
        val form = hours.toForm()
        _uiState.update {
            it.copy(isLoading = false, isLoaded = true, isSaving = false, isSaved = isSaved, error = null, form = form, saved = form)
        }
    }

    companion object {
        private const val LOAD_FAILED = "Jam buka gagal dimuat. Periksa internet, lalu coba lagi."
        private const val SAVE_FAILED = "Jam buka belum tersimpan. Periksa internet, lalu coba lagi."

        fun factory(outletId: suspend () -> String?, repository: BusinessHoursRepository): ViewModelProvider.Factory =
            viewModelFactory { BusinessHoursViewModel(outletId, repository) }
    }
}
