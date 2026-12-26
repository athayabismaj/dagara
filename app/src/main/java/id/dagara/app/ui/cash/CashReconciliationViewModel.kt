package id.dagara.app.ui.cash

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.data.repository.v1.CashMovementPolicy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.cashexpense.LocalCashExpenseResult
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.cash.ActiveShift
import id.dagara.app.data.cash.ActiveShiftFinder
import id.dagara.app.data.cash.OpenShiftResult
import id.dagara.app.data.cash.ShiftOpener
import id.dagara.app.data.cash.ShiftSendResult
import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.mapper.displaySessionNumber
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.local.receipt.TerminalSyncResult
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.OfflineSyncScheduler
import id.dagara.app.data.sync.SyncNowScheduleResult
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CashReconciliationViewModel(
    private val repository: CashReconciliationRepository,
    private val cashSessionLocalDataSource: CashSessionLocalDataSource? = null,
    private val localCashSessionService: LocalCashSessionService? = null,
    private val localCashExpenseService: LocalCashExpenseService? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val cashierUserId: String? = null,
    private val cashierNameFallback: String? = null,
    private val actorRole: String = "KASIR",
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val offlineSyncScheduler: OfflineSyncScheduler? = null,
    private val terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
    /** Kas masuk atau keluar sudah tercatat, uangnya lewat laci. */
    private val onCashMoved: () -> Unit = {},
    /** Mengirim pembukaan shift yang tersimpan di HP tanpa menunggu putaran sinkron. */
    private val sendShiftOpening: (suspend (shiftLocalId: Long) -> ShiftSendResult)? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        CashReconciliationUiState(
            isLoading = true,
            canOpenCashSession = AppAccessPolicy.canOpenCashSession(actorRole),
        )
    )
    val uiState: StateFlow<CashReconciliationUiState> = _uiState.asStateFlow()
    private var latestOfflineStatus = OfflineStatus()
    private var hasAmbiguousPettyCashSubmit = false
    private var loadCashJob: Job? = null
    private var hasCompletedInitialLoad = false
    private val activeShifts = ActiveShiftFinder(
        repository = repository,
        sessions = cashSessionLocalDataSource,
        sendOpening = sendShiftOpening,
        localTerminalCode = { terminalReceiptSequenceManager?.getCachedTerminalConfig()?.terminalCode },
        cashierName = resolveCashierNameFallback(),
    )
    private val shiftOpener = ShiftOpener(activeShifts, localCashSessionService, sendShiftOpening, ::terminalProblem)

    init {
        observeOfflineStatus()
        loadCash()
    }

    private fun observeOfflineStatus() {
        val repository = offlineStatusRepository ?: return
        viewModelScope.launch {
            repository.status.collect { status ->
                latestOfflineStatus = status
            }
        }
    }

    fun refreshOnResume() {
        if (!hasCompletedInitialLoad) return
        if (loadCashJob?.isActive == true) return
        loadCash()
    }

    fun loadCash(page: Int = _uiState.value.page) {
        loadCashJob?.cancel()
        loadCashJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }

                if (shouldUseLocalCashSession()) {
                    if (!restoreLocalOpenCashSessionIfAvailable(page)) {
                        val ageAlert = resolveOfflineSessionAgeAlert()
                        _uiState.update {
                            it.copy(
                                activeSession = null,
                                transactions = emptyList(),
                                cashMovements = emptyList(),
                                totalCashIn = BigDecimal.ZERO,
                                totalCashOut = BigDecimal.ZERO,
                                isLoading = false,
                                isSubmitting = false,
                                isUsingLocalActiveSession = false,
                                localCashSessionId = null,
                                localCashSessionSyncStatus = null,
                                offlineSessionAgeAlert = ageAlert,
                                message = if (it.canOpenCashSession) {
                                    "Mode kas lokal aktif. Buka sesi lokal untuk mulai transaksi offline."
                                } else {
                                    "Mode kas lokal aktif. Hanya kasir yang dapat membuka sesi kas."
                                }
                            )
                        }
                    }
                    return@launch
                }

                when (val found = activeShifts.find(resolveCashierUserId())) {
                    is ActiveShift.OnServer -> showServerShift(found, page)
                    is ActiveShift.OnPhone -> showLocalShift(found.session, page, SHIFT_NOT_SENT_MESSAGE)
                    ActiveShift.None -> showNoShift(page)
                    is ActiveShift.Unknown -> showLoadFailure(found.failure, page)
                }
            } finally {
                hasCompletedInitialLoad = true
            }
        }
    }

    private suspend fun showServerShift(shift: ActiveShift.OnServer, page: Int) {
        hasAmbiguousPettyCashSubmit = false
        val ageAlert = resolveOfflineSessionAgeAlert()
        val unsent = loadUnsentShiftData(shift.local?.localId)
        _uiState.update {
            it.copy(
                activeSession = shift.session,
                isUsingLocalActiveSession = false,
                unsentShiftData = unsent,
                localCashSessionId = shift.local?.localId,
                localCashSessionSyncStatus = null,
                offlineSessionAgeAlert = ageAlert,
                page = page,
                total = 0,
                totalPages = 1,
                transactions = emptyList(),
                cashMovements = emptyList()
            )
        }
        loadTransactionsForSession(shift.session.id, page)
    }

    private suspend fun showNoShift(page: Int) {
        hasAmbiguousPettyCashSubmit = false
        val ageAlert = resolveOfflineSessionAgeAlert()
        _uiState.update {
            it.copy(
                activeSession = null,
                isUsingLocalActiveSession = false,
                localCashSessionId = null,
                localCashSessionSyncStatus = null,
                offlineSessionAgeAlert = ageAlert,
                page = page,
                total = 0,
                totalPages = 1,
                transactions = emptyList(),
                cashMovements = emptyList(),
                totalCashIn = BigDecimal.ZERO,
                totalCashOut = BigDecimal.ZERO,
                isLoading = false,
            )
        }
    }

    private suspend fun showLoadFailure(failure: RepositoryResult<*>, page: Int) {
        val serverUnavailable = ServerUnavailabilityClassifier.isServerUnavailable(failure)
        if (serverUnavailable) {
            markBackendUnreachableAndSyncState()
            if (restoreLocalOpenCashSessionIfAvailable(page)) return
        }
        setLoadError(
            (failure as? RepositoryResult.Error)?.message ?: "Server kas tidak tersambung. Kas harian online belum dapat dimuat.",
            resolveOfflineSessionAgeAlert(),
        )
    }

    fun refresh() = loadCash(_uiState.value.page)

    fun previousPage() {
        val previous = (_uiState.value.page - 1).coerceAtLeast(1)
        if (previous != _uiState.value.page) loadCash(previous)
    }

    fun nextPage() {
        val state = _uiState.value
        val next = (state.page + 1).coerceAtMost(state.totalPages.coerceAtLeast(1))
        if (next != state.page) loadCash(next)
    }

    fun onOpeningCashChanged(value: String) {
        _uiState.update { it.copy(openingCashInput = sanitizeWholeRupiahInput(value), errorMessage = null) }
    }

    fun onClosingCashChanged(value: String) {
        _uiState.update { it.copy(closingCashInput = sanitizeWholeRupiahInput(value), errorMessage = null) }
    }

    fun onClosingNotesChanged(value: String) {
        _uiState.update { it.copy(closingNotesInput = value.limitChars(ServerTextLimit.SHIFT_NOTE), errorMessage = null) }
    }

    fun openSession() {
        if (!_uiState.value.canOpenCashSession) {
            return setActionError("Hanya kasir yang dapat membuka sesi kas.")
        }
        val startingCash = parseWholeRupiahInput(_uiState.value.openingCashInput)
            ?: return setActionError("Modal awal wajib diisi dengan angka valid.")
        if (startingCash < BigDecimal.ZERO) return setActionError("Modal awal tidak boleh kurang dari nol.")

        val cashierId = resolveCashierUserId() ?: return setActionError("Kasir sesi lokal belum valid.")
        if (!startSubmitting()) return

        viewModelScope.launch {
            when (val result = shiftOpener.open(cashierId, startingCash, isOffline = shouldUseLocalForMutation())) {
                is OpenShiftResult.OnServer -> {
                    val mirroredLocalId = mirrorRemoteSessionEntitySafely(result.session)?.localId
                    _uiState.update {
                        it.copy(
                            activeSession = result.session,
                            lastClosedSession = null,
                            openingCashInput = "",
                            isSubmitting = false,
                            isUsingLocalActiveSession = false,
                            localCashSessionId = mirroredLocalId,
                            localCashSessionSyncStatus = null,
                            message = "Shift dibuka."
                        )
                    }
                    loadCash(page = 1)
                }
                is OpenShiftResult.OnPhone -> {
                    if (result.isUnreachable) markBackendUnreachableAndSyncState()
                    _uiState.update { it.copy(lastClosedSession = null, openingCashInput = "") }
                    showLocalShift(result.session, page = 1, SHIFT_NOT_SENT_MESSAGE)
                    triggerAutoSyncAfterLocalSave()
                }
                is OpenShiftResult.Refused -> setActionError(result.message)
            }
        }
    }

    /** `false` bila kiriman lain masih berjalan. Ditandai sebelum dijalankan, jadi dua ketukan beruntun hanya mengirim sekali. */
    private fun startSubmitting(): Boolean {
        if (_uiState.value.isSubmitting) return false
        _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }
        return true
    }

    private suspend fun terminalProblem(): String? =
        when (val synced = runSuspendCatching { terminalReceiptSequenceManager?.syncFromServer() }.getOrNull()) {
            is TerminalSyncResult.Unregistered -> synced.message
            is TerminalSyncResult.Inactive -> synced.message
            else -> null
        }

    fun closeSession() {
        if (!_uiState.value.hasActiveSession) return setActionError("Tidak ada sesi kas aktif.")
        val closingCash = parseWholeRupiahInput(_uiState.value.closingCashInput)
            ?: return setActionError("Kas fisik akhir wajib diisi dengan angka valid.")
        if (closingCash < BigDecimal.ZERO) return setActionError("Kas fisik akhir tidak boleh kurang dari nol.")

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }

            if (_uiState.value.isUsingLocalActiveSession || shouldUseLocalCashSession()) {
                closeLocalSession(closingCash)
                return@launch
            }

            when (
                val result = repository.closeSession(
                    endingCashPhysical = closingCash,
                    notes = _uiState.value.closingNotesInput.trim().takeIf(String::isNotBlank)
                )
            ) {
                is RepositoryResult.Success -> {
                    val resolvedSession = if (result.data.userName.isNullOrBlank()) {
                        result.data.copy(userName = resolveCashierDisplayName())
                    } else {
                        result.data
                    }
                    mirrorRemoteSessionEntitySafely(resolvedSession)
                    _uiState.update {
                        it.copy(
                            activeSession = resolvedSession,
                            lastClosedSession = resolvedSession,
                            closingCashInput = "",
                            closingNotesInput = "",
                            isSubmitting = false,
                            isUsingLocalActiveSession = false,
                            localCashSessionId = null,
                            localCashSessionSyncStatus = null,
                            closeSessionSuccessEventId = it.closeSessionSuccessEventId + 1L,
                            message = "Sesi kas berhasil ditutup."
                        )
                    }
                    loadCash(page = 1)
                }

                is RepositoryResult.Error -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                        markBackendUnreachableAndSyncState()
                        closeLocalSession(closingCash)
                    } else {
                        setActionError(result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                        markBackendUnreachableAndSyncState()
                        closeLocalSession(closingCash)
                    } else {
                        setActionError(UserFacingErrorMapper.message())
                    }
                }
            }
        }
    }

    private suspend fun closeLocalSession(closingCash: BigDecimal) {
        val service = localCashSessionService ?: return setActionError("Service sesi kas lokal belum tersedia.")
        val localId = resolveLocalSessionId()
            ?: return setActionError("Sesi kas lokal belum valid.")

        when (
            val result = service.closeLocalSession(
                localId = localId,
                closingCash = closingCash,
                closingNote = _uiState.value.closingNotesInput
            )
        ) {
            is LocalCashSessionResult.Success -> {
                triggerAutoSyncAfterLocalSave()
                val movements = localCashExpenseService?.getLocalExpenses(localId).orEmpty()
                val sessionModel = result.session.toCashSession(
                    totalExpenses = movements.totalExpenses(),
                    totalCashIn = movements.totalCashIn(),
                    cashSales = service.getSessionSales(localId).cashSales,
                    userName = resolveCashierDisplayName(),
                )
                val ageAlert = resolveOfflineSessionAgeAlert(result.session)
                _uiState.update {
                    it.copy(
                        activeSession = sessionModel,
                        lastClosedSession = sessionModel,
                        closingCashInput = "",
                        closingNotesInput = "",
                        isSubmitting = false,
                        isUsingLocalActiveSession = true,
                        localCashSessionId = result.session.localId,
                        localCashSessionSyncStatus = result.session.syncStatus.name,
                        offlineSessionAgeAlert = ageAlert,
                        closeSessionSuccessEventId = it.closeSessionSuccessEventId + 1L,
                        errorMessage = null,
                        message = "Sesi kas lokal berhasil ditutup. Belum tersinkron ke server."
                    )
                }
            }
            is LocalCashSessionResult.Failed -> setActionError(result.message)
        }
    }

    fun showExpenseDialog() {
        showPettyCashDialog(id.dagara.app.data.local.cashexpense.CashMovementType.CASH_OUT)
    }

    fun hideExpenseDialog() {
        hidePettyCashDialog()
    }

    fun onExpenseAmountChanged(value: String) {
        onPettyCashAmountChanged(value)
    }

    fun onExpenseDescriptionChanged(value: String) {
        onPettyCashDescriptionChanged(value)
    }

    fun addExpense() {
        addPettyCash()
    }

    fun showPettyCashDialog(type: id.dagara.app.data.local.cashexpense.CashMovementType = id.dagara.app.data.local.cashexpense.CashMovementType.CASH_OUT) {
        hasAmbiguousPettyCashSubmit = false
        _uiState.update {
            it.copy(
                isPettyCashDialogOpen = true,
                isExpenseDialogOpen = true,
                pettyCashType = type,
                pettyCashAmountInput = "",
                pettyCashCategoryInput = if (type == id.dagara.app.data.local.cashexpense.CashMovementType.CASH_IN) "Tambah Modal Kembalian" else "Bensin Armada",
                pettyCashDescriptionInput = "",
                errorMessage = null
            )
        }
    }

    fun hidePettyCashDialog() {
        hasAmbiguousPettyCashSubmit = false
        _uiState.update {
            it.copy(isPettyCashDialogOpen = false, isExpenseDialogOpen = false)
        }
    }

    fun onPettyCashTypeChanged(type: id.dagara.app.data.local.cashexpense.CashMovementType) {
        _uiState.update {
            it.copy(
                pettyCashType = type,
                pettyCashCategoryInput = if (type == id.dagara.app.data.local.cashexpense.CashMovementType.CASH_IN) "Tambah Modal Kembalian" else "Bensin Armada"
            )
        }
    }

    fun onPettyCashAmountChanged(value: String) {
        val sanitized = sanitizeWholeRupiahInput(value)
        _uiState.update {
            it.copy(
                pettyCashAmountInput = sanitized,
                expenseAmountInput = sanitized,
                errorMessage = null
            )
        }
    }

    fun onPettyCashCategoryChanged(category: String) {
        _uiState.update { it.copy(pettyCashCategoryInput = category.limitChars(ServerTextLimit.EXPENSE_CATEGORY), errorMessage = null) }
    }

    fun onPettyCashDescriptionChanged(description: String) {
        val limited = description.limitChars(ServerTextLimit.EXPENSE_DESCRIPTION)
        _uiState.update {
            it.copy(
                pettyCashDescriptionInput = limited,
                expenseDescriptionInput = limited,
                errorMessage = null
            )
        }
    }

    fun addPettyCash() {
        val state = _uiState.value
        val rawInput = state.pettyCashAmountInput.ifBlank { state.expenseAmountInput }
        val amount = parseWholeRupiahInput(rawInput)
            ?: return setActionError("Nominal wajib diisi dengan angka valid.")
        if (amount <= BigDecimal.ZERO) return setActionError("Nominal harus lebih besar dari nol.")
        val type = state.pettyCashType
        val cat = state.pettyCashCategoryInput.trim()
        val rawDesc = state.pettyCashDescriptionInput.ifBlank { state.expenseDescriptionInput }
        val desc = rawDesc.trim().ifBlank { cat }
        val actionLabel = if (type == id.dagara.app.data.local.cashexpense.CashMovementType.CASH_IN) "Kas masuk" else "Pengeluaran"

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }

            if (_uiState.value.isUsingLocalActiveSession || (!hasAmbiguousPettyCashSubmit && shouldUseLocalForMutation())) {
                addLocalCashMovement(type, amount, cat, desc)
                return@launch
            }

            when (val result = CashMovementPolicy.submitOnline(repository, type, amount, cat, desc)) {
                is RepositoryResult.Success -> {
                    hasAmbiguousPettyCashSubmit = false
                    onCashMoved()
                    _uiState.update {
                        it.copy(
                            isPettyCashDialogOpen = false,
                            isExpenseDialogOpen = false,
                            isSubmitting = false,
                            message = "$actionLabel berhasil dicatat."
                        )
                    }
                    loadCash(page = 1)
                }
                is RepositoryResult.Error -> {
                    if (ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(result)) {
                        hasAmbiguousPettyCashSubmit = false
                        markBackendUnreachableAndSyncState()
                        addLocalCashMovement(type, amount, cat, desc)
                    } else {
                        if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                            hasAmbiguousPettyCashSubmit = true
                            markBackendUnreachableAndSyncState()
                        }
                        setActionError(result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    if (ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(result)) {
                        hasAmbiguousPettyCashSubmit = false
                        markBackendUnreachableAndSyncState()
                        addLocalCashMovement(type, amount, cat, desc)
                    } else {
                        if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                            hasAmbiguousPettyCashSubmit = true
                            markBackendUnreachableAndSyncState()
                        }
                        setActionError(UserFacingErrorMapper.message(code = "CONNECTION_INTERRUPTED"))
                    }
                }
            }
        }
    }

    private suspend fun addLocalCashMovement(
        type: id.dagara.app.data.local.cashexpense.CashMovementType,
        amount: BigDecimal,
        category: String,
        description: String
    ) {
        val service = localCashExpenseService ?: return setActionError("Service mutasi kas lokal belum tersedia.")
        val localSessionId = resolveLocalSessionId()
            ?: return setActionError("Sesi kas lokal belum valid.")

        val actionLabel = if (type == id.dagara.app.data.local.cashexpense.CashMovementType.CASH_IN) "Kas masuk" else "Pengeluaran"
        when (
            val result = service.addLocalCashMovement(
                cashSessionLocalId = localSessionId,
                type = type,
                amount = amount,
                category = category,
                description = description
            )
        ) {
            is id.dagara.app.data.local.cashexpense.LocalCashExpenseResult.Success -> {
                onCashMoved()
                triggerAutoSyncAfterLocalSave()
                _uiState.update {
                    it.copy(
                        isPettyCashDialogOpen = false,
                        isExpenseDialogOpen = false,
                        pettyCashAmountInput = "",
                        pettyCashDescriptionInput = "",
                        expenseAmountInput = "",
                        expenseDescriptionInput = "",
                        isSubmitting = false,
                        message = "$actionLabel kas lokal berhasil dicatat."
                    )
                }
                loadCash(page = 1)
            }
            is id.dagara.app.data.local.cashexpense.LocalCashExpenseResult.Failed -> setActionError(result.message)
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(errorMessage = null, message = null) }
    }

    private suspend fun loadUnsentShiftData(localSessionId: Long?): UnsentShiftData {
        if (localSessionId == null) return UnsentShiftData()
        return unsentShiftData(
            sales = localCashSessionService?.getSessionSales(localSessionId)?.transactions.orEmpty(),
            expenses = localCashExpenseService?.getLocalExpenses(localSessionId).orEmpty(),
        )
    }

    private suspend fun loadTransactionsForSession(sessionId: String, page: Int) {
        val state = _uiState.value
        val txResult = repository.getTransactions(page = page, limit = state.limit, sessionId = sessionId)
        val exResult = repository.getExpenses(sessionId)
        val movements = if (exResult is RepositoryResult.Success) {
            exResult.data.map { it.toCashMovementItem() }.sortedByDescending { it.createdAt }
        } else {
            emptyList()
        }
        val computedCashIn = movements.filter { it.isCashIn }.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }
        val computedCashOut = movements.filter { !it.isCashIn }.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }

        if (txResult is RepositoryResult.Success) {
            _uiState.update {
                it.copy(
                    transactions = txResult.data.data,
                    cashMovements = movements,
                    totalCashIn = computedCashIn,
                    totalCashOut = if (exResult is RepositoryResult.Success) computedCashOut else it.totalCashOut,
                    page = txResult.data.page,
                    limit = txResult.data.limit,
                    total = txResult.data.total,
                    totalPages = txResult.data.totalPages.coerceAtLeast(1),
                    isLoading = false
                )
            }
        } else {
            if (exResult is RepositoryResult.Success) {
                _uiState.update {
                    it.copy(
                        cashMovements = movements,
                        totalCashIn = computedCashIn,
                        totalCashOut = computedCashOut,
                    )
                }
            }
            if (txResult is RepositoryResult.Error) {
                setLoadError(txResult.message)
            } else {
                setLoadError("Server kas tidak tersambung. Transaksi sesi online belum dapat dimuat.")
            }
        }
    }

    private fun setLoadError(
        message: String,
        offlineSessionAgeAlert: OfflineSessionAgeAlert? = _uiState.value.offlineSessionAgeAlert
    ) {
        _uiState.update {
            it.copy(
                isLoading = false,
                isSubmitting = false,
                offlineSessionAgeAlert = offlineSessionAgeAlert,
                errorMessage = message
            )
        }
    }

    private fun setActionError(message: String) {
        _uiState.update { it.copy(isSubmitting = false, errorMessage = message) }
    }

    private suspend fun findExistingOpenSessionForCashier(
        cashierId: String?,
    ): LocalCashSessionEntity? {
        val dataSource = cashSessionLocalDataSource ?: return null
        val effectiveCashierId = cashierId?.trim()?.takeIf(String::isNotBlank)
            ?: return null
        return runSuspendCatching {
            dataSource.getLatestOpenSession(effectiveCashierId)
                ?: resolveCashierNameFallback()?.let { fallbackCashierId ->
                    if (fallbackCashierId == effectiveCashierId) {
                        null
                    } else {
                        dataSource.getLatestOpenSession(fallbackCashierId)
                    }
                }
        }.getOrNull()
    }

    private suspend fun mirrorRemoteSessionEntitySafely(session: CashSession): LocalCashSessionEntity? {
        return runSuspendCatching {
            cashSessionLocalDataSource?.mirrorRemoteSession(session)
        }.getOrNull()
    }

    private suspend fun resolveLocalSessionId(): Long? {
        _uiState.value.localCashSessionId?.takeIf { it > 0L }?.let { return it }
        val activeId = _uiState.value.activeSession?.id?.trim()?.takeIf(String::isNotBlank)
        activeId?.removePrefix("LOCAL-")?.toLongOrNull()?.let { return it }
        if (activeId != null) {
            runCatching { cashSessionLocalDataSource?.getCachedCashSessionByServerId(activeId)?.localId }
                .getOrNull()
                ?.let { return it }
        }
        return findExistingOpenSessionForCashier(
            cashierId = resolveCashierUserId(),
        )?.localId
    }

    private suspend fun restoreLocalOpenCashSessionIfAvailable(
        page: Int,
    ): Boolean {
        val currentCashierUserId = resolveCashierUserId()
            ?: _uiState.value.activeSession?.userId?.takeIf(String::isNotBlank)
        val localSession = findExistingOpenSessionForCashier(
            cashierId = currentCashierUserId,
        ) ?: return false
        showLocalShift(localSession, page, "Sesi kas aktif dari data lokal.\nServer tidak tersambung. Transaksi akan disimpan lokal.")
        return true
    }

    private suspend fun showLocalShift(localSession: LocalCashSessionEntity, page: Int, message: String) {
        val localExpenses = localCashExpenseService?.getLocalExpenses(localSession.localId).orEmpty()
        val totalExpenses = localExpenses.totalExpenses()
        val totalCashIn = localExpenses.totalCashIn()
        val ageAlert = resolveOfflineSessionAgeAlert(localSession)
        val sales = localCashSessionService?.getSessionSales(localSession.localId)
        val activeSession = localSession.toCashSession(
            totalExpenses = totalExpenses,
            totalCashIn = totalCashIn,
            drawerChange = localSession.drawerChangeSinceServerCopy(sales, localExpenses),
            cashSales = sales?.cashSales ?: BigDecimal.ZERO,
            userName = resolveCashierDisplayName(),
        )
        val localTransactions = sales?.transactions.orEmpty().map { tx -> tx.toCashTransaction(activeSession.id) }.reversed()

        _uiState.update {
            it.copy(
                activeSession = activeSession,
                transactions = localTransactions,
                cashMovements = localExpenses
                    .sortedByDescending { expense -> expense.occurredAt }
                    .map { expense -> expense.toCashMovementItem() },
                totalCashIn = totalCashIn,
                totalCashOut = totalExpenses,
                page = page,
                total = localTransactions.size.toLong(),
                totalPages = 1,
                isLoading = false,
                isSubmitting = false,
                isUsingLocalActiveSession = true,
                localCashSales = sales?.cashSales ?: BigDecimal.ZERO,
                localCashSessionId = localSession.localId,
                localCashSessionSyncStatus = localSession.syncStatus.name,
                offlineSessionAgeAlert = ageAlert,
                errorMessage = null,
                message = message,
            )
        }
    }

    private suspend fun resolveOfflineSessionAgeAlert(
        activeLocalSession: LocalCashSessionEntity? = null
    ): OfflineSessionAgeAlert? {
        val now = clockMillis()
        val activeCashierId = resolveCashierUserId()
        val fallbackName = resolveCashierNameFallback()
        val activeAlert = activeLocalSession
            ?.takeIf {
                it.deletedAt == null &&
                    it.serverId.isNullOrBlank() &&
                    it.syncStatus.isUnsent
            }
            ?.let { OfflineSessionAgePolicy.evaluateOpenedAt(it.openedAt, nowMillis = now) }
        val unsyncedSessions = runSuspendCatching {
            cashSessionLocalDataSource?.getUnsyncedOfflineSessions().orEmpty()
        }.getOrDefault(emptyList()).filter { session ->
            activeCashierId != null && (
                session.cashierUserId == activeCashierId ||
                    (fallbackName != null && session.cashierUserId == fallbackName)
                )
        }
        val daoAlert = OfflineSessionAgePolicy.evaluateUnsyncedSessions(
            sessions = unsyncedSessions,
            nowMillis = now
        )
        return when {
            daoAlert == null -> activeAlert
            activeAlert == null -> daoAlert
            activeAlert.ageHours >= daoAlert.ageHours -> activeAlert
            else -> daoAlert
        }
    }

    private suspend fun shouldUseLocalCashSession(): Boolean {
        val repository = offlineStatusRepository ?: return false
        val status = latestOfflineStatus
        if (status.appDataMode == AppDataMode.OFFLINE_ONLY) return true
        if (!repository.isOnline()) return true

        return when (repository.currentBackendStatus()) {
            BackendStatus.CONNECTED -> {
                if (repository.isBackendHealthStale()) {
                    val refreshed = repository.refreshBackendHealth(force = false)
                    latestOfflineStatus = status.copy(
                        backendStatus = refreshed,
                        isServerReachable = refreshed == BackendStatus.CONNECTED,
                    )
                    refreshed != BackendStatus.CONNECTED
                } else {
                    false
                }
            }
            BackendStatus.UNREACHABLE -> true
            BackendStatus.UNKNOWN -> {
                val refreshed = repository.refreshBackendHealth(force = true)
                latestOfflineStatus = status.copy(
                    backendStatus = refreshed,
                    isServerReachable = refreshed == BackendStatus.CONNECTED,
                )
                refreshed != BackendStatus.CONNECTED
            }
        }
    }

    /**
     * Pre-flight check for cash mutations: trusts fresh UNREACHABLE without probing,
     * otherwise runs a quick /api/readiness probe so dead local forwards (e.g. adb reverse)
     * switch to the local path before sending the mutation request.
     */
    private suspend fun shouldUseLocalForMutation(forceProbe: Boolean = false): Boolean {
        val repository = offlineStatusRepository ?: return false
        val status = latestOfflineStatus
        if (status.appDataMode == AppDataMode.OFFLINE_ONLY) return true
        if (!repository.isOnline()) return true
        if (!forceProbe && repository.currentBackendStatus() == BackendStatus.UNREACHABLE && !repository.isBackendHealthStale()) {
            return true
        }
        val refreshed = repository.refreshBackendHealth(force = true)
        latestOfflineStatus = status.copy(
            backendStatus = refreshed,
            isServerReachable = refreshed == BackendStatus.CONNECTED,
        )
        return refreshed != BackendStatus.CONNECTED
    }

    private fun markBackendUnreachableAndSyncState() {
        offlineStatusRepository?.markBackendUnreachable()
        latestOfflineStatus = latestOfflineStatus.copy(
            backendStatus = if (latestOfflineStatus.isInternetOnline) BackendStatus.UNREACHABLE else BackendStatus.UNKNOWN,
            isServerReachable = false,
        )
    }

    private fun resolveCashierUserId(): String? {
        return cashierUserId
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: _uiState.value.activeSession?.userId?.takeIf(String::isNotBlank)
    }

    private suspend fun triggerAutoSyncAfterLocalSave() {
        val scheduler = offlineSyncScheduler ?: return
        if (scheduler.scheduleSyncNowIfConnected(includeFailed = false) != SyncNowScheduleResult.ENQUEUED) {
            scheduler.scheduleIfEnabled()
        }
    }

    private fun resolveCashierNameFallback(): String? {
        return cashierNameFallback
            ?.trim()
            ?.takeIf(String::isNotBlank)
    }

    private fun resolveCashierDisplayName(): String? {
        return resolveCashierNameFallback()
            ?: _uiState.value.activeSession?.userName?.trim()?.takeIf(String::isNotBlank)
    }

    companion object {
        private const val SHIFT_NOT_SENT_MESSAGE = "Shift dibuka dan sudah bisa berjualan.\nBelum terkirim ke server, dikirim sendiri saat tersambung."

        fun factory(
            repository: CashReconciliationRepository,
            cashSessionLocalDataSource: CashSessionLocalDataSource? = null,
            localCashSessionService: LocalCashSessionService? = null,
            localCashExpenseService: LocalCashExpenseService? = null,
            offlineStatusRepository: OfflineStatusRepository? = null,
            cashierUserId: String? = null,
            cashierNameFallback: String? = null,
            actorRole: String = "KASIR",
            clockMillis: () -> Long = { System.currentTimeMillis() },
            offlineSyncScheduler: OfflineSyncScheduler? = null,
            terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
            onCashMoved: () -> Unit = {},
            sendShiftOpening: (suspend (shiftLocalId: Long) -> ShiftSendResult)? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                CashReconciliationViewModel(
                    repository = repository,
                    cashSessionLocalDataSource = cashSessionLocalDataSource,
                    localCashSessionService = localCashSessionService,
                    localCashExpenseService = localCashExpenseService,
                    offlineStatusRepository = offlineStatusRepository,
                    cashierUserId = cashierUserId,
                    cashierNameFallback = cashierNameFallback,
                    actorRole = actorRole,
                    clockMillis = clockMillis,
                    offlineSyncScheduler = offlineSyncScheduler,
                    terminalReceiptSequenceManager = terminalReceiptSequenceManager,
                    onCashMoved = onCashMoved,
                    sendShiftOpening = sendShiftOpening,
                )
            }
        }
    }
}

private fun LocalCashSessionEntity.toCashSession(
    totalExpenses: BigDecimal = BigDecimal.ZERO,
    totalCashIn: BigDecimal = BigDecimal.ZERO,
    drawerChange: BigDecimal = BigDecimal.ZERO,
    cashSales: BigDecimal = BigDecimal.ZERO,
    userName: String? = null,
): CashSession {
    // drawerChange hanya diisi untuk sesi OPEN; expectedCash sesi CLOSED sudah memuatnya.
    val openingCash = startingCash.toBigDecimal()
    val systemCash = (expectedCash?.toBigDecimal() ?: openingCash).add(drawerChange)
    // HP bisa tidak punya semua penjualan online shift ini; rincian hanya dipakai bila jumlahnya cocok.
    val breakdownTotal = openingCash.add(cashSales).add(totalCashIn).subtract(totalExpenses)
    return CashSession(
        id = serverId ?: "LOCAL-$localId",
        userId = cashierUserId,
        userName = userName?.trim()?.takeIf(String::isNotBlank),
        openedAt = openedAt.toOffsetDateTimeString(),
        closedAt = closedAt?.toOffsetDateTimeString(),
        openingCash = openingCash,
        closingCash = actualCash?.toBigDecimal(),
        systemCash = systemCash,
        difference = difference?.toBigDecimal(),
        totalExpenses = totalExpenses,
        totalCashIn = totalCashIn,
        notes = closingNote?.takeIf(String::isNotBlank) ?: openingNote,
        status = status,
        sessionNumber = displaySessionNumber(),
        totalCashSales = cashSales,
        hasCashBreakdown = breakdownTotal.compareTo(systemCash) == 0,
        // Shift yang sudah dikenal server bisa punya penjualan online, dan itu tidak tersimpan di HP ini.
        isEstimate = !serverId.isNullOrBlank(),
    )
}

internal fun List<LocalCashExpenseEntity>.totalExpenses(): BigDecimal {
    return filter { !it.category.orEmpty().startsWith("CASH_IN", ignoreCase = true) && !it.category.orEmpty().startsWith("KAS_MASUK", ignoreCase = true) }
        .fold(BigDecimal.ZERO) { acc, expense -> acc.add(expense.amount.toBigDecimal()) }
}

internal fun List<LocalCashExpenseEntity>.totalCashIn(): BigDecimal {
    return filter { it.category.orEmpty().startsWith("CASH_IN", ignoreCase = true) || it.category.orEmpty().startsWith("KAS_MASUK", ignoreCase = true) }
        .fold(BigDecimal.ZERO) { acc, expense -> acc.add(expense.amount.toBigDecimal()) }
}

private fun LocalCashExpenseEntity.toCashMovementItem(): CashMovementItem {
    val parsed = parseCashMovementDisplay(
        rawDescription = description,
        rawCategory = category,
    )
    return CashMovementItem(
        id = serverId ?: (if (parsed.isCashIn) "LOCAL-CASHIN-$localId" else "LOCAL-EXPENSE-$localId"),
        title = parsed.title,
        categoryLabel = parsed.categoryLabel,
        isCashIn = parsed.isCashIn,
        amount = amount.toBigDecimal(),
        createdAt = occurredAt.toOffsetDateTimeString(),
        isPendingSync = syncStatus.isUnsent,
    )
}

private fun id.dagara.app.data.model.CashExpense.toCashMovementItem(): CashMovementItem {
    val parsed = parseCashMovementDisplay(
        rawDescription = description,
        rawCategory = null,
    )
    return CashMovementItem(
        id = id,
        title = parsed.title,
        categoryLabel = parsed.categoryLabel,
        isCashIn = parsed.isCashIn,
        amount = amount,
        createdAt = createdAt,
        isPendingSync = false,
    )
}

internal data class ParsedCashMovementDisplay(
    val isCashIn: Boolean,
    val title: String,
    val categoryLabel: String?,
)

private val CASH_MOVEMENT_PREFIX_REGEX = Regex("^(KAS\\s*MASUK|KAS_MASUK|CASH_IN|CASH_OUT)\\s*:\\s*", RegexOption.IGNORE_CASE)

private fun isCashInText(text: String?): Boolean {
    val normalized = text.orEmpty().trim()
    return normalized.startsWith("CASH_IN", ignoreCase = true) ||
        normalized.startsWith("KAS_MASUK", ignoreCase = true) ||
        normalized.startsWith("KAS MASUK", ignoreCase = true)
}

internal fun parseCashMovementDisplay(
    rawDescription: String?,
    rawCategory: String?,
): ParsedCashMovementDisplay {
    val isCashIn = isCashInText(rawCategory) || isCashInText(rawDescription)
    val strippedDescription = rawDescription.orEmpty()
        .trim()
        .replace(CASH_MOVEMENT_PREFIX_REGEX, "")
        .trim()
    val strippedCategory = rawCategory.orEmpty()
        .trim()
        .replace(CASH_MOVEMENT_PREFIX_REGEX, "")
        .trim()
        .takeIf { it.isNotBlank() }

    val (resolvedTitle, resolvedCategory) = if (strippedCategory != null) {
        val title = strippedDescription.ifBlank { strippedCategory }
        val category = strippedCategory.takeUnless { it.equals(title, ignoreCase = true) }
        title to category
    } else {
        extractTrailingCategory(strippedDescription)
    }

    val fallbackTitle = if (isCashIn) "Kas Masuk" else "Kas Keluar"
    return ParsedCashMovementDisplay(
        isCashIn = isCashIn,
        title = resolvedTitle.ifBlank { fallbackTitle },
        categoryLabel = resolvedCategory,
    )
}

private fun extractTrailingCategory(description: String): Pair<String, String?> {
    if (description.endsWith(")")) {
        val openIndex = description.lastIndexOf(" (")
        if (openIndex > 0) {
            val base = description.substring(0, openIndex).trim()
            val innerCategory = description.substring(openIndex + 2, description.length - 1).trim()
            if (base.isNotBlank() && innerCategory.isNotBlank()) {
                val category = innerCategory.takeUnless { it.equals(base, ignoreCase = true) }
                return base to category
            }
        }
    }
    return description to null
}

private fun Long.toOffsetDateTimeString(): String {
    return Instant.ofEpochMilli(this)
        .atZone(ZoneId.of("Asia/Jakarta"))
        .toOffsetDateTime()
        .toString()
}
