package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1InventoryRepository
import id.dagara.app.ui.common.UiText
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.net.ConnectException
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutBarcodeTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeStockServer()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    // ---------- 1 dan 2: hanya SKU yang sama persis ----------

    @Test
    fun partialMatch_addsNothingAndSaysNotFound() = scanTest(stockOf("SMN-0012")) { vm ->
        vm.scan("0012")
        assertCart(vm)
        assertEquals("Barcode \"0012\" tidak ditemukan.", vm.error())
        assertNull(vm.uiState.value.scanNotification)
    }

    @Test
    fun partialMatchOnName_addsNothing() = scanTest(stockOf("CAT-01", name = "Cat 8991234 Putih")) { vm ->
        vm.scan("8991234")
        assertCart(vm)
        assertEquals("Barcode \"8991234\" tidak ditemukan.", vm.error())
    }

    @Test
    fun exactSku_isAddedOnceAndConfirmed() = scanTest(stockOf("SMN-0012"), stockOf("0012", name = "Paku")) { vm ->
        vm.scan("0012")
        assertCart(vm, "0012" to 1)
        assertEquals("Ditambahkan: Paku (+1)", vm.uiState.value.scanNotification)
        assertNull(vm.error())
    }

    @Test
    fun exactSkuBeyondTheFirstPageOfResults_isStillFound() = scanTest { vm ->
        server.products = (1..130).map { stockOf("A-12-$it", name = "A barang $it") } + stockOf("12", name = "Z lem")
        vm.scan("12")
        assertCart(vm, "12" to 1)
    }

    @Test
    fun productIdIsNotABarcode() = scanTest(stockOf("SMN-0012")) { vm ->
        vm.scan("id-SMN-0012")
        assertCart(vm)
    }

    @Test
    fun serverFailure_isNotReportedAsUnknownBarcode() = scanTest(stockOf("SMN-0012")) { vm ->
        vm.replaceProducts(emptyList())
        server.failure = RepositoryResult.Error("INTERNAL_ERROR", "rusak", httpStatus = 500)
        vm.scan("SMN-0012")
        assertCart(vm)
        assertEquals("Barcode \"SMN-0012\" belum bisa dicari. Periksa koneksi, lalu pindai lagi.", vm.error())
    }

    // ---------- 3: offline dan mode pemilik ----------

    @Test
    fun offline_usesTheSameExactRuleOnTheDeviceCatalog() = runTest(dispatcher) {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        try {
            database.productDao().upsertProducts(
                listOf(
                    localProduct("SMN-0012", "A semen"),
                    localProduct("PKU-7", "Paku"),
                    localProduct("OLD-1", "Cat lama", active = false),
                )
            )
            val vm = viewModel(V1InventoryRepository({ offlineApi() }, productDao = database.productDao()))
            advanceUntilIdle()
            vm.replaceProducts(emptyList())

            vm.scan("0012")
            assertCart(vm)
            assertEquals("Barcode \"0012\" tidak ditemukan.", vm.error())

            vm.clearErrorEvent()
            vm.scan("PKU-7")
            assertCart(vm, "PKU-7" to 1)

            vm.scan("OLD-1")
            assertCart(vm, "PKU-7" to 1)
            assertEquals("Cat lama nonaktif, jadi tidak bisa dijual.", vm.error())
        } finally {
            database.close()
        }
    }

    @Test
    fun owner_getsTheSameRule() = runTest(dispatcher) {
        server.products = listOf(stockOf("SMN-0012"))
        val vm = viewModel(server, role = "OWNER")
        advanceUntilIdle()
        vm.scan("0012")
        assertCart(vm)
        vm.scan("SMN-0012")
        assertCart(vm, "SMN-0012" to 1)
    }

    // ---------- 4: pembersihan, huruf besar/kecil, UPC-A dan EAN-13 ----------

    @Test
    fun spacesAndEnterAreRemoved_andLetterCaseIsIgnored() = scanTest(stockOf("SMN-0012"), stockOf("8991234567890")) { vm ->
        vm.scan(" smn-0012\r\n")
        vm.scan("8 991234 567890\t")
        assertCart(vm, "SMN-0012" to 1, "8991234567890" to 1)
    }

    @Test
    fun blankCode_doesNothing() = scanTest(stockOf("SMN-0012")) { vm ->
        vm.scan(" \n")
        assertCart(vm)
        assertNull(vm.error())
    }

    @Test
    fun twelveDigitUpc_matchesTheThirteenDigitFormAndBack() = scanTest(stockOf(EAN), stockOf("614141000036")) { vm ->
        vm.scan(UPC)
        vm.scan("0614141000036")
        assertCart(vm, EAN to 1, "614141000036" to 1)
    }

    @Test
    fun bothFormsOwnedByDifferentProducts_addsNothing() =
        scanTest(stockOf(UPC, name = "Lem kecil"), stockOf(EAN, name = "Lem besar")) { vm ->
            listOf(UPC, EAN).forEach { code ->
                vm.clearErrorEvent()
                vm.scan(code)
                assertCart(vm)
                assertEquals("Barcode \"$code\" cocok dengan Lem besar dan Lem kecil. Cari namanya, lalu pilih sendiri.", vm.error())
            }
        }

    @Test
    fun bothFormsButOnlyOneActive_addsTheActiveOne() =
        scanTest(stockOf(UPC, name = "Lem lama", active = false), stockOf(EAN, name = "Lem baru")) { vm ->
            vm.scan(UPC)
            assertCart(vm, EAN to 1)
        }

    @Test
    fun twelveDigitsThatAreNotAUpc_areNotPaddedWithZero() = scanTest(stockOf("0012345678909")) { vm ->
        vm.scan("012345678909")
        assertCart(vm)
    }

    // ---------- 5: pindai cepat beruntun ----------

    @Test
    fun rapidScans_areAllCountedForTheirOwnProduct() = scanTest { vm ->
        server.products = listOf(stockOf("A-1"), stockOf("B-2"), stockOf("C-3"))
        val slow = server.hold("A-1")
        listOf("A-1", "B-2", "A-1", "C-3", "B-2", "A-1").forEach { vm.onScanBarcode(it) }
        advanceUntilIdle()
        assertCart(vm, "B-2" to 2, "C-3" to 1)
        slow.complete(Unit)
        advanceUntilIdle()
        assertCart(vm, "A-1" to 3, "B-2" to 2, "C-3" to 1)
    }

    @Test
    fun scanSheet_keepsTheNewestResult() = scanTest { vm ->
        server.products = listOf(stockOf("A-1"), stockOf("B-2"))
        vm.openCameraScanner()
        val slow = server.hold("A-1")
        vm.onScanBarcode("A-1")
        advanceUntilIdle()
        assertEquals(ScanOutcome("A-1"), vm.uiState.value.lastScan)
        vm.onScanBarcode("B-2")
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()
        assertCart(vm, "B-2" to 1, "A-1" to 1)
        assertEquals("B-2", vm.uiState.value.lastScan?.product?.sku)

        vm.onScanBarcode("X-9")
        advanceUntilIdle()
        assertEquals("Barcode \"X-9\" tidak ditemukan.", vm.uiState.value.lastScan?.problem)
        assertTrue("kamera tetap terbuka", vm.uiState.value.isCameraScannerOpen)
        vm.openCameraScanner()
        assertNull(vm.uiState.value.lastScan)
    }

    @Test
    fun rapidScans_failureIsNotHiddenByTheNextSuccess() = scanTest { vm ->
        server.products = listOf(stockOf("B-2"))
        vm.onScanBarcode("X-9")
        vm.onScanBarcode("B-2")
        advanceUntilIdle()
        assertCart(vm, "B-2" to 1)
        assertEquals("Barcode \"X-9\" tidak ditemukan.", vm.error())
    }

    @Test
    fun lateAnswer_doesNotEnterTheNextCustomersCart() = scanTest { vm ->
        server.products = listOf(stockOf("A-1"), stockOf("B-2"))
        vm.scan("B-2")
        val slow = server.hold("A-1")
        vm.scan("A-1")
        vm.holdCurrentCart("Pak Budi")
        slow.complete(Unit)
        advanceUntilIdle()
        assertCart(vm)
        assertEquals("Barcode \"A-1\" belum masuk keranjang karena keranjangnya sudah berganti. Pindai lagi.", vm.error())

        vm.clearErrorEvent()
        vm.scan("A-1")
        assertCart(vm, "A-1" to 1)
    }

    @Test
    fun lateAnswer_doesNotChangeACheckoutThatIsBeingSent() = runTest(dispatcher) {
        server.products = listOf(stockOf("A-1"), stockOf("B-2"))
        val vm = viewModel(server, session = SESSION)
        advanceUntilIdle()
        vm.scan("B-2")
        vm.replaceProducts(emptyList())
        val slow = server.hold("A-1")
        vm.scan("A-1")
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("10000"))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLoading)
        slow.complete(Unit)
        advanceUntilIdle()
        assertCart(vm, "B-2" to 1)
        assertEquals("Barcode \"A-1\" belum masuk keranjang karena pembayaran sedang diproses. Pindai lagi.", vm.error())
    }

    // ---------- 6: nonaktif dan stok ----------

    @Test
    fun inactiveProduct_isExplained() = scanTest(stockOf("SMN-0012", name = "Semen", active = false)) { vm ->
        vm.scan("SMN-0012")
        assertCart(vm)
        assertEquals("Semen nonaktif, jadi tidak bisa dijual.", vm.error())
    }

    @Test
    fun outOfStock_isExplained() = scanTest(stockOf("SMN-0012", name = "Semen", quantity = "0")) { vm ->
        vm.scan("SMN-0012")
        assertCart(vm)
        assertEquals("Stok Semen kosong.", vm.error())
        assertNull(vm.uiState.value.scanNotification)
    }

    @Test
    fun scanningPastTheStock_doesNotClaimItWasAdded() = scanTest(stockOf("SMN-0012", name = "Semen", quantity = "1")) { vm ->
        vm.scan("SMN-0012")
        vm.clearScanNotification()
        vm.scan("SMN-0012")
        assertCart(vm, "SMN-0012" to 1)
        assertEquals("Stok Semen tidak cukup (tersedia 0 pcs).", vm.error())
        assertNull(vm.uiState.value.scanNotification)
    }

    // ---------- 7: mengetik di kolom cari ----------

    @Test
    fun typedNameAndEnter_addsNothingAndKeepsTheResults() = scanTest(stockOf("SMN-0012", name = "Semen")) { vm ->
        listOf("Semen", "sem", "0012", "SMN 0012").forEach { text ->
            vm.type(text)
            assertCart(vm)
            assertNull(vm.error())
            assertEquals(text, vm.uiState.value.searchQuery)
        }
    }

    @Test
    fun typedExactSkuAndEnter_addsItAndClearsTheField() = scanTest(stockOf("SMN-0012"), stockOf("PKU-7")) { vm ->
        vm.type(" smn-0012 ")
        assertCart(vm, "SMN-0012" to 1)
        assertEquals("", vm.uiState.value.searchQuery)
        assertEquals(2, vm.uiState.value.products.size)
    }

    @Test
    fun typedUpc_isTakenLiterally() = scanTest(stockOf(EAN)) { vm ->
        vm.type(UPC)
        assertCart(vm)
    }

    @Test
    fun lateSearchResults_doNotReplaceTheNewerOnes() = scanTest(stockOf("A-1"), stockOf("B-2")) { vm ->
        val slow = server.hold("A-1")
        vm.onSearchChanged("A-1")
        advanceUntilIdle()
        vm.onSearchChanged("")
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("A-1", "B-2"), vm.uiState.value.products.map { it.sku })
    }

    // ---------- alat bantu ----------

    /** [products] sudah tampil di katalog; barang yang ditambahkan ke [server] setelahnya hanya ditemukan lewat pencarian. */
    private fun scanTest(
        vararg products: ProductStock,
        block: suspend TestScope.(CheckoutViewModel) -> Unit,
    ) = runTest(dispatcher) {
        server.products = products.toList()
        val vm = viewModel(server)
        advanceUntilIdle()
        block(vm)
    }

    private fun viewModel(inventory: InventoryRepository, role: String = "KASIR", session: CashSession? = null) =
        CheckoutViewModel(
            checkoutRepository = FakeScanCheckout(),
            inventoryRepository = inventory,
            customerRepository = FakeScanCustomers(),
            cashReconciliationRepository = FakeScanCashSessions(session),
            actorRole = role,
        )

    private fun CheckoutViewModel.scan(code: String) {
        onScanBarcode(code)
        dispatcher.scheduler.advanceUntilIdle()
    }

    private fun CheckoutViewModel.type(text: String) {
        onSearchChanged(text)
        submitSearch()
        dispatcher.scheduler.advanceUntilIdle()
    }

    private fun CheckoutViewModel.error() = (uiState.value.errorEvent as? UiText.DynamicString)?.value

    private fun assertCart(vm: CheckoutViewModel, vararg expected: Pair<String, Int>) =
        assertEquals(expected.toMap(), vm.uiState.value.cartItems.associate { it.sku to it.quantity.toInt() })

    private fun localProduct(sku: String, name: String, active: Boolean = true) = LocalProductEntity(
        serverId = "id-$sku",
        clientGeneratedId = "c-$sku",
        name = name,
        sku = sku,
        stock = ScaledDecimal2.ofWhole(5),
        priceRetail = ScaledDecimal2.ofWhole(10_000),
        isActive = active,
    )

    private fun offlineApi() = Proxy.newProxyInstance(
        InventoryV1Api::class.java.classLoader,
        arrayOf(InventoryV1Api::class.java),
    ) { _, _, _ -> throw ConnectException("tanpa internet") } as InventoryV1Api

    private companion object {
        /** Barcode yang sama: UPC-A 12 angka dan bentuk EAN-13-nya. */
        const val UPC = "036000291452"
        const val EAN = "0036000291452"
        val SESSION = CashSession(
            id = "sesi-1", userId = "kasir-1", openedAt = "2026-12-25T08:00:00+07:00", closedAt = null,
            openingCash = BigDecimal.ZERO, closingCash = null, systemCash = null, difference = null,
            totalExpenses = BigDecimal.ZERO, notes = null, status = "OPEN",
        )
    }
}
