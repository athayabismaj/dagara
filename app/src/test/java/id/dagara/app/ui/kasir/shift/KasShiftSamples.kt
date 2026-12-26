package id.dagara.app.ui.kasir.shift

import id.dagara.app.data.cash.LastShift
import id.dagara.app.data.cash.ShiftActivity
import id.dagara.app.data.cash.ShiftActivityStatus
import id.dagara.app.data.cash.ShiftClosedByOther
import id.dagara.app.data.cash.UncertainCashEntry
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftEstimate
import id.dagara.app.data.model.UnsentShiftData
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

private fun rp(value: Long) = BigDecimal.valueOf(value)

/** 19 Des 2026 pukul 09.41 WIB. */
internal val shiftNow: Instant = Instant.parse("2026-12-19T02:41:00Z")
private val wib = ZoneId.of("Asia/Jakarta")

/** 500.000 + 928.000 + 100.000 − 22.000 = 1.506.000. */
internal val sampleSession = CashSession(
    id = "s1", userId = "k1", userName = "Budi Santoso", openedAt = "2026-12-19T07:30:00+07:00", closedAt = null, openingCash = rp(500_000), closingCash = null,
    systemCash = rp(1_506_000), difference = null, totalExpenses = rp(22_000), notes = null, status = "OPEN", totalCashSales = rp(928_000),
    totalManualCashIn = rp(100_000), sessionNumber = "SHF-19122026-04-01", transactionCount = 3, totalSales = rp(4_557_700), netCashSales = rp(928_000),
    totalNonCashSales = rp(2_260_600),
)

internal fun sampleActivity(
    key: String, type: CashMovementType, amount: Long, category: String, note: String = "", status: ShiftActivityStatus = ShiftActivityStatus.ON_SERVER,
) = ShiftActivity(
    key,
    CashEntry(
        id = key, type = type, amount = amount, category = category, note = note, number = "KMS-1", occurredAt = shiftNow.minusSeconds(3_360).toEpochMilli(),
        cancellation = if (status == ShiftActivityStatus.CANCELLED) CashEntry.Cancellation("Salah jumlah", shiftNow.toEpochMilli()) else null,
    ),
    status,
)

internal val sampleShift = RunningShift(
    localId = 1,
    session = sampleSession,
    activities = listOf(
        sampleActivity("in", CashMovementType.CASH_IN, 100_000, "Tambah uang kembalian"),
        sampleActivity("out", CashMovementType.CASH_OUT, 22_000, "Air / galon", "Galon 1 buah"),
    ),
    drawerLimit = 1_506_000,
)

internal val sampleRunning = KasShiftUiState(page = KasShiftPage.Running(sampleShift), now = shiftNow, zone = wib)

internal fun KasShiftUiState.edit(block: RunningShift.() -> RunningShift) = copy(page = KasShiftPage.Running(running!!.block()))

private val waiting = UnsentShiftData(saleCount = 2, saleTotal = rp(550_000), cashOutCount = 1)

internal val sampleOffline = sampleRunning.copy(isOffline = true, ageAlert = null).edit {
    copy(
        session = session.copy(estimate = ShiftEstimate(serverCopyAt = shiftNow.minusSeconds(1_200).toEpochMilli(), unsent = waiting)),
        activities = listOf(sampleActivity("new", CashMovementType.CASH_OUT, 15_000, "Konsumsi toko", "Kopi", ShiftActivityStatus.NOT_SENT)) + activities +
            sampleActivity("batal", CashMovementType.CASH_OUT, 50_000, "Bensin armada", status = ShiftActivityStatus.CANCELLED),
        unsent = waiting,
    )
}

internal val sampleMatching = sampleRunning.edit {
    copy(session = session.copy(estimate = ShiftEstimate(serverCopyAt = 1L, isServerCopyCurrent = true, isMatching = true)), hasMatchingFailed = true)
}

internal val sampleUncertain = sampleRunning.copy(
    uncertain = UncertainCashEntry("s1", "k", CashMovementType.CASH_OUT, 20_000, "Air / galon", "Galon", shiftNow.minusSeconds(120).toEpochMilli()),
    uncertainSaleCount = 1,
)

internal val sampleClosedByOther = ShiftClosedByOther("s0", "SHF-1", "Pak Hadi", shiftNow.minusSeconds(1_500).toEpochMilli(), isCashUncounted = true)

internal val sampleClosed = KasShiftUiState(
    page = KasShiftPage.Closed(LastShift(closedAt = shiftNow.minusSeconds(45_000).toEpochMilli(), countedCash = 1_500_000, difference = -6_000)),
    now = shiftNow, zone = wib,
)

internal val sampleResult = sampleSession.copy(status = "CLOSED", closedAt = "2026-12-19T09:40:00+07:00", closingCash = rp(1_500_000), difference = rp(-6_000))
