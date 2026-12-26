package id.dagara.app.ui.checkout

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Isi kiriman untuk setiap cara bayar: online dan offline harus menyimpan penjualan yang sama. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutSentPayloadTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun tunai() = runTest(dispatcher) { assertSent("PAID", "CASH 100000") { it.sell(PaymentMethod.TUNAI, amount = "100000") } }

    @Test fun transfer() = runTest(dispatcher) { assertSent("PAID", "TRANSFER 70000") { it.sell(PaymentMethod.TRANSFER) } }

    @Test fun qris() = runTest(dispatcher) { assertSent("PAID", "QRIS 70000") { it.sell(PaymentMethod.QRIS) } }

    @Test fun tempo() = runTest(dispatcher) { assertSent("CREDIT", "", dueDays = 14) { it.sell(PaymentMethod.HUTANG, it.knowCustomer()) } }

    @Test fun dp() = runTest(dispatcher) {
        assertSent("DOWN_PAYMENT", "CASH 20000", dueDays = 14) { it.sell(PaymentMethod.DP, it.knowCustomer(), amount = "20000") }
    }

    @Test fun `transfer dengan rekening dan nomor transfer`() = runTest(dispatcher) {
        assertSent("PAID", "TRANSFER 70000 BCA 7890 · 12345") { phone ->
            phone.app.onTransferAccountsChanged(accounts)
            phone.fillCart(PaymentMethod.TRANSFER)
            phone.app.onTransferReferenceChanged("12345")
            phone.press()
        }
    }

    @Test fun `DP lewat transfer ke rekening kedua`() = runTest(dispatcher) {
        assertSent("DOWN_PAYMENT", "TRANSFER 20000 Mandiri 5678", dueDays = 14) { phone ->
            phone.app.onTransferAccountsChanged(accounts)
            phone.fillCart(PaymentMethod.DP, phone.knowCustomer(), amount = "20000")
            phone.app.chooseDpMethod(PaymentMethod.TRANSFER)
            phone.app.chooseTransferAccount("mandiri")
            phone.press()
        }
    }

    @Test fun `campur tunai dan transfer, kelebihannya hanya dari tunai`() = runTest(dispatcher) {
        assertSent("PAID", "CASH 50000, TRANSFER 30000 BCA 7890") { phone ->
            phone.app.onTransferAccountsChanged(accounts)
            phone.fillCart(PaymentMethod.CAMPUR)
            phone.app.onMixedCashChanged("50000")
            phone.app.onMixedOtherChanged("30000")
            phone.press()
            assertEquals(10_000L, phone.app.uiState.value.completedSale!!.change)
        }
    }

    @Test fun `campur tunai dan QRIS dengan Isi sisanya`() = runTest(dispatcher) {
        assertSent("PAID", "CASH 50000, QRIS 20000") { phone ->
            phone.fillCart(PaymentMethod.CAMPUR)
            phone.app.chooseMixedOtherMethod(PaymentMethod.QRIS)
            phone.app.onMixedCashChanged("50000")
            phone.app.fillMixedRest()
            phone.press()
        }
    }

    private val accounts = listOf(
        TransferAccount("bca", "BCA", "123-456-7890", "Toko Maju"),
        TransferAccount("mandiri", "Mandiri", "987-00-1234-5678", "Toko Maju"),
    )

    private suspend fun TestScope.assertSent(type: String, payments: String, dueDays: Int? = null, sell: suspend (CheckoutPhone) -> Unit) {
        val online = CheckoutPhone(this).also { it.open() }
        sell(online)
        val sent = online.server.sales.single().command
        val plan = id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
            .plan(sent.paymentMethod, sent.amountPaid, sent.payments, sent.expectedTotal).getOrThrow()
        assertEquals("online", listOf(type, payments, dueDays, 70_000L), listOf(plan.paymentType, plan.payments.text(), sent.dueDays, sent.expectedTotal))
        online.close()

        val offline = CheckoutPhone(this).also { it.open() }
        offline.goOffline()
        sell(offline)
        val queued = offline.queuedSales().single()
        assertEquals("offline", listOf(type, payments, dueDays, 70_000L), listOf(queued.paymentType, queued.payments.text(), queued.dueDays, queued.totals.total))
        assertEquals("catatan", sent.notes, queued.notes)
        offline.close()
    }

    private fun List<id.dagara.app.data.remote.v1.CheckoutPaymentRequestDto>.text() =
        joinToString { listOfNotNull(it.method, it.amount, it.reference).joinToString(" ") }
}
