package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.data.sync.catalog.CatalogSyncReport
import id.dagara.app.data.sync.catalog.DeltaSyncOutcome
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Daftar produk Kasir dari data di HP. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutLocalCatalogTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private val inventory = FakeStockServer()
    private var elapsed = 0L

    /** Yang terjadi di server saat HP menyinkronkan; `false` = gagal tersambung. */
    private var onSync: suspend () -> Boolean = { true }
    private var syncs = 0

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
        checkoutRepository = FakeCheckoutServer(),
        inventoryRepository = inventory,
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = FakeOpenShift(),
        productLocalDataSource = ProductLocalDataSource(database.productDao()),
        elapsedRealtimeMillis = { elapsed },
        posCatalog = PosCatalogRepository(database.productDao(), database.appSettingDao(), ::sync, dispatcher),
    ).also { advanceUntilIdle() }

    private suspend fun sync(): CatalogSyncReport {
        syncs++
        val ok = onSync()
        return CatalogSyncReport(
            listOf("products", "stock").map {
                if (ok) DeltaSyncOutcome.Synced(it, false, 0, 0, null) else DeltaSyncOutcome.Failed(it, "NETWORK_UNAVAILABLE", "")
            },
            settingsSynced = ok,
        )
    }

    private fun save(vararg products: LocalProductEntity) = runBlocking { database.productDao().upsertProducts(products.toList()) }

    private fun markComplete() = runBlocking {
        settings.setDeltaCursor("products", "2026-12-25T03:30:00Z")
        settings.setDeltaCursor("stock", "2026-12-25T03:32:00Z")
    }

    private fun product(sku: String, stock: Long = 5, price: Long = 10_000, category: String = "c1", active: Boolean = true) =
        LocalProductEntity(
            serverId = "id-$sku", clientGeneratedId = "id-$sku", name = "Produk $sku", sku = sku, unitName = "sak",
            categoryServerId = category, categoryName = "Kategori $category", isActive = active,
            priceRetail = ScaledDecimal2.ofWhole(price), stock = ScaledDecimal2.ofWhole(stock), stockUpdatedAt = "2026-12-25T03:00:00Z",
        )

    private val CheckoutViewModel.shown get() = uiState.value.products.map { it.sku }

    @Test fun `offline memakai harga dan produk dari sinkron terakhir beserta waktunya`() = runTest(dispatcher) {
        save(product("A"), product("B", active = false), product("C", price = 7_000))
        markComplete()
        onSync = { false }
        val vm = openApp()

        assertEquals(listOf("A", "C"), vm.shown)
        with(vm.uiState.value.catalog) {
            assertTrue(isLocal && refreshFailed && !isRefreshing)
            assertEquals(Instant.parse("2026-12-25T03:30:00Z"), syncedAt)
        }
        assertTrue("server tidak ditanya", inventory.searches.isEmpty())
        assertNull(vm.uiState.value.productError)
    }

    @Test fun `produk yang dinonaktifkan pemilik hilang dan harganya berganti setelah sinkron`() = runTest(dispatcher) {
        save(product("A"), product("B"))
        markComplete()
        val gate = CompletableDeferred<Unit>()
        onSync = {
            gate.await()
            val a = database.productDao().getByServerId("id-A")!!
            val b = database.productDao().getByServerId("id-B")!!
            save(a.copy(isActive = false), b.copy(priceRetail = ScaledDecimal2.ofWhole(12_500)))
            true
        }
        val vm = openApp()
        assertEquals("daftar lama tampil selama menyegarkan", listOf("A", "B"), vm.shown)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("B"), vm.shown)
        assertEquals(0, BigDecimal("12500").compareTo(vm.uiState.value.products.single().unitPrice))
        assertFalse(vm.uiState.value.catalog.refreshFailed)
    }

    @Test fun `pemakaian pertama memakai daftar server lalu pindah ke data HP setelah lengkap`() = runTest(dispatcher) {
        inventory.products = listOf(stockOf("A"), stockOf("B"))
        val gate = CompletableDeferred<Unit>()
        onSync = { gate.await(); save(product("A"), product("B"), product("C")); markComplete(); true }
        val vm = openApp()
        assertEquals(listOf("A", "B"), vm.shown)
        assertFalse(vm.uiState.value.catalog.isLocal)

        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.catalog.isLocal)
        assertEquals(listOf("A", "B", "C"), vm.shown)
    }

    @Test fun `cari, kategori, stok tersedia, dan urutan`() = runTest(dispatcher) {
        save(product("A1", stock = 0), product("A2", price = 9_000), product("B1", category = "c2"), product("A3", price = 3_000))
        markComplete()
        val vm = openApp()
        assertEquals(listOf("c1", "c2"), vm.uiState.value.catalog.categories.map { it.id })

        vm.selectCategory("c1")
        vm.setProductFilter(onlyInStock = true, sort = PosCatalogSort.PRICE_LOW)
        advanceUntilIdle()
        assertEquals(listOf("A3", "A2"), vm.shown)

        vm.onSearchChanged("a2")
        advanceUntilIdle()
        assertEquals(listOf("A2"), vm.shown)

        vm.onSearchChanged("")
        vm.selectCategory(null)
        advanceUntilIdle()
        assertEquals(listOf("A3", "A2", "B1"), vm.shown)
    }

    @Test fun `kata cari mencari di semua kategori dan jumlahnya ikut dihitung`() = runTest(dispatcher) {
        save(product("A1", stock = 0), product("A2"), product("B1", category = "c2"), product("B2", category = "c2", active = false))
        markComplete()
        val vm = openApp()
        fun counts() = vm.uiState.value.catalog.let { it.matchCount to it.inStockCount }
        assertEquals(3 to 2, counts())
        vm.selectCategory("c1")
        advanceUntilIdle()
        assertEquals(2 to 1, counts())

        vm.onSearchChanged("b1")
        advanceUntilIdle()
        assertEquals(listOf("B1"), vm.shown)
        assertEquals(1 to 1, counts())
        vm.onSearchChanged("")
        advanceUntilIdle()
        assertEquals("kategori yang dipilih kembali berlaku", listOf("A1", "A2"), vm.shown)
    }

    @Test fun `daftar panjang bertambah saat digulir`() = runTest(dispatcher) {
        save(*Array(130) { product("%03d".format(it)) })
        markComplete()
        val vm = openApp()
        assertEquals(60, vm.shown.size)
        vm.loadMoreProducts(); advanceUntilIdle()
        vm.loadMoreProducts(); advanceUntilIdle()
        assertEquals(130, vm.shown.distinct().size)
        assertFalse(vm.uiState.value.catalog.hasMore)
        vm.loadMoreProducts(); advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoadingMoreProducts)
    }

    @Test fun `setelah transaksi tersimpan stok berkurang, kata cari kosong, dan saringan tetap`() = runTest(dispatcher) {
        save(product("A", stock = 5), product("B", category = "c2"))
        markComplete()
        val vm = openApp()
        vm.selectCategory("c1")
        vm.onSearchChanged("A")
        advanceUntilIdle()
        vm.addProduct(vm.uiState.value.products.single())
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("10000"))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.cartItems.isEmpty())
        assertEquals("", vm.uiState.value.searchQuery)
        assertEquals("c1", vm.uiState.value.catalog.categoryId)
        assertEquals(0, BigDecimal("4").compareTo(vm.uiState.value.products.single().stockQty))
    }

    @Test fun `barcode ditemukan di HP saat offline dan SKU yang hanya mirip tidak dimasukkan`() = runTest(dispatcher) {
        save(product("A-10"), product("A-1", active = false))
        markComplete()
        inventory.failure = id.dagara.app.data.repository.RepositoryResult.Exception(java.io.IOException("offline"))
        val vm = openApp()
        vm.onScanBarcode("A-10"); advanceUntilIdle()
        assertEquals(listOf("A-10"), vm.uiState.value.cartItems.map { it.sku })

        vm.onScanBarcode("A-1"); advanceUntilIdle()
        assertTrue(vm.uiState.value.errorEvent.toString().contains("nonaktif"))
        vm.onScanBarcode("A"); advanceUntilIdle()
        assertTrue(vm.uiState.value.errorEvent.toString().contains("belum bisa dicari"))
        assertEquals(1, vm.uiState.value.cartItems.size)
    }

    @Test fun `kembali ke Kasir menyegarkan paling sering tiap lima menit kecuali yang terakhir gagal`() = runTest(dispatcher) {
        save(product("A")); markComplete()
        val vm = openApp()
        vm.refreshProductsIfDue(); advanceUntilIdle()
        assertEquals(1, syncs)
        elapsed += 5 * 60_000L
        onSync = { false }
        vm.refreshProductsIfDue(); advanceUntilIdle()
        vm.refreshProductsIfDue(); advanceUntilIdle()
        assertEquals(3, syncs)
    }

    @Test fun `penyegaran diminta saat yang lama masih berjalan diulang setelahnya`() = runTest(dispatcher) {
        save(product("A")); markComplete()
        val gate = CompletableDeferred<Unit>()
        onSync = { gate.await(); true }
        val vm = openApp()
        vm.refreshProducts()
        vm.refreshProducts()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, syncs)
    }
}
