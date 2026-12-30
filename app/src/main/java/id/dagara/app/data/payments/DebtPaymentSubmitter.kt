package id.dagara.app.data.payments

import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.local.database.InMemoryPendingSubmissionStore
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.hasCode
import id.dagara.app.data.repository.isClearRefusal
import id.dagara.app.data.repository.isKeyForgotten
import id.dagara.app.data.repository.judgedByKeyAge
import id.dagara.app.data.repository.settlesEarlierRequest
import java.util.UUID

sealed interface DebtPaymentResult<out R> {
    data class Saved<R>(val receipt: R, val payment: DebtPayment) : DebtPaymentResult<R>

    /** Pasti belum tersimpan. Bila [needsHistory], itu tidak pasti dan riwayat pembayarannya harus dilihat dulu. */
    data class Refused(val message: String, val needsHistory: Boolean = false) : DebtPaymentResult<Nothing>

    /** [message] terisi bila ada yang perlu diketahui pengguna selain jawabannya belum sampai. */
    data class Uncertain(val sent: UncertainDebtPayment, val message: String?) : DebtPaymentResult<Nothing>

    /**
     * Pasti belum tersimpan: shift penerimanya terlalu lama ditutup. Kirimannya tetap disimpan sampai kasir memilih
     * [DebtPaymentSubmitter.sendToOpenShift] atau [DebtPaymentSubmitter.discard].
     */
    data class ShiftClosedTooLong(val sent: UncertainDebtPayment, val message: String? = null) : DebtPaymentResult<Nothing>
}

/**
 * Bayar piutang dan bayar hutang supplier. Kiriman ditulis ke HP sebelum berangkat dan dihapus hanya setelah ada kepastian. Selama
 * belum pasti, yang boleh dikirim hanya isi dan kunci yang sama, juga setelah aplikasi mati, sehingga uang tidak tercatat dua kali.
 */
class DebtPaymentSubmitter<R>(
    private val type: DebtPaymentType,
    private val partyId: String,
    store: PendingSubmissionStore?,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val post: suspend (payment: DebtPayment, idempotencyKey: String) -> RepositoryResult<R>,
) {
    private val store: PendingSubmissionStore = store ?: InMemoryPendingSubmissionStore()
    private val scope = type.scope(partyId)

    suspend fun uncertain(): UncertainDebtPayment? = store.load(scope)?.let(UncertainDebtPayment::from)

    /** Membuang catatan yang isinya rusak. `true` bila ada, supaya pengguna diminta melihat riwayat pembayaran. */
    suspend fun dropUnreadable(): Boolean {
        val record = store.load(scope) ?: return false
        if (UncertainDebtPayment.from(record) != null) return false
        store.clear(scope)
        return true
    }

    suspend fun send(payment: DebtPayment): DebtPaymentResult<R> {
        require(payment.type == type && payment.partyId == partyId)
        uncertain()?.let { return DebtPaymentResult.Uncertain(it, null) }
        val sent = UncertainDebtPayment(payment, "${type.keyPrefix}-${newKey()}", clockMillis())
        if (!store.save(sent.record(PendingSubmissionStatus.IN_FLIGHT, clockMillis()))) {
            return DebtPaymentResult.Refused("Pembayaran belum bisa disimpan di HP ini. Coba lagi.")
        }
        return settle(sent, post(payment, sent.idempotencyKey), isFirstTry = true)
    }

    /** Mengirim ulang isi dan kunci yang sama: server menjawab hasil yang lama, atau menyimpannya bila memang belum ada. */
    suspend fun checkAgain(sent: UncertainDebtPayment): DebtPaymentResult<R> =
        settle(sent, post(sent.payment, sent.idempotencyKey).judgedByKeyAge(sent.sentAt, clockMillis()), isFirstTry = false)

    /**
     * Mencatat kiriman yang ditolak [DebtPaymentResult.ShiftClosedTooLong] di shift yang sedang terbuka. Kuncinya sama, dan pilihan
     * ini ditulis ke HP sebelum berangkat, jadi pemeriksaan sesudahnya tidak kembali ke shift lama.
     */
    suspend fun sendToOpenShift(sent: UncertainDebtPayment): DebtPaymentResult<R> {
        val moved = sent.copy(payment = sent.payment.copy(cashSessionId = null))
        if (!store.save(moved.record(PendingSubmissionStatus.IN_FLIGHT, clockMillis()))) {
            return DebtPaymentResult.ShiftClosedTooLong(sent, "Pilihanmu belum bisa disimpan di HP ini. Coba lagi.")
        }
        return checkAgain(moved)
    }

    /** Melepas kiriman yang ditolak [DebtPaymentResult.ShiftClosedTooLong]. Tidak boleh dipakai untuk yang belum pasti. */
    suspend fun discard(sent: UncertainDebtPayment) {
        if (store.load(scope)?.idempotencyKey == sent.idempotencyKey) store.clear(scope)
    }

    private suspend fun settle(sent: UncertainDebtPayment, answer: RepositoryResult<R>, isFirstTry: Boolean): DebtPaymentResult<R> {
        val result = when {
            answer is RepositoryResult.Success -> DebtPaymentResult.Saved(answer.data, sent.payment)
            isFirstTry && ServerUnavailabilityClassifier.neverLeftPhone(answer) ->
                DebtPaymentResult.Refused(
                    // Tanpa internet, halaman bayar sudah menulis sebabnya.
                    if (UserFacingErrorMapper.hasInternet()) "Pembayaran belum terkirim. ${UserFacingErrorMapper.TROUBLE}" else "Pembayaran belum terkirim.",
                )
            answer !is RepositoryResult.Error || !answer.isDecisive(isFirstTry) -> DebtPaymentResult.Uncertain(sent, answer.noteWhileUncertain())
            answer.hasCode(ApiErrorCodes.CASH_SESSION_CLOSED_TOO_LONG) && sent.payment.cashSessionId != null -> DebtPaymentResult.ShiftClosedTooLong(sent)
            // Kuncinya dicari lebih dulu, jadi jawaban ini juga memastikan kiriman sebelumnya tidak tersimpan.
            answer.hasCode(ApiErrorCodes.CASH_SESSION_NOT_FOUND) -> DebtPaymentResult.Refused(SHIFT_NOT_FOUND)
            answer.hasCode(ApiErrorCodes.IDEMPOTENCY_KEY_REUSED) -> DebtPaymentResult.Refused(sent.reusedKeyMessage(isFirstTry), needsHistory = true)
            isFirstTry -> DebtPaymentResult.Refused(answer.message)
            else -> DebtPaymentResult.Refused("Pembayaran sebelumnya tidak tersimpan. ${answer.message}")
        }
        when (result) {
            is DebtPaymentResult.Uncertain, is DebtPaymentResult.ShiftClosedTooLong -> store.save(sent.record(PendingSubmissionStatus.AMBIGUOUS, clockMillis()))
            else -> store.clear(scope)
        }
        return result
    }

    private fun UncertainDebtPayment.reusedKeyMessage(isFirstTry: Boolean): String = when {
        isFirstTry -> "Pembayaran ini mungkin sudah tersimpan. Lihat pembayarannya dulu sebelum mencatat lagi."
        isKeyForgotten(sentAt, clockMillis()) ->
            "Pembayaran ini sudah lebih dari 30 hari, jadi tidak bisa dipastikan otomatis lagi. Lihat tab Pembayaran dulu sebelum mencatat lagi."
        else -> "Pembayaran sebelumnya sudah tercatat. Lihat tab Pembayaran dulu sebelum mencatat lagi."
    }

    private fun RepositoryResult.Error.isDecisive(isFirstTry: Boolean): Boolean = if (isFirstTry) isClearRefusal else settlesEarlierRequest()

    private fun RepositoryResult<*>.noteWhileUncertain(): String? = (this as? RepositoryResult.Error)?.takeIf { it.isClearRefusal }?.message

    private companion object {
        const val SHIFT_NOT_FOUND = "Cicilan belum tersimpan, karena shift yang menerima uangnya tidak ditemukan di akunmu. Isianmu tetap ada. " +
            "Periksa Kas shift, lalu simpan lagi."
    }
}
