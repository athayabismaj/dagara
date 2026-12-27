package id.dagara.app.data.payments

import id.dagara.app.data.local.database.InMemoryPendingSubmissionStore
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.isClearRefusal
import id.dagara.app.data.repository.settlesEarlierRequest
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Pembatalan satu pembayaran piutang, satuan atau gabungan, dibekukan sebelum dikirim. */
@Serializable
data class InstallmentCancellation(
    val paymentId: String,
    val customerName: String,
    val amount: Long,
    val reason: String,
    /** Shift yang uangnya berkurang. `null` untuk selain tunai, dan untuk tunai yang bukan dari laci. */
    val cashSessionId: String? = null,
    val cashierName: String? = null,
    val isCash: Boolean = false,
)

/** Pembatalan yang sudah dikirim dan jawabannya belum pasti. Isi dan kuncinya tidak berubah sampai ada kepastian. */
data class UncertainInstallmentCancellation(val cancellation: InstallmentCancellation, val idempotencyKey: String, val sentAt: Long) {
    internal val scope: String get() = PendingSubmissionScopes.receivableCancel(cancellation.paymentId)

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
            return UncertainInstallmentCancellation(cancellation, idempotencyKey, sentAt).takeIf { it.scope == scope.trim() }
        }
    }
}

/** Semua pembatalan pembayaran piutang yang belum pasti di HP ini, yang tertua dulu. */
suspend fun PendingSubmissionStore.uncertainInstallmentCancellations(): List<UncertainInstallmentCancellation> =
    loadByScopePrefix(PendingSubmissionScopes.RECEIVABLE_CANCEL_PREFIX).mapNotNull(UncertainInstallmentCancellation::from).sortedBy { it.sentAt }

sealed interface CancelInstallmentResult {
    data class Saved(val cancellation: InstallmentCancellation, val receipt: ReceivablePaymentReceipt) : CancelInstallmentResult

    /** Ditolak server, jadi pasti belum tersimpan. */
    data class Refused(val error: RepositoryResult.Error) : CancelInstallmentResult

    /** Tidak pernah meninggalkan HP. */
    data class NotSent(val message: String) : CancelInstallmentResult

    data class Uncertain(val sent: UncertainInstallmentCancellation) : CancelInstallmentResult
}

/**
 * Kiriman ditulis ke HP sebelum berangkat, satu catatan per pembayaran, dan dihapus hanya setelah ada kepastian. Selama belum pasti,
 * yang boleh dikirim hanya isi dan kunci yang sama, termasuk shiftnya, sehingga dua laci tidak berkurang untuk satu pembatalan.
 */
class InstallmentCancelSubmitter(
    private val repository: ReceivableRepository,
    store: PendingSubmissionStore?,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val store: PendingSubmissionStore = store ?: InMemoryPendingSubmissionStore()

    suspend fun uncertain(paymentId: String): UncertainInstallmentCancellation? {
        val record = store.load(PendingSubmissionScopes.receivableCancel(paymentId)) ?: return null
        // Isinya rusak: tidak bisa diperiksa lagi, dan status pembayaran yang baru dimuat sudah menjawabnya.
        return UncertainInstallmentCancellation.from(record) ?: null.also { store.clear(record.scope) }
    }

    suspend fun send(cancellation: InstallmentCancellation): CancelInstallmentResult {
        uncertain(cancellation.paymentId)?.let { return CancelInstallmentResult.Uncertain(it) }
        val sent = UncertainInstallmentCancellation(cancellation, "rcv-rev-${newKey()}", clockMillis())
        if (!store.save(sent.record(PendingSubmissionStatus.IN_FLIGHT, clockMillis()))) {
            return CancelInstallmentResult.NotSent("Belum bisa disimpan di HP ini. Coba lagi.")
        }
        return settle(sent, isFirstTry = true)
    }

    /** Mengirim ulang isi dan kunci yang sama: server menjawab hasil yang lama, atau menyimpannya bila memang belum ada. */
    suspend fun checkAgain(sent: UncertainInstallmentCancellation): CancelInstallmentResult = settle(sent, isFirstTry = false)

    private suspend fun settle(sent: UncertainInstallmentCancellation, isFirstTry: Boolean): CancelInstallmentResult {
        val answer = with(sent.cancellation) {
            repository.reverseReceivablePayment(ReverseReceivablePaymentCommand(paymentId, reason, sent.idempotencyKey, cashSessionId))
        }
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
