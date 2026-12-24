package id.dagara.app.ui.produk.form

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditProdukViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val log = mutableListOf<String>()
    private val write = FakeWriteRepository(log)
    private val tiers = FakeTierRepository(log)
    private val active = FakeActiveRepository(log)
    private val catalog = FakeProductCatalogRepository()
    private val photos = FakePhotoFiles()
    private val store = FakeStore()
    private var keys = 0
    private var server = detail()

    private fun detail(
        updatedAt: String = "v1",
        name: String = "Bata Ringan",
        retail: String = "9500",
        cost: Long = 7_400,
        tier: String = "9000",
    ) = ProductCatalogDetail(
        product = testProduct("p-1", name, priceRetail = retail, priceContractor = "9200").copy(
            baseUnitId = "unit-pcs",
            secondaryUnitId = "unit-palet",
            secondaryUnitName = "palet",
            secondaryUnitFactor = BigDecimal("500"),
            priceTiers = listOf(ProductPriceTier(minQty = BigDecimal("100"), unitPrice = BigDecimal(tier))),
        ),
        stock = testStock("10", CatalogStockStatus.SAFE).copy(avgCost = cost),
        retail = null,
        updatedAt = updatedAt,
        categoryId = "cat-1",
        baseUnitLocked = true,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        catalog.onDetail = { RepositoryResult.Success(server) }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = ProdukFormViewModel(
        productId = "p-1",
        pendingScope = PendingSubmissionScopes.productEdit("toko-1", "p-1"),
        catalogRepository = catalog,
        steps = ProdukSaveSteps(write, tiers, catalog, active, photos, "u-1"),
        photoFiles = photos,
        pendingStore = store,
        savedState = saved,
        online = MutableStateFlow(true),
        today = { "2026-12-24" },
        newKey = { "kunci-000${++keys}" },
        clockMillis = { 1L },
    ).also { scope.advanceUntilIdle() }

    private fun ProdukFormViewModel.saveNow() { save(); scope.advanceUntilIdle() }
    private fun ProdukFormViewModel.retail(value: String) = edit { it.copy(price = it.price.copy(retail = value)) }
    private val ProdukFormViewModel.now get() = state.value
    private fun JsonObject.value(name: String) = getValue(name).jsonPrimitive.content
    private val changed = RepositoryResult.Error(ApiErrorCodes.PRODUCT_CHANGED, "berubah", httpStatus = 409)

    @Test
    fun `renaming sends every existing value and leaves tiers and cost alone`() = scope.runTest {
        val vm = viewModel()
        assertFalse(vm.now.canSave)
        vm.edit { it.copy(name = "Bata Ringan Hebel") }
        vm.saveNow()

        assertEquals(listOf("ubah"), log)
        val body = write.updates.single().first
        assertEquals("Bata Ringan Hebel", body.value("name"))
        assertEquals("v1", body.value("expectedUpdatedAt"))
        assertEquals("SKU-p-1", body.value("sku"))
        assertEquals("cat-1", body.value("categoryId"))
        assertEquals("unit-pcs", body.value("baseUnitId"))
        assertEquals("9500", body.value("priceRetail"))
        assertEquals("9200", body.value("priceContractor"))
        assertEquals("10", body.value("minStock"))
        assertEquals("unit-palet", body.value("secondaryUnitId"))
        assertEquals("500", body.value("secondaryUnitFactor"))
        assertFalse("cost" in body)
        assertEquals("Perubahan Bata Ringan Hebel tersimpan.", vm.now.finished!!.message)
    }

    @Test
    fun `cost is sent only with its reason`() = scope.runTest {
        val vm = viewModel()
        vm.edit { it.copy(price = it.price.copy(cost = "7600")) }
        assertFalse(vm.now.canSave)
        vm.edit { it.copy(price = it.price.copy(costReason = "Nota salah")) }
        vm.saveNow()
        val cost = write.updates.single().first.getValue("cost").jsonObject
        assertEquals("7600", cost.value("newUnitCost"))
        assertEquals("7400", cost.value("expectedUnitCost"))
        assertEquals("Nota salah", cost.value("notes"))
    }

    @Test
    fun `price that clashes with tiers is held but old clashes do not block renaming`() = scope.runTest {
        val vm = viewModel()
        vm.retail("8900")
        assertTrue(vm.now.check.hasTierClash)
        assertFalse(vm.now.canSave)

        server = detail(tier = "9900")
        val legacy = viewModel()
        legacy.edit { it.copy(name = "Nama baru") }
        assertFalse(legacy.now.check.hasTierClash)
        assertTrue(legacy.now.canSave)
    }

    @Test
    fun `only the visibility switch is sent when only it changed`() = scope.runTest {
        val vm = viewModel()
        vm.edit { it.copy(isActive = false) }
        vm.saveNow()
        assertEquals(listOf("nonaktif"), log)
        assertNotNull(vm.now.finished)
    }

    @Test
    fun `failure after the product step keeps what is not saved yet`() = scope.runTest {
        active.onDeactivate = { RepositoryResult.Error("FORBIDDEN", "x", httpStatus = 403) }
        val vm = viewModel()
        vm.edit { it.copy(name = "Nama baru", isActive = false) }
        vm.saveNow()
        assertEquals("Produk sudah tersimpan. Tampil di kasir belum.", vm.now.notice!!.title)
        assertEquals(FormPhase.EDITING, vm.now.phase)

        active.onDeactivate = { RepositoryResult.Success(Unit) }
        vm.saveNow()
        assertEquals(listOf("ubah", "nonaktif", "nonaktif"), log)
        assertNotNull(vm.now.finished)
    }

    @Test
    fun `newer version without visible changes is retried by itself`() = scope.runTest {
        var count = 0
        val success = write.onUpdate
        write.onUpdate = {
            if (++count == 1) changed.also { server = detail("v7") } else success()
        }
        val vm = viewModel()
        vm.edit { it.copy(name = "Nama baru") }
        vm.saveNow()
        assertEquals(listOf("v1", "v7"), write.updates.map { it.first.value("expectedUpdatedAt") })
        assertNotNull(vm.now.finished)
    }

    @Test
    fun `changes by someone else are shown and typed input stays`() = scope.runTest {
        write.onUpdate = { changed.also { server = detail("v7", retail = "9700") } }
        val vm = viewModel()
        vm.edit { it.copy(name = "Nama baru") }
        vm.saveNow()
        assertEquals(1, write.updates.size)
        assertEquals("Produk ini baru saja diubah", vm.now.notice!!.title)
        assertEquals("Nama baru", vm.now.form!!.name)
        assertEquals("9700", vm.now.form!!.price.retail)
        assertTrue(vm.now.canSave)
    }

    @Test
    fun `conflict without fresh data waits for a reload`() = scope.runTest {
        write.onUpdate = { changed.also { catalog.onDetail = { offline() } } }
        val vm = viewModel()
        vm.edit { it.copy(name = "Nama baru") }
        vm.saveNow()
        assertEquals(NoticeAction.RELOAD, vm.now.notice!!.action)
        assertFalse(vm.now.canSave)
        catalog.onDetail = { RepositoryResult.Success(detail("v7")) }
        vm.reloadLatest()
        advanceUntilIdle()
        assertEquals("Nama baru", vm.now.form!!.name)
        assertTrue(vm.now.canSave)
    }

    @Test
    fun `offline edit is not opened from old data`() = scope.runTest {
        catalog.onDetail = { offline() }
        val vm = viewModel()
        assertNull(vm.now.form)
        assertNotNull(vm.now.loadError)
        catalog.onDetail = { RepositoryResult.Success(server) }
        vm.load()
        advanceUntilIdle()
        assertEquals("Bata Ringan", vm.now.form!!.name)
    }

    @Test
    fun `lost reply survives closing the app`() = scope.runTest {
        write.onUpdate = { RepositoryResult.Error(ApiErrorCodes.NETWORK_TIMEOUT, "timeout") }
        viewModel().run {
            edit { it.copy(name = "Nama baru") }
            saveNow()
        }
        write.onUpdate = { RepositoryResult.Success(SAVED) }
        val reopened = viewModel()
        assertEquals(FormPhase.UNCONFIRMED, reopened.now.phase)
        assertEquals("Nama baru", reopened.now.form!!.name)
        reopened.checkAgain()
        advanceUntilIdle()
        assertEquals(1, write.updates.toSet().size)
        assertNotNull(reopened.now.finished)
    }

    @Test
    fun `returning from edit price refreshes the base and keeps typed input`() = scope.runTest {
        val vm = viewModel()
        vm.edit { it.copy(name = "Nama baru") }
        vm.refreshIfExpected()
        advanceUntilIdle()
        assertEquals(1, catalog.detailCalls.size)

        vm.expectChanges()
        server = detail("v3", tier = "8500")
        vm.refreshIfExpected()
        advanceUntilIdle()
        assertEquals("Nama baru", vm.now.form!!.name)
        assertEquals("8500", vm.now.form!!.price.tiers.single().price)
        assertEquals("v3", vm.now.base!!.updatedAt)
    }

    @Test
    fun `photo taken while the form was reloading is not lost`() = scope.runTest {
        val gate = CompletableDeferred<Unit>()
        catalog.onDetail = { gate.await(); RepositoryResult.Success(server) }
        val vm = viewModel()
        assertNull(vm.now.form)
        vm.pickPhoto("content://kamera", "kamera.jpg")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertNotNull(vm.now.form!!.photo.newPath)
        assertTrue(vm.now.canSave)
    }

    @Test
    fun `old photo is deleted and a failed photo stays selected`() = scope.runTest {
        server = detail().let { it.copy(product = it.product.copy(photoUrl = "https://x/a.jpg")) }
        val vm = viewModel()
        vm.removePhoto()
        vm.saveNow()
        assertEquals(listOf("hapus-foto"), log)

        photos.isReadable = false
        val other = viewModel()
        other.pickPhoto("content://rusak", null)
        advanceUntilIdle()
        assertEquals("Foto tidak bisa dibaca. Coba foto lain.", other.now.photoError)

        photos.isReadable = true
        write.onPhoto = { RepositoryResult.Error(ApiErrorCodes.PAYLOAD_TOO_LARGE, "x", httpStatus = 413) }
        other.pickPhoto("content://besar", null)
        advanceUntilIdle()
        other.saveNow()
        assertNotNull(other.now.form!!.photo.newPath)
        assertEquals("Ukuran foto terlalu besar. Pilih foto lain.", other.now.notice!!.message)
    }
}
