package id.dagara.app.ui.cashier.transactions

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability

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
    "TRANSACTION_ALREADY_FINAL" -> "Transaksi ini sudah dibatalkan atau direfund."
    "VOID_REQUIRES_OWNER" -> "Transaksi ini hanya bisa dibatalkan pemilik, karena bukan transaksimu atau shift-nya sudah ditutup."
    "TRANSACTION_HAS_RECEIVABLE_PAYMENTS" -> "Piutang transaksi ini sudah dicicil. Batalkan cicilannya lebih dulu."
    "SESSION_NOT_OPEN" -> "Buka shift dulu untuk refund."
    "STOCK_INSUFFICIENT" -> "Stok tidak mencukupi untuk memproses tindakan ini."
    "STOCK_VERSION_CONFLICT" -> "Stok sedang diperbarui. Coba lagi."
    "TRANSACTION_NOT_FOUND" -> "Transaksi tidak ditemukan di server."
    else -> fallback
}

internal const val TRANSACTION_ALREADY_VOIDED = "TRANSACTION_ALREADY_VOIDED"
internal const val TRANSACTION_ALREADY_REFUNDED = "TRANSACTION_ALREADY_REFUNDED"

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
