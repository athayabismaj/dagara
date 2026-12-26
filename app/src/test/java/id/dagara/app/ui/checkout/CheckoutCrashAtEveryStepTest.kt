package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import java.net.ConnectException
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Aplikasi mati di setiap langkah penyimpanan. Setelah dibuka lagi: tepat satu nota, atau pesanan utuh yang belum terjual,
 * dan stok serta uang tunai di laci cocok dengannya.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutCrashAtEveryStepTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `penjualan offline`() = runTest(dispatcher) {
        everyCrashPoint { phone ->
            phone.connectivity.online = false
            phone.payAndDie()
            phone.restart()

            val sold = phone.localSales()
            if (sold == 0) phone.assertOrderIntact() else phone.assertSoldOnce()
            phone.finishOrderIfUnsold()
            assertEquals(1, phone.localSales())
            assertEquals(0, phone.server.sales.size)
            phone.assertChangeStillShown()
        }
    }

    @Test fun `kiriman yang tidak berangkat lalu disimpan offline`() = runTest(dispatcher) {
        everyCrashPoint { phone ->
            phone.server.nextAnswer = RepositoryResult.Exception(ConnectException("Connection refused"))
            phone.payAndDie()
            phone.server.nextAnswer = null
            phone.connectivity.online = true
            phone.restart()

            if (phone.localSales() == 0) phone.assertOrderIntact() else phone.assertSoldOnce()
            phone.finishOrderIfUnsold()
            assertEquals("nota di HP ditambah nota di server", 1, phone.localSales() + phone.server.sales.size)
            assertTrue(phone.uncertainRecords().isEmpty())
            phone.assertChangeStillShown()
        }
    }

    @Test fun `penjualan online`() = runTest(dispatcher) {
        everyCrashPoint { phone ->
            phone.payAndDie()
            phone.restart()

            phone.finishOrderIfUnsold()
            assertEquals(1, phone.server.sales.size)
            assertEquals(0, phone.localSales())
            assertTrue(phone.app.uiState.value.cartItems.isEmpty())
            assertTrue(phone.uncertainRecords().isEmpty())
            assertEquals("stok di HP", BigDecimal("49.00"), phone.stock())
            phone.assertChangeStillShown()
        }
    }

    /** Sisa dari versi sebelumnya, yang menghapus catatan belum pasti dalam langkah terpisah. */
    @Test fun `pesanan yang ternyata sudah di antrean ditutup tanpa dikirim lagi`() = runTest(dispatcher) {
        val phone = openPhone()
        phone.server.gate = CompletableDeferred()
        phone.server.nextAnswer = RepositoryResult.Exception(ConnectException("Connection refused"))
        phone.app.addProduct(cement())
        advanceUntilIdle()
        phone.pay()
        val leftover = phone.snapshotOrder()
        phone.server.gate!!.complete(Unit)
        advanceUntilIdle()
        phone.assertSoldOnce()

        phone.putBack(leftover)
        phone.restart()

        phone.assertSoldOnce()
        phone.assertChangeStillShown()
        assertTrue(phone.uncertainRecords().isEmpty())
        assertEquals("hanya kiriman yang tidak berangkat tadi", 1, phone.server.attempts.size)
        phone.close()
    }

    @Test fun `keranjang tidak bisa diubah selama menyimpan`() = runTest(dispatcher) {
        val phone = openPhone()
        phone.server.gate = CompletableDeferred()
        phone.app.addProduct(cement())
        advanceUntilIdle()
        phone.pay()

        phone.app.addProduct(cement())
        phone.app.selectPaymentMethod(PaymentMethod.TRANSFER)
        advanceUntilIdle()
        assertEquals(BigDecimal.ONE, phone.app.uiState.value.cartItems.single().quantity)
        assertEquals(PaymentMethod.TUNAI, phone.app.uiState.value.selectedPaymentMethod)
        phone.server.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, phone.server.sales.size)
        phone.close()
    }

    /** Mengulang [scenario] dengan aplikasi mati satu tulisan lebih lambat, sampai seluruh penyimpanan sempat selesai. */
    private suspend fun TestScope.everyCrashPoint(scenario: suspend TestScope.(CheckoutPhone) -> Unit) {
        var steps = 0
        while (true) {
            val phone = openPhone()
            phone.crashAfter = steps
            try {
                scenario(phone)
            } catch (failure: Throwable) {
                throw AssertionError("Aplikasi mati setelah $steps tulisan: ${failure.message}", failure)
            }
            val survived = phone.survived
            phone.close()
            if (survived) break
            steps++
        }
        assertTrue("penyimpanan harus punya beberapa langkah", steps > 3)
    }

    private suspend fun TestScope.openPhone(): CheckoutPhone = CheckoutPhone(this).also { it.open() }
}
