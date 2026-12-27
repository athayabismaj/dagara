package id.dagara.app.ui.checkout

import android.app.Application
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 1 palet dan 3 sak semen yang sama dijual dalam satu nota, lewat ketukan yang tersedia bagi kasir. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DuaSatuanSatuNotaTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.isiKeranjang() = CheckoutPhone(this).also { phone ->
        phone.open()
        phone.server.unitFactors = mapOf("unit-palet" to 40L)
        val semen = cement().copy(secondaryUnitId = "unit-palet", secondaryUnitName = "Palet", secondaryUnitFactor = BigDecimal("40"))
        phone.app.addProduct(semen)
        phone.app.toggleCartItemUnit("prod-1", toSecondary = true)
        repeat(3) { phone.app.addProduct(semen) }
        phone.settle()
        assertEquals(listOf("1 Palet", "3 Sak"), phone.app.uiState.value.cartItems.map { "${it.quantity.toPlainString()} ${it.unitName}" })
        assertEquals(43 * 70_000L, phone.app.uiState.value.finalTotal.toLong())
    }

    @Test fun `online terkirim sebagai dua baris`() = runTest(dispatcher) {
        val phone = isiKeranjang()
        phone.app.onAmountPaidChanged("3010000")
        phone.app.prepareCheckout()
        phone.settle()
        assertEquals(listOf("unit-palet" to "1", null to "3"), phone.server.sales.single().command.items.map { it.unitId to it.quantity.toPlainString() })
        assertNotNull(phone.app.uiState.value.completedSale)
        phone.close()
    }

    @Test fun `offline masuk antrean sebagai dua baris`() = runTest(dispatcher) {
        val phone = isiKeranjang()
        phone.goOffline()
        phone.app.onAmountPaidChanged("3010000")
        phone.app.prepareCheckout()
        phone.settle()
        val items = phone.queuedSales().single().items
        assertEquals(listOf("unit-palet" to "1", "unit-sak" to "3"), items.map { it.unitId to it.qty.toPlainString() })
        assertEquals(43 * 70_000L, items.sumOf { it.subtotal })
        phone.close()
    }
}
