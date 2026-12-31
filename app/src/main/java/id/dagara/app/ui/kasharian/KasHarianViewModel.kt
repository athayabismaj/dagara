package id.dagara.app.ui.kasharian

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.getAllUsers
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

/**
 * ViewModel halaman Kas harian bertab Shift | Pengeluaran.
 *
 * - Memuat seluruh halaman periode (maks 10 halaman / 1000 item per periode agar angka "Tampilkan N"
 *   hanya dipakai bila daftar periode itu benar-benar termuat penuh `isFullyLoaded`).
 * - Mengambil daftar kasir aktif & nonaktif dari `UserRepository` (`members?role=KASIR`) bila tersedia.
 * - Mendukung Tutup paksa shift lewat endpoint `forceCloseSession` yang sudah ada.
 */
class KasHarianViewModel(
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val userRepository: UserRepository? = null,
    initialTab: KasHarianTab? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private val startTab = initialTab ?: KasHarianTabMemory.lastTab

    private val _uiState = MutableStateFlow(
        KasHarianUiState(
            activeTab = startTab,
            today = todayProvider(),
            shiftFilter = ShiftFilterState(
                startDate = todayProvider().withDayOfMonth(1),
                endDate = todayProvider(),
            ),
            expenseFilter = ExpenseFilterState(
                startDate = todayProvider().withDayOfMonth(1),
                endDate = todayProvider(),
            ),
        )
    )
    val uiState: StateFlow<KasHarianUiState> = _uiState.asStateFlow()

    private var shiftJob: Job? = null
    private var expenseJob: Job? = null
    private var cashiersJob: Job? = null
    private var shiftDetailJob: Job? = null

    private var shiftsLoaded = false
    private var expensesLoaded = false

    private var shiftGen = 0L
    private var expenseGen = 0L
    private var cashiersGen = 0L

    init {
        KasHarianTabMemory.lastTab = startTab
        when (startTab) {
            KasHarianTab.SHIFT -> loadShifts()
            KasHarianTab.PENGELUARAN -> loadExpenses()
        }
        loadCashiers()
    }

    fun selectTab(tab: KasHarianTab) {
        KasHarianTabMemory.lastTab = tab
        _uiState.update { it.copy(activeTab = tab) }
        when (tab) {
            KasHarianTab.SHIFT -> if (!shiftsLoaded && shiftJob?.isActive != true) loadShifts()
            KasHarianTab.PENGELUARAN -> if (!expensesLoaded && expenseJob?.isActive != true) loadExpenses()
        }
    }

    fun openSearch() {
        _uiState.update { it.copy(searchOpen = true) }
    }

    fun closeSearch() {
        _uiState.update { it.copy(searchOpen = false, query = "") }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun refresh() {
        when (_uiState.value.activeTab) {
            KasHarianTab.SHIFT -> {
                invalidateExpenses()
                loadShifts()
            }
            KasHarianTab.PENGELUARAN -> {
                invalidateShifts()
                loadExpenses()
            }
        }
        loadCashiers()
    }

    private fun invalidateShifts() {
        shiftJob?.cancel()
        ++shiftGen
        shiftsLoaded = false
        _uiState.update { it.copy(shiftLoading = false) }
    }

    private fun invalidateExpenses() {
        expenseJob?.cancel()
        ++expenseGen
        expensesLoaded = false
        _uiState.update { it.copy(expenseLoading = false) }
    }

    fun applyShiftFilter(newFilter: ShiftFilterState) {
        val old = _uiState.value.shiftFilter
        val periodChanged = old.period != newFilter.period ||
            old.startDate != newFilter.startDate ||
            old.endDate != newFilter.endDate
        _uiState.update { it.copy(shiftFilter = newFilter) }
        if (periodChanged || !shiftsLoaded) {
            loadShifts()
        }
    }

    fun applyExpenseFilter(newFilter: ExpenseFilterState) {
        val old = _uiState.value.expenseFilter
        val periodChanged = old.period != newFilter.period ||
            old.startDate != newFilter.startDate ||
            old.endDate != newFilter.endDate ||
            old.sessionId != newFilter.sessionId
        _uiState.update { it.copy(expenseFilter = newFilter) }
        if (periodChanged || !expensesLoaded) {
            loadExpenses()
        }
    }

    fun resetShiftFilter() {
        val today = todayProvider()
        val def = ShiftFilterState(startDate = today.withDayOfMonth(1), endDate = today)
        applyShiftFilter(def)
    }

    fun resetExpenseFilter() {
        val today = todayProvider()
        val def = ExpenseFilterState(startDate = today.withDayOfMonth(1), endDate = today)
        applyExpenseFilter(def)
    }

    fun showAllDatesForActiveTab() {
        if (_uiState.value.activeTab == KasHarianTab.SHIFT) {
            applyShiftFilter(_uiState.value.shiftFilter.copy(period = KasPeriodPreset.SEMUA))
        } else {
            applyExpenseFilter(_uiState.value.expenseFilter.copy(period = KasPeriodPreset.SEMUA))
        }
    }

    fun removeShiftFilterChip(key: String) {
        val f = _uiState.value.shiftFilter
        val today = todayProvider()
        val next = when (key) {
            "period" -> f.copy(
                period = KasPeriodPreset.BULAN_INI,
                startDate = today.withDayOfMonth(1),
                endDate = today,
            )
            "status" -> f.copy(status = ShiftStatusFilter.SEMUA)
            "cashier" -> f.copy(cashierUserId = null, cashierName = null)
            "hours" -> f.copy(hours = ShiftHoursFilter.SEMUA)
            else -> f
        }
        applyShiftFilter(next)
    }

    fun removeExpenseFilterChip(key: String) {
        val f = _uiState.value.expenseFilter
        val today = todayProvider()
        val next = when (key) {
            "period" -> f.copy(
                period = KasPeriodPreset.BULAN_INI,
                startDate = today.withDayOfMonth(1),
                endDate = today,
            )
            "category" -> f.copy(category = null)
            "cashier" -> f.copy(cashierUserId = null, cashierName = null)
            "session" -> f.copy(sessionId = null, sessionLabel = null)
            else -> f
        }
        applyExpenseFilter(next)
    }

    fun openShiftDetail(session: CashSession) {
        _uiState.update { it.copy(selectedShift = session, selectedExpense = null, shiftChangesFailed = false, failure = null) }
        loadShiftDetail(session.id)
    }

    /** Daftar shift tidak memuat perubahan setelah ditutup dan kas keluar yang melebihi isi laci. */
    private fun loadShiftDetail(sessionId: String) {
        shiftDetailJob?.cancel()
        shiftDetailJob = viewModelScope.launch {
            val loaded = (cashReconciliationRepository.getSessionById(sessionId) as? RepositoryResult.Success)?.data
            _uiState.update { current ->
                val shift = current.selectedShift?.takeIf { it.id == sessionId }?.let { loaded ?: it } ?: return@update current
                current.copy(selectedShift = shift, shiftChangesFailed = !shift.isOpenShift() && loaded?.adjustmentsAfterClose == null)
            }
        }
    }

    fun openShiftDetailById(sessionId: String) {
        val existing = _uiState.value.allPeriodShifts.firstOrNull { it.id == sessionId }
        if (existing != null) {
            openShiftDetail(existing)
            return
        }
        viewModelScope.launch {
            try {
                when (val result = cashReconciliationRepository.getSessionById(sessionId)) {
                    is RepositoryResult.Success -> _uiState.update {
                        it.copy(
                            selectedShift = result.data,
                            selectedExpense = null,
                            shiftChangesFailed = !result.data.isOpenShift() && result.data.adjustmentsAfterClose == null,
                        )
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(failure = result.message)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(failure = "Rincian shift belum bisa dimuat. Coba lagi.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun openExpenseDetail(expense: CashExpense) {
        _uiState.update { it.copy(selectedExpense = expense, selectedShift = null) }
    }

    fun openExpensesForShift(session: CashSession) {
        val shiftNo = shiftShortNumber(session)
        val filter = _uiState.value.expenseFilter.copy(
            period = KasPeriodPreset.SEMUA,
            sessionId = session.id,
            sessionLabel = "Shift $shiftNo",
            category = null,
            cashierUserId = null,
            cashierName = null,
        )
        KasHarianTabMemory.lastTab = KasHarianTab.PENGELUARAN
        _uiState.update {
            it.copy(
                activeTab = KasHarianTab.PENGELUARAN,
                selectedShift = null,
                expenseFilter = filter,
            )
        }
        loadExpenses()
    }

    fun closeDetailSheets() {
        _uiState.update {
            it.copy(
                selectedShift = null,
                selectedExpense = null,
                forceCloseTarget = null,
                forceCloseError = null,
                failure = null,
            )
        }
    }

    fun openForceCloseDialog(session: CashSession) {
        _uiState.update { it.copy(forceCloseTarget = session, forceCloseError = null) }
    }

    fun dismissForceCloseDialog() {
        _uiState.update { it.copy(forceCloseTarget = null, forceCloseError = null) }
    }

    fun confirmForceClose(closingCash: BigDecimal, note: String?) {
        val target = _uiState.value.forceCloseTarget ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isForceClosing = true, forceCloseError = null) }
            try {
                when (
                    val result = cashReconciliationRepository.forceCloseSession(
                        sessionId = target.id,
                        endingCashPhysical = closingCash,
                        notes = note?.trim()?.takeIf(String::isNotEmpty),
                    )
                ) {
                    is RepositoryResult.Success -> {
                        val updated = result.data
                        _uiState.update { current ->
                            current.copy(
                                allPeriodShifts = current.allPeriodShifts.map {
                                    if (it.id == updated.id) updated else it
                                },
                                selectedShift = updated,
                                shiftChangesFailed = false,
                                forceCloseTarget = null,
                                isForceClosing = false,
                                forceCloseError = null,
                                notice = Notif(NotifKind.BERHASIL, "Shift ditutup"),
                            )
                        }
                    }
                    is RepositoryResult.Error -> _uiState.update {
                        it.copy(isForceClosing = false, forceCloseError = result.message)
                    }
                    is RepositoryResult.Exception -> _uiState.update {
                        it.copy(isForceClosing = false, forceCloseError = "Gagal menutup shift. Coba lagi.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun setPrintingShift(printing: Boolean) {
        _uiState.update { it.copy(isPrintingShift = printing) }
    }

    fun showFailure(message: String) {
        _uiState.update { it.copy(failure = message) }
    }

    fun dismissFailure() {
        _uiState.update { it.copy(failure = null) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun loadShifts() {
        shiftJob?.cancel()
        val gen = ++shiftGen
        shiftsLoaded = false
        shiftJob = viewModelScope.launch {
            val f = _uiState.value.shiftFilter
            val today = todayProvider()
            val (start, end) = resolvePeriodRange(f.period, f.startDate, f.endDate, today)
            _uiState.update { it.copy(shiftLoading = true, shiftError = null, today = today) }
            try {
                val collected = mutableListOf<CashSession>()
                var page = 1
                var totalPages = 1
                var total = 0L
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    val result = cashReconciliationRepository.getSessions(
                        page = page,
                        limit = PAGE_LIMIT,
                        startDate = start?.toString(),
                        endDate = end?.toString(),
                    )
                    if (gen != shiftGen) return@launch
                    when (result) {
                        is RepositoryResult.Success -> {
                            collected.addAll(result.data.data)
                            totalPages = result.data.totalPages.coerceAtLeast(1)
                            total = maxOf(result.data.total, collected.size.toLong())
                            if (result.data.data.isEmpty()) break
                            page++
                        }
                        is RepositoryResult.Error -> {
                            _uiState.update {
                                it.copy(shiftLoading = false, shiftError = result.message)
                            }
                            return@launch
                        }
                        is RepositoryResult.Exception -> {
                            _uiState.update {
                                it.copy(shiftLoading = false, shiftError = "Belum berhasil dimuat. Coba lagi.")
                            }
                            return@launch
                        }
                    }
                }
                val distinct = collected.distinctBy { it.id }
                val fullyLoaded = distinct.size.toLong() >= total || (page - 1) >= totalPages
                shiftsLoaded = true
                _uiState.update {
                    it.copy(
                        allPeriodShifts = distinct,
                        shiftTotalFromServer = total,
                        shiftFullyLoaded = fullyLoaded,
                        shiftLoadedPages = (page - 1).coerceAtLeast(1),
                        shiftTotalPages = totalPages,
                        shiftLoading = false,
                        shiftError = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadExpenses() {
        expenseJob?.cancel()
        val gen = ++expenseGen
        expensesLoaded = false
        expenseJob = viewModelScope.launch {
            val f = _uiState.value.expenseFilter
            val today = todayProvider()
            val (start, end) = resolvePeriodRange(f.period, f.startDate, f.endDate, today)
            _uiState.update { it.copy(expenseLoading = true, expenseError = null, today = today) }
            try {
                val collected = mutableListOf<CashExpense>()
                var page = 1
                var totalPages = 1
                var total = 0L
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    val result = cashReconciliationRepository.getExpenseHistory(
                        page = page,
                        limit = PAGE_LIMIT,
                        sessionId = f.sessionId,
                        startDate = start?.toString(),
                        endDate = end?.toString(),
                        includeVoided = true,
                    )
                    if (gen != expenseGen) return@launch
                    when (result) {
                        is RepositoryResult.Success -> {
                            collected.addAll(result.data.data)
                            totalPages = result.data.totalPages.coerceAtLeast(1)
                            total = maxOf(result.data.total, collected.size.toLong())
                            if (result.data.data.isEmpty()) break
                            page++
                        }
                        is RepositoryResult.Error -> {
                            _uiState.update {
                                it.copy(expenseLoading = false, expenseError = result.message)
                            }
                            return@launch
                        }
                        is RepositoryResult.Exception -> {
                            _uiState.update {
                                it.copy(expenseLoading = false, expenseError = "Belum berhasil dimuat. Coba lagi.")
                            }
                            return@launch
                        }
                    }
                }
                val distinct = collected.distinctBy { it.id }
                val fullyLoaded = distinct.size.toLong() >= total || (page - 1) >= totalPages
                expensesLoaded = true
                _uiState.update {
                    it.copy(
                        allPeriodExpenses = distinct,
                        expenseTotalFromServer = total,
                        expenseFullyLoaded = fullyLoaded,
                        expenseLoadedPages = (page - 1).coerceAtLeast(1),
                        expenseTotalPages = totalPages,
                        expenseLoading = false,
                        expenseError = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    private fun loadCashiers() {
        val repo = userRepository ?: return
        cashiersJob?.cancel()
        val gen = ++cashiersGen
        cashiersJob = viewModelScope.launch {
            try {
                val result = repo.getAllUsers()
                if (gen != cashiersGen) return@launch
                when (result) {
                    is RepositoryResult.Success -> {
                        val list = result.data.rows
                            .filter { it.roleName.equals("KASIR", ignoreCase = true) }
                            .map { user ->
                                KasirOption(
                                    userId = user.userId.ifBlank { user.id },
                                    name = user.name,
                                    isActive = user.isActive,
                                )
                            }
                            .sortedBy { it.name.lowercase() }
                        _uiState.update { it.copy(cashiers = list, cashiersLoaded = true) }
                    }
                    else -> _uiState.update { it.copy(cashiersLoaded = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    companion object {
        internal const val PAGE_LIMIT = 100
        internal const val MAX_AUTO_PAGES = 10

        fun factory(
            cashReconciliationRepository: CashReconciliationRepository,
            userRepository: UserRepository?,
            initialTab: KasHarianTab?,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                KasHarianViewModel(
                    cashReconciliationRepository = cashReconciliationRepository,
                    userRepository = userRepository,
                    initialTab = initialTab,
                ) as T
        }
    }
}
