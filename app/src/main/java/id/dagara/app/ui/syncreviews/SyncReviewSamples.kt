package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.SyncReviewParsedSummary
import id.dagara.app.data.repository.v1.SyncReviewPayloadSummaryLine
import id.dagara.app.data.repository.v1.SyncReviewPayment
import id.dagara.app.data.repository.v1.SyncReviewReasons
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import id.dagara.app.data.repository.v1.SyncReviewSale
import id.dagara.app.data.repository.v1.SyncReviewSaleItem
import java.math.BigDecimal
import java.time.LocalDate

/** Data contoh untuk pratinjau dan uji tampilan. */
internal fun sampleSyncReviewList() = OwnerSyncReviewUiState(
    reviews = listOf(
        sampleSyncReview(),
        sampleSyncReview(id = "r-2", reason = "RECEIPT_NUMBER_CONFLICT", total = 1_250_000L),
        sampleSyncReview(id = "r-3", kind = "CASH_EXPENSE", reason = "OFFLINE_AFTER_SESSION_CLOSED", total = 35_000L),
        sampleSyncReview(id = "r-4", kind = "CASH_SESSION_OPEN", reason = "SESSION_NUMBER_CONFLICT", total = 200_000L),
    ),
    isLoading = false,
    total = 4L,
    availableCashiers = listOf(OwnerSyncReviewCashierOption("u-1", "Rani"), OwnerSyncReviewCashierOption("u-2", "Budi")),
)

internal fun sampleSyncReview(
    id: String = "r-1",
    kind: String = "CHECKOUT",
    reason: String = "OFFLINE_STOCK_INSUFFICIENT",
    total: Long = 330_000L,
    cash: Long = total,
    status: String = "PENDING",
    problems: List<String> = emptyList(),
    recordedTime: SyncReviewRecordedTime = SyncReviewRecordedTime(LocalDate.of(2026, 12, 23), "23 Des 2026, 14.05"),
): OwnerSyncReviewItem {
    val isSale = kind == "CHECKOUT"
    return OwnerSyncReviewItem(
        id = id,
        kind = kind,
        deviceId = "dev-1",
        clientGeneratedId = "cg-$id",
        cashierUserId = "u-1",
        cashierName = "Rani",
        cashSessionId = "s-1",
        reasonCode = reason,
        status = status,
        resolutionNote = "Sudah dicek ke kasir".takeIf { status != "PENDING" },
        resolvedByName = "Pak Budi".takeIf { status != "PENDING" },
        resolvedAt = "2026-12-24T05:00:00Z".takeIf { status != "PENDING" },
        resultingResourceId = null,
        createdAt = "2026-12-24T02:00:00Z",
        summary = SyncReviewParsedSummary(
            reason = SyncReviewReasons.of(reason),
            payloadSummary = if (isSale) listOf(SyncReviewPayloadSummaryLine("No. nota", "TRX-23122026-01-004")) else emptyList(),
            amount = total,
            problems = problems,
            recordedTime = recordedTime,
            sale = if (isSale) sampleSale(total, cash) else null,
            cashChange = when (kind) {
                "CHECKOUT" -> cash
                "CASH_EXPENSE" -> -total
                "CASH_IN" -> total
                else -> null
            },
        ),
    )
}

private fun sampleSale(total: Long, cash: Long) = SyncReviewSale(
    receiptNumber = "TRX-23122026-01-004",
    paymentType = "FULL",
    customerName = null,
    total = total,
    paidAmount = total,
    changeAmount = 0L,
    remainingAmount = 0L,
    notes = null,
    payments = listOf(SyncReviewPayment(if (cash > 0L) "CASH" else "QRIS", total, null)),
    items = listOf(
        SyncReviewSaleItem("p-1", "Semen Tiga Roda 50 kg", true, "u-sak", "sak", BigDecimal("4"), 0L, total - 50_000L, null),
        SyncReviewSaleItem("p-2", "Paku 5 cm", true, "u-kg", "kg", BigDecimal("2.5"), 0L, 50_000L, "Campur ukuran"),
    ),
)
