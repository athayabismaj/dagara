package id.dagara.app.data.transactions

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.RefundDisposition
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ReversalType(
    val finalStatus: String,
    val approvalAction: ManagerApprovalAction,
    internal val keyPrefix: String,
    internal val scopePrefix: String,
    /** Versi lama hanya punya satu catatan untuk semua nota. */
    internal val oldScope: String,
) {
    VOID(
        "VOIDED", ManagerApprovalAction.VOID_TRANSACTION, "void-mobile-",
        PendingSubmissionScopes.CASHIER_VOID_PREFIX, PendingSubmissionScopes.CASHIER_VOID,
    ),
    REFUND(
        "REFUNDED", ManagerApprovalAction.REFUND_TRANSACTION, "refund-mobile-",
        PendingSubmissionScopes.CASHIER_REFUND_PREFIX, PendingSubmissionScopes.CASHIER_REFUND,
    ),
    ;

    fun scope(transactionId: String): String = scopePrefix + transactionId.trim()

    companion object {
        fun ofScope(scope: String): ReversalType? = entries.firstOrNull { scope.trim().startsWith(it.scopePrefix) || scope.trim() == it.oldScope }

        fun ofFinalStatus(status: String): ReversalType? = entries.firstOrNull { it.finalStatus.equals(status.trim(), ignoreCase = true) }
    }
}

/** Pembatalan atau refund satu nota, dibekukan sebelum dikirim. PIN pemilik tidak pernah ada di sini. */
data class TransactionReversal(
    val type: ReversalType,
    val transactionId: String,
    val reason: String,
    /** Hanya untuk refund. */
    val disposition: RefundDisposition? = null,
    val managerApprovalId: String? = null,
    /** Untuk daftar yang belum pasti; `null` pada catatan dari versi lama. */
    val receiptNumber: String? = null,
) {
    internal fun toJson(): String = json.encodeToString(Saved(transactionId, reason, disposition?.name, managerApprovalId, receiptNumber))

    /** Nama kolomnya sama dengan versi lama, jadi catatan yang tertinggal darinya tetap terbaca. */
    @Serializable
    private data class Saved(
        val transactionId: String,
        val reason: String,
        val dispositionName: String? = null,
        val managerApprovalId: String? = null,
        val receiptNumber: String? = null,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

        fun fromJson(type: ReversalType, text: String): TransactionReversal? = runCatching {
            val saved = json.decodeFromString<Saved>(text)
            val disposition = RefundDisposition.entries.firstOrNull { it.name.equals(saved.dispositionName?.trim(), ignoreCase = true) }
            TransactionReversal(type, saved.transactionId, saved.reason, disposition, saved.managerApprovalId, saved.receiptNumber)
                .takeIf { it.transactionId.isNotBlank() && it.reason.isNotBlank() && (type == ReversalType.VOID || disposition != null) }
        }.getOrNull()
    }
}

/** Pembatalan atau refund yang sudah dikirim dan jawabannya belum pasti. Isi dan kuncinya tidak berubah sampai ada kepastian. */
data class UncertainReversal(val reversal: TransactionReversal, val idempotencyKey: String, val sentAt: Long) {
    internal val scope: String get() = reversal.type.scope(reversal.transactionId)

    internal fun record(status: PendingSubmissionStatus, now: Long) = PendingSubmissionRecord(
        scope = scope,
        idempotencyKey = idempotencyKey,
        intentJson = reversal.toJson(),
        status = status,
        createdAt = sentAt,
        updatedAt = now,
    )

    companion object {
        internal fun from(record: PendingSubmissionRecord): UncertainReversal? =
            from(record.scope, record.idempotencyKey, record.intentJson, record.createdAt)

        fun from(scope: String, idempotencyKey: String, intentJson: String, sentAt: Long): UncertainReversal? {
            val reversal = ReversalType.ofScope(scope)?.let { TransactionReversal.fromJson(it, intentJson) } ?: return null
            return UncertainReversal(reversal, idempotencyKey, sentAt)
        }
    }
}

/** Semua pembatalan dan refund yang belum pasti di HP ini, yang tertua dulu. */
suspend fun PendingSubmissionStore.uncertainReversals(): List<UncertainReversal> = ReversalType.entries
    .flatMap { loadByScopePrefix(it.scopePrefix) + listOfNotNull(load(it.oldScope)) }
    .mapNotNull(UncertainReversal::from)
    .sortedBy { it.sentAt }

/** Uang yang kembali ke pembeli lewat satu cara bayar. */
data class ReturnedMoney(val method: String, val amount: BigDecimal) {
    val isCash: Boolean get() = method.equals("CASH", ignoreCase = true) || method.equals("TUNAI", ignoreCase = true)
}

/**
 * Uang yang kembali bila nota ini dibatalkan atau direfund, per cara bayar. Sama dengan yang dibalik server: hanya pembayaran saat
 * penjualan. Cicilan piutang tidak ikut, karena harus dibatalkan pemilik lebih dulu.
 */
fun CashTransactionDetail.moneyToReturn(): List<ReturnedMoney> = payments
    .filter { it.amount > BigDecimal.ZERO && it.paymentSource.equals("CHECKOUT", ignoreCase = true) }
    .groupBy { ReturnedMoney(it.method, it.amount).run { if (isCash) "CASH" else it.method.trim().uppercase() } }
    .map { (method, paid) -> ReturnedMoney(method, paid.sumOf { it.amount }) }
