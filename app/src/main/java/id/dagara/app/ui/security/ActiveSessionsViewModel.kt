package id.dagara.app.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActiveSessionsUiState(
    val isLoading: Boolean = true,
    val revokingFamilyId: String? = null,
    val sessions: List<DeviceSessionDto> = emptyList(),
    val errorMessage: String? = null,
    val actionMessage: String? = null,
)

class ActiveSessionsViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActiveSessionsUiState())
    val uiState: StateFlow<ActiveSessionsUiState> = _uiState.asStateFlow()

    init {
        loadSessions()
    }

    fun loadSessions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = authRepository.getActiveSessions()) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            sessions = res.data,
                            errorMessage = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Sesi aktif gagal dimuat karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun revokeSession(familyId: String) {
        if (_uiState.value.revokingFamilyId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(revokingFamilyId = familyId, errorMessage = null, actionMessage = null) }
            when (val res = authRepository.revokeSession(familyId)) {
                is RepositoryResult.Success -> {
                    _uiState.update { current ->
                        current.copy(
                            revokingFamilyId = null,
                            sessions = current.sessions.filterNot { it.familyId == familyId },
                            actionMessage = "HP itu sudah dikeluarkan.",
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(revokingFamilyId = null, errorMessage = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            revokingFamilyId = null,
                            errorMessage = "HP itu belum bisa dikeluarkan karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
    }

    companion object {
        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory =
            viewModelFactory { ActiveSessionsViewModel(authRepository) }
    }
}
