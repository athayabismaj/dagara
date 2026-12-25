package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult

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

internal fun checkoutOutcome(errorCode: String, isRecheck: Boolean): CheckoutOutcome {
    val code = errorCode.trim().uppercase()
    return when {
        code in REJECTED_AFTER_KEY_LOOKUP -> CheckoutOutcome.NOT_SAVED
        code in REJECTED_BEFORE_KEY_LOOKUP -> if (isRecheck) CheckoutOutcome.CHECK_RECEIPT else CheckoutOutcome.NOT_SAVED
        code == KEY_REUSED -> CheckoutOutcome.CHECK_RECEIPT
        else -> CheckoutOutcome.UNCERTAIN
    }
}

internal sealed interface ReceiptLookup {
    data class Saved(val transactionId: String) : ReceiptLookup
    data object NotSaved : ReceiptLookup
    data object Unknown : ReceiptLookup
}

/**
 * Memastikan lewat nomor nota. Nomor yang dipakai nota dengan total lain bukan milik pesanan ini. "Tidak ada" baru
 * dipercaya setelah [settledAfterMillis], supaya kiriman pertama yang masih diproses server tidak dianggap hilang.
 */
internal suspend fun CashReconciliationRepository.findSavedReceipt(
    order: UncertainOrder,
    errorCode: String,
    nowMillis: Long,
    settledAfterMillis: Long = 5L * 60L * 1000L,
): ReceiptLookup {
    val receiptNumber = order.command.receiptNumber?.trim()?.takeIf(String::isNotEmpty) ?: return ReceiptLookup.Unknown
    val result = getTransactions(page = 1, limit = 1, sessionId = null, receiptNumber = receiptNumber)
    val rows = (result as? RepositoryResult.Success)?.data?.data ?: return ReceiptLookup.Unknown
    rows.firstOrNull { it.isOf(order, receiptNumber) }?.let { return ReceiptLookup.Saved(it.id) }
    val isProof = errorCode.trim().uppercase() != KEY_REUSED && nowMillis - order.createdAt >= settledAfterMillis
    return if (isProof) ReceiptLookup.NotSaved else ReceiptLookup.Unknown
}

private fun CashTransaction.isOf(order: UncertainOrder, receiptNumber: String): Boolean =
    receiptId.trim().equals(receiptNumber, ignoreCase = true) &&
        order.command.expectedTotal.let { it == null || total.compareTo(it.toBigDecimal()) == 0 }
