package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.ui.common.UiText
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Sisa batas kredit = batas − piutang terakhir yang diketahui − penjualan tempo di HP ini yang belum terkirim. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CustomerCreditTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `penjualan tempo berturut-turut saat offline ikut dihitung`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(limit = 1_000_000, outstanding = 900_000)
        phone.goOffline()

        phone.sell(PaymentMethod.HUTANG, customer)
        assertFalse(phone.isWarnedAboutLimit())
        phone.sell(PaymentMethod.HUTANG, customer)
        assertTrue("70.000 kedua melewati batas", phone.isWarnedAboutLimit())
        assertEquals("tetap tersimpan; server yang memutuskan", 2, phone.localSales())
        phone.close()
    }

    @Test fun `memakai piutang terakhir yang tersimpan, lengkap dengan waktu datanya`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val yesterday = phone.now - 86_400_000L
        val customer = phone.knowCustomer(limit = 1_000_000, outstanding = 900_000, at = yesterday)
        phone.goOffline()
        phone.sell(PaymentMethod.DP, customer, amount = "30000")

        phone.fillCart(PaymentMethod.HUTANG, customer)
        val state = phone.app.uiState.value
        assertEquals(yesterday, state.customerCredit!!.dataAtMillis)
        assertEquals("900.000 + sisa DP 40.000", 940_000, state.customerCredit!!.used.toInt())
        assertEquals(60_000, state.customerCredit!!.left.toInt())
        assertEquals(CreditStatus.EXCEEDED, state.creditStatus)
        phone.close()
    }

    @Test fun `piutang yang sudah terkirim tetap dihitung sampai data pelanggan diambil lagi`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(limit = 1_000_000, outstanding = 0)
        phone.goOffline()
        phone.sell(PaymentMethod.HUTANG, customer)
        val sale = phone.database.transactionDao().getNonDeletedForCashier("kasir-1").single()
        phone.now += 60_000
        phone.database.transactionDao().markSynced(sale.localId, "tx-9", SyncStatus.SYNCED, phone.now, phone.now, receiptNumber = null)

        phone.fillCart(PaymentMethod.HUTANG, customer)
        assertEquals(70_000, phone.app.uiState.value.customerCredit!!.used.toInt())

        phone.now += 60_000
        phone.knowCustomer(limit = 1_000_000, outstanding = 70_000)
        phone.app.selectPaymentMethod(PaymentMethod.HUTANG)
        advanceUntilIdle()
        assertEquals("tidak terhitung dua kali", 70_000, phone.app.uiState.value.customerCredit!!.used.toInt())
        phone.close()
    }

    @Test fun `online memakai angka server yang baru, dan server yang memutuskan`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(limit = 1_000_000, outstanding = 0)
        phone.now += 1_000
        phone.customerServer.onServer = phone.customerServer.onServer!!.copy(outstandingAmount = ScaledDecimal2.ofWhole(950_000))
        phone.fillCart(PaymentMethod.HUTANG, customer)
        assertEquals(CreditStatus.REFUSED, phone.app.uiState.value.creditStatus)

        phone.app.selectPaymentMethod(PaymentMethod.TUNAI)
        assertEquals("lunas tidak menyentuh batas kredit", CreditStatus.FINE, phone.app.uiState.value.creditStatus)
        phone.close()
    }

    @Test fun `server tidak terjangkau hanya memperingatkan, bukan menolak`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(limit = 100_000, outstanding = 90_000)
        phone.now += 1_000
        phone.customerServer.isOffline = true
        phone.fillCart(PaymentMethod.HUTANG, customer)
        assertEquals(CreditStatus.EXCEEDED, phone.app.uiState.value.creditStatus)
        phone.close()
    }

    @Test fun `tanpa batas kredit tidak ada yang perlu diperingatkan`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(limit = 0, outstanding = 9_000_000)
        phone.fillCart(PaymentMethod.HUTANG, customer)
        assertFalse(phone.app.uiState.value.customerCredit!!.hasLimit)
        assertEquals(CreditStatus.FINE, phone.app.uiState.value.creditStatus)
        phone.close()
    }

    @Test fun `penjualan tempo online langsung terhitung bila setelahnya internet putus`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(limit = 1_000_000, outstanding = 900_000)
        phone.customerServer.isOffline = true
        phone.sell(PaymentMethod.HUTANG, customer)
        phone.goOffline()
        phone.fillCart(PaymentMethod.HUTANG, customer)
        assertEquals(970_000, phone.app.uiState.value.customerCredit!!.used.toInt())
        phone.close()
    }

    private fun CheckoutPhone.isWarnedAboutLimit(): Boolean =
        (app.uiState.value.errorEvent as? UiText.DynamicString)?.value.orEmpty().contains(CREDIT_EXCEEDED_OFFLINE_MESSAGE)
}
