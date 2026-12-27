package id.dagara.app.data.transactions

import id.dagara.app.data.local.database.InMemoryPendingSubmissionStore
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.hasCode
import id.dagara.app.data.repository.isClearRefusal
import id.dagara.app.data.repository.settlesEarlierRequest
import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

sealed interface ReversalResult {
    /** Tersimpan oleh kiriman ini. [wasUncertain] bila baru diketahui setelah diperiksa lagi. */
    data class Saved(val reversal: TransactionReversal, val refund: TransactionRefundResult?, val wasUncertain: Boolean) : ReversalResult

    /** Nota sudah dibatalkan atau direfund lebih dulu, bukan oleh kiriman ini. */
    data class AlreadyFinal(val type: ReversalType) : ReversalResult

    /** Ditolak server, jadi pasti belum tersimpan. */
    data class Refused(val error: RepositoryResult.Error) : ReversalResult {
        val needsNewApproval: Boolean get() = isAboutApproval(error.code)
    }

    /** Tidak pernah meninggalkan HP. */
    data class NotSent(val message: String) : ReversalResult

    data class Uncertain(val sent: UncertainReversal) : ReversalResult
}

/**
 * Batalkan dan refund untuk kasir dan pemilik. Kiriman ditulis ke HP sebelum berangkat, satu catatan per nota, dan dihapus hanya
 * setelah ada kepastian. Selama belum pasti, yang boleh dikirim untuk nota itu hanya isi dan kunci yang sama.
 */
class TransactionReversalSubmitter(
    private val repository: CashReconciliationRepository,
    store: PendingSubmissionStore?,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val store: PendingSubmissionStore = store ?: InMemoryPendingSubmissionStore()

    suspend fun uncertain(transactionId: String): UncertainReversal? {
        moveRecordsOfOldVersion()
        return ReversalType.entries.firstNotNullOfOrNull { type ->
            val record = store.load(type.scope(transactionId)) ?: return@firstNotNullOfOrNull null
            // Isinya rusak: tidak bisa diperiksa lagi, dan status nota yang baru dimuat sudah menjawabnya.
            UncertainReversal.from(record) ?: null.also { store.clear(record.scope) }
        }
    }

    suspend fun send(reversal: TransactionReversal): ReversalResult {
        uncertain(reversal.transactionId)?.let { return ReversalResult.Uncertain(it) }
        val sent = UncertainReversal(reversal, reversal.type.keyPrefix + newKey(), clockMillis())
        if (!store.save(sent.record(PendingSubmissionStatus.IN_FLIGHT, clockMillis()))) return ReversalResult.NotSent("Belum bisa disimpan di HP ini. Coba lagi.")
        return settle(sent, isFirstTry = true)
    }

    /** Mengirim ulang isi dan kunci yang sama: server menjawab hasil yang lama, atau menyimpannya bila memang belum ada. */
    suspend fun checkAgain(sent: UncertainReversal): ReversalResult = settle(sent, isFirstTry = false)

    suspend fun forget(sent: UncertainReversal) = store.clear(sent.scope)

    private suspend fun settle(sent: UncertainReversal, isFirstTry: Boolean): ReversalResult {
        val answer = post(sent)
        val result = when {
            answer is RepositoryResult.Success -> ReversalResult.Saved(sent.reversal, answer.data, wasUncertain = !isFirstTry)
            isFirstTry && ServerUnavailabilityClassifier.neverLeftPhone(answer) ->
                ReversalResult.NotSent("Belum terkirim. Periksa internet lalu coba lagi.")
            answer is RepositoryResult.Error -> judge(sent, answer, isFirstTry)
            else -> ReversalResult.Uncertain(sent)
        }
        when (result) {
            is ReversalResult.Uncertain -> store.save(sent.record(PendingSubmissionStatus.AMBIGUOUS, clockMillis()))
            else -> store.clear(sent.scope)
        }
        return result
    }

    private suspend fun post(sent: UncertainReversal): RepositoryResult<TransactionRefundResult?> = with(sent.reversal) {
        when (type) {
            ReversalType.VOID -> repository.voidTransaction(transactionId, reason, sent.idempotencyKey, managerApprovalId).withoutData()
            ReversalType.REFUND ->
                repository.refundTransaction(transactionId, reason, checkNotNull(disposition), sent.idempotencyKey, managerApprovalId)
        }
    }

    /** Server memeriksa kunci, status nota, dan persetujuan dalam satu transaksi database, jadi penolakan sesudahnya berarti tidak tersimpan. */
    private suspend fun judge(sent: UncertainReversal, error: RepositoryResult.Error, isFirstTry: Boolean): ReversalResult {
        if (error.hasCode(ApiErrorCodes.IDEMPOTENCY_KEY_REUSED)) return judgeByNote(sent, error)
        if (!isFirstTry && isAboutApproval(error.code)) return ReversalResult.Uncertain(sent)
        val isDecisive = if (isFirstTry) error.isClearRefusal else error.settlesEarlierRequest(::comesAfterKeyLookup)
        if (!isDecisive) return ReversalResult.Uncertain(sent)
        return error.finalStatus()?.let(ReversalResult::AlreadyFinal) ?: ReversalResult.Refused(error)
    }

    /** Kuncinya sudah dipakai dengan isi lain, jadi hanya status notanya yang bisa menjawab. */
    private suspend fun judgeByNote(sent: UncertainReversal, error: RepositoryResult.Error): ReversalResult {
        val note = repository.getTransactionById(sent.reversal.transactionId) as? RepositoryResult.Success
            ?: return ReversalResult.Uncertain(sent)
        return when (val status = ReversalType.ofFinalStatus(note.data.status)) {
            null -> ReversalResult.Refused(error)
            sent.reversal.type -> ReversalResult.Saved(sent.reversal, refund = null, wasUncertain = true)
            else -> ReversalResult.AlreadyFinal(status)
        }
    }

    private suspend fun moveRecordsOfOldVersion() = ReversalType.entries.forEach { type ->
        val old = store.load(type.oldScope) ?: return@forEach
        val sent = UncertainReversal.from(old)
        val isMoved = sent == null || store.load(sent.scope) != null || store.save(old.copy(scope = sent.scope))
        if (isMoved) store.clear(old.scope)
    }

    private fun RepositoryResult<*>.withoutData(): RepositoryResult<TransactionRefundResult?> = when (this) {
        is RepositoryResult.Success -> RepositoryResult.Success(null)
        is RepositoryResult.Error -> this
        is RepositoryResult.Exception -> this
    }

    private fun RepositoryResult.Error.finalStatus(): ReversalType? {
        if (!hasCode(ApiErrorCodes.TRANSACTION_ALREADY_FINAL)) return null
        return (details?.get("status") as? JsonPrimitive)?.contentOrNull?.let(ReversalType::ofFinalStatus)
    }
}

private fun isAboutApproval(code: String): Boolean = code.trim().uppercase().startsWith("MANAGER_APPROVAL_")

private fun comesAfterKeyLookup(code: String): Boolean = isAboutApproval(code) || code == ApiErrorCodes.VOID_REQUIRES_OWNER
