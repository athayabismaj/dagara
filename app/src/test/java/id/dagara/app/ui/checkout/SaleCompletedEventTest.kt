package id.dagara.app.ui.checkout

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Kabar "penjualan pasti tersimpan" yang membuka laci dan mencetak struk: sekali per nota, dan hanya bila sudah tersimpan. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SaleCompletedEventTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `uang tunai yang masuk dikenali di semua cara bayar, online dan offline`() = runTest(dispatcher) {
        val expected = mapOf(
            PaymentMethod.TUNAI to true, PaymentMethod.TRANSFER to false, PaymentMethod.QRIS to false, PaymentMethod.HUTANG to false, PaymentMethod.DP to true,
        )
        for ((method, hasCash) in expected) for (isOffline in listOf(false, true)) {
            val phone = CheckoutPhone(this).also { it.open() }
            val customer = phone.knowCustomer(termDays = 7)
            if (isOffline) phone.goOffline()
            phone.sell(method, customer, amount = if (method == PaymentMethod.DP) "20000" else null)
            val (sale, isActive) = phone.completed.single()
            assertEquals("$method offline=$isOffline", hasCash, sale.hasCash)
            assertTrue(isActive)
            assertEquals(phone.app.uiState.value.completedSale, sale)
            phone.close()
        }
    }

    @Test fun `DP transfer tanpa tunai, bayar campur dengan tunai`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.fillCart(PaymentMethod.DP, phone.knowCustomer(termDays = 7), amount = "20000")
        phone.app.chooseDpMethod(PaymentMethod.TRANSFER)
        phone.press()
        phone.app.startNewSale()
        phone.fillCart(PaymentMethod.CAMPUR)
        phone.app.onMixedCashChanged("20000")
        phone.app.chooseMixedOtherMethod(PaymentMethod.QRIS)
        phone.app.fillMixedRest()
        phone.press()
        assertEquals(listOf(false, true), phone.completed.map { it.first.hasCash })
        phone.close()
    }

    @Test fun `belum pasti tidak dikabarkan sampai dipastikan, lalu tepat sekali`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.server.losesNextAnswer = true
        phone.sell(PaymentMethod.TUNAI)
        assertTrue(phone.completed.isEmpty())
        phone.press()
        assertEquals(listOf(true), phone.completed.map { it.second })
        phone.restart()
        phone.settle()
        assertEquals("aplikasi yang dibuka lagi tidak mengulang kabarnya", 1, phone.completed.size)
        phone.close()
    }

    @Test fun `pesanan parkir yang dipastikan ditandai bukan pesanan di keranjang`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.server.losesNextAnswer = true
        phone.sell(PaymentMethod.TUNAI)
        phone.app.holdCurrentCart("Pesanan A")
        phone.settle()
        phone.app.recheckOrder(phone.app.uiState.value.heldCarts.single().id)
        phone.settle()
        assertEquals(listOf(true to false), phone.completed.map { (sale, isActive) -> sale.hasCash to isActive })
        phone.close()
    }

    @Test fun `penjualan yang gagal disimpan tidak dikabarkan`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.goOffline()
        phone.crashAfter = 0
        phone.payAndDie()
        assertTrue(phone.completed.isEmpty())
        phone.restart()
        phone.assertOrderIntact()
        phone.close()
    }
}
