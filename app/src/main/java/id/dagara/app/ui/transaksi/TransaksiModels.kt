package id.dagara.app.ui.transaksi

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.isVoidedPurchase
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.formatDateRangeLabel
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

internal enum class TransaksiTab(val key: String, val label: String) {
    PENJUALAN("penjualan", "Penjualan"),
    PEMBELIAN("pembelian", "Pembelian"),
}

internal enum class SalesStatusFilter(val label: String, val apiValue: String?) {
    SEMUA("Semua", null),
    LUNAS("Lunas", "PAID"),
    DP("DP", "PARTIAL"),
    BELUM_LUNAS("Belum lunas", "UNPAID"),
    DIBATALKAN("Dibatalkan", "VOIDED"),
    DIREFUND("Direfund", "REFUNDED"),
}

internal enum class SalesPaymentMethodFilter(val label: String, val apiValue: String?) {
    SEMUA("Semua", null),
    TUNAI("Tunai", "CASH"),
    TRANSFER("Transfer", "TRANSFER"),
    QRIS("QRIS", "QRIS"),
    TEMPO("Tempo", "TEMPO"),
}

internal enum class SalesReviewFlagFilter(val label: String, val apiValue: String?) {
    SEMUA("Semua", null),
    CREDIT_LIMIT_EXCEEDED_OFFLINE("Limit kredit offline", "CREDIT_LIMIT_EXCEEDED_OFFLINE"),
    CUSTOMER_INACTIVE_OFFLINE("Pelanggan nonaktif", "CUSTOMER_INACTIVE_OFFLINE"),
    PRODUCT_INACTIVE_OFFLINE("Produk nonaktif", "PRODUCT_INACTIVE_OFFLINE"),
    CLIENT_VALUES_ACCEPTED_BY_OWNER("Nilai kasir diterima", "CLIENT_VALUES_ACCEPTED_BY_OWNER"),
    OCCURRED_AT_ADJUSTED_BY_OWNER("Waktu disesuaikan", "OCCURRED_AT_ADJUSTED_BY_OWNER"),
}

internal enum class SalesHistorySort(val label: String, val apiValue: String) {
    TERBARU("Terbaru", "newest"),
    NOMINAL_TERBESAR("Nominal terbesar", "amount_desc"),
    NO_STRUK("No. struk", "receipt_number"),
}

internal enum class PurchaseStatusFilter(val label: String, val apiValue: String?) {
    SEMUA("Semua", null),
    LUNAS("Lunas", "PAID"),
    SEBAGIAN("Sebagian", "PARTIAL"),
    BELUM_LUNAS("Belum lunas", "UNPAID"),
    DIBATALKAN("Dibatalkan", PURCHASE_VOIDED_STATUS),
}

internal enum class PurchaseHistorySort(val label: String, val apiValue: String) {
    TERBARU("Terbaru", "newest"),
    NOMINAL_TERBESAR("Nominal terbesar", "amount_desc"),
    NAMA_AZ("Nama A–Z", "supplier_name"),
    TEMPO_TERDEKAT("Tempo terdekat", "due_date"),
}

internal const val THIS_SHIFT = "Shift ini"

@Immutable
internal data class SalesHistoryFilterDraft(
    val status: SalesStatusFilter = SalesStatusFilter.SEMUA,
    val paymentMethod: SalesPaymentMethodFilter = SalesPaymentMethodFilter.SEMUA,
    val reviewFlag: SalesReviewFlagFilter = SalesReviewFlagFilter.SEMUA,
    val sort: SalesHistorySort = SalesHistorySort.TERBARU,
    /** Hanya di halaman kasir. */
    val isThisShiftOnly: Boolean = false,
) {
    val hasActiveNonPeriodFilter: Boolean
        get() = isThisShiftOnly ||
            status != SalesStatusFilter.SEMUA ||
            paymentMethod != SalesPaymentMethodFilter.SEMUA ||
            reviewFlag != SalesReviewFlagFilter.SEMUA

    val isDirty: Boolean
        get() = hasActiveNonPeriodFilter || sort != SalesHistorySort.TERBARU

    fun activeChips(): List<Pair<String, String>> = buildList {
        if (isThisShiftOnly) add("shift" to THIS_SHIFT)
        if (status != SalesStatusFilter.SEMUA) add("status" to status.label)
        if (paymentMethod != SalesPaymentMethodFilter.SEMUA) add("method" to paymentMethod.label)
        if (reviewFlag != SalesReviewFlagFilter.SEMUA) add("flag" to reviewFlag.label)
    }

    fun removeChip(key: String): SalesHistoryFilterDraft = when (key) {
        "shift" -> copy(isThisShiftOnly = false)
        "status" -> copy(status = SalesStatusFilter.SEMUA)
        "method" -> copy(paymentMethod = SalesPaymentMethodFilter.SEMUA)
        "flag" -> copy(reviewFlag = SalesReviewFlagFilter.SEMUA)
        else -> this
    }
}

@Immutable
internal data class PurchaseHistoryFilterDraft(
    val status: PurchaseStatusFilter = PurchaseStatusFilter.SEMUA,
    val supplierId: String? = null,
    val supplierName: String? = null,
    val sort: PurchaseHistorySort = PurchaseHistorySort.TERBARU,
) {
    val hasActiveNonPeriodFilter: Boolean
        get() = status != PurchaseStatusFilter.SEMUA || !supplierId.isNullOrBlank()

    val isDirty: Boolean
        get() = hasActiveNonPeriodFilter || sort != PurchaseHistorySort.TERBARU

    fun activeChips(): List<Pair<String, String>> = buildList {
        if (status != PurchaseStatusFilter.SEMUA) add("status" to status.label)
        if (!supplierId.isNullOrBlank()) add("supplier" to (supplierName?.ifBlank { "Supplier" } ?: "Supplier"))
    }

    fun removeChip(key: String): PurchaseHistoryFilterDraft = when (key) {
        "status" -> copy(status = PurchaseStatusFilter.SEMUA)
        "supplier" -> copy(supplierId = null, supplierName = null)
        else -> this
    }
}

@Immutable
internal data class TransaksiStatusDisplay(
    val label: String,
    val color: Color,
    val showDot: Boolean = false,
    val isStruckThrough: Boolean = false,
)

internal fun resolveSaleStatusDisplay(
    status: String,
    colors: DagaraColorTokens,
): TransaksiStatusDisplay = when (status.trim().lowercase(Locale.ROOT)) {
    "paid", "lunas", "success", "completed", "settled" -> TransaksiStatusDisplay(
        label = "Lunas",
        color = colors.teksKedua,
    )
    "partial", "dp", "pending" -> TransaksiStatusDisplay(
        label = "DP",
        color = colors.teksPeringatan,
        showDot = true,
    )
    "unpaid", "hutang", "tempo", "belum lunas", "credit" -> TransaksiStatusDisplay(
        label = "Belum lunas",
        color = colors.teksPeringatan,
        showDot = true,
    )
    "voided", "void", "cancelled", "dibatalkan" -> TransaksiStatusDisplay(
        label = "Dibatalkan",
        color = colors.teksKedua,
        isStruckThrough = true,
    )
    "refunded", "refund", "direfund", "dikembalikan" -> TransaksiStatusDisplay(
        label = "Direfund",
        color = colors.merah,
        isStruckThrough = true,
    )
    else -> TransaksiStatusDisplay(
        label = status.trim().ifBlank { "Lunas" }.replaceFirstChar { it.uppercaseChar() },
        color = colors.teksKedua,
    )
}

internal const val PURCHASE_VOIDED_STATUS = "VOIDED"

internal fun resolvePurchaseStatusDisplay(
    status: String?,
    remainingAmount: BigDecimal?,
    dueDate: String?,
    today: LocalDate,
    colors: DagaraColorTokens,
): TransaksiStatusDisplay {
    if (isVoidedPurchase(status)) {
        return TransaksiStatusDisplay(label = "Dibatalkan", color = colors.teksKedua, isStruckThrough = true)
    }
    val normalized = status?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val hasRemaining = (remainingAmount ?: BigDecimal.ZERO) > BigDecimal.ZERO
    val isUnpaid = normalized in setOf("unpaid", "belum_lunas", "belum lunas", "hutang") ||
        (normalized.isBlank() && hasRemaining)
    val isPartial = normalized in setOf("partial", "sebagian", "dp")
    val parsedDue = parseLocalDate(dueDate)
    val isOverdue = (isUnpaid || isPartial) && parsedDue != null && parsedDue.isBefore(today)

    return when {
        isOverdue -> TransaksiStatusDisplay(
            label = "Lewat tempo",
            color = colors.merah,
            showDot = true,
        )
        isPartial -> TransaksiStatusDisplay(
            label = "Sebagian",
            color = colors.teksPeringatan,
            showDot = true,
        )
        isUnpaid -> TransaksiStatusDisplay(
            label = "Belum lunas",
            color = colors.teksPeringatan,
            showDot = true,
        )
        else -> TransaksiStatusDisplay(
            label = "Lunas",
            color = colors.teksKedua,
        )
    }
}

internal fun formatPaymentMethodId(raw: String?): String = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    "cash", "tunai" -> "Tunai"
    "transfer", "transfer bank", "bank_transfer" -> "Transfer"
    "qris", "qr" -> "QRIS"
    "credit", "tempo", "hutang", "kredit" -> "Tempo"
    "dp", "down_payment" -> "DP"
    null, "" -> "Tunai"
    else -> raw.trim().replaceFirstChar { it.uppercaseChar() }
}

internal fun formatSaleMethodsLabel(methods: List<String>): String {
    if (methods.isEmpty()) return "Tunai"
    val normalized = methods.map(::formatPaymentMethodId).distinct()
    return when {
        "Tempo" in normalized -> "Tempo"
        normalized.size == 1 -> normalized.first()
        else -> normalized.joinToString(" + ")
    }
}

internal fun formatReviewFlagLabel(flag: String): String = when (flag.trim().uppercase(Locale.ROOT)) {
    "CREDIT_LIMIT_EXCEEDED_OFFLINE" -> "Limit kredit offline"
    "CUSTOMER_INACTIVE_OFFLINE" -> "Pelanggan nonaktif"
    "PRODUCT_INACTIVE_OFFLINE" -> "Produk nonaktif"
    "CLIENT_VALUES_ACCEPTED_BY_OWNER" -> "Nilai kasir diterima"
    "OCCURRED_AT_ADJUSTED_BY_OWNER" -> "Waktu disesuaikan"
    else -> flag.trim().replace('_', ' ').lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }
}

/** Penanda jam buka toko bukan hal yang perlu ditinjau; keterangan izinnya ada di shift. */
internal fun isBusinessHoursFlag(flag: String): Boolean =
    flag.trim().uppercase(Locale.ROOT) in setOf("OUTSIDE_BUSINESS_HOURS", "OUTSIDE_HOURS_NO_PERMIT")

internal fun isWalkInCustomer(customerName: String?): Boolean {
    val trimmed = customerName?.trim().orEmpty()
    return trimmed.isEmpty() || trimmed.equals("Pelanggan umum", ignoreCase = true)
}

internal fun formatHistoryCountSubtitle(
    count: Long,
    unit: String,
    voidedCount: Long = 0L,
): String {
    val base = "${formatCountId(count)} $unit"
    return if (voidedCount > 0L) "$base · ${formatCountId(voidedCount)} dibatalkan" else base
}

internal fun formatCountId(count: Long): String {
    val text = count.toString()
    return text.reversed().chunked(3).joinToString(".").reversed()
}

internal fun formatPeriodButtonLabel(
    period: KeuanganPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): String = if (period == KeuanganPeriodPreset.SEMUA) {
    "Semua"
} else {
    formatDateRangeLabel(period, customStart, customEnd, today)
}

/** Nota yang masih di HP; status bayarnya baru pasti setelah terkirim. */
internal fun PhoneSaleState.toStatusDisplay(colors: DagaraColorTokens): TransaksiStatusDisplay = TransaksiStatusDisplay(
    label = if (this == PhoneSaleState.IN_REVIEW) "Perlu ditinjau" else "Belum terkirim",
    color = colors.teksPeringatan,
    showDot = true,
)

/**
 * Label pajak dinamis dari snapshot data transaksi — tidak pernah memakai tarif 11% tetap.
 * Mengembalikan null bila pajak tidak aktif atau nilainya nol.
 */
internal fun formatDynamicTaxLabel(detail: CashTransactionDetail): String? {
    if (!detail.taxEnabled) return null
    if (detail.taxAmount <= BigDecimal.ZERO && detail.taxableBase <= BigDecimal.ZERO) return null
    val label = detail.taxLabel?.trim()?.takeIf(String::isNotBlank) ?: "PPN"
    val rate = detail.taxRate.stripTrailingZeros().toPlainString().replace('.', ',')
    val baseLabel = "$label $rate%"
    return if (detail.taxMode.equals("INCLUDE", ignoreCase = true)) {
        "$baseLabel (sudah termasuk)"
    } else {
        baseLabel
    }
}

internal fun formatSummaryAmountOrHidden(
    summary: HistoryListSummary?,
    isOffline: Boolean,
    isHidden: Boolean,
): String? {
    if (isOffline || summary == null) return null
    return if (isHidden) "Rp •••••" else formatRupiahFull(summary.totalAmount)
}

internal fun formatDailyHeaderTrailing(
    dailyTotal: HistoryDailyTotal?,
    unit: String,
    isOffline: Boolean,
): String {
    if (isOffline || dailyTotal == null) return ""
    val countPart = "${formatCountId(dailyTotal.transactionCount)} $unit"
    val voidedPart = if (dailyTotal.voidedCount > 0L) " · ${formatCountId(dailyTotal.voidedCount)} dibatalkan" else ""
    return "$countPart$voidedPart · ${formatRupiahFull(dailyTotal.totalAmount)}"
}

internal fun formatRoundedRupiah(amount: BigDecimal): String = formatRupiahFull(amount.toLong())

internal fun formatQtyClean(qty: BigDecimal): String {
    val stripped = qty.stripTrailingZeros()
    val raw = if (stripped.scale() <= 0) stripped.toBigInteger().toString() else stripped.toPlainString()
    return raw.replace('.', ',')
}

internal fun saleRowTitle(tx: CashTransaction): String =
    if (isWalkInCustomer(tx.customerName)) tx.receiptId.ifBlank { tx.id } else tx.customerName!!.trim()

internal fun purchaseSubtitle(purchase: PurchaseSummary): String {
    val number = purchase.invoiceNo?.trim()?.takeIf(String::isNotBlank)
        ?: purchase.purchaseNumber.trim().takeIf(String::isNotBlank)
        ?: purchase.id.takeLast(6).uppercase(Locale.ROOT)
    val method = purchase.paymentMethod?.let(::formatPaymentMethodId)
    return if (!method.isNullOrBlank()) "$number · $method" else number
}
