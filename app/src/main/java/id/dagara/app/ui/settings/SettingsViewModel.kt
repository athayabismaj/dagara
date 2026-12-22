package id.dagara.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.AutoLockPolicy
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.local.receipt.TerminalActionResult
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.local.receipt.TerminalSyncResult
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.formatValidationReasonIndonesian
import id.dagara.app.data.remote.toValidationErrorDetail
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.printer.PrinterDeviceItem
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.BankAccount
import id.dagara.app.data.repository.v1.BankAccountRepository
import id.dagara.app.data.repository.v1.BankAccountUpsertCommand
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.repository.v1.TerminalDeviceHistoryItem
import id.dagara.app.data.repository.v1.TerminalRepository
import id.dagara.app.data.session.IdleLockTracker
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode

data class SettingsUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val fieldErrors: Map<String, String> = emptyMap(),
    val message: String? = null,
    val storeName: String = "",
    val branchLabel: String = "",
    val branchLabelLoaded: Boolean = false,
    val address: String = "",
    val phone: String = "",
    val receiptHeader: String = "",
    val receiptFooter: String = "",
    val taxEnabled: Boolean = false,
    val taxRateInput: String = "11",
    val taxMode: String = "EXCLUDE",
    val taxLabel: String = "PPN",
    val storeNpwp: String = "",
    val cashierDiscountLimitInput: String = "10",
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST",
    val tenantName: String = "",
    val tenantCode: String = "",
    val outletCode: String = "",
    val timezone: String = "Asia/Jakarta",
    val isUpdatingTenantName: Boolean = false,
    val offlinePinValidDaysInput: String = "7",
    val managerApprovalTtlInput: String = "",
    val baselineTaxEnabled: Boolean = false,
    val baselineTaxRateInput: String = "11",
    val baselineTaxMode: String = "EXCLUDE",
    val printerSize: String = "58mm",
    val cashTolerance: String = "0",
    val autoLockMinutes: String = "5",
    val ownerBiometricUnlock: Boolean = false,
    val showPinSetupDialog: Boolean = false,
    val isPinSetupSubmitting: Boolean = false,
    val pinSetupError: String? = null,
    val autoPrintReceipt: Boolean = true,
    val selectedPrinterName: String = "Bluetooth Printer",
    val printerConnectionType: PrinterConnectionType = PrinterConnectionType.BLUETOOTH,
    val printerBluetoothAddress: String = "",
    val printerBluetoothName: String = "",
    val autoCutPaper: Boolean = true,
    val openCashDrawer: Boolean = false,
    val scannerSoundFeedback: Boolean = true,
    val scannerVibrateFeedback: Boolean = true,
    val availablePrinters: List<PrinterDeviceItem> = emptyList(),
    val isScanningPrinters: Boolean = false,
    val isPrintingTest: Boolean = false,
    val deviceId: String = "",
    val terminalCode: String? = null,
    val terminalLabel: String? = null,
    val terminalSyncedAtMillis: Long? = null,
    val isTerminalSyncing: Boolean = false,
    val isTerminalSubmitting: Boolean = false,
    val terminalCodeInput: String = "",
    val terminalLabelInput: String = "",
    val registeredTerminals: List<PosTerminalDto> = emptyList(),
    val reassignWarningMessage: String? = null,
    val showLogoOnReceipt: Boolean = false,
    val receiptLogoUrl: String? = null,
    val receiptLogoFilePath: String? = null,
    val qrisUrl: String? = null,
    val qrisFilePath: String? = null,
    val qrisWarnings: List<String> = emptyList(),
    val isUploadingLogo: Boolean = false,
    val isUploadingQris: Boolean = false,
    val bankAccounts: List<BankAccount> = emptyList(),
    val isBankAccountsLoading: Boolean = false,
    val isBankAccountsMutating: Boolean = false,
    val deviceHistoryTerminalCode: String? = null,
    val deviceHistoryItems: List<TerminalDeviceHistoryItem> = emptyList(),
    val deviceHistoryPage: Int = 1,
    val deviceHistoryHasMore: Boolean = false,
    val isDeviceHistoryLoading: Boolean = false,
    val deviceHistoryError: String? = null,
) {
    val hasTaxChanges: Boolean
        get() = taxEnabled != baselineTaxEnabled ||
            taxRateInput.trim().replace(',', '.') != baselineTaxRateInput.trim().replace(',', '.') ||
            taxMode != baselineTaxMode
}

class SettingsViewModel(
    private val storeSettingsRepository: StoreSettingsRepository,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val loadRemoteSettings: Boolean = true,
    private val terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
    private val userRole: String? = null,
    private val pinUnlockService: PinUnlockService? = null,
    private val authRepository: AuthRepository? = null,
    private val idleLockTracker: IdleLockTracker? = null,
    private val isPinConfirmedProvider: (suspend () -> Boolean)? = null,
    private val markPinConfirmedAction: (suspend () -> Unit)? = null,
    private val terminalRepository: TerminalRepository? = null,
    private val receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
    private val tenantIdProvider: () -> String? = { null },
    private val bankAccountRepository: BankAccountRepository? = null,
) : ViewModel() {
    private val isOwnerRole: Boolean = userRole?.trim().equals("OWNER", ignoreCase = true)
    private var savedAutoLockMinutes: Int = AutoLockPolicy.defaultAutoLockMinutesForRole(userRole)
    private var pendingPreferences: DevicePreferences? = null
    private val thermalPrinterManager = ThermalPrinterManager(
        localAppSettingsDataSource = localAppSettingsDataSource,
        receiptMediaLocalCache = receiptMediaLocalCache,
        tenantIdProvider = tenantIdProvider,
    )
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            isLoading = loadRemoteSettings,
            autoLockMinutes = AutoLockPolicy.defaultAutoLockMinutesForRole(userRole).toString(),
            deviceId = terminalReceiptSequenceManager?.getDeviceId().orEmpty(),
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        if (loadRemoteSettings) {
            loadSettings()
            loadBankAccounts()
        }
        loadLocalPreferences()
        loadTerminalStatus(syncRemote = true)
    }

    fun reload() {
        if (loadRemoteSettings) {
            loadSettings()
            loadBankAccounts()
        } else {
            loadLocalPreferences()
        }
        loadTerminalStatus(syncRemote = true)
    }

    fun loadSettings() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, message = null) }
            when (val result = storeSettingsRepository.getStoreSettings()) {
                is RepositoryResult.Success -> applyStoreSettings(result.data)
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.throwable.message ?: "Pengaturan sistem gagal dimuat karena koneksi bermasalah."
                        )
                    }
                }
            }
        }
    }

    fun saveStoreSettings() {
        val state = _uiState.value
        val storeName = state.storeName.trim()
        if (storeName.isBlank()) {
            val msg = "Nama toko tidak boleh kosong."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("name" to msg), message = null) }
            return
        }
        if (state.branchLabelLoaded) {
            DocumentSettingsValidator.validateBranchLabel(state.branchLabel)?.let { msg ->
                _uiState.update { it.copy(error = null, fieldErrors = mapOf("branchLabel" to msg), message = null) }
                return
            }
        }
        val parsedTaxRate = state.taxRateInput.trim().replace(',', '.').toBigDecimalOrNull()
        if (parsedTaxRate == null || parsedTaxRate < BigDecimal.ZERO || parsedTaxRate > BigDecimal("100") || parsedTaxRate.scale() > 2) {
            val msg = "Tarif pajak harus antara 0 - 100 dan maksimal 2 desimal."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("taxRate" to msg), message = null) }
            return
        }
        val cleanedTaxLabel = state.taxLabel.trim().ifBlank { "PPN" }
        if (cleanedTaxLabel.length > 50) {
            val msg = "Label pajak maksimal 50 karakter."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("taxLabel" to msg), message = null) }
            return
        }
        val cleanedNpwp = state.storeNpwp.trim()
        if (cleanedNpwp.length > 50) {
            val msg = "NPWP toko maksimal 50 karakter."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("npwp" to msg), message = null) }
            return
        }
        val parsedDiscountLimit = state.cashierDiscountLimitInput.trim().replace(',', '.').toBigDecimalOrNull()
        if (parsedDiscountLimit == null || parsedDiscountLimit < BigDecimal.ZERO || parsedDiscountLimit > BigDecimal("100") || parsedDiscountLimit.scale() > 2) {
            val msg = "Batas diskon kasir harus antara 0 - 100 dan maksimal 2 desimal."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("cashierDiscountLimitPct" to msg), message = null) }
            return
        }
        val parsedOfflinePinDays = state.offlinePinValidDaysInput.trim().toIntOrNull()
        if (parsedOfflinePinDays == null || parsedOfflinePinDays !in 1..90) {
            val msg = "Masa berlaku PIN offline harus antara 1 sampai 90 hari."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("offlinePinValidDays" to msg), message = null) }
            return
        }
        val parsedApprovalTtl = state.managerApprovalTtlInput.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        if (state.managerApprovalTtlInput.trim().isNotEmpty() && (parsedApprovalTtl == null || parsedApprovalTtl <= 0)) {
            val msg = "TTL persetujuan manajer harus berupa angka menit lebih dari 0."
            _uiState.update { it.copy(error = null, fieldErrors = mapOf("managerApprovalTtlMinutes" to msg), message = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null, fieldErrors = emptyMap(), message = null) }
            val command = UpdateStoreSettingsCommand(
                storeName = storeName,
                address = state.address.trim().takeIf(String::isNotBlank),
                phone = state.phone.trim().takeIf(String::isNotBlank),
                receiptHeader = state.receiptHeader.trim().takeIf(String::isNotBlank),
                receiptFooter = state.receiptFooter.trim().takeIf(String::isNotBlank),
                printerSize = state.printerSize,
                cashierDiscountLimitPercent = parsedDiscountLimit.setScale(2, java.math.RoundingMode.HALF_UP),
                taxEnabled = state.taxEnabled,
                taxRate = parsedTaxRate.setScale(2, java.math.RoundingMode.HALF_UP),
                taxMode = state.taxMode,
                taxLabel = cleanedTaxLabel,
                storeNpwp = cleanedNpwp,
                cashRoundingUnit = state.cashRoundingUnit,
                cashRoundingRule = state.cashRoundingRule,
                offlinePinValidDays = parsedOfflinePinDays,
                managerApprovalTtlMinutes = parsedApprovalTtl,
                branchLabel = if (state.branchLabelLoaded) state.branchLabel.trim() else null,
                branchLabelSet = state.branchLabelLoaded,
            )

            when (val result = storeSettingsRepository.updateStoreSettings(command)) {
                is RepositoryResult.Success -> {
                    applyStoreSettings(result.data, "Pengaturan toko dan struk berhasil disimpan.")
                }
                is RepositoryResult.Error -> {
                    val detail = if (result.code.equals(ApiErrorCodes.VALIDATION_ERROR, ignoreCase = true)) {
                        (result.details ?: result.parsedError?.details)?.toValidationErrorDetail()
                    } else null
                    val mapped = detail?.let { mapStoreFieldDetail(it.field) }
                    if (detail != null && mapped != null) {
                        val (key, label) = mapped
                        val msg = formatValidationReasonIndonesian(label, detail.reason, detail.index)
                        _uiState.update {
                            it.copy(isSaving = false, error = null, fieldErrors = mapOf(key to msg), message = null)
                        }
                    } else {
                        _uiState.update { it.copy(isSaving = false, error = result.message, fieldErrors = emptyMap()) }
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = result.throwable.message ?: "Pengaturan gagal disimpan karena koneksi bermasalah."
                        )
                    }
                }
            }
        }
    }

    fun saveLocalPreferences() {
        val state = _uiState.value
        val validated = validateDevicePreferences(
            paperSize = state.printerSize,
            cashTolerance = state.cashTolerance,
            autoLockMinutes = state.autoLockMinutes,
            ownerBiometricUnlock = isOwnerRole && state.ownerBiometricUnlock,
            printerConnectionType = state.printerConnectionType.name,
            printerBluetoothAddress = state.printerBluetoothAddress,
            printerBluetoothName = state.printerBluetoothName,
            autoCutPaper = state.autoCutPaper,
            openCashDrawer = state.openCashDrawer,
            scannerSoundFeedback = state.scannerSoundFeedback,
            scannerVibrateFeedback = state.scannerVibrateFeedback,
        )
        if (validated.error != null) {
            _uiState.update { it.copy(error = validated.error, message = null) }
            return
        }
        val preferences = (validated.preferences ?: return).copy(autoPrintReceipt = state.autoPrintReceipt)
        val enablingScreenLock = preferences.autoLockMinutes > 0 && savedAutoLockMinutes == 0
        viewModelScope.launch {
            if (enablingScreenLock && isPinConfirmedProvider != null) {
                val confirmed = runCatching { isPinConfirmedProvider.invoke() }.getOrDefault(true)
                if (!confirmed) {
                    pendingPreferences = preferences
                    _uiState.update {
                        it.copy(
                            showPinSetupDialog = true,
                            isPinSetupSubmitting = false,
                            pinSetupError = null,
                            error = null,
                            message = null,
                        )
                    }
                    return@launch
                }
            }
            commitLocalPreferences(preferences)
        }
    }

    private suspend fun commitLocalPreferences(preferences: DevicePreferences) {
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        runCatching {
            localAppSettingsDataSource.setDevicePreferences(preferences)
        }.onSuccess {
            savedAutoLockMinutes = preferences.autoLockMinutes
            pendingPreferences = null
            if (preferences.autoLockMinutes > 0) {
                runCatching { idleLockTracker?.markSessionActiveNow() }
            }
            id.dagara.app.ui.barcode.BarcodeFeedbackHelper.isSoundEnabled = preferences.scannerSoundFeedback
            id.dagara.app.ui.barcode.BarcodeFeedbackHelper.isVibrateEnabled = preferences.scannerVibrateFeedback
            _uiState.update {
                it.copy(
                    isSaving = false,
                    showPinSetupDialog = false,
                    isPinSetupSubmitting = false,
                    pinSetupError = null,
                    cashTolerance = normalizeLegacyCashToleranceInput(preferences.cashTolerance),
                    autoLockMinutes = preferences.autoLockMinutes.toString(),
                    ownerBiometricUnlock = isOwnerRole && preferences.ownerBiometricUnlock && preferences.autoLockMinutes > 0,
                    message = "Preferensi perangkat berhasil disimpan pada terminal ini."
                )
            }
        }.onFailure {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    isPinSetupSubmitting = false,
                    error = "Preferensi perangkat gagal disimpan.",
                )
            }
        }
    }

    fun dismissPinSetupDialog() {
        pendingPreferences = null
        _uiState.update {
            it.copy(
                showPinSetupDialog = false,
                isPinSetupSubmitting = false,
                pinSetupError = null,
                autoLockMinutes = savedAutoLockMinutes.toString(),
                ownerBiometricUnlock = if (savedAutoLockMinutes == 0) false else it.ownerBiometricUnlock,
            )
        }
    }

    fun submitCreatePinForScreenLock(currentPassword: String, newPin: String, confirmPin: String) {
        if (currentPassword.isBlank()) {
            _uiState.update { it.copy(pinSetupError = "Kata sandi saat ini wajib diisi.") }
            return
        }
        CredentialValidator.validateNewPin(
            pin = newPin,
            requiredMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
            formatMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
        )?.let { msg ->
            _uiState.update { it.copy(pinSetupError = msg) }
            return
        }
        if (newPin != confirmPin) {
            _uiState.update { it.copy(pinSetupError = "Konfirmasi PIN tidak cocok.") }
            return
        }
        val repo = authRepository
        if (repo == null) {
            _uiState.update { it.copy(pinSetupError = "Layanan pembuatan PIN tidak tersedia.") }
            return
        }
        val targetPreferences = pendingPreferences ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isPinSetupSubmitting = true, pinSetupError = null) }
            when (val result = repo.resetPinWithPassword(currentPassword, newPin)) {
                is RepositoryResult.Success -> {
                    runCatching { markPinConfirmedAction?.invoke() }
                    commitLocalPreferences(targetPreferences)
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(isPinSetupSubmitting = false, pinSetupError = result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isPinSetupSubmitting = false,
                            pinSetupError = "Gagal menyimpan PIN. Periksa koneksi.",
                        )
                    }
                }
            }
        }
    }

    fun submitVerifyExistingPinForScreenLock(pin: String) {
        if (!CredentialValidator.isValidPin(pin)) {
            _uiState.update {
                it.copy(
                    pinSetupError = "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka."
                )
            }
            return
        }
        val service = pinUnlockService
        if (service == null) {
            _uiState.update { it.copy(pinSetupError = "Layanan verifikasi PIN tidak tersedia.") }
            return
        }
        val targetPreferences = pendingPreferences ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isPinSetupSubmitting = true, pinSetupError = null) }
            when (val result = service.unlock(pin)) {
                is RepositoryResult.Success -> {
                    when (val unlockData = result.data) {
                        PinUnlockResult.Unlocked -> {
                            runCatching { markPinConfirmedAction?.invoke() }
                            commitLocalPreferences(targetPreferences)
                        }
                        is PinUnlockResult.Failed -> {
                            _uiState.update {
                                it.copy(isPinSetupSubmitting = false, pinSetupError = unlockData.message)
                            }
                        }
                        is PinUnlockResult.ForceLogout -> {
                            _uiState.update {
                                it.copy(isPinSetupSubmitting = false, pinSetupError = unlockData.message)
                            }
                        }
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(isPinSetupSubmitting = false, pinSetupError = result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isPinSetupSubmitting = false,
                            pinSetupError = "Verifikasi PIN gagal karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    private fun loadLocalPreferences() {
        viewModelScope.launch {
            _uiState.update { it.copy(error = null) }
            runCatching { localAppSettingsDataSource.getDevicePreferences(role = userRole) }
                .onSuccess { preferences ->
                    savedAutoLockMinutes = preferences.autoLockMinutes
                    id.dagara.app.ui.barcode.BarcodeFeedbackHelper.isSoundEnabled = preferences.scannerSoundFeedback
                    id.dagara.app.ui.barcode.BarcodeFeedbackHelper.isVibrateEnabled = preferences.scannerVibrateFeedback
                    val connType = when (preferences.printerConnectionType) {
                        "USB" -> PrinterConnectionType.USB
                        "SYSTEM" -> PrinterConnectionType.SYSTEM
                        else -> PrinterConnectionType.BLUETOOTH
                    }
                    val displayName = when (connType) {
                        PrinterConnectionType.BLUETOOTH -> preferences.printerBluetoothName.ifBlank { "Belum ada printer Bluetooth" }
                        PrinterConnectionType.USB -> "Printer USB OTG"
                        PrinterConnectionType.SYSTEM -> "Android Print Dialog"
                    }
                    _uiState.update {
                        it.copy(
                            printerSize = preferences.paperSize,
                            printerConnectionType = connType,
                            printerBluetoothAddress = preferences.printerBluetoothAddress,
                            printerBluetoothName = preferences.printerBluetoothName,
                            selectedPrinterName = displayName,
                            autoCutPaper = preferences.autoCutPaper,
                            openCashDrawer = preferences.openCashDrawer,
                            cashTolerance = normalizeLegacyCashToleranceInput(preferences.cashTolerance),
                            autoLockMinutes = preferences.autoLockMinutes.toString(),
                            ownerBiometricUnlock = isOwnerRole && preferences.ownerBiometricUnlock && preferences.autoLockMinutes > 0,
                            autoPrintReceipt = preferences.autoPrintReceipt,
                            scannerSoundFeedback = preferences.scannerSoundFeedback,
                            scannerVibrateFeedback = preferences.scannerVibrateFeedback
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(error = "Preferensi perangkat gagal dimuat.") }
                }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    fun dismissReassignWarning() {
        _uiState.update { it.copy(reassignWarningMessage = null) }
    }

    fun onTerminalCodeInputChanged(value: String) {
        val digits = value.filter(Char::isDigit).take(2)
        _uiState.update { it.copy(terminalCodeInput = digits, error = null) }
    }

    fun onTerminalLabelInputChanged(value: String) {
        _uiState.update { it.copy(terminalLabelInput = value.take(60), error = null) }
    }

    fun syncTerminalStatus() {
        loadTerminalStatus(syncRemote = true, showSuccessMessage = true)
    }

    private fun loadTerminalStatus(
        syncRemote: Boolean,
        showSuccessMessage: Boolean = false,
    ) {
        val manager = terminalReceiptSequenceManager ?: return
        viewModelScope.launch {
            val cached = runCatching { manager.getCachedTerminalConfig() }.getOrNull()
            _uiState.update {
                it.copy(
                    deviceId = manager.getDeviceId(),
                    terminalCode = cached?.terminalCode,
                    terminalLabel = cached?.label,
                    terminalSyncedAtMillis = cached?.syncedAtMillis,
                    isTerminalSyncing = syncRemote,
                )
            }
            if (!syncRemote) return@launch

            val result = runCatching {
                val syncResult = manager.syncFromServer()
                val refreshed = runCatching { manager.getCachedTerminalConfig() }.getOrNull()
                val allTerminals = when (val repoRes = runCatching { terminalRepository?.getTerminals() }.getOrNull()) {
                    is RepositoryResult.Success -> repoRes.data
                    else -> when (val listRes = runCatching { manager.listAllTerminals() }.getOrNull()) {
                        is TerminalActionResult.Success -> listRes.data
                        else -> _uiState.value.registeredTerminals
                    }
                }
                Triple(syncResult, refreshed, allTerminals)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { state ->
                    state.copy(
                        isTerminalSyncing = false,
                        error = if (showSuccessMessage) {
                            err.message ?: "Status terminal gagal dimuat."
                        } else {
                            state.error
                        },
                    )
                }
            }.getOrNull() ?: return@launch

            val (syncResult, refreshed, allTerminals) = result
            val nextFreeCode = ReceiptNumberFormatter.nextAvailableTerminalCode(
                allTerminals.map { it.terminalCode }.toSet()
            )
            _uiState.update { state ->
                val resolvedCodeInput = if (refreshed?.terminalCode == null && state.terminalCodeInput.isBlank()) {
                    nextFreeCode.orEmpty()
                } else {
                    state.terminalCodeInput
                }
                when (syncResult) {
                    is TerminalSyncResult.Synced -> state.copy(
                        deviceId = manager.getDeviceId(),
                        terminalCode = syncResult.terminal.terminalCode,
                        terminalLabel = syncResult.terminal.label,
                        terminalSyncedAtMillis = refreshed?.syncedAtMillis,
                        isTerminalSyncing = false,
                        registeredTerminals = allTerminals,
                        terminalCodeInput = resolvedCodeInput,
                        message = if (showSuccessMessage) {
                            "Status terminal disinkronkan: Kode ${syncResult.terminal.terminalCode} (urutan terakhir: ${syncResult.effectiveLocalSequence})."
                        } else {
                            state.message
                        },
                        error = if (showSuccessMessage) null else state.error,
                    )
                    is TerminalSyncResult.Unregistered -> state.copy(
                        deviceId = manager.getDeviceId(),
                        terminalCode = null,
                        terminalLabel = null,
                        terminalSyncedAtMillis = refreshed?.syncedAtMillis,
                        isTerminalSyncing = false,
                        registeredTerminals = allTerminals,
                        terminalCodeInput = resolvedCodeInput,
                        message = if (showSuccessMessage) syncResult.message else state.message,
                        error = if (showSuccessMessage) null else state.error,
                    )
                    is TerminalSyncResult.Inactive -> state.copy(
                        deviceId = manager.getDeviceId(),
                        terminalCode = refreshed?.terminalCode,
                        terminalLabel = refreshed?.label,
                        terminalSyncedAtMillis = refreshed?.syncedAtMillis,
                        isTerminalSyncing = false,
                        registeredTerminals = allTerminals,
                        terminalCodeInput = resolvedCodeInput,
                        error = syncResult.message,
                    )
                    is TerminalSyncResult.Failed -> state.copy(
                        deviceId = manager.getDeviceId(),
                        terminalCode = refreshed?.terminalCode,
                        terminalLabel = refreshed?.label,
                        terminalSyncedAtMillis = refreshed?.syncedAtMillis,
                        isTerminalSyncing = false,
                        registeredTerminals = allTerminals,
                        terminalCodeInput = resolvedCodeInput,
                        error = if (showSuccessMessage) syncResult.message else state.error,
                    )
                }
            }
        }
    }

    fun registerTerminal() {
        val manager = terminalReceiptSequenceManager ?: return
        val rawCode = _uiState.value.terminalCodeInput.trim()
        val paddedCode = if (rawCode.length == 1 && rawCode[0].isDigit()) "0$rawCode" else rawCode
        if (!ReceiptNumberFormatter.isValidTerminalCode(paddedCode)) {
            _uiState.update {
                it.copy(error = "Kode terminal harus 2 digit angka antara 01 dan 99.", message = null)
            }
            return
        }
        val label = _uiState.value.terminalLabelInput.trim().takeIf(String::isNotBlank)
        viewModelScope.launch {
            _uiState.update { it.copy(isTerminalSubmitting = true, error = null, message = null) }
            when (val result = manager.registerTerminal(paddedCode, label)) {
                is TerminalActionResult.Success -> {
                    val refreshed = runCatching { manager.getCachedTerminalConfig() }.getOrNull()
                    val list = (manager.listAllTerminals() as? TerminalActionResult.Success)?.data
                        ?: _uiState.value.registeredTerminals
                    _uiState.update {
                        it.copy(
                            isTerminalSubmitting = false,
                            terminalCode = result.data.terminalCode,
                            terminalLabel = result.data.label,
                            terminalSyncedAtMillis = refreshed?.syncedAtMillis,
                            terminalCodeInput = result.data.terminalCode,
                            terminalLabelInput = result.data.label.orEmpty(),
                            registeredTerminals = list,
                            message = "Perangkat berhasil didaftarkan ke kode terminal ${result.data.terminalCode}.",
                        )
                    }
                }
                is TerminalActionResult.Error -> {
                    _uiState.update {
                        it.copy(isTerminalSubmitting = false, error = result.message)
                    }
                }
            }
        }
    }

    fun reassignTerminal(targetCode: String, label: String?) {
        val manager = terminalReceiptSequenceManager ?: return
        val trimmed = targetCode.trim()
        val paddedCode = if (trimmed.length == 1 && trimmed[0].isDigit()) "0$trimmed" else trimmed
        if (!ReceiptNumberFormatter.isValidTerminalCode(paddedCode)) {
            _uiState.update {
                it.copy(error = "Kode terminal harus 2 digit angka antara 01 dan 99.", message = null)
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTerminalSubmitting = true, error = null, message = null) }
            when (val result = manager.reassignTerminal(paddedCode, label)) {
                is TerminalActionResult.Success -> {
                    val refreshed = runCatching { manager.getCachedTerminalConfig() }.getOrNull()
                    val list = (manager.listAllTerminals() as? TerminalActionResult.Success)?.data
                        ?: _uiState.value.registeredTerminals
                    val serverWarning = result.data.warning.trim().ifBlank {
                        "Kode terminal ${result.data.terminal.terminalCode} telah dipindahkan ke perangkat ini. Antrean offline pada perangkat lama akan ditolak server."
                    }
                    _uiState.update {
                        it.copy(
                            isTerminalSubmitting = false,
                            terminalCode = result.data.terminal.terminalCode,
                            terminalLabel = result.data.terminal.label,
                            terminalSyncedAtMillis = refreshed?.syncedAtMillis,
                            terminalCodeInput = result.data.terminal.terminalCode,
                            terminalLabelInput = result.data.terminal.label.orEmpty(),
                            registeredTerminals = list,
                            reassignWarningMessage = serverWarning,
                            message = "Kode terminal ${result.data.terminal.terminalCode} berhasil dipindahkan ke perangkat ini.",
                        )
                    }
                }
                is TerminalActionResult.Error -> {
                    _uiState.update {
                        it.copy(isTerminalSubmitting = false, error = result.message)
                    }
                }
            }
        }
    }

    fun createTerminal(code: String, label: String?) {
        val trimmedCode = code.trim()
        val paddedCode = if (trimmedCode.length == 1 && trimmedCode[0].isDigit()) "0$trimmedCode" else trimmedCode
        if (!ReceiptNumberFormatter.isValidTerminalCode(paddedCode)) {
            _uiState.update {
                it.copy(error = "Kode terminal harus 2 digit angka antara 01 dan 99.", message = null)
            }
            return
        }
        val cleanLabel = label?.trim()?.takeIf { it.isNotBlank() }
        val manager = terminalReceiptSequenceManager
        if (manager != null) {
            _uiState.update {
                it.copy(terminalCodeInput = paddedCode, terminalLabelInput = cleanLabel.orEmpty())
            }
            registerTerminal()
            return
        }
        val repo = terminalRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isTerminalSubmitting = true, error = null, message = null) }
            when (val res = repo.registerTerminal(paddedCode, cleanLabel)) {
                is RepositoryResult.Success -> {
                    val list = (repo.getTerminals() as? RepositoryResult.Success)?.data
                        ?: _uiState.value.registeredTerminals
                    _uiState.update {
                        it.copy(
                            isTerminalSubmitting = false,
                            terminalCode = res.data.terminalCode,
                            terminalLabel = res.data.label,
                            registeredTerminals = list,
                            message = "Perangkat berhasil didaftarkan ke kode terminal ${res.data.terminalCode}.",
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isTerminalSubmitting = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(isTerminalSubmitting = false, error = "Terminal gagal didaftarkan karena koneksi bermasalah.")
                    }
                }
            }
        }
    }

    fun renameTerminal(code: String, label: String) {
        val repo = terminalRepository ?: return
        val cleanLabel = label.trim()
        if (cleanLabel.isEmpty()) {
            _uiState.update { it.copy(error = "Nama terminal wajib diisi.", message = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTerminalSubmitting = true, error = null, message = null) }
            when (val res = repo.updateTerminal(terminalCode = code, label = cleanLabel)) {
                is RepositoryResult.Success -> {
                    val list = (repo.getTerminals() as? RepositoryResult.Success)?.data
                        ?: _uiState.value.registeredTerminals.map { item ->
                            if (item.terminalCode == code) res.data else item
                        }
                    _uiState.update { state ->
                        val updatedSelfLabel = if (state.terminalCode == code) res.data.label else state.terminalLabel
                        state.copy(
                            isTerminalSubmitting = false,
                            terminalLabel = updatedSelfLabel,
                            registeredTerminals = list,
                            message = "Nama terminal $code diperbarui.",
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isTerminalSubmitting = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(isTerminalSubmitting = false, error = "Nama terminal gagal diubah karena koneksi bermasalah.")
                    }
                }
            }
        }
    }

    fun setTerminalActive(code: String, isActive: Boolean) {
        val repo = terminalRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isTerminalSubmitting = true, error = null, message = null) }
            when (val res = repo.updateTerminal(terminalCode = code, isActive = isActive)) {
                is RepositoryResult.Success -> {
                    val list = (repo.getTerminals() as? RepositoryResult.Success)?.data
                        ?: _uiState.value.registeredTerminals.map { item ->
                            if (item.terminalCode == code) res.data else item
                        }
                    _uiState.update { state ->
                        state.copy(
                            isTerminalSubmitting = false,
                            registeredTerminals = list,
                            message = if (isActive) {
                                "Terminal $code berhasil diaktifkan."
                            } else {
                                "Terminal $code berhasil dinonaktifkan."
                            },
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isTerminalSubmitting = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(isTerminalSubmitting = false, error = "Status terminal gagal diubah karena koneksi bermasalah.")
                    }
                }
            }
        }
    }

    fun openTerminalDeviceHistory(code: String) {
        val repo = terminalRepository ?: return
        _uiState.update {
            it.copy(
                deviceHistoryTerminalCode = code,
                deviceHistoryItems = emptyList(),
                deviceHistoryPage = 1,
                deviceHistoryHasMore = false,
                isDeviceHistoryLoading = true,
                deviceHistoryError = null,
            )
        }
        viewModelScope.launch {
            when (val res = repo.getDeviceHistory(terminalCode = code, page = 1, limit = 20)) {
                is RepositoryResult.Success -> _uiState.update { state ->
                    if (state.deviceHistoryTerminalCode != code) state else state.copy(
                        deviceHistoryItems = res.data.items,
                        deviceHistoryPage = res.data.page,
                        deviceHistoryHasMore = res.data.hasMore,
                        isDeviceHistoryLoading = false,
                        deviceHistoryError = null,
                    )
                }
                is RepositoryResult.Error -> _uiState.update { state ->
                    if (state.deviceHistoryTerminalCode != code) state else state.copy(
                        isDeviceHistoryLoading = false,
                        deviceHistoryError = res.message,
                    )
                }
                is RepositoryResult.Exception -> _uiState.update { state ->
                    if (state.deviceHistoryTerminalCode != code) state else state.copy(
                        isDeviceHistoryLoading = false,
                        deviceHistoryError = "Gagal memuat riwayat perangkat karena koneksi bermasalah.",
                    )
                }
            }
        }
    }

    fun loadMoreTerminalDeviceHistory() {
        val repo = terminalRepository ?: return
        val current = _uiState.value
        val code = current.deviceHistoryTerminalCode ?: return
        if (current.isDeviceHistoryLoading || !current.deviceHistoryHasMore) return
        val nextPage = current.deviceHistoryPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isDeviceHistoryLoading = true, deviceHistoryError = null) }
            when (val res = repo.getDeviceHistory(terminalCode = code, page = nextPage, limit = 20)) {
                is RepositoryResult.Success -> _uiState.update { state ->
                    if (state.deviceHistoryTerminalCode != code) state else state.copy(
                        deviceHistoryItems = (state.deviceHistoryItems + res.data.items).distinctBy { it.id },
                        deviceHistoryPage = res.data.page,
                        deviceHistoryHasMore = res.data.hasMore,
                        isDeviceHistoryLoading = false,
                        deviceHistoryError = null,
                    )
                }
                is RepositoryResult.Error -> _uiState.update { state ->
                    if (state.deviceHistoryTerminalCode != code) state else state.copy(
                        isDeviceHistoryLoading = false,
                        deviceHistoryError = res.message,
                    )
                }
                is RepositoryResult.Exception -> _uiState.update { state ->
                    if (state.deviceHistoryTerminalCode != code) state else state.copy(
                        isDeviceHistoryLoading = false,
                        deviceHistoryError = "Gagal memuat halaman berikutnya karena koneksi bermasalah.",
                    )
                }
            }
        }
    }

    fun dismissTerminalDeviceHistory() {
        _uiState.update {
            it.copy(
                deviceHistoryTerminalCode = null,
                deviceHistoryItems = emptyList(),
                deviceHistoryPage = 1,
                deviceHistoryHasMore = false,
                isDeviceHistoryLoading = false,
                deviceHistoryError = null,
            )
        }
    }

    fun onStoreNameChanged(value: String) = _uiState.update { it.copy(storeName = value, error = null, fieldErrors = it.fieldErrors - "name") }
    fun onBranchLabelChanged(value: String) = _uiState.update { it.copy(branchLabel = value, error = null, fieldErrors = it.fieldErrors - "branchLabel") }
    fun onAddressChanged(value: String) = _uiState.update { it.copy(address = value, error = null, fieldErrors = it.fieldErrors - "address") }
    fun onPhoneChanged(value: String) = _uiState.update { it.copy(phone = value, error = null, fieldErrors = it.fieldErrors - "phone") }
    fun onReceiptHeaderChanged(value: String) = _uiState.update { it.copy(receiptHeader = value, error = null) }
    fun onReceiptFooterChanged(value: String) = _uiState.update { it.copy(receiptFooter = value, error = null) }

    fun uploadReceiptLogo(context: Context, uri: Uri) {
        if (_uiState.value.isUploadingLogo) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingLogo = true, error = null, message = null) }
            val (bytes, name) = withContext(Dispatchers.IO) {
                runCatching { readReceiptMediaUploadBytes(context, uri, ReceiptMediaKind.LOGO) }
                    .getOrElse { ByteArray(0) to null }
            }
            when (val result = storeSettingsRepository.uploadReceiptLogo(bytes, name)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUploadingLogo = false,
                            receiptLogoUrl = result.data.url ?: it.receiptLogoUrl,
                            receiptLogoFilePath = result.data.localFilePath ?: it.receiptLogoFilePath,
                            message = "Logo struk berhasil diunggah.",
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isUploadingLogo = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isUploadingLogo = false,
                            error = result.throwable.message ?: "Logo struk gagal diunggah karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun deleteReceiptLogo() {
        if (_uiState.value.isUploadingLogo) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingLogo = true, error = null, message = null) }
            when (val result = storeSettingsRepository.deleteReceiptLogo()) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUploadingLogo = false,
                            receiptLogoUrl = null,
                            receiptLogoFilePath = null,
                            message = "Logo struk berhasil dihapus.",
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isUploadingLogo = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isUploadingLogo = false,
                            error = result.throwable.message ?: "Logo struk gagal dihapus karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun onToggleShowLogoOnReceipt(show: Boolean) {
        if (_uiState.value.isUploadingLogo || _uiState.value.isSaving) return
        val previous = _uiState.value.showLogoOnReceipt
        _uiState.update { it.copy(showLogoOnReceipt = show, isUploadingLogo = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = storeSettingsRepository.setShowLogoOnReceipt(show)) {
                is RepositoryResult.Success -> applyStoreSettings(
                    result.data,
                    if (result.data.showLogoOnReceipt) "Logo akan ditampilkan di struk." else "Logo disembunyikan dari struk.",
                )
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(showLogoOnReceipt = previous, isUploadingLogo = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            showLogoOnReceipt = previous,
                            isUploadingLogo = false,
                            error = result.throwable.message ?: "Pengaturan logo struk gagal disimpan.",
                        )
                    }
                }
            }
        }
    }

    fun uploadQris(context: Context, uri: Uri) {
        if (_uiState.value.isUploadingQris) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingQris = true, error = null, message = null) }
            val (bytes, name) = withContext(Dispatchers.IO) {
                runCatching { readReceiptMediaUploadBytes(context, uri, ReceiptMediaKind.QRIS) }
                    .getOrElse { ByteArray(0) to null }
            }
            when (val result = storeSettingsRepository.uploadQris(bytes, name)) {
                is RepositoryResult.Success -> {
                    val warnings = result.data.warnings
                    _uiState.update {
                        it.copy(
                            isUploadingQris = false,
                            qrisUrl = result.data.url ?: it.qrisUrl,
                            qrisFilePath = result.data.localFilePath ?: it.qrisFilePath,
                            qrisWarnings = warnings,
                            message = if (warnings.any { w -> w.equals("QR_NOT_DETECTED", ignoreCase = true) }) {
                                "QRIS tersimpan, namun kode QR EMVCo tidak terdeteksi."
                            } else {
                                "Gambar QRIS statis berhasil diunggah."
                            },
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isUploadingQris = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isUploadingQris = false,
                            error = result.throwable.message ?: "Gambar QRIS gagal diunggah karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun deleteQris() {
        if (_uiState.value.isUploadingQris) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingQris = true, error = null, message = null) }
            when (val result = storeSettingsRepository.deleteQris()) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUploadingQris = false,
                            qrisUrl = null,
                            qrisFilePath = null,
                            qrisWarnings = emptyList(),
                            message = "Gambar QRIS statis berhasil dihapus.",
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isUploadingQris = false, error = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isUploadingQris = false,
                            error = result.throwable.message ?: "Gambar QRIS gagal dihapus karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun dismissQrisWarning() = _uiState.update { it.copy(qrisWarnings = emptyList()) }

    fun updateTenantName(newName: String) {
        if (_uiState.value.isUpdatingTenantName) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingTenantName = true, error = null, message = null) }
            when (val res = storeSettingsRepository.updateTenantProfile(newName)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUpdatingTenantName = false,
                            tenantName = res.data.name,
                            tenantCode = res.data.code.ifBlank { it.tenantCode },
                            timezone = res.data.timezone.ifBlank { it.timezone },
                            message = "Nama usaha berhasil diperbarui.",
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isUpdatingTenantName = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isUpdatingTenantName = false,
                            error = res.throwable.message ?: "Nama usaha gagal diperbarui karena koneksi bermasalah.",
                        )
                    }
                }
            }
        }
    }

    fun loadBankAccounts() {
        val repo = bankAccountRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBankAccountsLoading = true) }
            when (val res = repo.listBankAccounts()) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isBankAccountsLoading = false, bankAccounts = res.data) }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isBankAccountsLoading = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isBankAccountsLoading = false,
                            error = res.throwable.message ?: "Daftar rekening bank gagal dimuat.",
                        )
                    }
                }
            }
        }
    }

    fun createBankAccount(command: BankAccountUpsertCommand) {
        val repo = bankAccountRepository ?: return
        if (_uiState.value.isBankAccountsMutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBankAccountsMutating = true, error = null, message = null) }
            when (val res = repo.createBankAccount(command)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, message = "Rekening bank berhasil ditambahkan.") }
                    loadBankAccounts()
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isBankAccountsMutating = false,
                            error = res.throwable.message ?: "Rekening bank gagal ditambahkan.",
                        )
                    }
                }
            }
        }
    }

    fun updateBankAccount(id: String, command: BankAccountUpsertCommand) {
        val repo = bankAccountRepository ?: return
        if (_uiState.value.isBankAccountsMutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBankAccountsMutating = true, error = null, message = null) }
            when (val res = repo.updateBankAccount(id, command)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, message = "Rekening bank berhasil diperbarui.") }
                    loadBankAccounts()
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isBankAccountsMutating = false,
                            error = res.throwable.message ?: "Rekening bank gagal diperbarui.",
                        )
                    }
                }
            }
        }
    }

    fun toggleBankAccountShowOnReceipt(account: BankAccount, show: Boolean) {
        updateBankAccount(
            id = account.id,
            command = BankAccountUpsertCommand(
                outletId = account.outletId,
                bankName = account.bankName,
                accountNumber = account.accountNumber,
                accountHolder = account.accountHolder,
                showOnReceipt = show,
                sortOrder = account.sortOrder,
                isActive = account.isActive,
            ),
        )
    }

    fun moveBankAccount(index: Int, delta: Int) {
        val repo = bankAccountRepository ?: return
        val list = _uiState.value.bankAccounts
        val targetIndex = index + delta
        if (index !in list.indices || targetIndex !in list.indices || _uiState.value.isBankAccountsMutating) return
        val first = list[index]
        val second = list[targetIndex]
        viewModelScope.launch {
            _uiState.update { it.copy(isBankAccountsMutating = true, error = null, message = null) }
            when (val res = repo.swapSortOrder(first, second)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBankAccountsMutating = false,
                            bankAccounts = res.data,
                            message = "Urutan rekening bank diperbarui.",
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isBankAccountsMutating = false,
                            error = res.throwable.message ?: "Urutan rekening gagal diperbarui.",
                        )
                    }
                }
            }
        }
    }

    fun deleteBankAccount(id: String) {
        val repo = bankAccountRepository ?: return
        if (_uiState.value.isBankAccountsMutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBankAccountsMutating = true, error = null, message = null) }
            when (val res = repo.deleteBankAccount(id)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, message = "Rekening bank berhasil dihapus.") }
                    loadBankAccounts()
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isBankAccountsMutating = false, error = res.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isBankAccountsMutating = false,
                            error = res.throwable.message ?: "Rekening bank gagal dihapus.",
                        )
                    }
                }
            }
        }
    }
    fun onTaxEnabledChanged(value: Boolean) = _uiState.update { it.copy(taxEnabled = value, error = null) }
    fun onTaxRateChanged(value: String) = _uiState.update { it.copy(taxRateInput = value.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6), error = null, fieldErrors = it.fieldErrors - "taxRate") }
    fun onTaxModeChanged(value: String) = _uiState.update { it.copy(taxMode = value, error = null) }
    fun onTaxLabelChanged(value: String) = _uiState.update { it.copy(taxLabel = value.take(50), error = null, fieldErrors = it.fieldErrors - "taxLabel") }
    fun onStoreNpwpChanged(value: String) = _uiState.update { it.copy(storeNpwp = value.take(50), error = null, fieldErrors = it.fieldErrors - "npwp") }
    fun onCashierDiscountLimitChanged(value: String) = _uiState.update {
        it.copy(cashierDiscountLimitInput = value.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6), error = null, fieldErrors = it.fieldErrors - "cashierDiscountLimitPct")
    }
    fun onCashRoundingUnitChanged(value: Int) = _uiState.update { it.copy(cashRoundingUnit = value, error = null) }
    fun onCashRoundingRuleChanged(value: String) = _uiState.update { it.copy(cashRoundingRule = value, error = null) }
    fun onOfflinePinValidDaysChanged(value: String) = _uiState.update {
        it.copy(offlinePinValidDaysInput = value.filter(Char::isDigit).take(3), error = null, fieldErrors = it.fieldErrors - "offlinePinValidDays")
    }
    fun onManagerApprovalTtlChanged(value: String) = _uiState.update {
        it.copy(managerApprovalTtlInput = value.filter(Char::isDigit).take(4), error = null, fieldErrors = it.fieldErrors - "managerApprovalTtlMinutes")
    }
    fun onPrinterSizeChanged(value: String) = _uiState.update { it.copy(printerSize = value, error = null) }
    fun onCashToleranceChanged(value: String) = _uiState.update {
        it.copy(cashTolerance = sanitizeWholeRupiahInput(value), error = null)
    }
    fun onAutoLockMinutesChanged(value: String) {
        val digits = value.filter(Char::isDigit)
        _uiState.update {
            it.copy(
                autoLockMinutes = digits,
                ownerBiometricUnlock = if (digits == "0") false else it.ownerBiometricUnlock,
                error = null,
            )
        }
    }
    fun onOwnerBiometricUnlockChanged(value: Boolean) {
        _uiState.update {
            it.copy(
                ownerBiometricUnlock = value && isOwnerRole && it.autoLockMinutes != "0",
                error = null,
            )
        }
    }
    fun onAutoPrintReceiptChanged(value: Boolean) = _uiState.update { it.copy(autoPrintReceipt = value, error = null) }
    fun onScannerSoundFeedbackChanged(value: Boolean) = _uiState.update { it.copy(scannerSoundFeedback = value, error = null) }
    fun onScannerVibrateFeedbackChanged(value: Boolean) = _uiState.update { it.copy(scannerVibrateFeedback = value, error = null) }

    fun onPrinterConnectionTypeChanged(type: PrinterConnectionType) {
        _uiState.update {
            val displayName = when (type) {
                PrinterConnectionType.BLUETOOTH -> it.printerBluetoothName.ifBlank { "Belum ada printer Bluetooth" }
                PrinterConnectionType.USB -> "Printer USB OTG"
                PrinterConnectionType.SYSTEM -> "Android Print Dialog"
            }
            it.copy(
                printerConnectionType = type,
                selectedPrinterName = displayName,
                error = null
            )
        }
    }

    fun onPrinterDeviceSelected(device: PrinterDeviceItem) {
        _uiState.update {
            it.copy(
                printerBluetoothAddress = device.address,
                printerBluetoothName = device.name,
                selectedPrinterName = device.name,
                error = null
            )
        }
    }

    fun onAutoCutPaperChanged(value: Boolean) = _uiState.update { it.copy(autoCutPaper = value, error = null) }
    fun onOpenCashDrawerChanged(value: Boolean) = _uiState.update { it.copy(openCashDrawer = value, error = null) }

    fun scanPrinters(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningPrinters = true, error = null) }
            runCatching {
                thermalPrinterManager.getAvailablePrinters(context, _uiState.value.printerConnectionType)
            }.onSuccess { devices ->
                _uiState.update {
                    it.copy(
                        availablePrinters = devices,
                        isScanningPrinters = false,
                        message = if (devices.isEmpty()) "Tidak ada perangkat printer yang ditemukan." else "Ditemukan ${devices.size} perangkat."
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isScanningPrinters = false,
                        error = err.message ?: "Gagal memindai perangkat printer."
                    )
                }
            }
        }
    }

    fun testPrint(context: Context) {
        val state = _uiState.value
        if (state.printerConnectionType == PrinterConnectionType.SYSTEM) {
            if (launchAndroidPrintDialog(context, state.printerSize, state.storeName)) {
                onPrinterFrameworkOpened()
            } else {
                onPrinterFrameworkFailed()
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPrintingTest = true, error = null, message = null) }
            val store = StoreSettings(
                storeName = state.storeName,
                address = state.address,
                phone = state.phone,
                receiptHeader = state.receiptHeader,
                receiptFooter = state.receiptFooter,
                printerSize = state.printerSize
            )
            runCatching {
                thermalPrinterManager.printTestReceipt(context, store)
            }.onSuccess { result ->
                _uiState.update {
                    when (result) {
                        is PrinterResult.Success -> it.copy(
                            isPrintingTest = false,
                            message = "Struk uji coba berhasil dikirim ke printer!"
                        )
                        is PrinterResult.Error -> it.copy(
                            isPrintingTest = false,
                            error = result.message
                        )
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isPrintingTest = false,
                        error = err.message ?: "Gagal mencetak struk uji coba."
                    )
                }
            }
        }
    }

    fun testCashDrawer(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(error = null, message = null) }
            runCatching {
                thermalPrinterManager.testOpenCashDrawer(context)
            }.onSuccess { result ->
                _uiState.update {
                    when (result) {
                        is PrinterResult.Success -> it.copy(
                            message = "Perintah buka laci kasir berhasil dikirim!"
                        )
                        is PrinterResult.Error -> it.copy(
                            error = result.message
                        )
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        error = err.message ?: "Gagal mengirim perintah buka laci kasir."
                    )
                }
            }
        }
    }

    fun onPrinterFrameworkOpened() = _uiState.update {
        it.copy(
            selectedPrinterName = "Android Print Framework",
            message = "Dialog cetak Android dibuka. Pilih printer dari layanan cetak perangkat.",
            error = null
        )
    }

    fun onPrinterFrameworkFailed() = _uiState.update {
        it.copy(error = "Layanan cetak Android tidak tersedia pada perangkat ini.", message = null)
    }

    private suspend fun applyStoreSettings(settings: StoreSettings, message: String? = null) {
        runCatching { localAppSettingsDataSource.setCachedStoreConfig(settings) }
        val extras = runCatching { localAppSettingsDataSource.getReceiptIdentityExtras() }.getOrNull()
        val tenantId = tenantIdProvider() ?: runCatching { localAppSettingsDataSource.getActiveTenantId() }.getOrNull()
        val outletId = settings.outletId?.takeIf(String::isNotBlank) ?: extras?.outletId
        val logoFile = if (!outletId.isNullOrBlank()) {
            receiptMediaLocalCache?.getFile(tenantId, outletId, ReceiptMediaKind.LOGO)?.absolutePath
        } else null
        val qrisFile = if (!outletId.isNullOrBlank()) {
            receiptMediaLocalCache?.getFile(tenantId, outletId, ReceiptMediaKind.QRIS)?.absolutePath
        } else null
        val resolvedTenantCode = settings.tenantCode.ifBlank {
            runCatching { localAppSettingsDataSource.getActiveTenantCode().orEmpty() }.getOrDefault("")
        }
        val formattedRate = settings.taxRate.stripTrailingZeros().toPlainString()
        _uiState.update {
            it.copy(
                isLoading = false,
                isSaving = false,
                isUploadingLogo = false,
                isUploadingQris = false,
                error = null,
                fieldErrors = emptyMap(),
                message = message,
                storeName = settings.storeName,
                branchLabel = settings.branchLabel.orEmpty(),
                branchLabelLoaded = true,
                address = settings.address.orEmpty(),
                phone = settings.phone.orEmpty(),
                receiptHeader = settings.receiptHeader.orEmpty(),
                receiptFooter = settings.receiptFooter.orEmpty(),
                taxEnabled = settings.taxEnabled,
                taxRateInput = formattedRate,
                taxMode = settings.taxMode,
                taxLabel = settings.taxLabel,
                storeNpwp = settings.storeNpwp.orEmpty(),
                cashierDiscountLimitInput = settings.cashierDiscountLimitPercent.stripTrailingZeros().toPlainString(),
                cashRoundingUnit = settings.cashRoundingUnit,
                cashRoundingRule = settings.cashRoundingRule,
                tenantName = settings.tenantName.ifBlank { settings.storeName },
                tenantCode = resolvedTenantCode.ifBlank { it.tenantCode },
                outletCode = settings.outletCode,
                timezone = settings.timezone.ifBlank { "Asia/Jakarta" },
                offlinePinValidDaysInput = settings.offlinePinValidDays.toString(),
                managerApprovalTtlInput = settings.managerApprovalTtlMinutes?.toString().orEmpty(),
                baselineTaxEnabled = settings.taxEnabled,
                baselineTaxRateInput = formattedRate,
                baselineTaxMode = settings.taxMode,
                printerSize = it.printerSize,
                showLogoOnReceipt = settings.showLogoOnReceipt,
                receiptLogoUrl = if (extras != null) extras.receiptLogoUrl else it.receiptLogoUrl,
                receiptLogoFilePath = if (receiptMediaLocalCache != null) logoFile else it.receiptLogoFilePath,
                qrisUrl = if (extras != null) extras.qrisUrl else it.qrisUrl,
                qrisFilePath = if (receiptMediaLocalCache != null) qrisFile else it.qrisFilePath,
            )
        }
    }

    companion object {
        internal fun mapStoreFieldDetail(rawField: String): Pair<String, String>? =
            when (rawField.trim().lowercase(java.util.Locale.ROOT).replace("_", "")) {
                "name", "storename" -> "name" to "Nama toko"
                "branchlabel" -> "branchLabel" to "Label cabang"
                "address" -> "address" to "Alamat toko"
                "phone" -> "phone" to "Nomor telepon"
                "taxrate" -> "taxRate" to "Tarif pajak"
                "taxlabel" -> "taxLabel" to "Label pajak"
                "npwp", "storenpwp" -> "npwp" to "NPWP toko"
                "cashierdiscountlimitpct", "cashierdiscountlimitpercent" -> "cashierDiscountLimitPct" to "Batas diskon kasir"
                "offlinepinvaliddays" -> "offlinePinValidDays" to "Masa berlaku PIN offline"
                "managerapprovalttlminutes" -> "managerApprovalTtlMinutes" to "TTL persetujuan manajer"
                else -> null
            }

        fun factory(
            storeSettingsRepository: StoreSettingsRepository,
            localAppSettingsDataSource: LocalAppSettingsDataSource,
            loadRemoteSettings: Boolean = true,
            terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
            userRole: String? = null,
            pinUnlockService: PinUnlockService? = null,
            authRepository: AuthRepository? = null,
            idleLockTracker: IdleLockTracker? = null,
            isPinConfirmedProvider: (suspend () -> Boolean)? = null,
            markPinConfirmedAction: (suspend () -> Unit)? = null,
            terminalRepository: TerminalRepository? = null,
            receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
            tenantIdProvider: () -> String? = { null },
            bankAccountRepository: BankAccountRepository? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                SettingsViewModel(
                    storeSettingsRepository = storeSettingsRepository,
                    localAppSettingsDataSource = localAppSettingsDataSource,
                    loadRemoteSettings = loadRemoteSettings,
                    terminalReceiptSequenceManager = terminalReceiptSequenceManager,
                    userRole = userRole,
                    pinUnlockService = pinUnlockService,
                    authRepository = authRepository,
                    idleLockTracker = idleLockTracker,
                    isPinConfirmedProvider = isPinConfirmedProvider,
                    markPinConfirmedAction = markPinConfirmedAction,
                    terminalRepository = terminalRepository,
                    receiptMediaLocalCache = receiptMediaLocalCache,
                    tenantIdProvider = tenantIdProvider,
                    bankAccountRepository = bankAccountRepository,
                )
            }
        }
    }
}

data class SettingsPinLockDeps(
    val pinUnlockService: PinUnlockService? = null,
    val authRepository: AuthRepository? = null,
    val idleLockTracker: IdleLockTracker? = null,
    val isPinConfirmedProvider: (suspend () -> Boolean)? = null,
    val markPinConfirmedAction: (suspend () -> Unit)? = null,
)

internal data class DevicePreferencesValidation(
    val preferences: DevicePreferences? = null,
    val error: String? = null
)

internal fun validateDevicePreferences(
    paperSize: String,
    cashTolerance: String,
    autoLockMinutes: String,
    ownerBiometricUnlock: Boolean = false,
    printerConnectionType: String = "BLUETOOTH",
    printerBluetoothAddress: String = "",
    printerBluetoothName: String = "",
    autoCutPaper: Boolean = true,
    openCashDrawer: Boolean = false,
    scannerSoundFeedback: Boolean = true,
    scannerVibrateFeedback: Boolean = true,
): DevicePreferencesValidation {
    if (paperSize !in setOf("58mm", "80mm")) {
        return DevicePreferencesValidation(error = "Ukuran kertas harus 58mm atau 80mm.")
    }
    val tolerance = parseWholeRupiahInput(cashTolerance)
        ?: return DevicePreferencesValidation(error = "Toleransi selisih kas harus berupa rupiah bulat tanpa desimal.")
    if (tolerance < BigDecimal.ZERO) {
        return DevicePreferencesValidation(error = "Toleransi kas tidak boleh negatif.")
    }
    val lockMinutes = autoLockMinutes.toIntOrNull()
        ?.takeIf { it in AutoLockPolicy.ALLOWED_MINUTES }
        ?: return DevicePreferencesValidation(error = "Pilih durasi kunci otomatis: Mati, 1, 5, atau 15 menit.")
    return DevicePreferencesValidation(
        preferences = DevicePreferences(
            paperSize = paperSize,
            printerConnectionType = printerConnectionType,
            printerBluetoothAddress = printerBluetoothAddress,
            printerBluetoothName = printerBluetoothName,
            autoCutPaper = autoCutPaper,
            openCashDrawer = openCashDrawer,
            cashTolerance = tolerance.toWholeRupiahInputText(),
            autoLockMinutes = lockMinutes,
            ownerBiometricUnlock = ownerBiometricUnlock && lockMinutes > 0,
            scannerSoundFeedback = scannerSoundFeedback,
            scannerVibrateFeedback = scannerVibrateFeedback
        )
    )
}

internal fun normalizeLegacyCashToleranceInput(raw: String): String {
    val trimmed = raw.trim()
    parseWholeRupiahInput(trimmed)?.let { return it.toWholeRupiahInputText() }
    val decimal = trimmed.replace(',', '.').toBigDecimalOrNull() ?: return trimmed
    return decimal.setScale(0, RoundingMode.HALF_UP)
        .coerceAtLeast(BigDecimal.ZERO)
        .toWholeRupiahInputText()
}
