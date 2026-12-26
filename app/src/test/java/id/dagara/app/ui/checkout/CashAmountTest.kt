package id.dagara.app.ui.checkout

import android.app.Application
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uang diterima: "uang pas" selalu sama dengan total terbaru, sedangkan yang diketik kasir tidak pernah diubah. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashAmountTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    // B-6: mengisi ongkir mengembalikan uang diterima ke uang pas

    @Test fun `mengisi ongkir tidak mengubah uang yang sudah diketik`() = phone { phone ->
        phone.fillCart(PaymentMethod.TUNAI, amount = "100000")
        phone.app.toggleDelivery(true)
        phone.app.updateDeliveryFee("25000")

        assertEquals("100000", phone.app.uiState.value.amountPaidInput)
        assertEquals("ongkir di luar total", BigDecimal("70000"), phone.app.uiState.value.finalTotal)
    }

    @Test fun `pemisah ribuan dan sen nol dibaca sebagai rupiah yang sama`() = phone { phone ->
        phone.fillCart(PaymentMethod.TUNAI)
        val typed = mapOf("80000" to 80_000L, "80.000" to 80_000L, "1.250.000" to 1_250_000L, "80000,00" to 80_000L, "80.000,0" to 80_000L)
        for ((raw, rupiah) in typed) {
            phone.app.onAmountPaidChanged(raw)
            val state = phone.app.uiState.value
            assertNull(raw, state.paymentProblem())
            assertEquals(raw, 0, state.amountTendered().compareTo(rupiah.toBigDecimal()))
        }
    }

    // B-7: uang pas tetap di atas total server yang lebih rendah

    @Test fun `uang pas ikut turun bila total server lebih rendah`() = phone { phone ->
        phone.server.catalogPrice = 65_000L
        phone.fillCart(PaymentMethod.TUNAI)
        phone.app.refreshPaymentPreview()
        advanceUntilIdle()

        assertEquals("65000", phone.app.uiState.value.amountPaidInput)
    }

    @Test fun `uang yang diketik tetap walau total server berubah ke atas atau ke bawah`() = phone { phone ->
        phone.fillCart(PaymentMethod.TUNAI, amount = "75000")
        for (price in listOf(65_000L, 80_000L)) {
            phone.server.catalogPrice = price
            phone.app.refreshPaymentPreview()
            advanceUntilIdle()
            assertEquals("75000", phone.app.uiState.value.amountPaidInput)
        }
    }

    @Test fun `total yang berubah saat tombol ditekan tidak langsung ditagih`() = phone { phone ->
        phone.fillCart(PaymentMethod.QRIS)
        phone.server.catalogPrice = 80_000L
        phone.press()

        assertTrue("kiriman tidak berangkat", phone.server.attempts.isEmpty())
        assertEquals(BigDecimal("80000"), phone.app.uiState.value.finalTotal)
        assertEquals(listOf<Long?>(70_000L, 80_000L), phone.app.uiState.value.priceChangeNotice!!.let { listOf(it.expectedTotal, it.actualTotal) })

        phone.press()
        assertEquals("ditekan lagi dengan total baru", listOf<Long?>(80_000L), phone.server.sales.map { it.command.expectedTotal })
    }

    @Test fun `uang kurang tidak pernah dianggap uang pas saat offline`() = phone { phone ->
        phone.goOffline()
        phone.sell(PaymentMethod.TUNAI, amount = "50000")

        assertEquals(0, phone.localSales())
        assertTrue(phone.app.uiState.value.cartItems.isNotEmpty())
    }

    @Test fun `ganti metode bolak-balik dengan pembulatan selalu menghasilkan total yang benar`() {
        // unit pembulatan -> total tunai untuk tagihan 70.260
        for ((unit, cashTotal) in listOf(0 to 70_260L, 100 to 70_300L, 500 to 70_500L, 1000 to 70_000L)) {
            var state = CheckoutUiState(cashRoundingUnit = unit)
                .recalculateCheckoutState(listOf(CartItem("prod-1", "Semen", BigDecimal("70260"), BigDecimal.ONE)), null)
            repeat(2) {
                // Setiap pasangan cara bayar dilewati, dari dan ke Tunai maupun di antara yang lain.
                for (method in PaymentMethod.entries.flatMap { from -> PaymentMethod.entries.flatMap { to -> listOf(from, to) } }) {
                    state = state.withPaymentMethod(method)
                    // Hanya pembayaran lunas yang ada tunainya yang dibulatkan; DP dan tempo tidak.
                    val isRounded = method == PaymentMethod.TUNAI || method == PaymentMethod.CAMPUR
                    assertEquals("pembulatan $unit, $method", if (isRounded) cashTotal else 70_260L, state.finalTotal.toLong())
                    if (method == PaymentMethod.TUNAI) assertEquals("uang pas", cashTotal.toString(), state.amountPaidInput)
                }
            }
        }
    }

    @Test fun `kembali ke Tunai mulai dari uang pas, mengetuk Tunai lagi tidak menghapus ketikan`() = phone { phone ->
        phone.fillCart(PaymentMethod.TUNAI, amount = "100000")
        phone.app.selectPaymentMethod(PaymentMethod.TUNAI)
        assertEquals("100000", phone.app.uiState.value.amountPaidInput)

        phone.app.selectPaymentMethod(PaymentMethod.TRANSFER)
        phone.app.selectPaymentMethod(PaymentMethod.TUNAI)
        assertEquals("70000", phone.app.uiState.value.amountPaidInput)
    }

    @Test fun `ketikan pesanan lama tidak terbawa ke pesanan berikutnya`() = phone { phone ->
        phone.sell(PaymentMethod.TUNAI, amount = "100000")
        phone.app.startNewSale()
        phone.app.addProduct(cement())
        advanceUntilIdle()
        assertEquals("70000", phone.app.uiState.value.amountPaidInput)
    }

    @Test fun `nominal cepat masuk akal untuk total kecil dan besar`() {
        val expected = mapOf(
            3_000L to listOf(5_000L, 10_000L),
            7_500L to listOf(10_000L, 20_000L),
            10_000L to listOf(15_000L, 20_000L),
            19_500L to listOf(20_000L, 50_000L),
            45_000L to listOf(50_000L, 100_000L),
            100_000L to listOf(110_000L, 150_000L),
            181_000L to listOf(190_000L, 200_000L),
            1_250_000L to listOf(1_300_000L, 1_500_000L),
            0L to emptyList(),
        )
        for ((total, amounts) in expected) assertEquals("total $total", amounts, cashQuickAmounts(total))
    }

    private fun phone(body: suspend TestScope.(CheckoutPhone) -> Unit) = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        body(phone)
        phone.close()
    }
}
