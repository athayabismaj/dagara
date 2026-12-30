package id.dagara.app.ui.transaksi.barangmasuk

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.form.FakeStore
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import java.net.SocketTimeoutException
import java.time.Instant
import java.time.ZoneId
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BarangMasukViewModelTest {
    private val purchasing = FakePurchasing()
    private val inventory = FakePurchaseInventory()
    private val catalog = FakeProductCatalogRepository().apply { onDetail = { catalogDetail(it) } }
    private val store = FakeStore()
    private val reminders = FakeVoidReminders()
    private var nowMillis = Instant.parse("2026-12-24T03:00:00Z").toEpochMilli()
    private var savedCount = 0
    private var keys = 0

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(entry: BarangMasukEntry = BarangMasukEntry(), saved: SavedStateHandle = SavedStateHandle()) =
        BarangMasukViewModel(
            entry = entry,
            pendingScope = SCOPE,
            sources = BarangMasukSources(purchasing, catalog, inventory, store, reminders),
            savedState = saved,
            online = flowOf(true),
            zone = ZoneId.of("Asia/Jakarta"),
            defaultOutletId = "outlet-1",
            now = { nowMillis },
            onSaved = { savedCount++ },
            newKey = { "kunci-${++keys}" },
            clockMillis = { nowMillis },
        )

    private fun BarangMasukViewModel.fill(quantity: String = "10", price: String = "46500") {
        addProduct(formProduct())
        editItem(1) { it.copy(quantity = quantity, price = price) }
        selectSupplier(SUPPLIER)
    }

    private val BarangMasukViewModel.now get() = state.value

    private fun reject(code: String, status: Int, details: String? = null) {
        purchasing.onCreate = {
            RepositoryResult.Error(
                code, "pesan server", httpStatus = status,
                details = details?.let { Json.parseToJsonElement(it) as JsonObject },
            )
        }
    }

    // ---------- simpan aman ----------

    @Test fun `simpan mengirim nota lalu menyegarkan kasir`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        assertFalse(vm.now.canSave)
        vm.fill()
        advanceUntilIdle()
        vm.save()
        advanceUntilIdle()

        val command = purchasing.commands.single()
        assertEquals("kunci-1", command.idempotencyKey)
        assertEquals("outlet-1", command.outletId)
        assertEquals("Satu menit di belakang jam server", "2026-12-24T02:59:00Z", command.occurredAt)
        assertEquals(null, command.dueDays)
        assertEquals("nota-baru", vm.now.saved?.id)
        assertEquals("Barang masuk tersimpan", vm.now.saved?.notif?.title)
        assertEquals("10 sak Produk p-1", vm.now.saved?.notif?.detail)
        assertEquals(1, savedCount)
        assertTrue(store.records.isEmpty())
        assertTrue(reminders.values.isEmpty())
    }

    @Test fun `ketuk dua kali hanya mengirim sekali`() = runTest {
        val gate = CompletableDeferred<Unit>()
        purchasing.onCreate = { gate.await(); RepositoryResult.Success(RECEIPT) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        vm.save()
        advanceUntilIdle()
        vm.save()
        vm.editItem(1) { it.copy(quantity = "99") }
        assertEquals("10", vm.now.form!!.items.single().quantity)
        gate.complete(Unit)
        advanceUntilIdle()
        vm.save()
        advanceUntilIdle()
        assertEquals(1, purchasing.commands.size)
    }

    @Test fun `timeout mengunci isian dan periksa lagi mengirim hal yang persis sama`() = runTest {
        purchasing.onCreate = { RepositoryResult.Exception(SocketTimeoutException()) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        advanceUntilIdle()
        assertEquals(SavePhase.UNCONFIRMED, vm.now.phase)
        assertFalse(vm.now.isEditable)

        // Aplikasi ditutup sistem dan dibuka lagi keesokan harinya.
        nowMillis += 24 * 3_600_000L
        val reopened = viewModel()
        advanceUntilIdle()
        assertEquals(SavePhase.UNCONFIRMED, reopened.now.phase)
        assertEquals("10", reopened.now.form!!.items.single().quantity)

        reject("RATE_LIMITED", 429)
        reopened.checkAgain()
        advanceUntilIdle()
        assertEquals("429 tidak menjawab nasib kiriman pertama", SavePhase.UNCONFIRMED, reopened.now.phase)

        purchasing.onCreate = { RepositoryResult.Success(RECEIPT) }
        reopened.checkAgain()
        reopened.checkAgain()
        advanceUntilIdle()
        assertEquals(3, purchasing.commands.size)
        assertEquals(1, purchasing.commands.distinct().size)
        assertEquals("nota-baru", reopened.now.saved?.id)
        assertTrue(store.records.isEmpty())
    }

    @Test fun `tidak terkirim menyimpan isian, kunci sama selama isinya sama`() = runTest {
        reject("NETWORK_UNAVAILABLE", 0)
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        advanceUntilIdle()
        assertEquals(SavePhase.EDITING, vm.now.phase)
        assertTrue(store.records.isEmpty())
        nowMillis += 120_000
        vm.save()
        advanceUntilIdle()
        assertEquals("Isi dan jam yang dibekukan dipakai lagi", purchasing.commands[0], purchasing.commands[1])
        vm.editItem(1) { it.copy(quantity = "11") }
        vm.save()
        advanceUntilIdle()
        assertEquals("kunci-2", purchasing.commands[2].idempotencyKey)
    }

    @Test fun `gagal mencatat di perangkat berarti tidak mengirim`() = runTest {
        store.canSave = false
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        advanceUntilIdle()
        assertTrue(purchasing.commands.isEmpty())
        assertEquals(SavePhase.EDITING, vm.now.phase)
    }

    @Test fun `isian kembali setelah layar dibuat ulang sistem`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved = saved)
        advanceUntilIdle()
        vm.fill("7")
        vm.edit { it.copy(notes = "Titip gudang") }
        advanceUntilIdle()
        val restored = viewModel(saved = saved)
        advanceUntilIdle()
        assertEquals("7", restored.now.form!!.items.single().quantity)
        assertEquals("Titip gudang", restored.now.form!!.notes)
        assertTrue(restored.now.hasUnsavedInput)
    }

    // ---------- penolakan server ----------

    @Test fun `barang nonaktif atau hilang ditandai tanpa menghapus isian`() = runTest {
        reject("PRODUCT_INACTIVE", 422)
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.addProduct(formProduct("p-2", "Paku"))
        vm.editItem(2) { it.copy(quantity = "1", price = "1000") }
        advanceUntilIdle()
        catalog.onDetail = { id ->
            if (id == "p-1") catalogDetail(id, isActive = false) else RepositoryResult.Error("PRODUCT_NOT_FOUND", "x", httpStatus = 404)
        }
        vm.save()
        advanceUntilIdle()
        val check = vm.now.check
        assertTrue(check.items.getValue(1).product!!.message.contains("nonaktif"))
        assertTrue(check.items.getValue(2).product!!.message.contains("sudah tidak ada"))
        assertEquals("10", vm.now.form!!.items[0].quantity)
        assertFalse(vm.now.canSave)
        vm.removeItem(2)
        assertEquals(1, vm.now.form!!.items.size)
    }

    @Test fun `supplier nonaktif dan outlet hilang menandai kolomnya`() = runTest {
        reject("SUPPLIER_INACTIVE", 422)
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        advanceUntilIdle()
        assertTrue(vm.now.check.supplier!!.message.contains("nonaktif"))
        vm.selectSupplier(SUPPLIER.copy(id = "sup-2"))
        assertTrue(vm.now.canSave)

        reject("OUTLET_NOT_FOUND", 404)
        inventory.outlets = RepositoryResult.Success(listOf(outlet("outlet-2"), outlet("outlet-3")))
        vm.save()
        advanceUntilIdle()
        assertEquals("Pilih outlet tujuan.", vm.now.check.outlet?.message)
    }

    @Test fun `stok berubah memuat ulang perkiraan`() = runTest {
        reject("STOCK_VERSION_CONFLICT", 409)
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        advanceUntilIdle()
        catalog.onDetail = { catalogDetail(it, quantity = "25") }
        vm.save()
        advanceUntilIdle()
        assertEquals(0, vm.now.estimates.getValue(1).stockBefore.compareTo(java.math.BigDecimal(25)))
        assertTrue(vm.now.notice!!.message.contains("Stok baru saja berubah"))
        assertTrue(vm.now.canSave)
    }

    @Test fun `kunci terpakai mengajak cek riwayat dan tidak mengirim sendiri`() = runTest {
        reject("IDEMPOTENCY_KEY_REUSED", 409)
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        advanceUntilIdle()
        assertEquals(1, purchasing.commands.size)
        assertTrue(vm.now.notice!!.opensHistory)
        vm.save()
        advanceUntilIdle()
        assertNotEquals(purchasing.commands[0].idempotencyKey, purchasing.commands[1].idempotencyKey)
    }

    /** Server mengingat kunci 30 hari. Sesudahnya nota yang sudah tersimpan dijawab 500 terus-menerus. */
    @Test fun `nota yang terlalu lama belum pasti diputuskan lewat riwayat`() = runTest {
        purchasing.onCreate = { RepositoryResult.Exception(SocketTimeoutException()) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.save()
        advanceUntilIdle()

        reject("INTERNAL_SERVER_ERROR", 500)
        nowMillis += 29 * DAY_MILLIS
        vm.checkAgain()
        advanceUntilIdle()
        assertEquals("Selama kuncinya diingat, galat server belum menjawab apa pun", SavePhase.UNCONFIRMED, vm.now.phase)

        nowMillis += 2 * DAY_MILLIS
        vm.checkAgain()
        advanceUntilIdle()
        assertEquals(SavePhase.EDITING, vm.now.phase)
        assertTrue(vm.now.notice!!.opensHistory)
        assertTrue(store.records.isEmpty())
        assertEquals(1, purchasing.commands.map { it.idempotencyKey }.distinct().size)
    }

    @Test fun `catatan yang tidak terbaca tidak hilang diam-diam`() = runTest {
        store.records[SCOPE] = PendingSubmissionRecord(
            SCOPE, "kunci-lama", "{}", "{rusak", PendingSubmissionStatus.AMBIGUOUS, createdAt = 1L, updatedAt = 1L,
        )
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.now.notice!!.opensHistory)
        assertEquals(SavePhase.EDITING, vm.now.phase)
        assertTrue(store.records.isEmpty())
    }

    // ---------- mengganti nota lama ----------

    @Test fun `catat ulang terisi dari nota lama dengan pembanding`() = runTest {
        purchasing.purchase = RepositoryResult.Success(oldPurchase())
        val vm = viewModel(BarangMasukEntry(sourcePurchaseId = "nota-lama"))
        advanceUntilIdle()
        val form = vm.now.form!!
        assertEquals("Tanggal menurut zona waktu usaha", "2026-12-21", form.date)
        assertEquals(OldLine("100", "sak", 46_000), form.items.single().old)
        assertEquals("100", form.items.single().quantity)
        assertEquals("INV-9", form.invoiceNo)
        assertEquals(PayMethod.TEMPO, form.method)
        assertEquals("1000000", form.downPayment)
        assertEquals(PayMethod.TRANSFER, form.downPaymentMethod)
        assertEquals("2027-01-20", form.dueOn.toString())
        assertFalse(vm.now.hasUnsavedInput)

        vm.edit { it.copy(date = "2026-12-23") }
        assertEquals("Pilihan tanggal nota lama tetap", "2027-01-20", vm.now.form!!.dueOn.toString())
    }

    @Test fun `isi yang sama dengan nota lama minta konfirmasi`() = runTest {
        purchasing.purchase = RepositoryResult.Success(oldPurchase())
        val vm = viewModel(BarangMasukEntry(sourcePurchaseId = "nota-lama"))
        advanceUntilIdle()
        vm.edit { it.copy(notes = "Hanya catatan") }
        vm.save()
        advanceUntilIdle()
        assertTrue(vm.now.asksUnchanged)
        vm.answerUnchanged(saveAnyway = false)
        advanceUntilIdle()
        assertTrue(purchasing.commands.isEmpty())
        vm.save()
        vm.answerUnchanged(saveAnyway = true)
        advanceUntilIdle()
        assertEquals("Waktu asli nota lama", "2026-12-20T18:30:00Z", purchasing.commands.single().occurredAt)
        assertEquals(30, purchasing.commands.single().dueDays)
        assertTrue("Nota lama sudah batal", reminders.values.isEmpty())
    }

    @Test fun `catat yang benar dulu meninggalkan pengingat walau dipastikan belakangan`() = runTest {
        purchasing.purchase = RepositoryResult.Success(oldPurchase())
        purchasing.onCreate = { RepositoryResult.Exception(SocketTimeoutException()) }
        val vm = viewModel(BarangMasukEntry(sourcePurchaseId = "nota-lama", mode = RecordMode.CORRECT))
        advanceUntilIdle()
        vm.editItem(1) { it.copy(quantity = "90") }
        vm.save()
        advanceUntilIdle()
        assertTrue(purchasing.commands.isEmpty().not() && reminders.values.isEmpty())

        purchasing.onCreate = { RepositoryResult.Success(RECEIPT) }
        val reopened = viewModel()
        advanceUntilIdle()
        reopened.checkAgain()
        advanceUntilIdle()
        assertEquals(mapOf("nota-lama" to "PO-20261224-0007"), reminders.values)
        assertEquals("nota-lama", reopened.now.saved?.source?.purchaseId)
        assertEquals(RecordMode.CORRECT, reopened.now.saved?.source?.mode)
    }

    @Test fun `satuan yang sudah berubah tidak disalin`() = runTest {
        val old = oldPurchase()
        purchasing.purchase = RepositoryResult.Success(
            old.copy(items = old.items.map { it.copy(unitId = "u-dus", unitSymbol = "dus", unitFactor = java.math.BigDecimal(40)) }),
        )
        catalog.onDetail = { catalogDetail(it, factor = "24") }
        val vm = viewModel(BarangMasukEntry(sourcePurchaseId = "nota-lama"))
        advanceUntilIdle()
        val item = vm.now.form!!.items.single()
        assertEquals("", item.quantity)
        assertTrue(item.old!!.isUnitGone)
    }

    @Test fun `nota lama gagal dimuat bisa dicoba lagi`() = runTest {
        val vm = viewModel(BarangMasukEntry(sourcePurchaseId = "nota-lama"))
        advanceUntilIdle()
        assertTrue(vm.now.loadError!!.contains("Periksa internet"))
        purchasing.purchase = RepositoryResult.Success(oldPurchase())
        vm.load()
        advanceUntilIdle()
        assertNull(vm.now.loadError)
        assertEquals(1, vm.now.form!!.items.size)
    }

    // ---------- tanggal, outlet, produk ----------

    @Test fun `tanggal lampau dikirim pukul 12 waktu usaha`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.edit { it.copy(date = "2026-12-20") }
        vm.save()
        advanceUntilIdle()
        assertEquals("2026-12-20T05:00:00Z", purchasing.commands.single().occurredAt)
    }

    @Test fun `lewat tengah malam tidak mundur ke hari sebelumnya`() = runTest {
        nowMillis = Instant.parse("2026-12-23T17:00:20Z").toEpochMilli()
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("2026-12-24", vm.now.form!!.date)
        vm.fill()
        vm.save()
        advanceUntilIdle()
        assertEquals("2026-12-23T17:00:00Z", purchasing.commands.single().occurredAt)
    }

    @Test fun `outlet hanya ditanyakan bila lebih dari satu dan gagal dimuat tidak menghalangi`() = runTest {
        val single = viewModel()
        advanceUntilIdle()
        assertFalse(single.now.showsOutlet)

        inventory.outlets = RepositoryResult.Success(listOf(outlet("outlet-1"), outlet("outlet-2")))
        val many = viewModel()
        advanceUntilIdle()
        assertTrue(many.now.showsOutlet)
        assertEquals("outlet-1", many.now.form!!.outletId)

        inventory.outlets = RepositoryResult.Exception(SocketTimeoutException())
        val failed = viewModel()
        advanceUntilIdle()
        failed.fill()
        assertTrue(failed.now.isOutletFailed && failed.now.canSave)
    }

    @Test fun `dari Detail produk barangnya langsung terisi`() = runTest {
        val vm = viewModel(BarangMasukEntry(productId = "p-77"))
        advanceUntilIdle()
        assertEquals("p-77", vm.now.form!!.items.single().product.id)
        assertFalse(vm.now.hasUnsavedInput)
        assertTrue("Riwayat gagal dimuat, form tetap bisa dipakai", vm.now.warnings.isEmpty() && vm.now.isEditable)
    }

    @Test fun `produk dan supplier baru masuk tanpa menghapus isian`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.fill()
        vm.addNewProduct("p-baru")
        vm.addNewSupplier(testSupplier("sup-baru", "CV Baru"))
        advanceUntilIdle()
        assertEquals(listOf("p-1", "p-baru"), vm.now.form!!.items.map { it.product.id })
        assertEquals("10", vm.now.form!!.items[0].quantity)
        assertEquals("CV Baru", vm.now.form!!.supplier?.name)
        vm.addProduct(formProduct())
        assertEquals("Sudah ada di nota", vm.now.popup?.title)
    }

    private companion object {
        const val DAY_MILLIS = 86_400_000L
        val SCOPE = PendingSubmissionScopes.purchaseCreate("usaha-1")
        fun outlet(id: String) = OutletSummary(id, id, "Outlet $id")
    }
}
