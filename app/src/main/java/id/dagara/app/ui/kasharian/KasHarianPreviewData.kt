package id.dagara.app.ui.kasharian

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionAdjustment
import java.math.BigDecimal
import java.time.LocalDate

/** Data contoh untuk preview & screenshot Roborazzi Kas harian (selaras SPESIFIKASI). */
internal fun sampleKasHarianToday(): LocalDate = LocalDate.of(2026, 12, 19)

internal fun sampleShifts(): List<CashSession> = listOf(
    CashSession(
        id = "s-open-2",
        userId = "u-agus",
        userName = "Agus Pratama",
        openedAt = "2026-12-19T07:40:00+07:00",
        closedAt = null,
        openingCash = BigDecimal(150_000),
        closingCash = null,
        systemCash = BigDecimal(176_500),
        difference = null,
        totalExpenses = BigDecimal.ZERO,
        totalReceivableCash = BigDecimal.ZERO,
        totalCashSales = BigDecimal(26_500),
        transactionCount = 3L,
        totalSales = BigDecimal(26_500),
        totalNonCashSales = BigDecimal.ZERO,
        netCashSales = BigDecimal(26_500),
        voidedCount = 0L,
        notes = null,
        status = "OPEN",
        sessionNumber = "SHF-19122026-02-01",
    ),
    CashSession(
        id = "s-open-1",
        userId = "u-rina",
        userName = "Rina Kartika",
        openedAt = "2026-12-19T07:02:00+07:00",
        closedAt = null,
        openingCash = BigDecimal(200_000),
        closingCash = null,
        systemCash = BigDecimal(312_000),
        difference = null,
        totalExpenses = BigDecimal(35_000),
        totalReceivableCash = BigDecimal.ZERO,
        totalCashSales = BigDecimal(147_000),
        notes = null,
        status = "OPEN",
        sessionNumber = "SHF-19122026-01-01",
    ),
    CashSession(
        id = "s-closed-10",
        userId = "u-budi",
        userName = "Bambang Setiawan",
        openedAt = "2026-12-10T00:22:00+07:00",
        closedAt = "2026-12-10T08:10:00+07:00",
        openingCash = BigDecimal(200_000),
        closingCash = BigDecimal(418_500),
        systemCash = BigDecimal(418_500),
        difference = BigDecimal.ZERO,
        totalExpenses = BigDecimal(15_000),
        totalReceivableCash = BigDecimal.ZERO,
        totalCashSales = BigDecimal(233_500),
        notes = null,
        status = "CLOSED",
        sessionNumber = "SHF-10122026-03-01",
    ),
    CashSession(
        id = "s-closed-09",
        userId = "u-rina",
        userName = "Rina Kartika",
        openedAt = "2026-12-09T07:00:00+07:00",
        closedAt = "2026-12-09T15:05:00+07:00",
        openingCash = BigDecimal(200_000),
        closingCash = BigDecimal(647_037),
        systemCash = BigDecimal(652_037),
        difference = BigDecimal(-5_000),
        totalExpenses = BigDecimal(86_000),
        totalReceivableCash = BigDecimal(51_037),
        totalCashSales = BigDecimal(487_000),
        transactionCount = 23L,
        totalSales = BigDecimal(752_000),
        totalNonCashSales = BigDecimal(315_000),
        netCashSales = BigDecimal(437_000),
        voidedCount = 2L,
        notes = null,
        status = "CLOSED",
        sessionNumber = "SHF-09122026-01-01",
    ),
    CashSession(
        id = "s-closed-08",
        userId = "u-agus",
        userName = "Agus Pratama",
        openedAt = "2026-12-08T15:10:00+07:00",
        closedAt = "2026-12-08T22:00:00+07:00",
        openingCash = BigDecimal(150_000),
        closingCash = BigDecimal(389_000),
        systemCash = BigDecimal(387_000),
        difference = BigDecimal(2_000),
        totalExpenses = BigDecimal.ZERO,
        totalReceivableCash = BigDecimal.ZERO,
        totalCashSales = BigDecimal(237_000),
        notes = null,
        status = "CLOSED",
        sessionNumber = "SHF-08122026-02-01",
    ),
)

internal fun sampleExpenses(): List<CashExpense> = listOf(
    CashExpense(
        id = "exp-1",
        sessionId = "s-open-1",
        userId = "u-rina",
        userName = "Rina Kartika",
        amount = BigDecimal(35_000),
        description = "Ongkos kuli angkut semen dari truk",
        createdAt = "2026-12-19T09:30:00+07:00",
        expenseNumber = "EXP-19122026-001",
        category = "Bensin armada",
        sessionNumber = "SHF-19122026-01-01",
    ),
    CashExpense(
        id = "exp-2",
        sessionId = "s-closed-10",
        userId = "u-budi",
        userName = "Bambang Setiawan",
        amount = BigDecimal(40_000),
        description = "Beli plastik packing dan lakban toko",
        createdAt = "2026-12-10T10:15:00+07:00",
        expenseNumber = "EXP-10122026-001",
        category = "ATK & lakban",
        sessionNumber = "SHF-10122026-03-01",
    ),
    CashExpense(
        id = "exp-3",
        sessionId = "s-closed-09",
        userId = "u-budi",
        userName = "Bambang Setiawan",
        amount = BigDecimal(45_000),
        description = "Air mineral dan snack bongkar muat semen",
        createdAt = "2026-12-09T10:15:00+07:00",
        expenseNumber = "EXP-09122026-001",
        category = "Konsumsi toko",
        sessionNumber = "SHF-09122026-01-01",
    ),
)

/** Shift susulan yang uangnya belum dihitung, lalu berubah lagi setelah ditutup. */
internal fun sampleRecoveredShift(): CashSession = sampleShifts().first { it.id == "s-closed-09" }.copy(
    id = "s-recovered",
    closingCash = BigDecimal(652_037),
    difference = BigDecimal.ZERO,
    isRecovered = true,
    isCashCounted = false,
    adjustmentsAfterClose = sampleShiftChanges(),
)

internal fun sampleShiftChanges(): List<CashSessionAdjustment> = listOf(
    CashSessionAdjustment(
        changedAt = "2026-12-19T09:20:00+07:00",
        actorName = "Bambang Setiawan",
        trigger = "checkout_sync",
        expectedCashBefore = BigDecimal(622_037),
        expectedCashAfter = BigDecimal(652_037),
        differenceBefore = BigDecimal(25_000),
        differenceAfter = BigDecimal(-5_000),
    ),
    CashSessionAdjustment(
        changedAt = "2026-12-10T08:05:00+07:00",
        actorName = null,
        trigger = "expense_sync",
        expectedCashBefore = BigDecimal(642_037),
        expectedCashAfter = BigDecimal(622_037),
        differenceBefore = BigDecimal(5_000),
        differenceAfter = BigDecimal(25_000),
    ),
)

internal fun sampleKasirs(): List<KasirOption> = listOf(
    KasirOption("u-agus", "Agus Pratama", true),
    KasirOption("u-rina", "Rina Kartika", true),
    KasirOption("u-budi", "Bambang Setiawan", false),
)

internal fun sampleKasHarianUiState(): KasHarianUiState {
    val today = sampleKasHarianToday()
    return KasHarianUiState(
        activeTab = KasHarianTab.SHIFT,
        today = today,
        shiftFilter = ShiftFilterState(startDate = today.withDayOfMonth(1), endDate = today),
        allPeriodShifts = sampleShifts(),
        shiftTotalFromServer = sampleShifts().size.toLong(),
        shiftFullyLoaded = true,
        expenseFilter = ExpenseFilterState(startDate = today.withDayOfMonth(1), endDate = today),
        allPeriodExpenses = sampleExpenses(),
        expenseTotalFromServer = sampleExpenses().size.toLong(),
        expenseFullyLoaded = true,
        cashiers = sampleKasirs(),
        cashiersLoaded = true,
    )
}
