package id.dagara.app.data.payments

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.remote.PreDispatchIOException
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.form.FakeStore
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtPaymentSubmitterTest {
    private val store = FakeStore()
    private var answer: RepositoryResult<String> = RepositoryResult.Success("ok")
    private val sent = mutableListOf<Pair<DebtPayment, String>>()
    private var keys = 0
    private var nowMillis = 10L
    private val submitter = DebtPaymentSubmitter(
        type = DebtPaymentType.RECEIVABLE,
        partyId = "c-1",
        store = store,
        newKey = { "k${++keys}" },
        clockMillis = { nowMillis },
        post = { payment, key ->
            assertEquals("ditulis ke HP sebelum berangkat", key, store.records.getValue(SCOPE).idempotencyKey)
            sent += payment to key
            answer
        },
    )
    private val payment = DebtPayment(DebtPaymentType.RECEIVABLE, "c-1", 400L, "transfer", "BCA \"01\"", "titip", listOf("n-1", "n-2"))

    private fun error(status: Int?, code: String) = RepositoryResult.Error(code, "Pesan server.", httpStatus = status)

    private suspend fun leaveUncertain(): UncertainDebtPayment {
        answer = RepositoryResult.Exception(IOException("terputus"))
        return (submitter.send(payment) as DebtPaymentResult.Uncertain).sent
    }

    @Test
    fun firstTry_onlyAClearAnswerRemovesTheRecord() = runTest {
        val clear = listOf(error(400, "VALIDATION_ERROR"), error(401, "UNAUTHORIZED"), error(409, "SESSION_NOT_OPEN"), error(429, "RATE_LIMITED"))
        for (item in clear) {
            answer = item
            assertEquals(item.code, DebtPaymentResult.Refused("Pesan server."), submitter.send(payment))
            assertTrue(store.records.isEmpty())
        }
        val unclear = listOf(
            error(null, "NETWORK_TIMEOUT"), error(408, "REQUEST_TIMEOUT"), error(409, "CONFLICT"), error(500, "INTERNAL_SERVER_ERROR"),
            error(502, "HTTP_502"), error(503, "SERVICE_UNAVAILABLE"), RepositoryResult.Exception(IOException()),
        )
        for (item in unclear) {
            store.records.clear()
            answer = item
            assertTrue("$item", submitter.send(payment) is DebtPaymentResult.Uncertain)
            assertEquals(PendingSubmissionStatus.AMBIGUOUS, store.records.getValue(SCOPE).status)
        }
    }

    @Test
    fun requestThatNeverLeftThePhone_isNotUncertain_butARecheckThatNeverLeftStaysUncertain() = runTest {
        answer = RepositoryResult.Exception(PreDispatchIOException(IOException("offline")))
        assertTrue(submitter.send(payment) is DebtPaymentResult.Refused)
        assertTrue(store.records.isEmpty())

        val uncertain = leaveUncertain()
        answer = RepositoryResult.Exception(PreDispatchIOException(IOException("offline")))
        assertTrue(submitter.checkAgain(uncertain) is DebtPaymentResult.Uncertain)
        assertEquals(uncertain, submitter.uncertain())
    }

    @Test
    fun recheck_isSettledOnlyByAnAnswerThatComesAfterTheKeyLookup() = runTest {
        for (item in listOf(
            error(401, "UNAUTHORIZED"), error(403, "FORBIDDEN"), error(429, "RATE_LIMITED"), error(426, "APP_UPDATE_REQUIRED"),
            error(404, "HTTP_404"), error(409, "CONFLICT"), error(500, "INTERNAL_SERVER_ERROR"), error(null, "NETWORK_TIMEOUT"),
        )) {
            store.records.clear()
            val uncertain = leaveUncertain()
            answer = item
            assertTrue("$item", submitter.checkAgain(uncertain) is DebtPaymentResult.Uncertain)
            assertEquals("$item", uncertain, submitter.uncertain())
        }
        for (item in listOf(error(400, "VALIDATION_ERROR"), error(404, "RECEIVABLE_NOT_FOUND"), error(409, "SESSION_NOT_OPEN"), error(422, "X"))) {
            store.records.clear()
            val uncertain = leaveUncertain()
            answer = item
            assertEquals(DebtPaymentResult.Refused("Pembayaran sebelumnya tidak tersimpan. Pesan server."), submitter.checkAgain(uncertain))
            assertNull(submitter.uncertain())
        }
        store.records.clear()
        val uncertain = leaveUncertain()
        answer = error(409, "IDEMPOTENCY_KEY_REUSED")
        val refused = submitter.checkAgain(uncertain) as DebtPaymentResult.Refused
        assertTrue("tidak boleh mengaku belum tersimpan", refused.message.startsWith("Pembayaran sebelumnya sudah ada di server."))
    }

    @Test
    fun aReusedKey_sendsTheUserToTheHistory_withoutClaimingItWasNotSaved() = runTest {
        for (isRecheck in listOf(false, true)) {
            val uncertain = if (isRecheck) leaveUncertain() else null
            answer = error(409, "IDEMPOTENCY_KEY_REUSED")
            val refused = (uncertain?.let { submitter.checkAgain(it) } ?: submitter.send(payment)) as DebtPaymentResult.Refused
            assertTrue("periksa lagi=$isRecheck", refused.needsHistory)
            assertFalse(refused.message, refused.message.contains("tidak tersimpan") || refused.message.contains("belum tersimpan"))
            assertNull("tidak ada lagi yang dikirim ulang", submitter.uncertain())
        }
        answer = error(409, "SESSION_NOT_OPEN")
        assertFalse((submitter.send(payment) as DebtPaymentResult.Refused).needsHistory)
    }

    @Test
    fun recheckAfterTheServerForgotTheKey_sendsTheUserToThePaymentHistory() = runTest {
        val refusals = listOf(error(500, "INTERNAL_SERVER_ERROR"), error(409, "RECEIVABLE_ALREADY_PAID"))
        for (item in refusals) {
            store.records.clear()
            nowMillis = 10L
            val uncertain = leaveUncertain()
            nowMillis += 31L * 24L * 3_600_000L
            answer = item
            val refused = submitter.checkAgain(uncertain) as DebtPaymentResult.Refused
            assertTrue(refused.message, refused.message.contains("Lihat tab Pembayaran dulu"))
            assertFalse("bisa saja sudah tersimpan", refused.message.contains("tidak tersimpan"))
            assertNull(submitter.uncertain())
        }
        for (item in listOf(error(401, "UNAUTHORIZED"), error(503, "SERVICE_UNAVAILABLE"), RepositoryResult.Exception(IOException()))) {
            store.records.clear()
            nowMillis = 10L
            val uncertain = leaveUncertain()
            nowMillis += 31L * 24L * 3_600_000L
            answer = item
            assertTrue("$item", submitter.checkAgain(uncertain) is DebtPaymentResult.Uncertain)
        }
    }

    @Test
    fun anotherPaymentCannotBeSent_whileOneIsUncertain() = runTest {
        val uncertain = leaveUncertain()
        assertEquals(DebtPaymentResult.Uncertain(uncertain, null), submitter.send(payment.copy(amount = 500L)))
        assertEquals(1, sent.size)

        answer = RepositoryResult.Success("ok")
        assertEquals(DebtPaymentResult.Saved("ok", payment), submitter.checkAgain(uncertain))
        assertEquals(sent[0], sent[1])
        submitter.send(payment)
        assertNotEquals(sent[1].second, sent[2].second)
    }

    @Test
    fun paymentIsNotSent_whenItCannotBeWrittenToThePhone() = runTest {
        store.canSave = false
        assertTrue(submitter.send(payment) is DebtPaymentResult.Refused)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun unreadableRecordIsDroppedOnce_andAReadableOneIsKept() = runTest {
        assertFalse(submitter.dropUnreadable())
        store.records[SCOPE] = PendingSubmissionRecord(SCOPE, "k", "{rusak", status = PendingSubmissionStatus.AMBIGUOUS, createdAt = 1L, updatedAt = 1L)
        assertTrue(submitter.dropUnreadable())
        assertFalse(submitter.dropUnreadable())
        leaveUncertain()
        assertFalse(submitter.dropUnreadable())
    }

    @Test
    fun uncertainPaymentsNeverExpire_andAreListedOldestFirst() = runTest {
        for (type in DebtPaymentType.entries) {
            assertTrue(PendingSubmissionScopes.neverExpires(type.scope("x")))
            for ((id, at) in listOf("baru" to 20L, "lama" to 5L)) {
                val item = UncertainDebtPayment(payment.copy(type = type, partyId = id), "k-$id", at)
                store.save(item.record(PendingSubmissionStatus.IN_FLIGHT, at))
            }
            assertEquals(listOf("lama", "baru"), store.uncertainDebtPayments(type).map { it.payment.partyId })
        }
        assertFalse("bentuk lama per nota tetap kedaluwarsa", PendingSubmissionScopes.neverExpires(PendingSubmissionScopes.supplierPayment("p-1")))
    }

    private companion object {
        const val SCOPE = "receivable-pay:c-1:batch"
    }
}
