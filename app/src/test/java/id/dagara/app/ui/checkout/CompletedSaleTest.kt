package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Pembayaran berhasil" menampilkan penjualan yang benar, tidak bisa hilang, dan tidak menyela pembeli lain. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CompletedSaleTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `angkanya sama untuk online dan offline di semua cara bayar`() = runTest(dispatcher) {
        val expected = mapOf(
            PaymentMethod.TUNAI to Triple(100_000L, 30_000L, 0L),
            PaymentMethod.TRANSFER to Triple(70_000L, 0L, 0L),
            PaymentMethod.QRIS to Triple(70_000L, 0L, 0L),
            PaymentMethod.HUTANG to Triple(0L, 0L, 70_000L),
            PaymentMethod.DP to Triple(20_000L, 0L, 50_000L),
        )
        for ((method, numbers) in expected) {
            val sales = listOf(false, true).map { isOffline ->
                val phone = CheckoutPhone(this).also { it.open() }
                val customer = phone.knowCustomer(termDays = 7)
                if (isOffline) phone.goOffline()
                phone.sell(method, customer, amount = if (method == PaymentMethod.DP) "20000" else if (method == PaymentMethod.TUNAI) "100000" else null)
                val done = phone.app.uiState.value.completedSale!!
                assertEquals("$method offline=$isOffline", numbers, Triple(done.received, done.change, done.remaining))
                assertEquals(70_000L, done.total)
                assertEquals("Budi", done.customerName)
                assertEquals(isOffline, done.isOffline)
                assertTrue(done.receiptNumber.startsWith("TRX-"))
                phone.close()
                done.copy(orderId = "", isOffline = false, receiptId = null)
            }
            assertEquals("$method", sales[0], sales[1])
        }
    }

    @Test fun `ongkos kirim ikut tertulis tetapi di luar total`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.fillCart(PaymentMethod.TUNAI)
        phone.app.toggleDelivery(true)
        phone.app.updateDeliveryFee("25000")
        phone.app.updateDeliveryAddress("Jl. Melati 5")
        phone.pay(PaymentMethod.TUNAI)
        val done = phone.app.uiState.value.completedSale!!
        assertEquals(listOf(70_000L, 25_000L), listOf(done.total, done.deliveryFee))
        assertTrue(done.hasDelivery)
        phone.close()
    }

    @Test fun `periksa lagi pesanan yang ditahan tidak menyela pembeli yang sedang dilayani`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.server.losesNextAnswer = true
        phone.sell(PaymentMethod.TUNAI)
        phone.app.holdCurrentCart("Pak Joko")
        advanceUntilIdle()
        phone.app.addProduct(cement())
        advanceUntilIdle()

        phone.app.recheckOrder(phone.app.uiState.value.heldCarts.single().id)
        advanceUntilIdle()

        val state = phone.app.uiState.value
        assertNull("layar berhasil pesanan lain tidak boleh muncul", state.completedSale)
        assertEquals(1, state.cartItems.size)
        val receipt = phone.server.sales.single().command.receiptNumber
        assertEquals("Pesanan \"Pak Joko\" sudah tersimpan, $receipt.", state.quickFeedbackMessage)
        phone.close()
    }

    @Test fun `transaksi baru mengosongkan semua sisa pesanan lama dan tidak muncul lagi`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer()
        phone.fillCart(PaymentMethod.TRANSFER, customer)
        phone.app.toggleDelivery(true)
        phone.app.updateDeliveryAddress("Jl. Melati 5")
        phone.pay(PaymentMethod.TRANSFER)
        phone.app.startNewSale()
        advanceUntilIdle()
        phone.restart()

        val state = phone.app.uiState.value
        assertNull(state.completedSale)
        assertNull(state.selectedCustomer)
        assertNull(state.transactionDiscount)
        assertNull(state.activeQuotationId)
        assertFalse(state.isDeliveryEnabled)
        assertEquals("", state.deliveryAddress)
        assertEquals(PaymentMethod.TUNAI, state.selectedPaymentMethod)
        assertEquals(BigDecimal.ZERO, state.finalTotal)
        phone.close()
    }

    @Test fun `penjualan yang ditolak tidak menampilkan berhasil`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.server.nextAnswer = RepositoryResult.Error("STOCK_INSUFFICIENT", "Stok kurang", 409)
        phone.sell(PaymentMethod.TUNAI)
        assertNull(phone.app.uiState.value.completedSale)
        assertEquals(1, phone.app.uiState.value.cartItems.size)
        phone.close()
    }
}
