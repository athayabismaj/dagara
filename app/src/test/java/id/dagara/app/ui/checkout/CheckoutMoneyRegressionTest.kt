package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.StoreSettings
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Cara bayar dan total milik satu pesanan tidak terbawa ke pesanan lain (T-2 dan T-3 di rencana kasir). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutMoneyRegressionTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private val stock = FakeStockServer(stockOf("A", quantity = "3"), stockOf("B"))
    private val server = FakeCheckoutServer()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())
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
        localAppSettingsDataSource = settings,
        checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }),
    ).also { advanceUntilIdle() }

    // T-2: metode bayar terbawa setelah transaksi ditahan

    @Test fun `pesanan baru setelah menahan transaksi kembali ke Tunai`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.selectPaymentMethod(PaymentMethod.TRANSFER)
        vm.holdCurrentCart("Pak Budi")
        vm.addProduct(posProduct("B"))
        advanceUntilIdle()

        assertEquals(PaymentMethod.TUNAI, vm.uiState.value.selectedPaymentMethod)
    }

    @Test fun `bayar campur pesanan yang ditahan tidak terbawa ke pesanan baru`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.toggleSplitPayment(true)
        vm.setSplitDpMode(true)
        vm.holdCurrentCart("Pak Budi")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isSplitPaymentEnabled)
        assertFalse(state.isSplitDpMode)
        assertTrue(state.splitPaymentLines.isEmpty())
    }

    @Test fun `transaksi yang dimuat memakai Tunai walau keranjang sebelumnya Tempo`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.holdCurrentCart("Pak Budi")
        vm.addProduct(posProduct("B"))
        vm.selectPaymentMethod(PaymentMethod.HUTANG)
        vm.resumeHeldCart(vm.uiState.value.heldCarts.single().id)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(listOf("A"), state.cartItems.map { it.sku })
        assertEquals(PaymentMethod.TUNAI, state.selectedPaymentMethod)
        assertEquals("10000", state.amountPaidInput)
    }

    // T-3: total di daftar parkir kehilangan PPN dan pembulatan setelah aplikasi dibuka lagi

    @Test fun `total transaksi yang ditahan sama sebelum dan sesudah aplikasi dibuka lagi`() = runTest(dispatcher) {
        settings.setCachedStoreConfig(
            StoreSettings(
                storeName = "Toko Uji", taxEnabled = true, taxRate = BigDecimal("11"), taxMode = "EXCLUDE",
                cashRoundingUnit = 500, cashRoundingRule = "NEAREST",
            )
        )
        val vm = openApp()
        vm.addProduct(posProduct("A", price = "10300"))
        assertEquals("harga 10.300 + PPN 1.133, dibulatkan tunai", 0, BigDecimal("11500").compareTo(vm.uiState.value.finalTotal))
        vm.selectPaymentMethod(PaymentMethod.TRANSFER)
        vm.holdCurrentCart("Pak Budi")
        advanceUntilIdle()
        assertEquals("total parkir = total saat dimuat (Tunai)", 0, BigDecimal("11500").compareTo(vm.uiState.value.heldCarts.single().finalTotal))

        assertEquals(0, BigDecimal("11500").compareTo(openApp().uiState.value.heldCarts.single().finalTotal))
    }
}
