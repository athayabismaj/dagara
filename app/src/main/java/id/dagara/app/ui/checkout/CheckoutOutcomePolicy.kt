package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/** Kesimpulan atas jawaban gagal dari `POST /sales/checkout`. */
internal enum class CheckoutOutcome {
    /** Server menjawab jelas bahwa pesanan ini tidak tersimpan. */
    NOT_SAVED,

    /** Jawabannya tidak membuktikan apa pun; nomor notanya masih bisa dicari di server. */
    CHECK_RECEIPT,

    /** Belum pasti tersimpan: pesanan tetap terkunci dan kuncinya dipakai lagi. */
    UNCERTAIN,
}

/**
 * Penolakan yang membuktikan pesanan TIDAK tersimpan.
 *
 * Server mengunci kunci kiriman, mencari nota yang sudah tersimpan dengan kunci itu, baru memeriksa hal-hal di bawah ini
 * di dalam satu transaksi database. Kode ini hanya muncul bila notanya tidak ditemukan dan semua perubahannya dibatalkan.
 * Kode apa pun di luar daftar, termasuk gangguan server (5xx), 401, 403 umum, 429, dan kode baru, dianggap belum pasti.
 */
private val REJECTED_AFTER_KEY_LOOKUP = setOf(
    // Perangkat, tanggal nota, dan shift
    "TERMINAL_NOT_REGISTERED", "TERMINAL_INACTIVE", "TERMINAL_DEVICE_MISMATCH", "RECEIPT_DATE_MISMATCH", "SESSION_NOT_OPEN",
    // Pelanggan dan penawaran
    "CUSTOMER_NOT_FOUND", "CUSTOMER_INACTIVE", "CREDIT_LIMIT_EXCEEDED", "QUOTATION_NOT_FOUND", "QUOTATION_NOT_CONVERTIBLE",
    // Barang, harga, dan stok
    "PRODUCT_NOT_FOUND", "PRODUCT_INACTIVE", "PRICE_CHANGED", "STOCK_INSUFFICIENT", "STOCK_VERSION_CONFLICT",
    // Persetujuan diskon
    "DISCOUNT_APPROVAL_REQUIRED", "DISCOUNT_ATTEMPT_NOT_FOUND", "DISCOUNT_ATTEMPT_MISMATCH",
    "DISCOUNT_ATTEMPT_ALREADY_USED", "DISCOUNT_ATTEMPT_EXPIRED",
    "MANAGER_APPROVAL_NOT_FOUND", "MANAGER_APPROVAL_ALREADY_USED", "MANAGER_APPROVAL_EXPIRED",
    "MANAGER_APPROVAL_ACTION_MISMATCH", "MANAGER_APPROVAL_RESOURCE_TYPE_MISMATCH",
    "MANAGER_APPROVAL_RESOURCE_MISMATCH", "MANAGER_APPROVAL_REQUESTER_MISMATCH",
    // Nomor nota dipakai transaksi lain
    "RECEIPT_NUMBER_CONFLICT",
    // Ditolak aplikasi sendiri: tanpa nomor nota, kiriman ini tidak pernah berangkat
    "RECEIPT_NUMBER_REQUIRED",
)

/**
 * Pemeriksaan isi kiriman yang berjalan SEBELUM kunci dicari. Pada kiriman pertama ini pasti gagal. Pada kiriman ulang
 * tidak: nota yang sudah tersimpan pun ditolak bila, misalnya, waktunya sudah lewat 72 jam.
 */
private val REJECTED_BEFORE_KEY_LOOKUP = setOf(
    "VALIDATION_ERROR", "INVALID_RECEIPT_NUMBER_FORMAT", "RECEIPT_ISSUED_AT_REQUIRED", "INVALID_RECEIPT_ISSUED_AT",
)

/** Kuncinya sudah dikenal server dengan isi lain, jadi notanya mungkin ada. */
private const val KEY_REUSED = "IDEMPOTENCY_KEY_REUSED"

/** Penolakan yang sebabnya sementara; mengulang kiriman yang sama nanti sudah cukup. */
private val TEMPORARY_STATUSES = setOf(401, 408, 425, 426, 429)

/**
 * Pada pemeriksaan ulang ([isRecheck]), penolakan 4xx yang tidak dikenal pun dilanjutkan ke pencarian nota. Tanpa itu,
 * pesanan yang selalu ditolak dengan kode yang sama tidak akan pernah bisa dipastikan.
 */
internal fun checkoutOutcome(errorCode: String, isRecheck: Boolean, httpStatus: Int? = null): CheckoutOutcome {
    val code = errorCode.trim().uppercase()
    val isLastingRefusal = httpStatus != null && httpStatus in 400..499 && httpStatus !in TEMPORARY_STATUSES
    return when {
        code in REJECTED_AFTER_KEY_LOOKUP -> CheckoutOutcome.NOT_SAVED
        code in REJECTED_BEFORE_KEY_LOOKUP -> if (isRecheck) CheckoutOutcome.CHECK_RECEIPT else CheckoutOutcome.NOT_SAVED
        code == KEY_REUSED -> CheckoutOutcome.CHECK_RECEIPT
        isRecheck && isLastingRefusal -> CheckoutOutcome.CHECK_RECEIPT
        else -> CheckoutOutcome.UNCERTAIN
    }
}

internal sealed interface ReceiptLookup {
    data class Saved(val transactionId: String) : ReceiptLookup

    /** Server mengenali kunci kiriman ini, jadi penjualannya ada, tetapi notanya tidak bisa ditunjukkan. */
    data class KnownToServer(val receiptNumber: String) : ReceiptLookup

    data object NotSaved : ReceiptLookup

    /** Belum pasti untuk sementara. [isTooEarly]: kiriman pertama mungkin masih diproses server. */
    data class Unknown(val isTooEarly: Boolean = false) : ReceiptLookup
}

/**
 * Memastikan lewat nomor nota, setelah server tidak bisa menjawab dari kunci kirimannya. Nota di nomor itu bisa milik
 * orang lain, jadi pemiliknya dibuktikan dulu ([isOf]). "Tidak ada" baru dipercaya setelah [settledAfterMillis], supaya
 * kiriman pertama yang masih diproses server tidak dianggap hilang.
 */
internal suspend fun CashReconciliationRepository.findSavedReceipt(
    order: UncertainOrder,
    errorCode: String,
    nowMillis: Long,
    cashierUserId: String?,
    settledAfterMillis: Long = 5L * 60L * 1000L,
): ReceiptLookup {
    val receiptNumber = order.command.receiptNumber?.trim()?.takeIf(String::isNotEmpty) ?: return ReceiptLookup.Unknown()
    val result = getTransactions(page = 1, limit = 1, sessionId = null, receiptNumber = receiptNumber)
    val rows = (result as? RepositoryResult.Success)?.data?.data ?: return ReceiptLookup.Unknown()
    rows.firstOrNull { it.receiptId.trim().equals(receiptNumber, ignoreCase = true) }?.let { row ->
        val isOurs = isOf(row, order.command, cashierUserId) ?: return ReceiptLookup.Unknown()
        if (isOurs) return ReceiptLookup.Saved(row.id)
    }
    return when {
        errorCode.trim().uppercase() == KEY_REUSED -> ReceiptLookup.KnownToServer(receiptNumber)
        nowMillis - order.createdAt >= settledAfterMillis -> ReceiptLookup.NotSaved
        else -> ReceiptLookup.Unknown(isTooEarly = true)
    }
}

/**
 * Benar bila [row] adalah pesanan ini. Server menyimpan waktu terbit nota persis seperti yang dikirim HP, jadi nomor,
 * total, dan waktu terbit yang sama sudah membuktikannya. Tanpa waktu yang terbaca, kasir, pelanggan, dan barangnya
 * dicocokkan; `null` bila barangnya belum bisa dibaca.
 */
private suspend fun CashReconciliationRepository.isOf(
    row: CashTransaction,
    command: CheckoutSubmitCommand,
    cashierUserId: String?,
): Boolean? {
    if (command.expectedTotal?.let { row.total.compareTo(it.toBigDecimal()) != 0 } == true) return false
    val issuedAt = command.receiptIssuedAt.toInstantOrNull()
    val savedAt = row.createdAt.toInstantOrNull()
    if (issuedAt != null && savedAt != null) return Duration.between(issuedAt, savedAt).abs() < SAME_ISSUE_TIME
    val isOtherCashier = !cashierUserId.isNullOrBlank() && row.cashierId.isNotBlank() && row.cashierId != cashierUserId
    val isOtherCustomer = !command.customerId.isNullOrBlank() && row.customerId != command.customerId
    if (isOtherCashier || isOtherCustomer) return false
    val detail = (getTransactionById(row.id) as? RepositoryResult.Success)?.data ?: return null
    return detail.items.quantities { it.productId to it.quantity } == command.items.quantities { it.productId to it.quantity }
}

private val SAME_ISSUE_TIME: Duration = Duration.ofSeconds(2)

private fun String?.toInstantOrNull(): Instant? =
    this?.let { runCatching { OffsetDateTime.parse(it.trim()).toInstant() }.getOrNull() }

private fun <T> List<T>.quantities(read: (T) -> Pair<String, BigDecimal>): Map<String, BigDecimal> =
    map(read).groupBy({ it.first }, { it.second }).mapValues { (_, all) -> all.reduce(BigDecimal::add).stripTrailingZeros() }
