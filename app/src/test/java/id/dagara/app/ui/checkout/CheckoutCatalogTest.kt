package id.dagara.app.ui.checkout

import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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

/** Daftar produk kasir yang dibaca dari server, dikunci sebelum logikanya dipindah dari CheckoutViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutCatalogTest {
    private val dispatcher = StandardTestDispatcher()
    private val stock = FakeStockServer(*Array(250) { stockOf("%03d".format(it)) }, stockOf("OFF", active = false))
    private var refreshes = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openApp() = CheckoutViewModel(
        checkoutRepository = FakeCheckoutServer(),
        inventoryRepository = stock,
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = FakeOpenShift(),
        catalogRefresher = { refreshes++ },
    ).also { advanceUntilIdle() }

    @Test fun `halaman berikutnya ditambahkan tanpa produk ganda atau nonaktif`() = runTest(dispatcher) {
        val vm = openApp()
        val firstPage = vm.uiState.value.products.size
        assertTrue(firstPage in 1..100)
        repeat(12) { vm.loadMoreProducts(); advanceUntilIdle() }

        val names = vm.uiState.value.products.map { it.name }
        assertEquals(250, names.size)
        assertEquals(names.distinct(), names)
        assertFalse(vm.uiState.value.isLoadingMoreProducts)
    }

    @Test fun `pencarian menunggu ketikan berhenti dan jawaban lama dibuang`() = runTest(dispatcher) {
        val vm = openApp()
        stock.searches.clear()
        val slow = stock.hold("00")
        vm.onSearchChanged("0")
        advanceTimeBy(100)
        vm.onSearchChanged("00")
        advanceTimeBy(400)
        vm.onSearchChanged("249")
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf<String?>("00", "249"), stock.searches)
        assertEquals(listOf("249"), vm.uiState.value.products.map { it.sku })
    }

    @Test fun `gagal memuat menampilkan sebabnya dan daftar lama tetap ada`() = runTest(dispatcher) {
        val vm = openApp()
        val shown = vm.uiState.value.products
        stock.failure = RepositoryResult.Error("SERVER_ERROR", "Server sedang bermasalah.")
        vm.onSearchChanged("249")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.productError.toString().contains("Server sedang bermasalah."))
        assertEquals(shown, vm.uiState.value.products)

        stock.failure = null
        vm.refreshProducts()
        advanceUntilIdle()
        assertEquals(1, refreshes)
        assertNull(vm.uiState.value.productError)
        assertEquals(listOf("249"), vm.uiState.value.products.map { it.sku })
    }
}
