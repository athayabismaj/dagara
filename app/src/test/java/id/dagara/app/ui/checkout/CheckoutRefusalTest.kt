package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.CheckoutV1Errors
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Penolakan yang pasti: pesanannya utuh, bisa diubah, dan data yang membuatnya ditolak dimuat lagi. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutRefusalTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun refusal(code: String) = RepositoryResult.Error(code, CheckoutV1Errors.message(code, null, "pesan server"), httpStatus = 409)

    @Test fun `ditolak karena stok atau barang, totalnya diminta lagi dan pesanannya utuh`() = runTest(dispatcher) {
        STALE_CATALOG_CODES.forEach { code ->
            val phone = CheckoutPhone(this).also { it.open() }
            phone.fillCart(PaymentMethod.TUNAI)
            phone.server.nextAnswer = refusal(code)
            phone.press()
            val state = phone.app.uiState.value
            assertEquals(code, 2, phone.server.previews.size)
            assertTrue(code, state.uncertainOrderIds.isEmpty() && !state.isLoading)
            phone.assertOrderIntact()
            phone.press()
            assertEquals(code, 1, phone.server.sales.size)
            phone.close()
        }
    }

    @Test fun `shift yang ditutup dari tempat lain langsung terlihat dan pesanannya utuh`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        phone.fillCart(PaymentMethod.TUNAI)
        phone.shift.session = null
        phone.server.nextAnswer = refusal(CheckoutV1Errors.SESSION_NOT_OPEN)
        phone.app.prepareCheckout()
        advanceUntilIdle()
        val state = phone.app.uiState.value
        assertFalse(state.hasActiveCashSession)
        assertEquals("Shift sudah ditutup. Buka shift dulu.", (state.errorEvent as UiText.DynamicString).value)
        assertNull(state.completedSale)
        assertEquals(listOf("prod-1"), state.cartItems.map { it.productId })
        assertEquals(0 to 0, phone.localSales() to phone.server.sales.size)
        phone.close()
    }

    @Test fun `tidak boleh melihat pelanggan diputuskan dari kode, bukan dari teks pesan`() {
        fun denied(code: String, message: String, status: Int?) = RepositoryResult.Error(code, message, httpStatus = status).isCustomerLookupAccessDenied()
        assertTrue(denied("FORBIDDEN", "apa saja", 403))
        assertTrue(denied("SOMETHING", "apa saja", 403))
        assertFalse(denied("INTERNAL_ERROR", "Akses ditolak oleh basis data admin atau owner", 500))
    }
}
