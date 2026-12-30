package id.dagara.app.ui.settings

import id.dagara.app.ui.kasir.shared.printProblemText
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.AutoLockPolicy
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.printer.PrinterDeviceItem
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.IdleLockTracker
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.barcode.BarcodeFeedbackHelper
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

internal data class DeviceSettingsForm(
    val paperSize: String = "58mm",
    val connectionType: PrinterConnectionType = PrinterConnectionType.BLUETOOTH,
    val printerAddress: String = "",
    val printerName: String = "",
    val autoPrintReceipt: Boolean = false,
    val autoCutPaper: Boolean = true,
    val openCashDrawer: Boolean = false,
    val scannerSound: Boolean = true,
    val scannerVibrate: Boolean = true,
    val autoLockMinutes: Int = 5,
    val ownerBiometricUnlock: Boolean = false,
) {
    fun samePrinterAs(other: DeviceSettingsForm): Boolean =
        connectionType == other.connectionType && printerAddress == other.printerAddress && paperSize == other.paperSize
}

internal data class ScreenLockPinUiState(val isSubmitting: Boolean = false, val error: String? = null)

internal data class DeviceSettingsUiState(
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val form: DeviceSettingsForm = DeviceSettingsForm(),
    val saved: DeviceSettingsForm = DeviceSettingsForm(),
    val availablePrinters: List<PrinterDeviceItem> = emptyList(),
    val isScanningPrinters: Boolean = false,
    val isTesting: Boolean = false,
    /** Terisi saat kunci layar dinyalakan tetapi PIN akun belum dipastikan. */
    val pinSetup: ScreenLockPinUiState? = null,
    val error: String? = null,
    val message: String? = null,
) {
    val hasChanges: Boolean get() = form != saved
}

/** Pengaturan yang hanya berlaku di HP ini: printer, pemindai, dan kunci layar. */
internal class DeviceSettingsViewModel(
    private val localSettings: LocalAppSettingsDataSource,
    private val printerManager: ThermalPrinterManager,
    private val userRole: String?,
    private val pinLock: SettingsPinLockDeps,
) : ViewModel() {
    private val isOwner = userRole?.trim().equals("OWNER", ignoreCase = true)
    private val _uiState = MutableStateFlow(DeviceSettingsUiState())
    val uiState: StateFlow<DeviceSettingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val preferences = runSuspendCatching { localSettings.getDevicePreferences(role = userRole) }.getOrNull()
            if (preferences == null) {
                _uiState.update { it.copy(error = "Pengaturan perangkat gagal dimuat. Coba lagi.") }
                return@launch
            }
            applyScannerFeedback(preferences)
            val form = preferences.toForm()
            _uiState.update { it.copy(isLoaded = true, form = form, saved = form, error = null) }
        }
    }

    fun edit(change: DeviceSettingsForm.() -> DeviceSettingsForm) {
        _uiState.update { state ->
            val form = state.form.change()
            val biometric = form.ownerBiometricUnlock && isOwner && form.autoLockMinutes > 0
            state.copy(form = form.copy(ownerBiometricUnlock = biometric), error = null)
        }
    }

    fun selectPrinter(device: PrinterDeviceItem) = edit { copy(printerAddress = device.address, printerName = device.name) }

    fun selectConnection(type: PrinterConnectionType) {
        edit { copy(connectionType = type) }
        _uiState.update { it.copy(availablePrinters = emptyList()) }
    }

    fun save() {
        val state = _uiState.value
        if (!state.isLoaded || state.isSaving) return
        if (state.form.autoLockMinutes !in AutoLockPolicy.ALLOWED_MINUTES) {
            _uiState.update { it.copy(error = "Pilih durasi kunci otomatis: Mati, 1, 5, atau 15 menit.", message = null) }
            return
        }
        val turnsLockOn = state.form.autoLockMinutes > 0 && state.saved.autoLockMinutes == 0
        viewModelScope.launch {
            val isPinConfirmed = pinLock.isPinConfirmedProvider
            if (turnsLockOn && isPinConfirmed != null && !runSuspendCatching { isPinConfirmed() }.getOrDefault(true)) {
                _uiState.update { it.copy(pinSetup = ScreenLockPinUiState(), error = null, message = null) }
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
                    else -> result.settingsError("Gagal menyimpan PIN. Periksa koneksi.")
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
                    else -> result.settingsError("Verifikasi PIN gagal karena koneksi bermasalah.")
                }
            }
        }
    }

    fun scanPrinters(context: Context) {
        if (_uiState.value.isScanningPrinters) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningPrinters = true, error = null, message = null) }
            val devices = runSuspendCatching {
                printerManager.getAvailablePrinters(context, _uiState.value.form.connectionType)
            }.getOrNull()
            _uiState.update {
                when {
                    devices == null -> it.copy(
                        isScanningPrinters = false,
                        error = "Printer gagal dicari. Pastikan Bluetooth menyala dan izinnya diberikan.",
                    )
                    devices.isEmpty() -> it.copy(
                        isScanningPrinters = false,
                        availablePrinters = devices,
                        message = "Printer tidak ditemukan. Pastikan printer menyala dan sudah dipasangkan.",
                    )
                    else -> it.copy(isScanningPrinters = false, availablePrinters = devices)
                }
            }
        }
    }

    fun testPrint(context: Context) = testPrinter(
        success = "Struk uji coba dikirim ke printer.",
        failure = "Struk uji coba gagal dicetak. Periksa printer lalu coba lagi.",
    ) {
        val store = localSettings.getCachedStoreConfig()
        if (_uiState.value.saved.connectionType == PrinterConnectionType.SYSTEM) {
            if (launchAndroidPrintDialog(context, _uiState.value.saved.paperSize, store.storeName)) {
                PrinterResult.Success
            } else {
                PrinterResult.Error("Printer bawaan Android tidak tersedia di perangkat ini.")
            }
        } else {
            printerManager.printTestReceipt(
                context,
                StoreSettings(
                    storeName = store.storeName,
                    address = store.address,
                    phone = store.phone,
                    receiptHeader = store.receiptHeader,
                    receiptFooter = store.receiptFooter,
                    printerSize = _uiState.value.saved.paperSize,
                ),
            )
        }
    }

    fun testCashDrawer(context: Context) = testPrinter(
        success = "Perintah buka laci dikirim ke printer.",
        failure = "Laci gagal dibuka. Periksa printer lalu coba lagi.",
    ) { printerManager.testOpenCashDrawer(context) }

    fun clearMessage() = _uiState.update { it.copy(message = null, error = null) }

    private fun testPrinter(success: String, failure: String, action: suspend () -> PrinterResult) {
        val state = _uiState.value
        if (state.isTesting || !state.isLoaded) return
        if (!state.form.samePrinterAs(state.saved)) {
            _uiState.update { it.copy(error = "Simpan dulu pilihan printer, lalu coba lagi.", message = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTesting = true, error = null, message = null) }
            val result = runSuspendCatching { action() }.getOrNull()
            _uiState.update {
                when (result) {
                    is PrinterResult.Success -> it.copy(isTesting = false, message = success)
                    is PrinterResult.Error -> it.copy(isTesting = false, error = printProblemText(result.reason))
                    null -> it.copy(isTesting = false, error = failure)
                }
            }
        }
    }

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
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        val form = _uiState.value.form
        val saved = runSuspendCatching {
            val preferences = form.applyTo(localSettings.getDevicePreferences(role = userRole))
            localSettings.setDevicePreferences(preferences)
            preferences
        }.getOrNull()
        if (saved == null) {
            _uiState.update { it.copy(isSaving = false, pinSetup = null, error = "Pengaturan perangkat gagal disimpan. Coba lagi.") }
            return
        }
        if (saved.autoLockMinutes > 0) {
            runSuspendCatching { pinLock.idleLockTracker?.markSessionActiveNow() }
        }
        applyScannerFeedback(saved)
        _uiState.update {
            it.copy(isSaving = false, pinSetup = null, saved = form, message = "Pengaturan HP ini disimpan.")
        }
    }

    private fun applyScannerFeedback(preferences: DevicePreferences) {
        BarcodeFeedbackHelper.isSoundEnabled = preferences.scannerSoundFeedback
        BarcodeFeedbackHelper.isVibrateEnabled = preferences.scannerVibrateFeedback
    }

    private fun DevicePreferences.toForm() = DeviceSettingsForm(
        paperSize = paperSize,
        connectionType = PrinterConnectionType.entries.firstOrNull { it.name == printerConnectionType }
            ?: PrinterConnectionType.BLUETOOTH,
        printerAddress = printerBluetoothAddress,
        printerName = printerBluetoothName,
        autoPrintReceipt = autoPrintReceipt,
        autoCutPaper = autoCutPaper,
        openCashDrawer = openCashDrawer,
        scannerSound = scannerSoundFeedback,
        scannerVibrate = scannerVibrateFeedback,
        autoLockMinutes = autoLockMinutes,
        ownerBiometricUnlock = isOwner && ownerBiometricUnlock && autoLockMinutes > 0,
    )

    /** Menyalin dari nilai tersimpan supaya pengaturan yang tidak tampil di halaman ini tidak berubah. */
    private fun DeviceSettingsForm.applyTo(current: DevicePreferences) = current.copy(
        paperSize = paperSize,
        printerConnectionType = connectionType.name,
        printerBluetoothAddress = printerAddress,
        printerBluetoothName = printerName,
        autoPrintReceipt = autoPrintReceipt,
        autoCutPaper = autoCutPaper,
        openCashDrawer = openCashDrawer,
        scannerSoundFeedback = scannerSound,
        scannerVibrateFeedback = scannerVibrate,
        autoLockMinutes = autoLockMinutes,
        ownerBiometricUnlock = ownerBiometricUnlock,
    )

    companion object {
        fun factory(
            localSettings: LocalAppSettingsDataSource,
            printerManager: ThermalPrinterManager,
            userRole: String?,
            pinLock: SettingsPinLockDeps,
        ): ViewModelProvider.Factory = viewModelFactory {
            DeviceSettingsViewModel(localSettings, printerManager, userRole, pinLock)
        }
    }
}
