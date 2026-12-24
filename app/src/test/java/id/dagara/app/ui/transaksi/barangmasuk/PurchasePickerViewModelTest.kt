package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** Server palsu dengan 120 produk dan 120 supplier: pencarian dan halaman dikerjakan "server", bukan layar. */
@OptIn(ExperimentalCoroutinesApi::class)
class PurchasePickerViewModelTest {
    private val items = (1..120).map { testItem(it.toString(), name = "Barang %03d".format(it)) }
    private val catalog = FakeProductCatalogRepository().apply {
        onPage = { call ->
            val found = items.filter { it.product.productName.contains(call.query.search, true) || it.product.sku.contains(call.query.search, true) }
            RepositoryResult.Success(
                ProductCatalogPage(
                    items = found.drop((call.page - 1) * call.limit).take(call.limit),
                    total = found.size.toLong(),
                    page = call.page,
                    totalPages = (found.size + call.limit - 1) / call.limit,
                ),
            )
        }
    }
    private val purchasing = FakePurchasing().apply {
        val all = (1..120).map { testSupplier("sup-$it", "Supplier %03d".format(it)) }
        onSuppliers = { search, page, limit ->
            val found = all.filter { it.name.contains(search.orEmpty(), true) }
            RepositoryResult.Success(
                SupplierPage(found.drop((page - 1) * limit).take(limit), found.size.toLong(), page, limit, (found.size + limit - 1) / limit),
            )
        }
    }
    private val vm by lazy { PurchasePickerViewModel(catalog, purchasing) }

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `produk ke-51 ditemukan lewat pencarian server`() = runTest {
        vm.open(PurchasePicker.PRODUCT)
        advanceUntilIdle()
        assertEquals(50, vm.state.value.products.size)
        assertTrue(vm.state.value.products.none { it.id == "51" })

        vm.editQuery("Barang 0")
        vm.editQuery("Barang 051")
        advanceUntilIdle()
        assertEquals(listOf("51"), vm.state.value.products.map { it.id })
        assertEquals("Ketikan yang disusul tidak dikirim", listOf("", "Barang 051"), catalog.pageCalls.map { it.query.search })
        assertTrue(catalog.pageCalls.all { it.query.status == CatalogStatusFilter.ACTIVE })
    }

    @Test fun `muat lagi sampai produk terakhir`() = runTest {
        vm.open(PurchasePicker.PRODUCT)
        advanceUntilIdle()
        repeat(3) {
            vm.loadMore()
            vm.loadMore()
            advanceUntilIdle()
        }
        assertEquals(120, vm.state.value.products.size)
        assertEquals(listOf(1, 2, 3), catalog.pageCalls.map { it.page })
    }

    @Test fun `supplier ke-51 ditemukan lewat pencarian server`() = runTest {
        vm.open(PurchasePicker.SUPPLIER)
        advanceUntilIdle()
        vm.editQuery("Supplier 098")
        advanceUntilIdle()
        assertEquals(listOf("sup-98"), vm.state.value.suppliers.map { it.id })
    }

    @Test fun `kode yang cocok persis langsung dipilih walau di luar halaman pertama`() = runTest {
        vm.submit("sku-77")
        advanceUntilIdle()
        assertEquals("77", vm.state.value.scanned?.id)
        vm.scannedAdded()
        assertNull(vm.state.value.open)
    }

    @Test fun `kode sebagian tidak memilih sendiri dan kode asing diberi tahu`() = runTest {
        vm.submit("SKU-7")
        advanceUntilIdle()
        assertEquals("SKU-7 persis ada", "7", vm.state.value.scanned?.id)
        vm.submit("SKU-")
        advanceUntilIdle()
        assertNull(vm.state.value.scanned)
        assertEquals(50, vm.state.value.products.size)
        vm.submit("899123")
        advanceUntilIdle()
        assertEquals("899123", vm.state.value.unknownCode)
    }

    @Test fun `gagal memuat bisa dicoba lagi`() = runTest {
        val working = catalog.onPage
        catalog.onPage = { offline() }
        vm.open(PurchasePicker.PRODUCT)
        advanceUntilIdle()
        assertTrue(vm.state.value.isFailed)
        catalog.onPage = working
        vm.retry()
        advanceUntilIdle()
        assertEquals(50, vm.state.value.products.size)
    }
}
