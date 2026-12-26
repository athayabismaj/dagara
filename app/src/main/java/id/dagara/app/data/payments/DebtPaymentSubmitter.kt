package id.dagara.app.data.payments

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import java.util.UUID

sealed interface DebtPaymentResult<out R> {
    data class Saved<R>(val receipt: R, val payment: DebtPayment) : DebtPaymentResult<R>

    /** Pasti belum tersimpan, atau tersimpan dengan isi lain yang harus dilihat dulu. */
    data class Refused(val message: String) : DebtPaymentResult<Nothing>

    /** [message] terisi bila ada yang perlu diketahui pengguna selain jawabannya belum sampai. */
    data class Uncertain(val sent: UncertainDebtPayment, val message: String?) : DebtPaymentResult<Nothing>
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
    private val store: PendingSubmissionStore = store ?: MemoryStore()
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
        settle(sent, post(sent.payment, sent.idempotencyKey), isFirstTry = false)

    private suspend fun settle(sent: UncertainDebtPayment, answer: RepositoryResult<R>, isFirstTry: Boolean): DebtPaymentResult<R> {
        val result = when {
            answer is RepositoryResult.Success -> DebtPaymentResult.Saved(answer.data, sent.payment)
            isFirstTry && ServerUnavailabilityClassifier.neverLeftPhone(answer) ->
                DebtPaymentResult.Refused("Pembayaran belum terkirim. Periksa internet lalu coba lagi.")
            answer !is RepositoryResult.Error || !answer.isDecisive(isFirstTry) -> DebtPaymentResult.Uncertain(sent, answer.noteWhileUncertain())
            isFirstTry -> DebtPaymentResult.Refused(answer.message)
            answer.hasCode(ApiErrorCodes.IDEMPOTENCY_KEY_REUSED) ->
                DebtPaymentResult.Refused("Pembayaran sebelumnya sudah ada di server. Lihat tab Pembayaran dulu sebelum mencatat lagi.")
            else -> DebtPaymentResult.Refused("Pembayaran sebelumnya tidak tersimpan. ${answer.message}")
        }
        when (result) {
            is DebtPaymentResult.Uncertain -> store.save(sent.record(PendingSubmissionStatus.AMBIGUOUS, clockMillis()))
            else -> store.clear(scope)
        }
        return result
    }

    /**
     * Hanya 4xx yang memutuskan nasib kiriman pertama. `CONFLICT` tidak: kiriman dengan kunci yang sama masih diproses.
     *
     * Saat memeriksa ulang syaratnya lebih ketat. Penolakan yang keluar sebelum server mencari kuncinya (belum masuk, terlalu
     * sering, aplikasi harus diperbarui) tidak mengatakan apa pun tentang kiriman sebelumnya.
     */
    private fun RepositoryResult.Error.isDecisive(isFirstTry: Boolean): Boolean {
        val status = httpStatus ?: return false
        if (status !in CLIENT_ERRORS || status == HTTP_TIMEOUT || hasCode(ApiErrorCodes.CONFLICT)) return false
        return isFirstTry || (status in STATUSES_AFTER_LOOKUP && !code.startsWith("HTTP_") && !ServerUnavailabilityClassifier.isAuthError(this))
    }

    private fun RepositoryResult<*>.noteWhileUncertain(): String? =
        (this as? RepositoryResult.Error)?.message?.takeIf { httpStatus in CLIENT_ERRORS && httpStatus != HTTP_TIMEOUT && !hasCode(ApiErrorCodes.CONFLICT) }

    private fun RepositoryResult.Error.hasCode(expected: String): Boolean = code.trim().equals(expected, ignoreCase = true)

    /** Untuk pemanggil tanpa penyimpanan, misalnya pratinjau. */
    private class MemoryStore : PendingSubmissionStore {
        private var record: PendingSubmissionRecord? = null
        override suspend fun load(scope: String) = record
        override suspend fun save(record: PendingSubmissionRecord): Boolean {
            this.record = record
            return true
        }
        override suspend fun clear(scope: String) {
            record = null
        }
        override suspend fun purgeExpired() = Unit
    }

    private companion object {
        const val HTTP_TIMEOUT = 408
        val CLIENT_ERRORS = 400..499
        val STATUSES_AFTER_LOOKUP = setOf(400, 404, 409, 422)
    }
}
