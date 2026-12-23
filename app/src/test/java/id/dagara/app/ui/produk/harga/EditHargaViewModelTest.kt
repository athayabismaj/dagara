package id.dagara.app.ui.produk.harga

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.math.BigDecimal
import java.net.SocketTimeoutException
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
class EditHargaViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val catalog = FakeProductCatalogRepository()
    private val pricing = FakePricingRepository()
    private val store = FakePendingStore()
    private val online = MutableStateFlow(true)
    private var keys = 0

    /** Data di "server". */
    private var server: ProductCatalogDetail = detail()

    private class FakePricingRepository : ProductPricingRepository {
        val calls = mutableListOf<Pair<JsonObject, String>>()
        var onSave: suspend (JsonObject) -> RepositoryResult<ProductCatalogDetail> = { error("belum diatur") }

        override suspend fun savePricing(productId: String, content: JsonObject, idempotencyKey: String) =
            onSave(content.also { calls += it to idempotencyKey })
    }

    private class FakePendingStore : PendingSubmissionStore {
        val records = mutableMapOf<String, PendingSubmissionRecord>()
        var canSave = true

        override suspend fun load(scope: String) = records[scope]
        override suspend fun save(record: PendingSubmissionRecord): Boolean {
            if (canSave) records[record.scope] = record
            return canSave
        }
        override suspend fun clear(scope: String) { records.remove(scope) }
        override suspend fun purgeExpired() = Unit
    }

    private fun detail(
        updatedAt: String = "v1",
        retail: String = "9500",
        cost: Long = 7_400,
        tiers: List<ProductPriceTier> = listOf(ProductPriceTier(minQty = BigDecimal("100"), unitPrice = BigDecimal("9000"))),
    ) = ProductCatalogDetail(
        product = testProduct("p-1", "Bata Ringan", priceRetail = retail).copy(priceTiers = tiers),
        stock = testStock("10", CatalogStockStatus.SAFE).copy(avgCost = cost),
        retail = null,
        updatedAt = updatedAt,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        catalog.onDetail = { RepositoryResult.Success(server) }
        pricing.onSave = { RepositoryResult.Success(server) }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        saved: SavedStateHandle = SavedStateHandle(),
        scopeKey: String = PendingSubmissionScopes.productPricing("toko-1", "p-1"),
    ) = EditHargaViewModel("p-1", scopeKey, catalog, pricing, store, saved, online, { "kunci-000${++keys}" }, { 1L })
        .also { scope.advanceUntilIdle() }

    private fun EditHargaViewModel.setRetail(value: String) = edit { it.copy(retail = value) }
    private fun EditHargaViewModel.saveNow() { save(); scope.advanceUntilIdle() }
    private fun EditHargaViewModel.checkNow() { checkAgain(); scope.advanceUntilIdle() }
    private val EditHargaViewModel.now get() = state.value
    private fun JsonObject.value(name: String) = getValue(name).jsonPrimitive.content

    private fun error(code: String, status: Int, details: JsonObject? = null) =
        RepositoryResult.Error(code, "pesan server", httpStatus = status, details = details)

    private fun timeout() = RepositoryResult.Error(ApiErrorCodes.NETWORK_TIMEOUT, "timeout")

    @Test
    fun `success clears the stored key and reports once`() = scope.runTest {
        val vm = viewModel()
        assertFalse(vm.now.canSave)
        vm.setRetail("9800")
        vm.saveNow()
        assertEquals("Harga Bata Ringan tersimpan.", vm.now.savedMessage)
        assertTrue(store.records.isEmpty())
        assertFalse(vm.now.asksBeforeLeaving)
        assertEquals("v1", pricing.calls.single().first.value("expectedUpdatedAt"))
        assertFalse("cost" in pricing.calls.single().first)
    }

    @Test
    fun `double tap sends once`() = scope.runTest {
        val vm = viewModel()
        vm.setRetail("9800")
        vm.save()
        vm.save()
        advanceUntilIdle()
        assertEquals(1, pricing.calls.size)
    }

    @Test
    fun `key is stored before sending and form is locked while saving`() = scope.runTest {
        val gate = CompletableDeferred<Unit>()
        pricing.onSave = {
            assertEquals(PendingSubmissionStatus.IN_FLIGHT, store.records.values.single().status)
            gate.await()
            RepositoryResult.Success(server)
        }
        val vm = viewModel()
        vm.setRetail("9800")
        vm.saveNow()
        vm.setRetail("1")
        assertEquals("9800", vm.now.form!!.retail)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.now.savedMessage != null)
    }

    @Test
    fun `timeout locks the form and checking again sends the same content and key`() = scope.runTest {
        pricing.onSave = { timeout() }
        val vm = viewModel()
        vm.setRetail("9800")
        vm.saveNow()
        assertEquals(SavePhase.UNCONFIRMED, vm.now.phase)
        assertFalse(vm.now.canSave)
        vm.setRetail("9900")
        vm.saveNow()
        assertEquals("9800", vm.now.form!!.retail)
        assertEquals(1, pricing.calls.size)

        // Tetap tidak tersambung, sesi ditolak, atau masih dikerjakan server: nasib permintaan pertama belum terjawab.
        listOf(
            error(ApiErrorCodes.NETWORK_UNAVAILABLE, 0), error(ApiErrorCodes.UNAUTHORIZED, 401),
            error(ApiErrorCodes.RATE_LIMITED, 429), error(ApiErrorCodes.CONFLICT, 409), error("HTTP_503", 503),
        ).forEach { reply ->
            pricing.onSave = { reply }
            vm.checkNow()
            assertEquals(reply.code, SavePhase.UNCONFIRMED, vm.now.phase)
        }
        pricing.onSave = { RepositoryResult.Success(server) }
        vm.checkNow()
        assertEquals("Harga Bata Ringan tersimpan.", vm.now.savedMessage)
        assertEquals(1, pricing.calls.toSet().size)
    }

    @Test
    fun `locked form survives leaving the screen and closing the app`() = scope.runTest {
        pricing.onSave = { RepositoryResult.Exception(SocketTimeoutException()) }
        viewModel().apply { setRetail("9800"); saveNow() }
        catalog.onDetail = { offline() }

        val reopened = viewModel()
        assertEquals(SavePhase.UNCONFIRMED, reopened.now.phase)
        assertEquals("9800", reopened.now.form!!.retail)
        assertFalse(reopened.now.asksBeforeLeaving)
        pricing.onSave = { RepositoryResult.Success(server) }
        reopened.checkNow()
        assertEquals(1, pricing.calls.toSet().size)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun `pending save of another business or product is not used`() = scope.runTest {
        pricing.onSave = { timeout() }
        viewModel().apply { setRetail("9800"); saveNow() }
        listOf(
            PendingSubmissionScopes.productPricing("toko-2", "p-1"),
            PendingSubmissionScopes.productPricing("toko-1", "p-2"),
        ).forEach { other ->
            val vm = viewModel(scopeKey = other)
            assertEquals(SavePhase.IDLE, vm.now.phase)
            assertEquals("9500", vm.now.form!!.retail)
        }
    }

    @Test
    fun `request that never left keeps the key for the same content and replaces it for new content`() = scope.runTest {
        pricing.onSave = { error(ApiErrorCodes.CONNECTION_FAILED, 0) }
        val vm = viewModel()
        vm.setRetail("9800")
        vm.saveNow()
        assertEquals(SavePhase.IDLE, vm.now.phase)
        assertTrue(store.records.isEmpty())
        vm.saveNow()
        assertEquals(pricing.calls[0], pricing.calls[1])
        vm.setRetail("9900")
        vm.saveNow()
        assertNotEquals(pricing.calls[1].second, pricing.calls[2].second)
    }

    @Test
    fun `own change that only moved the version is saved without bothering the user`() = scope.runTest {
        val vm = viewModel()
        vm.setRetail("9800")
        server = detail(updatedAt = "v2")
        pricing.onSave = { content ->
            if (content.value("expectedUpdatedAt") == "v1") error(ApiErrorCodes.PRODUCT_CHANGED, 409)
            else RepositoryResult.Success(server)
        }
        vm.saveNow()
        assertTrue(vm.now.savedMessage != null)
        assertEquals(listOf("v1", "v2"), pricing.calls.map { it.first.value("expectedUpdatedAt") })
        assertNotEquals(pricing.calls[0].second, pricing.calls[1].second)
    }

    @Test
    fun `price changed by someone else is explained and typed values stay`() = scope.runTest {
        val vm = viewModel()
        vm.setRetail("9800")
        server = detail(updatedAt = "v2", tiers = emptyList())
        pricing.onSave = { error(ApiErrorCodes.PRODUCT_CHANGED, 409) }
        vm.saveNow()
        assertEquals(1, pricing.calls.size)
        assertEquals("9800", vm.now.form!!.retail)
        assertTrue(vm.now.form!!.tiers.isEmpty())
        assertTrue(vm.now.notice!!.message.contains("harga grosir berubah"))
        assertTrue(vm.now.canSave)

        pricing.onSave = { RepositoryResult.Success(server) }
        vm.saveNow()
        assertEquals("v2", pricing.calls.last().first.value("expectedUpdatedAt"))
    }

    @Test
    fun `cost changed shows the new cost on its field and keeps the typed one`() = scope.runTest {
        val vm = viewModel()
        vm.edit { it.copy(cost = "7600", costReason = "Nota salah") }
        server = detail(cost = 7_500)
        pricing.onSave = { error(ApiErrorCodes.COST_CHANGED, 409) }
        vm.saveNow()
        assertEquals("Harga beli sekarang Rp 7.500, sebelumnya Rp 7.400.", vm.now.costNote)
        assertEquals("7600", vm.now.form!!.cost)
        assertEquals("Nota salah", vm.now.form!!.costReason)
        assertEquals("Harga beli baru saja berubah", vm.now.notice!!.title)
    }

    @Test
    fun `conflict that cannot be reloaded keeps input and blocks saving until reloaded`() = scope.runTest {
        val vm = viewModel()
        vm.setRetail("9800")
        pricing.onSave = { error(ApiErrorCodes.PRODUCT_CHANGED, 409) }
        catalog.onDetail = { offline() }
        vm.saveNow()
        assertTrue(vm.now.notice!!.offersReload)
        assertFalse(vm.now.canSave)
        server = detail(updatedAt = "v2")
        catalog.onDetail = { RepositoryResult.Success(server) }
        vm.reloadLatest()
        advanceUntilIdle()
        assertEquals("9800", vm.now.form!!.retail)
        assertTrue(vm.now.canSave)
    }

    @Test
    fun `rule error lands on the tier row and clears when edited`() = scope.runTest {
        pricing.onSave = {
            error(
                ApiErrorCodes.PRICE_RULE_INVALID, 422,
                buildJsonObject { put("field", "priceTiers"); put("tierIndex", 0); put("rule", "TIER_NOT_BELOW_RETAIL") },
            )
        }
        val vm = viewModel()
        vm.setRetail("9800")
        vm.saveNow()
        assertEquals(ServerIssue(ServerIssueField.TIER_PRICE, "Harus di bawah harga retail.", 0), vm.now.serverIssue)
        assertEquals("9800", vm.now.form!!.retail)
        assertFalse(vm.now.canSave)
        vm.setRetail("9900")
        assertNull(vm.now.serverIssue)
        assertTrue(vm.now.canSave)
    }

    @Test
    fun `server error on recheck is decided by reading the product`() = scope.runTest {
        pricing.onSave = { error(ApiErrorCodes.INTERNAL_SERVER_ERROR, 500) }
        val unsaved = viewModel()
        unsaved.setRetail("9800")
        unsaved.saveNow()
        assertEquals(SavePhase.UNCONFIRMED, unsaved.now.phase)
        unsaved.checkNow()
        assertEquals(SavePhase.IDLE, unsaved.now.phase)
        assertTrue(unsaved.now.canSave)

        unsaved.saveNow()
        assertNotEquals(pricing.calls.first().second, pricing.calls.last().second)
        server = detail(updatedAt = "v2", retail = "9800")
        unsaved.checkNow()
        assertTrue(unsaved.now.savedMessage != null)
    }

    @Test
    fun `nothing is sent when the key cannot be stored`() = scope.runTest {
        store.canSave = false
        val vm = viewModel()
        vm.setRetail("9800")
        vm.saveNow()
        assertTrue(pricing.calls.isEmpty())
        assertEquals("9800", vm.now.form!!.retail)
        assertEquals(SavePhase.IDLE, vm.now.phase)
    }

    @Test
    fun `typed values survive the system closing the app and offline only disables saving`() = scope.runTest {
        val saved = SavedStateHandle()
        viewModel(saved).setRetail("9800")
        online.value = false
        catalog.onDetail = { offline() }
        val restored = viewModel(saved)
        assertEquals("9800", restored.now.form!!.retail)
        assertFalse(restored.now.canSave)
        assertTrue(restored.now.asksBeforeLeaving)
        online.value = true
        advanceUntilIdle()
        assertTrue(restored.now.canSave)
    }

    @Test
    fun `offline open explains and never uses cached prices`() = scope.runTest {
        catalog.onDetail = { offline() }
        val vm = viewModel()
        assertNull(vm.now.form)
        assertTrue(vm.now.loadError!!.contains("butuh internet"))
        catalog.onDetail = { RepositoryResult.Success(server) }
        vm.load()
        advanceUntilIdle()
        assertEquals("9500", vm.now.form!!.retail)
    }

    @Test
    fun `old data that breaks the rules is flagged as soon as it opens`() = scope.runTest {
        server = detail(tiers = listOf(ProductPriceTier(minQty = BigDecimal("100"), unitPrice = BigDecimal("9800"))))
        val vm = viewModel()
        assertTrue(vm.now.hasLegacyErrors)
        assertEquals("Harus di bawah harga retail Rp 9.500.", vm.now.check.tiers.single().price!!.message)
    }
}
