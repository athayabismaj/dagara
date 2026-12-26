package id.dagara.app.data.cash

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.util.UUID

/** Kas keluar yang sudah dikirim dan jawabannya belum pasti. Isi, shift, dan kuncinya tidak berubah sampai ada kepastian. */
data class UncertainCashOut(
    val shiftId: String,
    val idempotencyKey: String,
    val amount: Long,
    val category: String,
    val description: String,
    val sentAt: Long,
) {
    val scope: String get() = PendingSubmissionScopes.cashOut(shiftId)

    /** Bentuk ini juga dipakai versi lama, jadi catatan yang tertinggal darinya tetap terbaca. */
    val intent: String get() = "$AMOUNT$amount$CATEGORY$category$DESCRIPTION$description"

    companion object {
        private const val AMOUNT = "amount="
        private const val CATEGORY = "|category="
        private const val DESCRIPTION = "|description="

        fun from(record: PendingSubmissionRecord): UncertainCashOut? =
            from(record.scope, record.idempotencyKey, record.intentJson, record.createdAt)

        fun from(scope: String, idempotencyKey: String, intent: String, sentAt: Long): UncertainCashOut? {
            return UncertainCashOut(
                shiftId = PendingSubmissionScopes.cashOutShiftId(scope),
                idempotencyKey = idempotencyKey,
                amount = intent.removePrefix(AMOUNT).substringBefore(CATEGORY).toLongOrNull() ?: return null,
                category = intent.substringAfter(CATEGORY, "").substringBefore(DESCRIPTION),
                description = intent.substringAfter(DESCRIPTION, ""),
                sentAt = sentAt,
            )
        }
    }
}

sealed interface CashOutResult {
    data object Saved : CashOutResult

    /** Pasti belum berangkat, jadi aman dicatat di HP. */
    data object NeverLeft : CashOutResult

    /** Pasti belum tersimpan. */
    data class Refused(val message: String) : CashOutResult
    data class Uncertain(val cashOut: UncertainCashOut, val message: String?) : CashOutResult
}

/**
 * Kas keluar langsung ke server. Kiriman ditulis ke HP sebelum berangkat dan dihapus hanya setelah ada kepastian, sehingga
 * kiriman ulang selalu membawa kunci, isi, dan shift yang sama, juga setelah aplikasi mati atau shift berganti.
 */
class CashOutSubmitter(
    private val store: PendingSubmissionStore,
    private val post: suspend (UncertainCashOut) -> RepositoryResult<CashExpense>,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) {
    /** Yang belum pasti di shift mana pun; yang tertua diselesaikan lebih dulu. */
    suspend fun uncertain(): UncertainCashOut? = store.loadByScopePrefix(PendingSubmissionScopes.CASH_OUT_PREFIX)
        .sortedBy { it.createdAt }.firstNotNullOfOrNull(UncertainCashOut::from)

    suspend fun send(shiftId: String, amount: Long, category: String, description: String): CashOutResult {
        uncertain()?.let { return CashOutResult.Uncertain(it, null) }
        val usedCategory = category.trim().ifEmpty { DEFAULT_CATEGORY }.take(MAX_CATEGORY_LENGTH)
        val cashOut = UncertainCashOut(
            shiftId, newKey(), amount, usedCategory, description.trim().ifEmpty { usedCategory }, clockMillis(),
        )
        if (!store.save(cashOut.record(PendingSubmissionStatus.IN_FLIGHT))) return CashOutResult.Refused("Kas keluar belum bisa disimpan di HP ini. Coba lagi.")
        return settle(cashOut, post(cashOut), isFirstTry = true)
    }

    suspend fun checkAgain(cashOut: UncertainCashOut): CashOutResult = settle(cashOut, post(cashOut), isFirstTry = false)

    private suspend fun settle(cashOut: UncertainCashOut, answer: RepositoryResult<CashExpense>, isFirstTry: Boolean): CashOutResult {
        val problem = (answer as? RepositoryResult.Error)?.message
        val result = when {
            answer is RepositoryResult.Success -> CashOutResult.Saved
            answer.isUnanswered() -> when {
                isFirstTry && ServerUnavailabilityClassifier.neverLeftPhone(answer) -> CashOutResult.NeverLeft
                else -> CashOutResult.Uncertain(cashOut, null)
            }
            // Server menolak sebelum mencari kuncinya, jadi kiriman sebelumnya tetap belum diketahui.
            !isFirstTry && answer.isRefusedBeforeLookup() -> CashOutResult.Uncertain(cashOut, problem)
            else -> CashOutResult.Refused(problem ?: UserFacingErrorMapper.message())
        }
        if (result is CashOutResult.Uncertain) store.save(cashOut.record(PendingSubmissionStatus.AMBIGUOUS)) else store.clear(cashOut.scope)
        return result
    }

    private fun UncertainCashOut.record(status: PendingSubmissionStatus) = PendingSubmissionRecord(
        scope = scope, idempotencyKey = idempotencyKey, intentJson = intent, status = status, createdAt = sentAt, updatedAt = clockMillis(),
    )

    /** Hanya 4xx yang memutuskan nasib kiriman. `CONFLICT` tidak: kiriman dengan kunci yang sama masih diproses. */
    private fun RepositoryResult<*>.isUnanswered(): Boolean = this !is RepositoryResult.Error ||
        httpStatus !in CLIENT_ERRORS || code.equals(ApiErrorCodes.CONFLICT, ignoreCase = true)

    private fun RepositoryResult<*>.isRefusedBeforeLookup(): Boolean =
        this is RepositoryResult.Error && (httpStatus in RETRYABLE_REFUSALS || ServerUnavailabilityClassifier.isAuthError(this))

    companion object {
        const val DEFAULT_CATEGORY = "Lainnya"
        private const val MAX_CATEGORY_LENGTH = 100
        private val CLIENT_ERRORS = 400..499
        private val RETRYABLE_REFUSALS = setOf(401, 403, 429)
    }
}

suspend fun CashReconciliationRepository.send(cashOut: UncertainCashOut): RepositoryResult<CashExpense> =
    addExpense(cashOut.shiftId, cashOut.idempotencyKey, cashOut.amount, cashOut.category, cashOut.description)
