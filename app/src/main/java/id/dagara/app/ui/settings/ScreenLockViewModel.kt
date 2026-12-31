package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.AutoLockPolicy
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.IdleLockTracker
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Yang dibutuhkan untuk memastikan PIN akun sebelum kunci layar dinyalakan. */
internal data class SettingsPinLockDeps(
    val pinUnlockService: PinUnlockService? = null,
    val authRepository: AuthRepository? = null,
    val idleLockTracker: IdleLockTracker? = null,
    val isPinConfirmedProvider: (suspend () -> Boolean)? = null,
    val markPinConfirmedAction: (suspend () -> Unit)? = null,
)

internal data class ScreenLockForm(val autoLockMinutes: Int = 5, val ownerBiometricUnlock: Boolean = false)

internal data class ScreenLockPinUiState(val isSubmitting: Boolean = false, val error: String? = null)

internal data class ScreenLockUiState(
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val form: ScreenLockForm = ScreenLockForm(),
    val saved: ScreenLockForm = ScreenLockForm(),
    /** Terisi saat kunci aplikasi dinyalakan tetapi PIN akun belum dipastikan. */
    val pinSetup: ScreenLockPinUiState? = null,
    val error: String? = null,
    val isSaved: Boolean = false,
) {
    val hasChanges: Boolean get() = form != saved
}

/** Kunci aplikasi di HP ini: kunci otomatis dan, untuk pemilik, sidik jari. */
internal class ScreenLockViewModel(
    private val localSettings: LocalAppSettingsDataSource,
    private val userRole: String?,
    private val pinLock: SettingsPinLockDeps,
) : ViewModel() {
    private val isOwner = userRole?.trim().equals("OWNER", ignoreCase = true)
    private val _uiState = MutableStateFlow(ScreenLockUiState())
    val uiState: StateFlow<ScreenLockUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val preferences = runSuspendCatching { localSettings.getDevicePreferences(role = userRole) }.getOrNull()
            if (preferences == null) {
                _uiState.update { it.copy(error = "Pengaturan kunci gagal dimuat. Coba lagi.") }
                return@launch
            }
            val form = ScreenLockForm(
                autoLockMinutes = preferences.autoLockMinutes,
                ownerBiometricUnlock = isOwner && preferences.ownerBiometricUnlock && preferences.autoLockMinutes > 0,
            )
            _uiState.update { it.copy(isLoaded = true, form = form, saved = form, error = null) }
        }
    }

    fun edit(change: ScreenLockForm.() -> ScreenLockForm) {
        _uiState.update { state ->
            val form = state.form.change()
            val biometric = form.ownerBiometricUnlock && isOwner && form.autoLockMinutes > 0
            state.copy(form = form.copy(ownerBiometricUnlock = biometric), error = null)
        }
    }

    fun save() {
        val state = _uiState.value
        if (!state.isLoaded || state.isSaving) return
        if (state.form.autoLockMinutes !in AutoLockPolicy.ALLOWED_MINUTES) {
            _uiState.update { it.copy(error = "Pilih durasi kunci otomatis: Mati, 1, 5, atau 15 menit.") }
            return
        }
        val turnsLockOn = state.form.autoLockMinutes > 0 && state.saved.autoLockMinutes == 0
        viewModelScope.launch {
            val isPinConfirmed = pinLock.isPinConfirmedProvider
            if (turnsLockOn && isPinConfirmed != null && !runSuspendCatching { isPinConfirmed() }.getOrDefault(true)) {
                _uiState.update { it.copy(pinSetup = ScreenLockPinUiState(), error = null) }
                return@launch
            }
            persist()
        }
    }

    fun cancelPinSetup() = _uiState.update { state ->
        val savedMinutes = state.saved.autoLockMinutes
        state.copy(
            pinSetup = null,
            form = state.form.copy(
                autoLockMinutes = savedMinutes,
                ownerBiometricUnlock = state.form.ownerBiometricUnlock && savedMinutes > 0,
            ),
        )
    }

    fun createPin(currentPassword: String, newPin: String, confirmPin: String) {
        val formatMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka."
        val problem = when {
            currentPassword.isBlank() -> "Kata sandi saat ini wajib diisi."
            else -> CredentialValidator.validateNewPin(pin = newPin, requiredMessage = formatMessage, formatMessage = formatMessage)
                ?: "Konfirmasi PIN tidak cocok.".takeIf { newPin != confirmPin }
        }
        val authRepository = pinLock.authRepository
        when {
            problem != null -> showPinError(problem)
            authRepository == null -> showPinError("PIN belum bisa dibuat di perangkat ini.")
            else -> submitPin {
                when (val result = authRepository.resetPinWithPassword(currentPassword, newPin)) {
                    is RepositoryResult.Success -> null
                    else -> result.settingsError("Gagal menyimpan PIN. Periksa internet.")
                }
            }
        }
    }

    fun verifyExistingPin(pin: String) {
        val service = pinLock.pinUnlockService
        when {
            !CredentialValidator.isValidPin(pin) -> showPinError(
                "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka.",
            )
            service == null -> showPinError("PIN belum bisa diperiksa di perangkat ini.")
            else -> submitPin {
                when (val result = service.unlock(pin)) {
                    is RepositoryResult.Success -> when (val outcome = result.data) {
                        PinUnlockResult.Unlocked -> null
                        is PinUnlockResult.Failed -> outcome.message
                        is PinUnlockResult.ForceLogout -> outcome.message
                    }
                    else -> result.settingsError("Verifikasi PIN gagal karena internet bermasalah.")
                }
            }
        }
    }

    fun consumeSaved() = _uiState.update { it.copy(isSaved = false) }

    private fun showPinError(message: String) =
        _uiState.update { it.copy(pinSetup = it.pinSetup?.copy(isSubmitting = false, error = message)) }

    /** [action] mengembalikan pesan galat, atau `null` bila PIN sudah dipastikan. */
    private fun submitPin(action: suspend () -> String?) {
        val setup = _uiState.value.pinSetup ?: return
        if (setup.isSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(pinSetup = ScreenLockPinUiState(isSubmitting = true)) }
            val problem = action()
            if (problem != null) {
                showPinError(problem)
                return@launch
            }
            runSuspendCatching { pinLock.markPinConfirmedAction?.invoke() }
            persist()
        }
    }

    private suspend fun persist() {
        _uiState.update { it.copy(isSaving = true, error = null) }
        val form = _uiState.value.form
        val isStored = runSuspendCatching {
            // Pilihan sidik jari milik pemilik; kasir di HP yang sama tidak melihat dan tidak mematikannya.
            val biometric = if (isOwner) form.ownerBiometricUnlock else localSettings.getOwnerBiometricUnlock()
            localSettings.setScreenLock(form.autoLockMinutes, biometric)
        }.isSuccess
        if (!isStored) {
            _uiState.update { it.copy(isSaving = false, pinSetup = null, error = "Pengaturan kunci gagal disimpan. Coba lagi.") }
            return
        }
        if (form.autoLockMinutes > 0) {
            runSuspendCatching { pinLock.idleLockTracker?.markSessionActiveNow() }
        }
        _uiState.update { it.copy(isSaving = false, pinSetup = null, saved = form, isSaved = true) }
    }

    companion object {
        fun factory(
            localSettings: LocalAppSettingsDataSource,
            userRole: String?,
            pinLock: SettingsPinLockDeps,
        ): ViewModelProvider.Factory = viewModelFactory { ScreenLockViewModel(localSettings, userRole, pinLock) }
    }
}
