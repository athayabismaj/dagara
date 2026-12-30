package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Batas stok berlaku walau barangnya sudah tidak tampil di daftar (T-5 di rencana kasir). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutStockLimitTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private val stock = FakeStockServer(stockOf("A", quantity = "3"), stockOf("B"))
    private val server = FakeCheckoutServer()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private fun TestScope.openApp() = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = stock,
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = FakeOpenShift(),
        productLocalDataSource = ProductLocalDataSource(database.productDao()),
        checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }),
    ).also { advanceUntilIdle() }

    private fun CheckoutViewModel.quantityOf(sku: String) =
        uiState.value.cartItems.single { it.sku == sku }.quantity.toString()

    @Test fun `batas stok tetap berlaku setelah kasir mencari barang lain`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(vm.uiState.value.products.single { it.sku == "A" })
        vm.onSearchChanged("Produk B")
        advanceUntilIdle()
        assertEquals(listOf("B"), vm.uiState.value.products.map { it.sku })

        repeat(5) { vm.updateCartQuantity("id-A", vm.uiState.value.cartItems.single().quantity + BigDecimal.ONE) }

        assertEquals("3", vm.quantityOf("A"))
        assertTrue(vm.uiState.value.noticeText.orEmpty().startsWith("Stok tinggal"))
    }

    @Test fun `batas stok tetap berlaku untuk keranjang yang dipulihkan`() = runTest(dispatcher) {
        database.productDao().upsert(
            LocalProductEntity(
                serverId = "id-A", clientGeneratedId = "id-A", name = "Produk A", sku = "A", unitName = "pcs",
                priceRetail = ScaledDecimal2.ofWhole(10_000L), stock = ScaledDecimal2.ofWhole(3L),
                stockUpdatedAt = "2026-12-25T08:00:00Z",
            )
        )
        openApp().addProduct(posProduct("A", stock = "3"))
        advanceUntilIdle()

        stock.products = listOf(stockOf("B"))
        val reopened = openApp()
        assertEquals("1", reopened.quantityOf("A"))
        reopened.updateCartQuantity("id-A", reopened.uiState.value.cartItems.single().quantity + BigDecimal("9"))

        assertEquals("1", reopened.quantityOf("A"))
    }
}
