package id.dagara.app.ui.cashier.transactions

import id.dagara.app.ui.salestransactions.SalesSortOrder
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val DEFAULT_BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
internal const val CASHIER_TRANSACTION_MAX_LIMIT: Int = 100

/** Memetakan string zona waktu usaha menjadi [ZoneId], fallback ke Asia/Jakarta bila kosong/tidak valid. */
internal fun resolveBusinessZoneId(rawTimezone: String?): ZoneId {
    val trimmed = rawTimezone?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_BUSINESS_ZONE
    return runCatching { ZoneId.of(trimmed) }.getOrElse { DEFAULT_BUSINESS_ZONE }
}

/**
 * Mengembalikan rentang tanggal usaha (`YYYY-MM-DD`) untuk preset riwayat transaksi kasir.
 * Preset `"Semua"` tidak mengirim batas tanggal (`null to null`) agar semua transaksi dikembalikan.
 */
internal fun resolveCashierDatePresetRange(
    preset: String?,
    today: LocalDate,
): Pair<LocalDate?, LocalDate?> {
    val normalized = preset?.trim()?.lowercase(Locale.ROOT) ?: return today to today
    return when (normalized) {
        "semua", "all" -> null to null
        "hari ini" -> today to today
        "7 hari", "minggu ini", "minggu" -> today.minusDays(6) to today
        "30 hari", "bulan ini", "bulan" -> today.minusDays(29) to today
        else -> today to today
    }
}

/** Menormalkan rentang tanggal ke format ISO `YYYY-MM-DD` dengan jaminan `startDate <= endDate`. */
internal fun normalizeIsoDateRange(
    startDateStr: String?,
    endDateStr: String?,
): Pair<String?, String?> {
    val parsedStart = startDateStr?.trim()?.take(10)?.takeIf { it.isNotEmpty() }?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }
    val parsedEnd = endDateStr?.trim()?.take(10)?.takeIf { it.isNotEmpty() }?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }
    if (parsedStart == null && parsedEnd == null) {
        val rawStart = startDateStr?.trim()?.take(10)?.takeIf { it.isNotEmpty() }
        val rawEnd = endDateStr?.trim()?.take(10)?.takeIf { it.isNotEmpty() }
        return rawStart to rawEnd
    }
    val resolvedStart = parsedStart ?: parsedEnd!!
    val resolvedEnd = parsedEnd ?: parsedStart!!
    val (orderedStart, orderedEnd) = if (resolvedStart.isAfter(resolvedEnd)) {
        resolvedEnd to resolvedStart
    } else {
        resolvedStart to resolvedEnd
    }
    return orderedStart.format(DateTimeFormatter.ISO_LOCAL_DATE) to
        orderedEnd.format(DateTimeFormatter.ISO_LOCAL_DATE)
}

internal data class CashierTransactionServerQuery(
    val page: Int,
    val limit: Int,
    val search: String?,
    val status: String?,
    val paymentMethod: String?,
    val startDate: String?,
    val endDate: String?,
    val sort: String = "newest",
)

/**
 * Menyusun query `GET /api/v1/sales/transactions` dari snapshot UI state saat permintaan dibuat.
 */
internal fun buildCashierTransactionServerQuery(
    state: CashierTransactionHistoryUiState,
    page: Int,
    today: LocalDate,
): CashierTransactionServerQuery {
    val safePage = page.coerceAtLeast(1)
    val safeLimit = state.limit.coerceIn(1, CASHIER_TRANSACTION_MAX_LIMIT)
    val searchParam = state.query.trim().takeIf { it.isNotBlank() }

    val (startDate, endDate) = when {
        state.selectedPreset?.trim().equals("Semua", ignoreCase = true) -> null to null
        !state.startDate.isNullOrBlank() || !state.endDate.isNullOrBlank() ->
            normalizeIsoDateRange(state.startDate ?: state.endDate, state.endDate ?: state.startDate)
        !state.selectedPreset.isNullOrBlank() -> {
            val (presetStart, presetEnd) = resolveCashierDatePresetRange(state.selectedPreset, today)
            presetStart?.format(DateTimeFormatter.ISO_LOCAL_DATE) to
                presetEnd?.format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
        else -> normalizeIsoDateRange(
            state.selectedDate ?: today.format(DateTimeFormatter.ISO_LOCAL_DATE),
            state.selectedDate ?: today.format(DateTimeFormatter.ISO_LOCAL_DATE),
        )
    }

    var statusParam: String? = when (state.statusFilter.trim().lowercase(Locale.ROOT)) {
        "", "semua", "all" -> null
        "lunas", "paid" -> "PAID"
        "dp", "partial" -> "PARTIAL"
        "belum lunas", "hutang", "unpaid", "credit" -> "UNPAID"
        "dibatalkan", "void", "voided" -> "VOIDED"
        "dikembalikan", "direfund", "refund", "refunded" -> "REFUNDED"
        else -> state.statusFilter.trim()
    }

    val paymentParam: String? = when (state.paymentMethodFilter.trim().lowercase(Locale.ROOT)) {
        "", "semua", "all" -> null
        "cash", "tunai" -> "CASH"
        "transfer", "transfer bank", "bank_transfer" -> "TRANSFER"
        "qris", "qr" -> "QRIS"
        "hutang", "bon", "credit", "tempo" -> "TEMPO"
        else -> state.paymentMethodFilter.trim()
    }

    val sortParam = when (state.sortOrder) {
        SalesSortOrder.Newest -> "newest"
        SalesSortOrder.HighestAmount -> "amount_desc"
        SalesSortOrder.ReceiptAsc -> "receipt_number"
    }

    return CashierTransactionServerQuery(
        page = safePage,
        limit = safeLimit,
        search = searchParam,
        status = statusParam,
        paymentMethod = paymentParam,
        startDate = startDate,
        endDate = endDate,
        sort = sortParam,
    )
}
