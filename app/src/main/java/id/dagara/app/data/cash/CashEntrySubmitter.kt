package id.dagara.app.data.cash

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.model.label
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CashEntryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.judgedByKeyAge
import id.dagara.app.ui.common.toRupiahText
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Kas masuk, kas keluar, atau pembatalan catatan yang sudah dikirim dan jawabannya belum pasti. Isi, shift, dan kuncinya tidak
 * berubah sampai ada kepastian.
 */
data class UncertainCashEntry(
    val shiftId: String,
    val idempotencyKey: String,
    val type: CashMovementType,
    val amount: Long,
    val category: String,
    val description: String,
    val sentAt: Long,
    /** Terisi bila yang dikirim adalah pembatalan catatan itu. */
    val cancels: CancelledEntry? = null,
) {
    @Serializable
    data class CancelledEntry(val entryId: String, val reason: String, val type: CashMovementType)

    val scope: String
        get() = when {
            cancels != null -> PendingSubmissionScopes.cashCancel(shiftId)
            type == CashMovementType.CASH_IN -> PendingSubmissionScopes.cashIn(shiftId)
            else -> PendingSubmissionScopes.cashOut(shiftId)
        }

    /** Bentuk ini juga dipakai versi lama, jadi catatan yang tertinggal darinya tetap terbaca. */
    val intent: String get() = "$AMOUNT$amount$CATEGORY$category$DESCRIPTION$description"

    val title: String get() = if (cancels != null) "Pembatalan ${type.label.lowercase()}" else type.label

    internal fun record(status: PendingSubmissionStatus, now: Long) = PendingSubmissionRecord(
        scope = scope, idempotencyKey = idempotencyKey, intentJson = intent, payloadJson = cancels?.let { json.encodeToString(it) },
        status = status, createdAt = sentAt, updatedAt = now,
    )

    companion object {
        private const val AMOUNT = "amount="
        private const val CATEGORY = "|category="
        private const val DESCRIPTION = "|description="
        private val json = Json { ignoreUnknownKeys = true }

        fun from(record: PendingSubmissionRecord): UncertainCashEntry? =
            from(record.scope, record.idempotencyKey, record.intentJson, record.payloadJson, record.createdAt)

        fun from(scope: String, idempotencyKey: String, intent: String, payload: String?, sentAt: Long): UncertainCashEntry? {
            val cancels = if (PendingSubmissionScopes.isCashCancel(scope)) {
                payload?.let { runCatching { json.decodeFromString<CancelledEntry>(it) }.getOrNull() } ?: return null
            } else {
                null
            }
            return UncertainCashEntry(
                shiftId = PendingSubmissionScopes.cashEntryShiftId(scope),
                idempotencyKey = idempotencyKey,
                type = cancels?.type ?: if (PendingSubmissionScopes.isCashIn(scope)) CashMovementType.CASH_IN else CashMovementType.CASH_OUT,
                amount = intent.removePrefix(AMOUNT).substringBefore(CATEGORY).toLongOrNull() ?: return null,
                category = intent.substringAfter(CATEGORY, "").substringBefore(DESCRIPTION),
                description = intent.substringAfter(DESCRIPTION, ""),
                sentAt = sentAt,
                cancels = cancels,
            )
        }
    }
}

sealed interface CashEntrySendResult {
    /** Tersimpan, atau catatannya memang sudah dibatalkan. */
    data object Saved : CashEntrySendResult

    /** Pasti belum berangkat, jadi aman dicatat di HP. */
    data object NeverLeft : CashEntrySendResult

    /** Pasti belum tersimpan. */
    data class Refused(val message: String, val code: String?) : CashEntrySendResult

    /** Pasti belum tersimpan, dan shiftnya sudah ditutup. Uangnya sudah berpindah, jadi harus menyusul lewat antrean. */
    data class ShiftClosed(val entry: UncertainCashEntry) : CashEntrySendResult
    data class Uncertain(val entry: UncertainCashEntry, val message: String?) : CashEntrySendResult
}

/**
 * Kas masuk, kas keluar, dan pembatalan langsung ke server. Kiriman ditulis ke HP sebelum berangkat dan dihapus hanya setelah ada
 * kepastian, sehingga kiriman ulang selalu membawa kunci, isi, dan shift yang sama, juga setelah aplikasi mati atau shift berganti.
 */
class CashEntrySubmitter(
    private val store: PendingSubmissionStore,
    private val repository: CashEntryRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) {
    /** Yang belum pasti di shift mana pun; yang tertua diselesaikan lebih dulu. */
    suspend fun uncertain(): UncertainCashEntry? = PendingSubmissionScopes.CASH_ENTRY_PREFIXES.flatMap { store.loadByScopePrefix(it) }
        .sortedBy { it.createdAt }.firstNotNullOfOrNull(UncertainCashEntry::from)

    suspend fun record(shiftId: String, type: CashMovementType, amount: Long, category: String, description: String): CashEntrySendResult {
        val usedCategory = category.trim().ifEmpty { CashEntryCategories.OTHER }.take(MAX_CATEGORY_LENGTH)
        return send(UncertainCashEntry(shiftId, newKey(), type, amount, usedCategory, description.trim().ifEmpty { usedCategory }, clockMillis()))
    }

    suspend fun cancel(shiftId: String, entry: CashEntry, reason: String): CashEntrySendResult = send(
        UncertainCashEntry(
            shiftId, newKey(), entry.type, entry.amount, entry.category, entry.note, clockMillis(),
            cancels = UncertainCashEntry.CancelledEntry(entry.id, reason.trim(), entry.type),
        )
    )

    suspend fun checkAgain(entry: UncertainCashEntry): CashEntrySendResult {
        val answer = post(entry)
        // Pembatalan dijawab server dari status catatannya sendiri, jadi umur kuncinya tidak berpengaruh.
        return settle(entry, if (entry.cancels == null) answer.judgedByKeyAge(entry.sentAt, clockMillis()) else answer, isFirstTry = false)
    }

    /** Dipanggil setelah [CashEntrySendResult.ShiftClosed] aman dicatat di antrean. */
    suspend fun forget(entry: UncertainCashEntry) = store.clear(entry.scope)

    private suspend fun send(entry: UncertainCashEntry): CashEntrySendResult {
        uncertain()?.let { return CashEntrySendResult.Uncertain(it, null) }
        if (!store.save(entry.record(PendingSubmissionStatus.IN_FLIGHT, clockMillis()))) {
            return CashEntrySendResult.Refused("${entry.title} belum bisa disimpan di HP ini. Coba lagi.", code = null)
        }
        return settle(entry, post(entry), isFirstTry = true)
    }

    private suspend fun post(entry: UncertainCashEntry): RepositoryResult<CashEntry> = when (val cancels = entry.cancels) {
        null -> repository.record(entry.shiftId, entry.type, entry.idempotencyKey, entry.amount, entry.category, entry.description)
        else -> repository.cancel(entry.shiftId, cancels.type, cancels.entryId, entry.idempotencyKey, cancels.reason)
    }

    private suspend fun settle(entry: UncertainCashEntry, answer: RepositoryResult<CashEntry>, isFirstTry: Boolean): CashEntrySendResult {
        val error = answer as? RepositoryResult.Error
        val result = when {
            answer is RepositoryResult.Success || error.hasCode(ApiErrorCodes.CASH_ENTRY_ALREADY_VOIDED) -> CashEntrySendResult.Saved
            answer.isUnanswered() -> when {
                isFirstTry && ServerUnavailabilityClassifier.neverLeftPhone(answer) -> CashEntrySendResult.NeverLeft
                else -> CashEntrySendResult.Uncertain(entry, null)
            }
            // Server menolak sebelum mencari kuncinya, jadi kiriman sebelumnya tetap belum diketahui.
            !isFirstTry && answer.isRefusedBeforeLookup() -> CashEntrySendResult.Uncertain(entry, error?.message)
            // Server mencari kuncinya sebelum memeriksa shift, jadi jawaban ini berarti kiriman pertama tidak pernah tersimpan.
            !isFirstTry && entry.cancels == null && error.hasCode(ApiErrorCodes.SESSION_NOT_OPEN) -> CashEntrySendResult.ShiftClosed(entry)
            else -> CashEntrySendResult.Refused(refusalText(error), error?.code)
        }
        when (result) {
            is CashEntrySendResult.Uncertain -> store.save(entry.record(PendingSubmissionStatus.AMBIGUOUS, clockMillis()))
            is CashEntrySendResult.ShiftClosed -> Unit
            else -> store.clear(entry.scope)
        }
        return result
    }

    private fun refusalText(error: RepositoryResult.Error?): String = when {
        error == null -> UserFacingErrorMapper.message()
        error.hasCode(ApiErrorCodes.CASH_DRAWER_INSUFFICIENT) -> {
            val inDrawer = (error.details?.get("expectedCash") as? JsonPrimitive)?.longOrNull
            if (inDrawer != null) "Kas di laci hanya ${inDrawer.toBigDecimal().toRupiahText()}." else "Kas di laci tidak cukup."
        }
        error.hasCode(ApiErrorCodes.SESSION_NOT_OPEN) -> "Shift sudah ditutup."
        error.hasCode(ApiErrorCodes.CASH_ENTRY_NOT_FOUND) || error.hasCode(ApiErrorCodes.CASH_SESSION_NOT_FOUND) -> "Catatan ini tidak ditemukan."
        error.hasCode(ApiErrorCodes.IDEMPOTENCY_KEY_REUSED) -> "Lihat Aktivitas kas shift ini dulu sebelum mencatat lagi."
        else -> error.message
    }

    /** Hanya 4xx yang memutuskan nasib kiriman. `CONFLICT` tidak: kiriman dengan kunci yang sama masih diproses. */
    private fun RepositoryResult<*>.isUnanswered(): Boolean = this !is RepositoryResult.Error ||
        httpStatus !in CLIENT_ERRORS || httpStatus == HTTP_TIMEOUT || hasCode(ApiErrorCodes.CONFLICT)

    private fun RepositoryResult<*>.isRefusedBeforeLookup(): Boolean =
        this is RepositoryResult.Error && (httpStatus in RETRYABLE_REFUSALS || ServerUnavailabilityClassifier.isAuthError(this))

    private fun RepositoryResult.Error?.hasCode(code: String): Boolean = this?.code?.trim().equals(code, ignoreCase = true)

    private companion object {
        const val MAX_CATEGORY_LENGTH = 100
        const val HTTP_TIMEOUT = 408
        val CLIENT_ERRORS = 400..499
        val RETRYABLE_REFUSALS = setOf(401, 403, 429)
    }
}
