package id.dagara.app.ui.kasharian

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.kasharian.components.shiftChangeLines
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KasHarianViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun remembersLastTabAndSwitchesWhenExplicitlyRequested() = runTest {
        val repo = fakeRepo(sampleShifts(), sampleExpenses(), totalShifts = 5L)
        val vm = KasHarianViewModel(
            cashReconciliationRepository = repo,
            initialTab = KasHarianTab.PENGELUARAN,
            todayProvider = { LocalDate.of(2026, 12, 19) },
        )
        advanceUntilIdle()
        assertEquals(KasHarianTab.PENGELUARAN, vm.uiState.value.activeTab)
        assertEquals(KasHarianTab.PENGELUARAN, KasHarianTabMemory.lastTab)
        assertTrue(vm.uiState.value.shiftFullyLoaded)

        vm.selectTab(KasHarianTab.SHIFT)
        assertEquals(KasHarianTab.SHIFT, KasHarianTabMemory.lastTab)
    }

    @Test
    fun marksNotFullyLoadedWhenServerTotalExceedsLoadedCap() = runTest {
        val repo = fakeRepo(sampleShifts(), sampleExpenses(), totalShifts = 1500L)
        val vm = KasHarianViewModel(
            cashReconciliationRepository = repo,
            initialTab = KasHarianTab.SHIFT,
            todayProvider = { LocalDate.of(2026, 12, 19) },
        )
        advanceUntilIdle()
        assertFalse(vm.uiState.value.shiftFullyLoaded)
    }

    @Test
    fun groupsShiftsByDayAndSortsByCashWhenRequested() = runTest {
        val today = LocalDate.of(2026, 12, 19)
        val shifts = sampleShifts()
        val grouped = groupShiftsByDay(filterShifts(shifts, ShiftFilterState(), ""), today)
        assertEquals(4, grouped.size)
        assertEquals("Hari ini", grouped.first().label)
        assertEquals("2 shift", grouped.first().trailingLabel)

        val sortedByCash = filterShifts(shifts, ShiftFilterState(sort = ShiftSortOrder.KAS_TERBESAR), "")
        assertEquals("s-closed-09", sortedByCash.first().id)
    }

    @Test
    fun uncountedRecoveredShift_isNeverCalledCashMatched() {
        val shifts = sampleShifts() + sampleRecoveredShift()
        assertEquals("Uang belum dihitung", shiftStatusBadge(sampleRecoveredShift()).first)
        assertTrue(shiftName(sampleRecoveredShift()).startsWith("Shift susulan "))
        val matched = filterShifts(shifts, ShiftFilterState(status = ShiftStatusFilter.COCOK), "").map { it.id }
        assertFalse("s-recovered" in matched)
        // Shift yang masih buka memang belum dihitung, dan statusnya tetap "Buka".
        val open = shifts.first { it.isOpenShift() }.copy(isCashCounted = false)
        assertEquals("Buka", shiftStatusBadge(open).first)
    }

    @Test
    fun openingClosedShift_loadsChangesAfterClose_andSaysWhenTheyCannotBeLoaded() = runTest {
        val closed = sampleShifts().first { it.id == "s-closed-09" }
        var detail: RepositoryResult<CashSession> = RepositoryResult.Success(closed.copy(adjustmentsAfterClose = sampleShiftChanges()))
        val vm = KasHarianViewModel(
            cashReconciliationRepository = fakeRepo(sampleShifts(), sampleExpenses(), totalShifts = 4L) { detail },
            initialTab = KasHarianTab.SHIFT,
            todayProvider = { LocalDate.of(2026, 12, 19) },
        )
        advanceUntilIdle()
        vm.openShiftDetail(closed)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.selectedShift?.adjustmentsAfterClose?.size)
        assertFalse(vm.uiState.value.shiftChangesFailed)

        detail = RepositoryResult.Error("NETWORK_ERROR", "x")
        vm.openShiftDetail(closed)
        advanceUntilIdle()
        assertEquals("s-closed-09", vm.uiState.value.selectedShift?.id)
        assertTrue(vm.uiState.value.shiftChangesFailed)

        // Lembar yang sudah ditutup tidak terbuka lagi oleh jawaban yang terlambat.
        vm.openShiftDetail(closed)
        vm.closeDetailSheets()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.selectedShift)
    }

    @Test
    fun changeLines_hideDifferenceWhenCashIsNotCounted() {
        val change = sampleShiftChanges().first()
        assertEquals(
            listOf("Kas seharusnya Rp 622.037 menjadi Rp 652.037", "Selisih +Rp 25.000 menjadi −Rp 5.000"),
            shiftChangeLines(change, showDifference = true),
        )
        assertEquals(1, shiftChangeLines(change, showDifference = false).size)
    }

    private fun fakeRepo(
        shifts: List<CashSession>,
        expenses: List<CashExpense>,
        totalShifts: Long,
        sessionDetail: () -> RepositoryResult<CashSession> = { throw UnsupportedOperationException("getSessionById") },
    ): CashReconciliationRepository = Proxy.newProxyInstance(
        CashReconciliationRepository::class.java.classLoader,
        arrayOf(CashReconciliationRepository::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getSessions" -> RepositoryResult.Success(
                CashSessionPage(
                    data = shifts,
                    total = totalShifts,
                    page = 1,
                    limit = 100,
                    totalPages = if (totalShifts > 100) 20 else 1,
                )
            )
            "getExpenseHistory" -> RepositoryResult.Success(
                CashExpensePage(
                    data = expenses,
                    total = expenses.size.toLong(),
                    page = 1,
                    limit = 100,
                    totalPages = 1,
                )
            )
            "getSessionById" -> sessionDetail()
            "forceCloseSession" -> RepositoryResult.Success(shifts.first().copy(status = "CLOSED", closingCash = BigDecimal(176_500)))
            else -> throw UnsupportedOperationException(method.name)
        }
    } as CashReconciliationRepository
}
