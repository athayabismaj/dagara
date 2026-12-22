package id.dagara.app.ui.cashier.transactions

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal data class TransactionActionAccess(
    val canVoid: Boolean,
    val canRefund: Boolean,
    val requiresManagerApproval: Boolean,
)

internal fun transactionActionAccess(
    role: String,
    transactionStatus: String,
    transactionType: String,
): TransactionActionAccess {
    val normalizedStatus = transactionStatus.trim().uppercase()
    val directCorrection = AppAccessPolicy.can(role, AppCapability.DIRECT_TRANSACTION_CORRECTION)
    val approvedCorrection = AppAccessPolicy.can(role, AppCapability.APPROVED_TRANSACTION_CORRECTION)
    val supportedRole = directCorrection || approvedCorrection
    // API v1 memetakan penjualan sebagai "SALE"; "PENJUALAN" tetap dari cache/riwayat lokal lama.
    val eligibleSale = transactionType.trim().uppercase() in SALE_TRANSACTION_TYPES
    val terminalStatus = normalizedStatus in setOf("VOIDED", "REFUNDED")
    val eligible = supportedRole && eligibleSale && !terminalStatus
    return TransactionActionAccess(
        canVoid = eligible,
        canRefund = eligible,
        requiresManagerApproval = eligible && !directCorrection && approvedCorrection,
    )
}

private val SALE_TRANSACTION_TYPES = setOf("SALE", "PENJUALAN")

internal fun validateActionApproval(
    expectedAction: ManagerApprovalAction,
    transaction: CashTransactionDetail,
    grant: ManagerApprovalGrant,
): String? = when {
    grant.action != expectedAction -> "Persetujuan pemilik tidak sesuai dengan tindakan yang dipilih."
    grant.resourceId != transaction.id -> "Persetujuan pemilik tidak sesuai dengan transaksi ini."
    else -> null
}

internal fun transactionActionErrorMessage(code: String, fallback: String): String = when (code.trim().uppercase()) {
    "MANAGER_APPROVAL_REQUIRED" -> "Tindakan ini memerlukan persetujuan pemilik."
    "MANAGER_APPROVAL_EXPIRED" -> "Persetujuan telah kedaluwarsa. Minta persetujuan baru."
    "MANAGER_APPROVAL_ALREADY_USED" -> "Persetujuan sudah digunakan. Minta persetujuan baru."
    "MANAGER_APPROVAL_NOT_FOUND" -> "Persetujuan tidak ditemukan. Minta persetujuan baru."
    "MANAGER_APPROVAL_ACTION_MISMATCH",
    "MANAGER_APPROVAL_RESOURCE_MISMATCH",
    "MANAGER_APPROVAL_RESOURCE_TYPE_MISMATCH",
    "MANAGER_APPROVAL_REQUESTER_MISMATCH" -> "Persetujuan tidak cocok dengan transaksi atau tindakan ini."
    TRANSACTION_ALREADY_VOIDED -> "Transaksi sudah pernah dibatalkan."
    TRANSACTION_ALREADY_REFUNDED -> "Transaksi sudah pernah direfund."
    "TRANSACTION_ALREADY_FINAL" -> "Transaksi sudah berstatus final dan tidak dapat diproses ulang."
    "VOID_REQUIRES_OWNER" -> "Void transaksi ini hanya bisa dilakukan pemilik (bukan transaksi kamu atau sesi kasnya sudah ditutup)."
    "TRANSACTION_HAS_RECEIVABLE_PAYMENTS" -> "Transaksi sudah memiliki pembayaran piutang sehingga tidak dapat dibatalkan/direfund."
    "SESSION_NOT_OPEN" -> "Buka sesi kas terlebih dahulu untuk memproses refund."
    "STOCK_INSUFFICIENT" -> "Stok tidak mencukupi untuk memproses tindakan ini."
    "STOCK_VERSION_CONFLICT" -> "Stok sedang diperbarui. Coba lagi."
    "TRANSACTION_NOT_FOUND" -> "Transaksi tidak ditemukan di server."
    else -> fallback
}

internal const val TRANSACTION_ALREADY_VOIDED = "TRANSACTION_ALREADY_VOIDED"
internal const val TRANSACTION_ALREADY_REFUNDED = "TRANSACTION_ALREADY_REFUNDED"

private val NEW_APPROVAL_CODES = setOf(
    "MANAGER_APPROVAL_REQUIRED",
    "MANAGER_APPROVAL_EXPIRED",
    "MANAGER_APPROVAL_ALREADY_USED",
    "MANAGER_APPROVAL_NOT_FOUND",
    "MANAGER_APPROVAL_ACTION_MISMATCH",
    "MANAGER_APPROVAL_RESOURCE_MISMATCH",
    "MANAGER_APPROVAL_RESOURCE_TYPE_MISMATCH",
    "MANAGER_APPROVAL_REQUESTER_MISMATCH",
)

internal fun requiresNewActionApproval(code: String): Boolean = code.trim().uppercase() in NEW_APPROVAL_CODES

/** Hasil belum pasti atau konflik sementara: idempotencyKey yang sama wajib dipakai ulang. */
internal fun isAmbiguousTransactionActionError(code: String): Boolean =
    code.startsWith("HTTP_5") || code in setOf(
        "NETWORK_TIMEOUT",
        "NETWORK_UNAVAILABLE",
        "CONNECTION_FAILED",
        "CONNECT_TIMEOUT",
        "CONNECTION_INTERRUPTED",
        "INVALID_RESPONSE",
        "EMPTY_BODY",
        "STOCK_VERSION_CONFLICT",
    )

/** `409 TRANSACTION_ALREADY_FINAL` dengan `details.status = REFUNDED` (keputusan dari code + details). */
internal fun isTransactionAlreadyRefundedError(code: String, details: JsonObject?): Boolean =
    finalStatusOf(code, details) == "REFUNDED"

/** `409 TRANSACTION_ALREADY_FINAL` dengan `details.status = VOIDED`. */
internal fun isTransactionAlreadyVoidedError(code: String, details: JsonObject?): Boolean =
    finalStatusOf(code, details) == "VOIDED"

/** Key yang sama dipakai untuk payload berbeda: cek status terbaru sebelum membuat key baru. */
internal fun isTransactionActionIdempotencyConflictError(code: String): Boolean =
    code.trim().uppercase() == "IDEMPOTENCY_KEY_REUSED"

private fun finalStatusOf(code: String, details: JsonObject?): String? {
    if (code.trim().uppercase() != "TRANSACTION_ALREADY_FINAL") return null
    return (details?.get("status") as? JsonPrimitive)?.contentOrNull?.trim()?.uppercase()
}
