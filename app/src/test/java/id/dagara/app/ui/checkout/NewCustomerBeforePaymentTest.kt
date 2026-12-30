package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.sync.v1.QueuedSendResult
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pelanggan yang dibuat saat offline dikirim sendiri sebelum pembayaran online. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NewCustomerBeforePaymentTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun CheckoutPhone.error() = app.uiState.value.errorEvent.toString()

    @Test fun `online dikirim dulu, lalu notanya memakai id server`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.sell(PaymentMethod.HUTANG, phone.addUnsentCustomer())
        assertEquals(1, phone.newCustomersSent.size)
        assertEquals("srv-dewi", phone.server.sales.single().command.customerId)
        assertNotNull(phone.app.uiState.value.completedSale)
        assertEquals(0, phone.localSales())
        phone.close()
    }

    @Test fun `pakai di keranjang saat keranjang masih dipulihkan tidak tertimpa isi lama`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val budi = phone.knowCustomer()
        phone.fillCart(PaymentMethod.TUNAI, phone.addUnsentCustomer())
        phone.restart { useCustomer(budi) }
        with(phone.app.uiState.value) {
            assertEquals("budi", selectedCustomer?.id)
            assertEquals(1, cartItems.size)
        }
        phone.close()
    }

    @Test fun `hanya melihat total tidak mengirim pelanggan`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.fillCart(PaymentMethod.HUTANG, phone.addUnsentCustomer())
        phone.app.refreshPaymentPreview()
        phone.settle()
        assertTrue(phone.newCustomersSent.isEmpty())
        phone.close()
    }

    @Test fun `ditolak menjelaskan sebabnya, isian tetap, dan bisa dicoba lagi`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.addUnsentCustomer()
        phone.newCustomerAnswer = QueuedSendResult.Refused("RATE_LIMITED", 429, null, retryAfterSeconds = 40)
        phone.fillCart(PaymentMethod.DP, customer, amount = "20000")
        val before = phone.app.uiState.value
        phone.press()
        assertTrue(phone.error(), "Pelanggan baru belum terkirim. Terlalu sering mencoba. Coba lagi dalam 40 detik" in phone.error())
        val after = phone.app.uiState.value
        assertEquals(before.cartItems, after.cartItems)
        assertEquals(customer.id, after.selectedCustomer?.id)
        assertEquals(before.amountPaidInput, after.amountPaidInput)
        assertEquals(PaymentMethod.DP, after.selectedPaymentMethod)
        assertFalse(after.isLoading)
        assertTrue(phone.server.sales.isEmpty())
        assertEquals("tidak diam-diam disimpan offline", 0, phone.localSales())

        phone.newCustomerAnswer = QueuedSendResult.Sent
        phone.press()
        assertEquals("srv-dewi", phone.server.sales.single().command.customerId)
        phone.close()
    }

    @Test fun `server tidak terjangkau, penjualannya disimpan di HP dan merujuk pelanggan yang sama`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.addUnsentCustomer()
        phone.newCustomerAnswer = QueuedSendResult.Unreachable
        phone.sell(PaymentMethod.HUTANG, customer)
        assertTrue(phone.server.sales.isEmpty())
        assertEquals(customer.id, phone.queuedSales().single().customerRef?.clientGeneratedId)
        assertNull(phone.app.uiState.value.errorEvent)
        phone.close()
    }

    @Test fun `minta persetujuan diskon juga mengirim pelanggannya dulu`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.server.requiresApproval = true
        phone.newCustomerAnswer = QueuedSendResult.Unreachable
        phone.fillCart(PaymentMethod.TUNAI, phone.addUnsentCustomer())
        val fifteen = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("15"))
        phone.app.openDiscountSheet(DiscountTarget.Nota)
        phone.app.saveDiscountSheet(fifteen, null)
        phone.settle()
        assertNull("tanpa server tidak ada yang bisa disetujui", phone.app.uiState.value.approvalRequest)
        assertNotNull(phone.app.uiState.value.discountSheet?.error)
        phone.newCustomerAnswer = QueuedSendResult.OwnedByOther
        phone.app.saveDiscountSheet(fifteen, null)
        phone.settle()
        assertEquals("sebabnya terbaca di lembar diskon", QueuedSendResult.OwnedByOther.problemText(), phone.app.uiState.value.discountSheet?.error)

        phone.newCustomerAnswer = QueuedSendResult.Sent
        phone.app.saveDiscountSheet(fifteen, null)
        phone.settle()
        assertNotNull(phone.app.uiState.value.approvalRequest)
        assertEquals("srv-dewi", phone.app.uiState.value.selectedCustomer?.id)
        phone.close()
    }

    @Test fun `setiap sebab punya penjelasannya sendiri`() {
        val texts = listOf(
            QueuedSendResult.Busy, QueuedSendResult.OwnedByOther, QueuedSendResult.SignInRequired,
            QueuedSendResult.Refused("INTERNAL_ERROR", 500, null), QueuedSendResult.Refused("CUSTOMER_PHONE_EXISTS", 409, null, isFinal = true),
        ).map { it.problemText() }
        assertEquals(texts.size, texts.toSet().size)
        assertTrue(texts.last(), texts.last().startsWith("Pelanggan baru tidak bisa disimpan.") && texts.last().endsWith("Pilih pelanggan lain."))
    }
}
