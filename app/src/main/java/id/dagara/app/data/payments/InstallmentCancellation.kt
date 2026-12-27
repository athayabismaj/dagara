package id.dagara.app.data.payments

import id.dagara.app.data.local.database.InMemoryPendingSubmissionStore
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.isClearRefusal
import id.dagara.app.data.repository.settlesEarlierRequest
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Pembatalan satu pembayaran piutang atau hutang supplier, satuan atau gabungan, dibekukan sebelum dikirim. */
@Serializable
data class InstallmentCancellation(
    val paymentId: String,
    /** Pelanggan, atau supplier untuk pembayaran hutang. */
    @SerialName("customerName") val partyName: String,
    val amount: Long,
    val reason: String,
    /** Shift yang uangnya berkurang. `null` untuk selain tunai, dan untuk tunai yang bukan dari laci. */
    val cashSessionId: String? = null,
    val cashierName: String? = null,
    val isCash: Boolean = false,
)

/** Pembatalan yang sudah dikirim dan jawabannya belum pasti. Isi dan kuncinya tidak berubah sampai ada kepastian. */
data class UncertainInstallmentCancellation(
    val cancellation: InstallmentCancellation,
    val idempotencyKey: String,
    val sentAt: Long,
    val type: DebtPaymentType = DebtPaymentType.RECEIVABLE,
) {
    internal val scope: String get() = type.cancelScope(cancellation.paymentId)

    internal fun record(status: PendingSubmissionStatus, now: Long) = PendingSubmissionRecord(
        scope = scope,
        idempotencyKey = idempotencyKey,
        intentJson = json.encodeToString(cancellation),
        status = status,
        createdAt = sentAt,
        updatedAt = now,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

        internal fun from(record: PendingSubmissionRecord): UncertainInstallmentCancellation? =
            from(record.scope, record.idempotencyKey, record.intentJson, record.createdAt)

        fun from(scope: String, idempotencyKey: String, intentJson: String, sentAt: Long): UncertainInstallmentCancellation? {
            val cancellation = runCatching { json.decodeFromString<InstallmentCancellation>(intentJson) }.getOrNull() ?: return null
            val type = if (PendingSubmissionScopes.isSupplierCancel(scope)) DebtPaymentType.SUPPLIER else DebtPaymentType.RECEIVABLE
            return UncertainInstallmentCancellation(cancellation, idempotencyKey, sentAt, type).takeIf { it.scope == scope.trim() }
        }
    }
}

private fun DebtPaymentType.cancelScope(paymentId: String): String = when (this) {
    DebtPaymentType.RECEIVABLE -> PendingSubmissionScopes.receivableCancel(paymentId)
    DebtPaymentType.SUPPLIER -> PendingSubmissionScopes.supplierCancel(paymentId)
}

/** Semua pembatalan pembayaran sejenis yang belum pasti di HP ini, yang tertua dulu. */
suspend fun PendingSubmissionStore.uncertainInstallmentCancellations(type: DebtPaymentType): List<UncertainInstallmentCancellation> =
    loadByScopePrefix(type.cancelScope("")).mapNotNull(UncertainInstallmentCancellation::from).sortedBy { it.sentAt }

sealed interface CancelInstallmentResult<out R> {
    data class Saved<R>(val cancellation: InstallmentCancellation, val receipt: R) : CancelInstallmentResult<R>

    /** Ditolak server, jadi pasti belum tersimpan. */
    data class Refused(val error: RepositoryResult.Error) : CancelInstallmentResult<Nothing>

    /** Tidak pernah meninggalkan HP. */
    data class NotSent(val message: String) : CancelInstallmentResult<Nothing>

    data class Uncertain(val sent: UncertainInstallmentCancellation) : CancelInstallmentResult<Nothing>
}

/**
 * Kiriman ditulis ke HP sebelum berangkat, satu catatan per pembayaran, dan dihapus hanya setelah ada kepastian. Selama belum pasti,
 * yang boleh dikirim hanya isi dan kunci yang sama, termasuk shiftnya, sehingga dua laci tidak berkurang untuk satu pembatalan.
 */
class InstallmentCancelSubmitter<R>(
    private val type: DebtPaymentType,
    store: PendingSubmissionStore?,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val reverse: suspend (InstallmentCancellation, idempotencyKey: String) -> RepositoryResult<R>,
) {
    private val store: PendingSubmissionStore = store ?: InMemoryPendingSubmissionStore()

    suspend fun uncertain(paymentId: String): UncertainInstallmentCancellation? {
        val record = store.load(type.cancelScope(paymentId)) ?: return null
        // Isinya rusak: tidak bisa diperiksa lagi, dan status pembayaran yang baru dimuat sudah menjawabnya.
        return UncertainInstallmentCancellation.from(record) ?: null.also { store.clear(record.scope) }
    }

    suspend fun send(cancellation: InstallmentCancellation): CancelInstallmentResult<R> {
        uncertain(cancellation.paymentId)?.let { return CancelInstallmentResult.Uncertain(it) }
        val sent = UncertainInstallmentCancellation(cancellation, "${type.cancelKeyPrefix}-${newKey()}", clockMillis(), type)
        if (!store.save(sent.record(PendingSubmissionStatus.IN_FLIGHT, clockMillis()))) {
            return CancelInstallmentResult.NotSent("Belum bisa disimpan di HP ini. Coba lagi.")
        }
        return settle(sent, isFirstTry = true)
    }

    /** Mengirim ulang isi dan kunci yang sama: server menjawab hasil yang lama, atau menyimpannya bila memang belum ada. */
    suspend fun checkAgain(sent: UncertainInstallmentCancellation): CancelInstallmentResult<R> = settle(sent, isFirstTry = false)

    private suspend fun settle(sent: UncertainInstallmentCancellation, isFirstTry: Boolean): CancelInstallmentResult<R> {
        val answer = reverse(sent.cancellation, sent.idempotencyKey)
        val result = when {
            answer is RepositoryResult.Success -> CancelInstallmentResult.Saved(sent.cancellation, answer.data)
            isFirstTry && ServerUnavailabilityClassifier.neverLeftPhone(answer) ->
                CancelInstallmentResult.NotSent("Belum terkirim. Periksa internet lalu coba lagi.")
            answer is RepositoryResult.Error && (if (isFirstTry) answer.isClearRefusal else answer.settlesEarlierRequest()) ->
                CancelInstallmentResult.Refused(answer)
            else -> CancelInstallmentResult.Uncertain(sent)
        }
        when (result) {
            is CancelInstallmentResult.Uncertain -> store.save(sent.record(PendingSubmissionStatus.AMBIGUOUS, clockMillis()))
            else -> store.clear(sent.scope)
        }
        return result
    }
}

private val DebtPaymentType.cancelKeyPrefix: String
    get() = when (this) {
        DebtPaymentType.RECEIVABLE -> "rcv-rev"
        DebtPaymentType.SUPPLIER -> "sup-rev"
    }

fun receivableCancelSubmitter(
    repository: ReceivableRepository,
    store: PendingSubmissionStore?,
    newKey: () -> String,
): InstallmentCancelSubmitter<ReceivablePaymentReceipt> = InstallmentCancelSubmitter(DebtPaymentType.RECEIVABLE, store, newKey) { cancellation, key ->
    with(cancellation) { repository.reverseReceivablePayment(ReverseReceivablePaymentCommand(paymentId, reason, key, cashSessionId)) }
}

fun supplierCancelSubmitter(
    repository: PurchasingRepository,
    store: PendingSubmissionStore?,
    newKey: () -> String,
): InstallmentCancelSubmitter<SupplierPaymentEntry> = InstallmentCancelSubmitter(DebtPaymentType.SUPPLIER, store, newKey) { cancellation, key ->
    repository.reverseSupplierPayment(cancellation.paymentId, cancellation.reason, key)
}
