package id.dagara.app.ui.transaksi.detail

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PurchaseVoidReminders
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.model.PurchaseVoid
import id.dagara.app.data.model.RecountedProduct
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.form.FakeStore
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.net.SocketTimeoutException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoidPurchaseViewModelTest {
    private val store = FakeStore()
    private val reminders = FakeReminders()
    private val catalog = FakeProductCatalogRepository().apply {
        onDetail = { id -> RepositoryResult.Success(ProductCatalogDetail(testProduct(id), testStock("9").copy(avgCost = 46_000), null)) }
    }
    private val calls = mutableListOf<Pair<String, String>>()
    private var answer: suspend () -> RepositoryResult<PurchaseDetail> = { RepositoryResult.Success(voided()) }
    private val savedState = SavedStateHandle()
    private var refreshed = 0
    private var keys = 0

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun repository(): PurchasingRepository {
        val base = Proxy.newProxyInstance(
            PurchasingRepository::class.java.classLoader,
            arrayOf(PurchasingRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as PurchasingRepository
        return object : PurchasingRepository by base {
            override suspend fun voidPurchase(purchaseId: String, reason: String, idempotencyKey: String): RepositoryResult<PurchaseDetail> {
                calls += reason to idempotencyKey
                return answer()
            }
        }
    }

    private fun viewModel(saved: SavedStateHandle = savedState) = VoidPurchaseViewModel(
        purchaseId = "nota-1",
        pendingScope = SCOPE,
        purchasingRepository = repository(),
        catalogRepository = catalog,
        pendingStore = store,
        reminders = reminders,
        savedState = saved,
        online = flowOf(true),
        onVoided = { refreshed++ },
        newKey = { "kunci-${++keys}" },
        clockMillis = { 1_000L },
    )

    private fun reject(code: String, status: Int, details: String? = null, retryAfter: Long? = null) {
        answer = {
            RepositoryResult.Error(
                code = code,
                message = "pesan server",
                httpStatus = status,
                retryAfterSeconds = retryAfter,
                details = details?.let { Json.parseToJsonElement(it) as JsonObject },
            )
        }
    }

    private fun VoidPurchaseViewModel.submitReason(reason: String = "Salah jumlah") {
        open()
        editReason(reason)
        submit()
    }

    @Test fun `alasan wajib minimal lima karakter`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason("  abcd ")
        advanceUntilIdle()
        assertTrue(calls.isEmpty())
        vm.submitReason("abcde")
        advanceUntilIdle()
        assertEquals(listOf("abcde" to "kunci-1"), calls)
    }

    @Test fun `ketuk dua kali hanya mengirim sekali`() = runTest {
        val gate = CompletableDeferred<Unit>()
        answer = { gate.await(); RepositoryResult.Success(voided()) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason()
        vm.submit()
        advanceUntilIdle()
        vm.submit()
        vm.close()
        assertTrue("Dialog tidak bisa ditutup selama mengirim", vm.state.value.isOpen)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, calls.size)
    }

    @Test fun `berhasil menampilkan hasil sebenarnya dan menyegarkan kasir`() = runTest {
        reminders.values["nota-1"] = "PB-2"
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("PB-2", vm.state.value.replacementNumber)
        vm.submitReason()
        advanceUntilIdle()
        vm.onPurchaseLoaded(vm.state.value.result!!)
        advanceUntilIdle()

        val state = vm.state.value
        assertFalse(state.isOpen)
        assertTrue(state.isJustVoided)
        assertEquals("Nota dibatalkan", state.notice?.title)
        assertEquals("VPO-1", state.notice?.detail)
        assertNull(state.replacementNumber)
        assertTrue(reminders.values.isEmpty())
        assertTrue(store.records.isEmpty())
        assertEquals(1, refreshed)
        assertEquals(StockAfterVoid(BigDecimal("9"), "sak", 46_000), state.stockAfter["p-1"])
    }

    @Test fun `timeout mengunci alasan lalu periksa lagi memakai isi dan kunci yang sama`() = runTest {
        answer = { RepositoryResult.Exception(SocketTimeoutException()) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason()
        advanceUntilIdle()
        assertEquals(VoidPhase.UNCONFIRMED, vm.state.value.phase)
        vm.editReason("Alasan lain")
        vm.submit()
        assertEquals("Salah jumlah", vm.state.value.reason)
        assertTrue(SCOPE in store.records)

        // Aplikasi ditutup sistem, layar dibuka lagi.
        val reopened = viewModel(SavedStateHandle())
        advanceUntilIdle()
        assertEquals(VoidPhase.UNCONFIRMED, reopened.state.value.phase)
        assertEquals("Salah jumlah", reopened.state.value.reason)

        // 429 tidak menjawab nasib permintaan pertama.
        reject("RATE_LIMITED", 429, retryAfter = 30)
        reopened.checkAgain()
        advanceUntilIdle()
        assertEquals(VoidPhase.UNCONFIRMED, reopened.state.value.phase)
        assertTrue((reopened.state.value.error as VoidError.General).message.contains("30 detik"))

        answer = { RepositoryResult.Success(voided()) }
        reopened.checkAgain()
        reopened.checkAgain()
        advanceUntilIdle()
        assertEquals(List(3) { "Salah jumlah" to "kunci-1" }, calls)
        assertTrue(reopened.state.value.isJustVoided)
        assertTrue(store.records.isEmpty())
    }

    @Test fun `tidak terkirim boleh dicoba lagi dengan kunci yang sama`() = runTest {
        reject("NETWORK_UNAVAILABLE", 0)
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason()
        advanceUntilIdle()
        assertEquals(VoidPhase.EDITING, vm.state.value.phase)
        assertTrue(store.records.isEmpty())
        vm.submit()
        advanceUntilIdle()
        assertEquals(listOf("kunci-1", "kunci-1"), calls.map { it.second })
    }

    @Test fun `stok kurang menyebut barang tersedia dan perlu`() = runTest {
        reject(
            "STOCK_INSUFFICIENT",
            422,
            """{"items":[{"productId":"p-1","available":"3.00","requested":"100.00"}]}""",
        )
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason()
        advanceUntilIdle()
        assertEquals(
            VoidError.StockShort(listOf(VoidShortage("p-1", BigDecimal("3.00"), BigDecimal("100.00")))),
            vm.state.value.error,
        )
        assertEquals("sak", vm.state.value.baseUnits["p-1"])
        assertTrue(vm.state.value.isOpen)
    }

    @Test fun `hutang sudah dibayar dan nota hilang punya langkah sendiri`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        reject("PURCHASE_HAS_SUPPLIER_PAYMENTS", 409, """{"payableId":"h-1","paidAmount":50000}""")
        vm.submitReason()
        advanceUntilIdle()
        assertEquals(VoidError.HasPayments(BigDecimal("50000")), vm.state.value.error)
        reject("PURCHASE_NOT_FOUND", 404)
        vm.submit()
        advanceUntilIdle()
        assertEquals(VoidError.NotFound, vm.state.value.error)
    }

    @Test fun `sudah dibatalkan menutup dialog dan memuat ulang nota`() = runTest {
        reminders.values["nota-1"] = "PB-2"
        reject("PURCHASE_ALREADY_VOIDED", 409, """{"voidNumber":"VPO-9"}""")
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason()
        advanceUntilIdle()
        assertFalse(vm.state.value.isOpen)
        assertEquals("Nota sudah dibatalkan", vm.state.value.notice?.title)
        assertEquals("VPO-9", vm.state.value.notice?.detail)
        assertEquals(1, vm.state.value.reloadCount)
        assertFalse(vm.state.value.isJustVoided)
        assertTrue(reminders.values.isEmpty())
    }

    @Test fun `kunci terpakai isi lain memuat ulang nota dan tidak mengirim sendiri`() = runTest {
        reject("IDEMPOTENCY_KEY_REUSED", 409)
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitReason()
        advanceUntilIdle()
        assertEquals(1, calls.size)
        assertEquals(1, vm.state.value.reloadCount)
        assertEquals(VoidError.CheckNote, vm.state.value.error)
        vm.submit()
        advanceUntilIdle()
        assertEquals("kunci-2", calls.last().second)

        vm.openNote()
        assertFalse(vm.state.value.isOpen)
        assertEquals("nota dibaca ulang", 3, vm.state.value.reloadCount)
    }

    @Test fun `pengingat bertahan sampai ditutup sendiri`() = runTest {
        reminders.values["nota-1"] = "PB-2"
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("PB-2", viewModel(SavedStateHandle()).also { advanceUntilIdle() }.state.value.replacementNumber)
        vm.dismissReminder()
        advanceUntilIdle()
        assertTrue(reminders.values.isEmpty())
    }

    @Test fun `hasil stok menggabung satuan dan memisahkan barang yang sudah diopname`() {
        val purchase = voided().copy(
            items = listOf(line("p-1", "2", "40"), line("p-1", "5", "1"), line("p-2", "3", "1")),
            void = PurchaseVoid("VPO-1", "Salah", "", "", listOf(RecountedProduct("p-2", "Paku"))),
        )
        val stocks = purchase.voidedStocks()
        assertEquals(BigDecimal("85"), stocks[0].quantity)
        assertFalse(stocks[0].isRecounted)
        assertTrue(stocks[1].isRecounted)
    }

    private class FakeReminders : PurchaseVoidReminders {
        val values = mutableMapOf<String, String>()
        override suspend fun get(purchaseId: String) = values[purchaseId]
        override suspend fun set(purchaseId: String, replacementNumber: String) { values[purchaseId] = replacementNumber }
        override suspend fun clear(purchaseId: String) { values.remove(purchaseId) }
    }

    private companion object {
        val SCOPE = PendingSubmissionScopes.purchaseVoid("usaha-1", "nota-1")

        fun line(productId: String, quantity: String, factor: String) = PurchaseItemDetail(
            productId = productId,
            productName = "Barang $productId",
            quantity = BigDecimal(quantity),
            priceAtTransaction = BigDecimal("1000"),
            subtotal = BigDecimal("1000"),
            unitFactor = BigDecimal(factor),
        )

        fun voided() = PurchaseDetail(
            id = "nota-1",
            supplierId = "sup-1",
            supplierName = "PT Sumber Makmur",
            invoiceNo = null,
            total = BigDecimal("1000"),
            notes = null,
            receivedAt = "",
            createdAt = "",
            items = listOf(line("p-1", "10", "1")),
            purchaseNumber = "PB-1",
            status = "VOIDED",
            void = PurchaseVoid("VPO-1", "Salah jumlah", "2026-12-24T03:00:00Z", "Hendra"),
        )
    }
}
