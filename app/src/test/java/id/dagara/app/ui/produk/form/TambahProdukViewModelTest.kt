package id.dagara.app.ui.produk.form

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.OpeningStockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.harga.TierInput
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.math.BigDecimal
import java.net.ConnectException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TambahProdukViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val log = mutableListOf<String>()
    private val write = FakeWriteRepository(log)
    private val tiers = FakeTierRepository(log)
    private val catalog = FakeProductCatalogRepository()
    private val photos = FakePhotoFiles()
    private val store = FakeStore()
    private val online = MutableStateFlow(true)
    private var keys = 0
    private var date = "2026-12-24"

    private val timeout = RepositoryResult.Error(ApiErrorCodes.NETWORK_TIMEOUT, "timeout")
    private val withTier = sampleNewProdukForm().let {
        it.copy(price = it.price.copy(tiers = listOf(TierInput(1, "10", "57000"))))
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        tiers.onSave = { RepositoryResult.Success(detail("v2")) }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun detail(updatedAt: String, tier: String? = "57000") = ProductCatalogDetail(
        product = testProduct("p-baru", "Semen Tiga Roda 50kg", priceRetail = "60000")
            .copy(priceTiers = listOfNotNull(tier?.let { ProductPriceTier(minQty = BigDecimal.TEN, unitPrice = BigDecimal(it)) })),
        stock = testStock("0", CatalogStockStatus.SAFE).copy(avgCost = 52_000),
        retail = null,
        updatedAt = updatedAt,
    )

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = ProdukFormViewModel(
        productId = null,
        pendingScope = PendingSubmissionScopes.productCreate("toko-1"),
        catalogRepository = catalog,
        steps = ProdukSaveSteps(write, tiers, catalog, FakeActiveRepository(log), photos, "u-1"),
        photoFiles = photos,
        pendingStore = store,
        savedState = saved,
        online = online,
        today = { date },
        newKey = { "kunci-000${++keys}" },
        clockMillis = { 1L },
    ).also { scope.advanceUntilIdle() }

    private fun filled(form: ProdukForm = sampleNewProdukForm()) = viewModel().apply { edit { form } }
    private fun ProdukFormViewModel.saveNow() { save(); scope.advanceUntilIdle() }
    private fun ProdukFormViewModel.checkNow() { checkAgain(); scope.advanceUntilIdle() }
    private fun ProdukFormViewModel.continueNow() { continueRemaining(); scope.advanceUntilIdle() }
    private val ProdukFormViewModel.now get() = state.value
    private fun JsonObject.value(name: String) = getValue(name).jsonPrimitive.content

    @Test
    fun `saves product, tiers, opening stock, and photo in order`() = scope.runTest {
        val vm = filled(withTier)
        vm.pickPhoto("content://foto", "kamera.jpg")
        advanceUntilIdle()
        vm.saveNow()

        assertEquals(listOf("produk", "grosir", "stok", "foto"), log)
        val body = write.creates.single().first
        assertFalse("sku" in body)
        assertEquals("52000", body.value("initialUnitCost"))
        assertEquals("v1", tiers.calls.single().first.value("expectedUpdatedAt"))
        val stock = write.stocks.single()
        assertEquals(BigDecimal("12.5"), stock.quantity)
        assertEquals("2026-12-24", stock.date)
        assertEquals(52_000L, stock.unitCost)
        assertEquals("Stok awal", stock.note)
        assertEquals(FinishedSave("p-baru", "Produk Semen Tiga Roda 50kg tersimpan dengan SKU PRD-00001."), vm.now.finished)
        assertTrue(store.records.isEmpty())
        assertTrue("berkas sementara dihapus", photos.files.isEmpty() && "kamera.jpg" in photos.deleted)
        assertFalse(vm.now.asksBeforeLeaving)
    }

    @Test
    fun `only filled steps are sent and double tap saves once`() = scope.runTest {
        val vm = filled(sampleNewProdukForm().copy(openingStock = ""))
        vm.save()
        vm.save()
        advanceUntilIdle()
        assertEquals(listOf("produk"), log)
    }

    @Test
    fun `missing cost is asked once and may be saved`() = scope.runTest {
        val vm = filled(sampleNewProdukForm().let { it.copy(price = it.price.copy(cost = "")) })
        vm.saveNow()
        assertTrue(vm.now.asksAboutCost)
        assertTrue(log.isEmpty())
        vm.answerCostQuestion(false)
        advanceUntilIdle()
        assertTrue(log.isEmpty())
        assertEquals("Semen Tiga Roda 50kg", vm.now.form!!.name)

        vm.saveNow()
        vm.answerCostQuestion(true)
        advanceUntilIdle()
        assertEquals(listOf("produk", "stok"), log)
        assertFalse("initialUnitCost" in write.creates.single().first)
        assertEquals(0L, write.stocks.single().unitCost)
    }

    @Test
    fun `lost reply locks the form and checking resends the same content and key`() = scope.runTest {
        write.onCreate = { timeout }
        val vm = filled()
        vm.saveNow()
        assertEquals(FormPhase.UNCONFIRMED, vm.now.phase)
        assertEquals("Belum dipastikan tersimpan", vm.now.notice!!.title)
        assertNull(vm.now.savedProductId)
        vm.edit { it.copy(name = "Lain") }
        assertEquals("Semen Tiga Roda 50kg", vm.now.form!!.name)

        vm.checkNow()
        assertEquals(FormPhase.UNCONFIRMED, vm.now.phase)

        write.onCreate = { RepositoryResult.Success(SAVED) }
        vm.checkNow()
        assertEquals(1, write.creates.toSet().size)
        assertEquals(3, write.creates.size)
        assertEquals("p-baru", vm.now.finished!!.productId)
    }

    @Test
    fun `lost reply survives closing the app`() = scope.runTest {
        write.onCreate = { timeout }
        filled().saveNow()

        // Aplikasi ditutup dan dibuka lagi dari awal: hanya catatan di perangkat yang tersisa.
        write.onCreate = { RepositoryResult.Success(SAVED) }
        val reopened = viewModel()
        assertEquals(FormPhase.UNCONFIRMED, reopened.now.phase)
        assertEquals(sampleNewProdukForm(), reopened.now.form)
        reopened.checkNow()
        assertEquals(1, write.creates.toSet().size)
        assertEquals("p-baru", reopened.now.finished!!.productId)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun `lost opening stock reply never creates a second product`() = scope.runTest {
        write.onStock = { OpeningStockResult.Failed(timeout) }
        filled().saveNow()

        val reopened = viewModel()
        assertEquals(FormPhase.UNCONFIRMED, reopened.now.phase)
        assertEquals("Produk sudah tersimpan. Stok awal belum dipastikan.", reopened.now.notice!!.title)
        assertEquals("p-baru", reopened.now.savedProductId)
        date = "2026-12-25"
        write.onStock = { OpeningStockResult.Saved }
        reopened.checkNow()
        assertEquals(listOf("produk", "stok", "stok"), log)
        assertEquals("tanggal kiriman ulang tetap sama", 1, write.stocks.toSet().size)
        assertEquals("p-baru", reopened.now.finished!!.productId)
    }

    @Test
    fun `failed follow-up step continues without the product step`() = scope.runTest {
        write.onStock = { OpeningStockResult.Failed(RepositoryResult.Exception(ConnectException("putus"))) }
        val vm = filled()
        vm.saveNow()
        assertEquals(FormPhase.PARTIAL, vm.now.phase)
        assertEquals("Produk sudah tersimpan. Stok awal belum.", vm.now.notice!!.title)
        assertEquals(listOf(SaveStep.STOCK), vm.now.remaining)

        write.onStock = { OpeningStockResult.Saved }
        val reopened = viewModel()
        assertEquals(FormPhase.PARTIAL, reopened.now.phase)
        reopened.continueNow()
        assertEquals(listOf("produk", "stok", "stok"), log)
        assertEquals("p-baru", reopened.now.finished!!.productId)
    }

    @Test
    fun `remaining steps can be skipped`() = scope.runTest {
        write.onStock = { OpeningStockResult.Failed(RepositoryResult.Exception(ConnectException("putus"))) }
        val vm = filled()
        vm.saveNow()
        vm.skipRemaining()
        advanceUntilIdle()
        assertEquals("p-baru", vm.now.finished!!.productId)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun `opening stock recorded by someone else is told apart from ours`() = scope.runTest {
        write.onStock = { OpeningStockResult.TakenByOther(BigDecimal("40"), "Sari") }
        val vm = filled()
        vm.saveNow()
        assertEquals(FormPhase.PARTIAL, vm.now.phase)
        assertTrue(vm.now.remaining.isEmpty())
        val notice = vm.now.notice!!
        assertEquals("Stok awal tidak disimpan karena sudah dicatat sebelumnya: 40 sak oleh Sari.", notice.message)
        assertEquals(NoticeAction.ADJUST_STOCK, notice.action)
        vm.continueNow()
        assertEquals(1, write.stocks.size)
        assertEquals("p-baru", vm.now.finished!!.productId)
    }

    @Test
    fun `opening stock after movement explains the current stock`() = scope.runTest {
        write.onStock = { OpeningStockResult.StockMoved(BigDecimal("7.5")) }
        val vm = filled()
        vm.saveNow()
        assertEquals(
            "Stok awal tidak disimpan karena stok produk ini sudah pernah bergerak. Stok sekarang 7,5 sak.",
            vm.now.notice!!.message,
        )
    }

    @Test
    fun `tiers already saved are recognised instead of sent again`() = scope.runTest {
        tiers.onSave = { RepositoryResult.Error(ApiErrorCodes.PRODUCT_CHANGED, "berubah", httpStatus = 409) }
        catalog.onDetail = { RepositoryResult.Success(detail("v5")) }
        val vm = filled(withTier)
        vm.saveNow()
        assertEquals(1, tiers.calls.size)
        assertEquals("p-baru", vm.now.finished!!.productId)
    }

    @Test
    fun `tiers are resent once with the latest version`() = scope.runTest {
        var count = 0
        tiers.onSave = {
            if (++count == 1) RepositoryResult.Error(ApiErrorCodes.PRODUCT_CHANGED, "berubah", httpStatus = 409)
            else RepositoryResult.Success(detail("v6"))
        }
        catalog.onDetail = { RepositoryResult.Success(detail("v5", tier = null)) }
        val vm = filled(withTier)
        vm.saveNow()
        assertEquals(listOf("v1", "v5"), tiers.calls.map { it.first.value("expectedUpdatedAt") })
        assertNotEquals(tiers.calls[0].second, tiers.calls[1].second)
        assertEquals("p-baru", vm.now.finished!!.productId)
    }

    @Test
    fun `rejected content keeps the input and uses a new key only when changed`() = scope.runTest {
        write.onCreate = { RepositoryResult.Error(ApiErrorCodes.SKU_TAKEN, "x", httpStatus = 409) }
        val vm = filled(sampleNewProdukForm().copy(sku = "SMN-1"))
        vm.saveNow()
        assertEquals("SKU sudah dipakai produk lain.", vm.now.issues.fields[FormField.SKU])
        assertFalse(vm.now.canSave)
        assertEquals("SMN-1", vm.now.form!!.sku)
        assertTrue(store.records.isEmpty())

        vm.edit { it.copy(sku = "SMN-2") }
        vm.saveNow()
        vm.edit { it.copy(sku = "SMN-3") }
        vm.edit { it.copy(sku = "SMN-2") }
        vm.saveNow()
        val used = write.creates.map { it.second }
        assertNotEquals(used[0], used[1])
        assertEquals(used[1], used[2])
    }

    @Test
    fun `sku of an inactive product offers to open it`() = scope.runTest {
        val details = buildJsonObject { put("productId", "p-lama"); put("name", "Semen Lama") }
        write.onCreate = { RepositoryResult.Error(ApiErrorCodes.SKU_BELONGS_TO_INACTIVE, "x", httpStatus = 422, details = details) }
        val vm = filled()
        vm.saveNow()
        assertEquals(InactiveProduct("p-lama", "Semen Lama"), vm.now.issues.inactiveProduct)
    }

    @Test
    fun `server error on recheck is resolved by looking for the product`() = scope.runTest {
        write.onCreate = { RepositoryResult.Error("INTERNAL", "x", httpStatus = 500) }
        catalog.onPage = { RepositoryResult.Success(ProductCatalogPage(emptyList(), total = 0, page = 1, totalPages = 1)) }
        val vm = filled()
        vm.saveNow()
        assertEquals(FormPhase.UNCONFIRMED, vm.now.phase)
        vm.checkNow()
        assertEquals(FormPhase.EDITING, vm.now.phase)
        assertEquals("Sudah diperiksa: belum tersimpan di server. Simpan lagi.", vm.now.notice!!.message)
        assertTrue(vm.now.canSave)
    }

    @Test
    fun `offline disables saving and typed input survives process death`() = scope.runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        vm.edit { sampleNewProdukForm() }
        online.value = false
        advanceUntilIdle()
        assertFalse(vm.now.canSave)
        vm.saveNow()
        assertTrue(log.isEmpty())
        assertEquals(sampleNewProdukForm(), viewModel(saved).now.form)
        assertEquals(ProdukForm(), viewModel().now.form)
    }

    @Test
    fun `nothing is sent when the key cannot be stored`() = scope.runTest {
        store.canSave = false
        val vm = filled()
        vm.saveNow()
        assertTrue(log.isEmpty())
        assertEquals("Belum tersimpan", vm.now.notice!!.title)
        assertTrue(vm.now.canSave)
    }
}
