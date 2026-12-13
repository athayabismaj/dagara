package com.tbterminal.app.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.remote.dto.DeviceSessionDto
import com.tbterminal.app.data.repository.AuthRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActiveSessionsUiState(
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val revokingFamilyId: String? = null,
    val sessions: List<DeviceSessionDto> = emptyList(),
    val errorMessage: String? = null,
    val actionMessage: String? = null,
)

sealed interface ActiveSessionsEvent {
    data object LoggedOutAll : ActiveSessionsEvent
}

class ActiveSessionsViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActiveSessionsUiState())
    val uiState: StateFlow<ActiveSessionsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ActiveSessionsEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ActiveSessionsEvent> = _events.asSharedFlow()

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
        if (_uiState.value.isMutating || _uiState.value.revokingFamilyId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(revokingFamilyId = familyId, errorMessage = null, actionMessage = null) }
            when (val res = authRepository.revokeSession(familyId)) {
                is RepositoryResult.Success -> {
                    _uiState.update { current ->
                        current.copy(
                            revokingFamilyId = null,
                            sessions = current.sessions.filterNot { it.familyId == familyId },
                            actionMessage = "Sesi perangkat berhasil dicabut.",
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
                            errorMessage = "Sesi gagal dicabut karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun logoutAllDevices() {
        if (_uiState.value.isMutating || _uiState.value.revokingFamilyId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, actionMessage = null) }
            when (val res = authRepository.logoutAllDevices()) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isMutating = false) }
                    _events.tryEmit(ActiveSessionsEvent.LoggedOutAll)
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isMutating = false, errorMessage = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = "Gagal keluar dari semua perangkat karena koneksi bermasalah.",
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
