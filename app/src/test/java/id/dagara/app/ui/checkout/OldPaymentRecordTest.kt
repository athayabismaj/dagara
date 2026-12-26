package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.model.CheckoutPaymentLine
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pesanan belum pasti yang disimpan versi lama, dengan sampai lima baris pembayaran, masih bisa diperiksa setelah aplikasi diperbarui. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldPaymentRecordTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `tiga baris lama dikirim ulang persis seperti aslinya`() = runTest(dispatcher) {
        val lines = listOf(line("TUNAI", "20000"), line("TRANSFER", "30000", "BCA 111"), line("QRIS", "20000"))
        val phone = phoneWithOldRecord(lines, isDp = false)
        val state = phone.app.uiState.value
        assertTrue(state.hasAmbiguousCheckout)
        assertEquals(PaymentMethod.CAMPUR, state.selectedPaymentMethod)
        assertEquals(MixedPayment("20000", "50000", PaymentMethod.TRANSFER), state.mixedPayment)
        assertEquals(0, BigDecimal("70000").compareTo(state.finalTotal))

        phone.app.recheckOrder(state.activeOrderId)
        phone.settle()
        assertEquals(lines, phone.server.attempts.last().payments)
        assertEquals(phone.server.attempts.first().idempotencyKey, phone.server.attempts.last().idempotencyKey)
        assertEquals("tetap satu nota", 1, phone.server.sales.size)
        phone.close()
    }

    @Test fun `DP lama yang dibayar dua cara tampil sebagai satu jumlah DP`() = runTest(dispatcher) {
        val phone = phoneWithOldRecord(listOf(line("TUNAI", "10000"), line("TRANSFER", "15000")), isDp = true)
        val state = phone.app.uiState.value
        assertEquals(PaymentMethod.DP to "25000", state.selectedPaymentMethod to state.amountPaidInput)
        phone.close()
    }

    private fun line(method: String, amount: String, reference: String? = null) = CheckoutPaymentLine(method, amount, reference)

    /** Penjualan yang jawabannya hilang, lalu catatannya ditulis ulang dengan bentuk versi lama. */
    private suspend fun TestScope.phoneWithOldRecord(lines: List<CheckoutPaymentLine>, isDp: Boolean): CheckoutPhone {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.server.losesNextAnswer = true
        phone.sell(PaymentMethod.TUNAI)
        val record = phone.uncertainRecords().single()
        val saved = CheckoutPersistenceJson.decodeFromString<PersistedCheckoutPendingSubmission>(record.payloadJson!!)
        val old = saved.copy(
            command = saved.command.copy(payments = lines.map { PersistedCheckoutPaymentLine(it.method, it.amount, it.reference) }),
            isSplitPaymentEnabled = true,
            isSplitDpMode = isDp,
            splitPaymentLines = lines.map { PersistedSplitPaymentLine(id = it.method, method = it.method, amountInput = it.amount, reference = it.reference.orEmpty()) },
        )
        phone.database.pendingSubmissionDao().upsert(record.copy(payloadJson = CheckoutPersistenceJson.encodeToString(old)))
        phone.restart()
        return phone
    }
}
