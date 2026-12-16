package id.dagara.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.OutletOption
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.OnboardingItemKey
import id.dagara.app.data.repository.v1.OnboardingRepository
import id.dagara.app.data.repository.v1.OnboardingStatus
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.repository.v1.TerminalRepository
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnboardingWizardStep(
    val stepNumber: Int,
    val title: String,
    val subtitle: String,
) {
    PROFILE_AND_TAX(
        stepNumber = 1,
        title = "Profil Usaha & Pajak",
        subtitle = "Atur nama usaha, pajak penjualan, dan pembulatan tunai.",
    ),
    OUTLET_AND_RECEIPT(
        stepNumber = 2,
        title = "Outlet & Struk",
        subtitle = "Lengkapi identitas toko di nota serta pengaturan logo/QRIS/rekening.",
    ),
    FIRST_CASHIER(
        stepNumber = 3,
        title = "Kasir Pertama",
        subtitle = "Buat akun kasir pertama agar karyawan bisa masuk ke POS.",
    ),
    FIRST_TERMINAL(
        stepNumber = 4,
        title = "Terminal Pertama",
        subtitle = "Tentukan perangkat kasir yang akan mencatat penjualan.",
    ),
}

enum class TerminalSetupChoice {
    NONE,
    THIS_PHONE,
    CASHIER_LATER,
}

data class OwnerOnboardingUiState(
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val currentStep: OnboardingWizardStep = OnboardingWizardStep.PROFILE_AND_TAX,
    val onboardingStatus: OnboardingStatus? = null,
    val error: String? = null,
    val message: String? = null,
    // Step 1: Profil usaha & pajak
    val baselineStoreSettings: StoreSettings? = null,
    val tenantNameInput: String = "",
    val baselineTenantName: String = "",
    val tenantCode: String = "",
    val timezone: String = "Asia/Jakarta",
    val taxEnabled: Boolean = false,
    val taxRateInput: String = "11",
    val taxMode: String = "EXCLUDE",
    val taxLabel: String = "PPN",
    val storeNpwp: String = "",
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST",
    // Step 2: Outlet & Struk
    val storeNameInput: String = "",
    val addressInput: String = "",
    val phoneInput: String = "",
    val receiptHeaderInput: String = "",
    val receiptFooterInput: String = "",
    // Step 3: Kasir pertama
    val outlets: List<OutletOption> = emptyList(),
    val selectedOutletId: String? = null,
    val cashierNameInput: String = "",
    val cashierUsernameInput: String = "",
    val cashierPasswordInput: String = "",
    val cashierPinInput: String = "",
    val cashierEmailInput: String = "",
    val cashierCreatedSuccess: Boolean = false,
    // Step 4: Terminal pertama
    val terminalChoice: TerminalSetupChoice = TerminalSetupChoice.NONE,
    val currentDeviceId: String = "",
    val existingTerminals: List<PosTerminalDto> = emptyList(),
    val thisDeviceTerminal: PosTerminalDto? = null,
    val nextAvailableTerminalCode: String = "",
    val terminalCodeInput: String = "",
    val terminalLabelInput: String = "",
    val terminalRegisteredSuccess: Boolean = false,
) {
    val hasTenantNameChanges: Boolean
        get() = tenantNameInput.trim() != baselineTenantName.trim()
}

class OwnerOnboardingViewModel(
    private val onboardingRepository: OnboardingRepository,
    private val storeSettingsRepository: StoreSettingsRepository,
    private val userRepository: UserRepository,
    private val terminalRepository: TerminalRepository,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
    private val tenantIdProvider: () -> String? = { null },
    private val deviceIdProvider: () -> String = { "" },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OwnerOnboardingUiState(currentDeviceId = deviceIdProvider())
    )
    val uiState: StateFlow<OwnerOnboardingUiState> = _uiState.asStateFlow()

    init {
        markSeen()
        loadInitialData()
    }

    private fun markSeen() {
        val tenantId = tenantIdProvider()?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val ds = localAppSettingsDataSource ?: return
        viewModelScope.launch {
            runCatching { ds.markOnboardingFullScreenSeen(tenantId) }
        }
    }

    fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val statusDeferred = async { onboardingRepository.getStatus() }
            val settingsDeferred = async { storeSettingsRepository.getStoreSettings() }
            val outletsDeferred = async { userRepository.getOutlets() }
            val terminalsDeferred = async { terminalRepository.getTerminals() }

            val status = (statusDeferred.await() as? RepositoryResult.Success)?.data
            val settings = (settingsDeferred.await() as? RepositoryResult.Success)?.data
            val outlets = (outletsDeferred.await() as? RepositoryResult.Success)?.data.orEmpty()
            val terminals = (terminalsDeferred.await() as? RepositoryResult.Success)?.data.orEmpty()

            val deviceId = deviceIdProvider().ifBlank {
                terminalReceiptSequenceManager?.getDeviceId().orEmpty()
            }
            val usedCodes = terminals.map { it.terminalCode.trim() }.toSet()
            val nextFreeCode = ReceiptNumberFormatter.nextAvailableTerminalCode(usedCodes).orEmpty()
            val matchedDeviceTerminal = if (deviceId.isNotBlank()) {
                terminals.firstOrNull { it.deviceId == deviceId }
            } else {
                null
            }

            _uiState.update { state ->
                val resolvedOutletId = state.selectedOutletId
                    ?: settings?.outletId
                    ?: outlets.firstOrNull()?.id
                state.copy(
                    isLoading = false,
                    onboardingStatus = status ?: state.onboardingStatus,
                    baselineStoreSettings = settings ?: state.baselineStoreSettings,
                    tenantNameInput = settings?.tenantName ?: state.tenantNameInput,
                    baselineTenantName = settings?.tenantName ?: state.baselineTenantName,
                    tenantCode = settings?.tenantCode ?: state.tenantCode,
                    timezone = settings?.timezone ?: state.timezone,
                    taxEnabled = settings?.taxEnabled ?: state.taxEnabled,
                    taxRateInput = settings?.taxRate?.stripTrailingZeros()?.toPlainString() ?: state.taxRateInput,
                    taxMode = settings?.taxMode ?: state.taxMode,
                    taxLabel = settings?.taxLabel ?: state.taxLabel,
                    storeNpwp = settings?.storeNpwp.orEmpty(),
                    cashRoundingUnit = settings?.cashRoundingUnit ?: state.cashRoundingUnit,
                    cashRoundingRule = settings?.cashRoundingRule ?: state.cashRoundingRule,
                    storeNameInput = settings?.storeName ?: state.storeNameInput,
                    addressInput = settings?.address.orEmpty(),
                    phoneInput = settings?.phone.orEmpty(),
                    receiptHeaderInput = settings?.receiptHeader.orEmpty(),
                    receiptFooterInput = settings?.receiptFooter.orEmpty(),
                    outlets = outlets,
                    selectedOutletId = resolvedOutletId,
                    cashierCreatedSuccess = status?.isDone(OnboardingItemKey.HAS_CASHIER) == true,
                    currentDeviceId = deviceId,
                    existingTerminals = terminals,
                    thisDeviceTerminal = matchedDeviceTerminal,
                    nextAvailableTerminalCode = nextFreeCode,
                    terminalCodeInput = if (state.terminalCodeInput.isBlank() || state.terminalCodeInput in usedCodes) {
                        nextFreeCode
                    } else {
                        state.terminalCodeInput
                    },
                )
            }
        }
    }

    fun refreshStatus() {
        viewModelScope.launch {
            val status = (onboardingRepository.getStatus() as? RepositoryResult.Success)?.data ?: return@launch
            _uiState.update { state ->
                state.copy(
                    onboardingStatus = status,
                    cashierCreatedSuccess = state.cashierCreatedSuccess || status.isDone(OnboardingItemKey.HAS_CASHIER),
                )
            }
        }
    }

    fun selectStep(step: OnboardingWizardStep) {
        _uiState.update { it.copy(currentStep = step, error = null, message = null) }
    }

    fun skipCurrentStep(onFinished: () -> Unit) {
        val current = _uiState.value.currentStep
        val next = OnboardingWizardStep.entries.getOrNull(current.ordinal + 1)
        if (next != null) {
            _uiState.update { it.copy(currentStep = next, error = null, message = null) }
        } else {
            onFinished()
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(error = null, message = null) }
    }

    // Step 1 bindings
    fun onTenantNameChanged(value: String) = _uiState.update { it.copy(tenantNameInput = value, error = null) }
    fun onTaxEnabledChanged(value: Boolean) = _uiState.update { it.copy(taxEnabled = value, error = null) }
    fun onTaxRateChanged(value: String) = _uiState.update { it.copy(taxRateInput = value, error = null) }
    fun onTaxModeChanged(value: String) = _uiState.update { it.copy(taxMode = value, error = null) }
    fun onTaxLabelChanged(value: String) = _uiState.update { it.copy(taxLabel = value, error = null) }
    fun onStoreNpwpChanged(value: String) = _uiState.update { it.copy(storeNpwp = value, error = null) }
    fun onCashRoundingUnitChanged(value: Int) = _uiState.update { it.copy(cashRoundingUnit = value, error = null) }
    fun onCashRoundingRuleChanged(value: String) = _uiState.update { it.copy(cashRoundingRule = value, error = null) }

    fun saveTenantName() {
        val cleaned = _uiState.value.tenantNameInput.trim()
        if (cleaned.isEmpty()) {
            _uiState.update { it.copy(error = "Nama usaha tidak boleh kosong.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, message = null) }
            when (val res = storeSettingsRepository.updateTenantProfile(cleaned)) {
                is RepositoryResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isSubmitting = false,
                            tenantNameInput = res.data.name,
                            baselineTenantName = res.data.name,
                            tenantCode = res.data.code,
                            timezone = res.data.timezone,
                            message = "Nama usaha berhasil diperbarui.",
                        )
                    }
                    refreshStatus()
                }
                is RepositoryResult.Error -> _uiState.update { it.copy(isSubmitting = false, error = res.message) }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isSubmitting = false, error = "Gagal menyimpan nama usaha karena koneksi bermasalah.")
                }
            }
        }
    }

    fun saveTaxAndAdvance() {
        val state = _uiState.value
        val base = state.baselineStoreSettings
        val parsedRate = state.taxRateInput.trim().replace(',', '.').toBigDecimalOrNull()
        if (state.taxEnabled && (parsedRate == null || parsedRate < BigDecimal.ZERO || parsedRate > BigDecimal("100"))) {
            _uiState.update { it.copy(error = "Tarif pajak harus antara 0% sampai 100%.") }
            return
        }
        val effectiveRate = parsedRate ?: base?.taxRate ?: BigDecimal("11.00")
        val resolvedOutletName = state.storeNameInput.trim().ifEmpty { base?.storeName?.ifBlank { state.baselineTenantName } ?: "Outlet Utama" }
        val command = UpdateStoreSettingsCommand(
            storeName = resolvedOutletName,
            address = base?.address,
            phone = base?.phone,
            receiptHeader = base?.receiptHeader,
            receiptFooter = base?.receiptFooter,
            printerSize = base?.printerSize ?: "58mm",
            cashierDiscountLimitPercent = base?.cashierDiscountLimitPercent ?: BigDecimal("10.00"),
            taxEnabled = state.taxEnabled,
            taxRate = effectiveRate,
            taxMode = state.taxMode,
            taxLabel = state.taxLabel.trim().ifEmpty { "PPN" },
            storeNpwp = state.storeNpwp.trim().takeIf { it.isNotEmpty() },
            cashRoundingUnit = state.cashRoundingUnit,
            cashRoundingRule = state.cashRoundingRule,
            offlinePinValidDays = base?.offlinePinValidDays ?: 7,
            managerApprovalTtlMinutes = base?.managerApprovalTtlMinutes,
            showLogoOnReceipt = base?.showLogoOnReceipt ?: false,
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, message = null) }
            when (val res = storeSettingsRepository.updateStoreSettings(command)) {
                is RepositoryResult.Success -> {
                    _uiState.update { s ->
                        s.copy(
                            isSubmitting = false,
                            baselineStoreSettings = res.data,
                            currentStep = OnboardingWizardStep.OUTLET_AND_RECEIPT,
                            message = "Pengaturan pajak & pembulatan disimpan.",
                        )
                    }
                    refreshStatus()
                }
                is RepositoryResult.Error -> _uiState.update { it.copy(isSubmitting = false, error = res.message) }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isSubmitting = false, error = "Gagal menyimpan pengaturan pajak karena koneksi bermasalah.")
                }
            }
        }
    }

    // Step 2 bindings
    fun onStoreNameChanged(value: String) = _uiState.update { it.copy(storeNameInput = value, error = null) }
    fun onAddressChanged(value: String) = _uiState.update { it.copy(addressInput = value, error = null) }
    fun onPhoneChanged(value: String) = _uiState.update { it.copy(phoneInput = value, error = null) }
    fun onReceiptHeaderChanged(value: String) = _uiState.update { it.copy(receiptHeaderInput = value, error = null) }
    fun onReceiptFooterChanged(value: String) = _uiState.update { it.copy(receiptFooterInput = value, error = null) }

    fun saveOutletAndAdvance() {
        val state = _uiState.value
        val cleanedStoreName = state.storeNameInput.trim()
        if (cleanedStoreName.isEmpty()) {
            _uiState.update { it.copy(error = "Nama outlet / toko pada struk wajib diisi.") }
            return
        }
        val base = state.baselineStoreSettings
        val command = UpdateStoreSettingsCommand(
            storeName = cleanedStoreName,
            address = state.addressInput.trim().takeIf { it.isNotEmpty() },
            phone = state.phoneInput.trim().takeIf { it.isNotEmpty() },
            receiptHeader = state.receiptHeaderInput.trim().takeIf { it.isNotEmpty() },
            receiptFooter = state.receiptFooterInput.trim().takeIf { it.isNotEmpty() },
            printerSize = base?.printerSize ?: "58mm",
            cashierDiscountLimitPercent = base?.cashierDiscountLimitPercent ?: BigDecimal("10.00"),
            taxEnabled = base?.taxEnabled ?: state.taxEnabled,
            taxRate = base?.taxRate ?: BigDecimal("11.00"),
            taxMode = base?.taxMode ?: state.taxMode,
            taxLabel = base?.taxLabel ?: state.taxLabel,
            storeNpwp = base?.storeNpwp,
            cashRoundingUnit = base?.cashRoundingUnit ?: state.cashRoundingUnit,
            cashRoundingRule = base?.cashRoundingRule ?: state.cashRoundingRule,
            offlinePinValidDays = base?.offlinePinValidDays ?: 7,
            managerApprovalTtlMinutes = base?.managerApprovalTtlMinutes,
            showLogoOnReceipt = base?.showLogoOnReceipt ?: false,
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, message = null) }
            when (val res = storeSettingsRepository.updateStoreSettings(command)) {
                is RepositoryResult.Success -> {
                    _uiState.update { s ->
                        s.copy(
                            isSubmitting = false,
                            baselineStoreSettings = res.data,
                            currentStep = OnboardingWizardStep.FIRST_CASHIER,
                            message = "Identitas outlet & struk disimpan.",
                        )
                    }
                    refreshStatus()
                }
                is RepositoryResult.Error -> _uiState.update { it.copy(isSubmitting = false, error = res.message) }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isSubmitting = false, error = "Gagal menyimpan data outlet karena koneksi bermasalah.")
                }
            }
        }
    }

    // Step 3 bindings
    fun onCashierNameChanged(value: String) = _uiState.update { it.copy(cashierNameInput = value, error = null) }
    fun onCashierUsernameChanged(value: String) = _uiState.update { it.copy(cashierUsernameInput = value, error = null) }
    fun onCashierPasswordChanged(value: String) = _uiState.update { it.copy(cashierPasswordInput = value, error = null) }
    fun onCashierPinChanged(value: String) = _uiState.update { it.copy(cashierPinInput = value, error = null) }
    fun onCashierEmailChanged(value: String) = _uiState.update { it.copy(cashierEmailInput = value, error = null) }
    fun onOutletSelected(outletId: String) = _uiState.update { it.copy(selectedOutletId = outletId, error = null) }

    fun createFirstCashierAndAdvance() {
        val state = _uiState.value
        val name = state.cashierNameInput.trim()
        val username = state.cashierUsernameInput.trim()
        val password = state.cashierPasswordInput
        val pin = state.cashierPinInput.trim()
        val email = state.cashierEmailInput.trim().takeIf { it.isNotEmpty() }

        when {
            name.isEmpty() -> {
                _uiState.update { it.copy(error = "Nama kasir wajib diisi.") }
                return
            }
            username.length < 3 -> {
                _uiState.update { it.copy(error = "Username kasir minimal 3 karakter.") }
                return
            }
            else -> {
                CredentialValidator.validatePassword(password)?.let { msg ->
                    _uiState.update { it.copy(error = msg) }
                    return
                }
                CredentialValidator.validateNewPin(
                    pin = pin,
                    requiredMessage = "PIN wajib diisi.",
                    formatMessage = "PIN harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
                )?.let { msg ->
                    _uiState.update { it.copy(error = msg) }
                    return
                }
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, message = null) }
            val result = userRepository.createUser(
                CreateUserCommand(
                    name = name,
                    username = username,
                    password = password,
                    pin = pin,
                    email = email,
                    roleId = "KASIR",
                    outletId = state.selectedOutletId,
                )
            )
            when (result) {
                is RepositoryResult.Success -> {
                    // PIN and password must never persist in memory or settings
                    _uiState.update { s ->
                        s.copy(
                            isSubmitting = false,
                            cashierNameInput = "",
                            cashierUsernameInput = "",
                            cashierPasswordInput = "",
                            cashierPinInput = "",
                            cashierEmailInput = "",
                            cashierCreatedSuccess = true,
                            currentStep = OnboardingWizardStep.FIRST_TERMINAL,
                            message = "Akun kasir '${result.data.name}' berhasil dibuat.",
                        )
                    }
                    refreshStatus()
                }
                is RepositoryResult.Error -> _uiState.update { it.copy(isSubmitting = false, error = result.message) }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isSubmitting = false, error = "Gagal membuat akun kasir karena koneksi bermasalah.")
                }
            }
        }
    }

    // Step 4 bindings (NEVER assumes owner phone is POS — explicit 2 choices)
    fun selectTerminalSetupChoice(choice: TerminalSetupChoice) {
        _uiState.update { it.copy(terminalChoice = choice, error = null, message = null) }
    }

    fun onTerminalCodeInputChanged(value: String) {
        val digitsOnly = value.filter(Char::isDigit).take(2)
        _uiState.update { it.copy(terminalCodeInput = digitsOnly, error = null) }
    }

    fun onTerminalLabelInputChanged(value: String) {
        _uiState.update { it.copy(terminalLabelInput = value, error = null) }
    }

    fun registerThisDeviceAsTerminal(onFinished: () -> Unit) {
        val state = _uiState.value
        val code = state.terminalCodeInput.trim()
        if (!ReceiptNumberFormatter.isValidTerminalCode(code)) {
            _uiState.update { it.copy(error = "Kode terminal harus 2 digit angka antara 01 sampai 99.") }
            return
        }
        val label = state.terminalLabelInput.trim().takeIf { it.isNotEmpty() }
        val outletId = state.selectedOutletId ?: state.baselineStoreSettings?.outletId

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, message = null) }
            when (val res = terminalRepository.registerTerminal(code, label, outletId)) {
                is RepositoryResult.Success -> {
                    val created = res.data
                    localAppSettingsDataSource?.setTerminalConfig(
                        terminalCode = created.terminalCode,
                        label = created.label,
                        syncedAtMillis = System.currentTimeMillis(),
                    )
                    terminalReceiptSequenceManager?.syncFromServer()
                    val latestTerminals = (terminalRepository.getTerminals() as? RepositoryResult.Success)?.data
                        ?: (state.existingTerminals + created).distinctBy { it.terminalCode }.sortedBy { it.terminalCode }
                    val nextFree = ReceiptNumberFormatter.nextAvailableTerminalCode(
                        latestTerminals.map { it.terminalCode }.toSet()
                    ).orEmpty()
                    _uiState.update { s ->
                        s.copy(
                            isSubmitting = false,
                            existingTerminals = latestTerminals,
                            thisDeviceTerminal = created,
                            nextAvailableTerminalCode = nextFree,
                            terminalRegisteredSuccess = true,
                            message = "HP ini terdaftar sebagai Terminal ${created.terminalCode}.",
                        )
                    }
                    refreshStatus()
                    onFinished()
                }
                is RepositoryResult.Error -> {
                    val isCodeConflict = res.code.uppercase() == ApiErrorCodes.TERMINAL_CODE_TAKEN ||
                        res.httpStatus == 409
                    val refreshed = (terminalRepository.getTerminals() as? RepositoryResult.Success)?.data
                        ?: state.existingTerminals
                    val used = refreshed.map { it.terminalCode.trim() }.toSet()
                    val suggested = ReceiptNumberFormatter.nextAvailableTerminalCode(used).orEmpty()
                    val conflictMsg = when (res.code.uppercase()) {
                        ApiErrorCodes.TERMINAL_CODE_TAKEN ->
                            if (suggested.isNotBlank()) {
                                "Kode terminal $code sudah dipakai perangkat lain. Disarankan menggunakan kode $suggested."
                            } else {
                                res.message
                            }
                        ApiErrorCodes.TERMINAL_DEVICE_ALREADY_REGISTERED ->
                            "Perangkat ini sudah terdaftar aktif pada kode terminal lain."
                        else -> res.message
                    }
                    _uiState.update { s ->
                        s.copy(
                            isSubmitting = false,
                            existingTerminals = refreshed,
                            nextAvailableTerminalCode = suggested,
                            terminalCodeInput = if (isCodeConflict && suggested.isNotBlank()) suggested else s.terminalCodeInput,
                            error = conflictMsg,
                        )
                    }
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isSubmitting = false, error = "Gagal mendaftarkan terminal karena koneksi bermasalah.")
                }
            }
        }
    }

    companion object {
        fun factory(
            onboardingRepository: OnboardingRepository,
            storeSettingsRepository: StoreSettingsRepository,
            userRepository: UserRepository,
            terminalRepository: TerminalRepository,
            localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
            terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
            tenantIdProvider: () -> String? = { null },
            deviceIdProvider: () -> String = { "" },
        ) = viewModelFactory {
            OwnerOnboardingViewModel(
                onboardingRepository = onboardingRepository,
                storeSettingsRepository = storeSettingsRepository,
                userRepository = userRepository,
                terminalRepository = terminalRepository,
                localAppSettingsDataSource = localAppSettingsDataSource,
                terminalReceiptSequenceManager = terminalReceiptSequenceManager,
                tenantIdProvider = tenantIdProvider,
                deviceIdProvider = deviceIdProvider,
            )
        }
    }
}
