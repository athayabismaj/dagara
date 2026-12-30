package id.dagara.app.ui.produk.sesuaikan

import androidx.lifecycle.SavedStateHandle
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockAdjustmentRecord
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.data.sync.SyncResult
import id.dagara.app.ui.produk.form.FakeStore
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.FakeStockCatalogRepository
import id.dagara.app.ui.produk.shared.stockPage
import id.dagara.app.ui.produk.shared.testStockItem
import java.math.BigDecimal
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SesuaikanStokViewModelTest {
    private val server = FakeStockServer().apply {
        add("a", "20")
        add("b", "9")
    }
    private val catalog = FakeProductCatalogRepository()
    private val scanList = listOf("a", "b", "c").map { testStockItem(it, name = "Produk $it") }
    private val stockList = FakeStockCatalogRepository().apply {
        // Server mencari di nama dan SKU.
        onPage = { call ->
            RepositoryResult.Success(stockPage(scanList.filter { it.matches(call.query.search) }, call.copy(query = call.query.copy(search = ""))))
        }
    }
    private val store = FakeStore()
    private val online = MutableStateFlow(true)
    private var unsent = UnsentSales()
    private var onSync: suspend () -> SyncResult = { SyncResult.Success(0) }
    private var changedCount = 0
    private var ids = 0
    private var nowMillis = Instant.parse("2026-12-24T03:32:00Z").toEpochMilli()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun StockListItem.matches(text: String) = name.contains(text, true) || sku.contains(text, true)

    private fun viewModel(
        entry: AdjustTarget? = AdjustTarget("a"),
        saved: SavedStateHandle = SavedStateHandle(),
        tenant: String = "usaha-1",
    ) = SesuaikanStokViewModel(
        entry = entry,
        entryOutletId = entry?.outletId,
        sources = SesuaikanStokSources(
            adjustments = server,
            stock = stockList,
            products = catalog,
            unsentSales = { unsent },
            pending = PendingAdjustments(store, tenant) { nowMillis },
            outlets = { RepositoryResult.Success(listOf(OutletSummary("outlet-1", "PST", "Pusat"))) },
            sync = { onSync() },
        ),
        savedState = saved,
        online = online,
        zone = ZoneId.of("Asia/Jakarta"),
        userId = "user-1",
        canSeeCost = true,
        now = { nowMillis },
        onStockChanged = { changedCount++ },
        newId = { "kirim-${++ids}" },
        clockMillis = { nowMillis },
    )

    private val SesuaikanStokViewModel.now get() = state.value

    private fun TestScope.opened(entry: AdjustTarget? = AdjustTarget("a"), saved: SavedStateHandle = SavedStateHandle()) =
        viewModel(entry, saved).also { advanceUntilIdle() }

    private fun SesuaikanStokViewModel.fill(quantity: String, type: AdjustType = AdjustType.OPNAME, notes: String = "") =
        edit { it.copy(type = type, quantity = quantity, notes = notes) }

    private fun TestScope.scan(vm: SesuaikanStokViewModel, id: String) {
        vm.scan("sku-$id")
        advanceUntilIdle()
    }

    private val StockAdjustmentCommand.sent get() = quantity.toPlainString() to expectedVersion

    /** Server menyimpan, tetapi jawabannya tidak pernah sampai. */
    private fun loseReply() {
        server.onSubmit = { apply -> apply(); RepositoryResult.Exception(SocketTimeoutException()) }
    }

    /** Kirimannya sendiri tidak sampai, tetapi aplikasi tidak bisa memastikannya. */
    private fun loseRequest() {
        server.onSubmit = { RepositoryResult.Exception(SocketTimeoutException()) }
    }

    // ---------- simpan ----------

    @Test fun `opname menyimpan hasil hitung dengan versi yang dilihat`() = runTest {
        val vm = opened()
        assertEquals("10.32", vm.now.stock!!.takenAt)
        assertFalse(vm.now.canSave)
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("17" to 5L, server.commands.single().sent)
        assertEquals("Stok disesuaikan", vm.now.saved?.title)
        assertEquals(1, changedCount)
        assertTrue(store.records.isEmpty())
    }

    @Test fun `rusak 2 dari stok 20 mengirim sisa 18`() = runTest {
        val vm = opened()
        vm.fill("2", AdjustType.DAMAGE, "Pecah")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        val command = server.commands.single()
        assertEquals("DAMAGE", command.type)
        assertEquals("18" to 5L, command.sent)
        assertEquals(0, BigDecimal(18).compareTo(server.items.getValue("a").quantity))
    }

    @Test fun `ketuk dua kali hanya mengirim sekali dan isian terkunci`() = runTest {
        val gate = CompletableDeferred<Unit>()
        server.onSubmit = { apply -> gate.await(); apply() }
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.save(continuesNext = true)
        vm.fill("99")
        assertEquals("17", vm.now.form.quantity)
        assertEquals(AdjustPhase.SAVING, vm.now.phase)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, server.commands.size)
    }

    @Test fun `putus sebelum terkirim membuka isian lagi`() = runTest {
        server.onSubmit = { RepositoryResult.Exception(UnknownHostException()) }
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("Belum terkirim", vm.now.notice?.title)
        assertEquals("17", vm.now.form.quantity)
        assertTrue(vm.now.canSave)
        assertTrue(store.records.isEmpty())
    }

    @Test fun `gagal mencatat di perangkat tidak mengirim apa pun`() = runTest {
        val vm = opened()
        vm.fill("17")
        store.canSave = false
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertTrue(server.commands.isEmpty())
        assertTrue(vm.now.canSave)
        assertEquals("Belum tersimpan", vm.now.notice?.title)
    }

    @Test fun `penolakan biasa membuka isian dan menjelaskan dari kode`() = runTest {
        server.onSubmit = { FakeStockServer.error(ApiErrorCodes.FORBIDDEN, 403) }
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("Kamu tidak punya akses untuk menyesuaikan stok.", vm.now.notice?.message)
        assertTrue(vm.now.isEditable)
    }

    // ---------- stok berubah selagi mengisi ----------

    @Test fun `terjual di perangkat lain - isian tetap, perubahan tampil, tidak ada kirim ulang`() = runTest {
        val vm = opened(AdjustTarget("b"))
        vm.fill("7", notes = "Gudang belakang")
        server.sell("b", "2")
        vm.save(continuesNext = false)
        advanceUntilIdle()

        assertEquals("Hanya kiriman pertama, yang ditolak", 1, server.commands.size)
        assertEquals("Stok tidak tertimpa", 0, BigDecimal(7).compareTo(server.items.getValue("b").quantity))
        assertEquals("7", vm.now.form.quantity)
        assertEquals("Gudang belakang", vm.now.form.notes)
        val change = vm.now.change!!
        assertEquals("Stok berubah dari 9 menjadi 7 lembar", change.headline)
        assertEquals(listOf("Penjualan −2 lembar pada 10.41"), change.lines)
        assertTrue(vm.now.mustAnswerChange)
        assertFalse(vm.now.canSave)
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals(1, server.commands.size)

        vm.answerChange(includesChange = true)
        assertTrue(vm.now.canSave)
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("7" to 6L, server.commands.last().sent)
        assertNotNull(vm.now.saved)
    }

    @Test fun `hitung ulang hanya mengosongkan jumlah`() = runTest {
        val vm = opened(AdjustTarget("b"))
        vm.fill("7", notes = "Gudang belakang")
        server.sell("b", "2")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.answerChange(includesChange = false)
        assertEquals("", vm.now.form.quantity)
        assertEquals("Gudang belakang", vm.now.form.notes)
        assertNull(vm.now.change)
        assertEquals("7", vm.now.stock!!.quantity)
    }

    @Test fun `rusak setelah konflik menghitung sisa dari stok baru`() = runTest {
        val vm = opened()
        vm.fill("2", AdjustType.DAMAGE, "Pecah")
        server.sell("a", "3")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("18" to 5L, server.commands.single().sent)
        assertNotNull(vm.now.change)
        assertEquals("2", vm.now.form.quantity)
        assertEquals(0, BigDecimal(15).compareTo(vm.now.result!!.after))
        assertFalse(vm.now.mustAnswerChange)
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals(listOf("18" to 5L, "15" to 6L), server.commands.map { it.sent })
        assertEquals(0, BigDecimal(15).compareTo(server.items.getValue("a").quantity))
    }

    @Test fun `kembali ke layar menunjukkan perubahan tanpa mengganti isian`() = runTest {
        val vm = opened(AdjustTarget("b"))
        server.sell("b", "1")
        vm.refresh()
        advanceUntilIdle()
        assertEquals("Tanpa isian, angkanya langsung diganti", "8", vm.now.stock!!.quantity)
        assertNull(vm.now.change)

        vm.fill("7")
        server.sell("b", "2")
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.now.mustAnswerChange)
        server.sell("b", "1")
        vm.refresh()
        advanceUntilIdle()
        assertEquals("Semua sejak mulai mengisi", 2, vm.now.change!!.lines.size)
        assertEquals("7", vm.now.form.quantity)
    }

    // ---------- belum pasti tersimpan ----------

    @Test fun `jawaban hilang padahal tersimpan - periksa lagi menemukannya tanpa mengirim ulang`() = runTest {
        loseReply()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals(AdjustPhase.UNCONFIRMED, vm.now.phase)
        assertFalse(vm.now.isEditable)
        vm.checkAgain()
        advanceUntilIdle()
        assertEquals("Stok disesuaikan", vm.now.saved?.title)
        assertEquals(1, server.commands.size)
    }

    @Test fun `opname berselisih 0 yang jawabannya hilang tetap dikenali`() = runTest {
        loseReply()
        val vm = opened()
        vm.fill("20")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.checkAgain()
        advanceUntilIdle()
        assertNotNull(vm.now.saved)
        assertEquals(1, server.commands.size)
    }

    @Test fun `belum tercatat - kirim lagi memakai isi dan versi yang sama`() = runTest {
        loseRequest()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.checkAgain()
        advanceUntilIdle()
        assertEquals(AdjustPhase.NOT_RECORDED, vm.now.phase)
        assertEquals("Tidak pernah mengirim sendiri", 1, server.commands.size)
        server.onSubmit = { it() }
        vm.resend()
        advanceUntilIdle()
        assertEquals(server.commands[0], server.commands[1])
        assertNotNull(vm.now.saved)
    }

    @Test fun `kiriman pertama ternyata menyusul - kirim lagi tidak tercatat dua kali`() = runTest {
        loseRequest()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.checkAgain()
        advanceUntilIdle()
        // Kiriman pertama baru sampai sekarang.
        server.apply(server.commands.single())
        server.onSubmit = { it() }
        vm.resend()
        advanceUntilIdle()
        assertNotNull(vm.now.saved)
        assertEquals(1, server.items.getValue("a").records.size)
    }

    @Test fun `belum tercatat lalu stok berubah - lanjut seperti konflik`() = runTest {
        loseRequest()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        server.sell("a", "1")
        vm.checkAgain()
        advanceUntilIdle()
        assertEquals(AdjustPhase.EDITING, vm.now.phase)
        assertTrue(vm.now.mustAnswerChange)
        assertEquals("17", vm.now.form.quantity)
        assertTrue(store.records.isEmpty())
    }

    @Test fun `periksa lagi yang gagal tetap mengunci isian`() = runTest {
        loseReply()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        server.onPosition = { RepositoryResult.Error("RATE_LIMITED", "", httpStatus = 429, retryAfterSeconds = 20) }
        vm.checkAgain()
        advanceUntilIdle()
        assertEquals(AdjustPhase.UNCONFIRMED, vm.now.phase)
        assertTrue(vm.now.notice!!.message.contains("20 detik"))
        assertEquals(1, store.records.size)
    }

    @Test fun `ubah isian setelah belum tercatat`() = runTest {
        loseRequest()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.checkAgain()
        advanceUntilIdle()
        vm.editAgain()
        advanceUntilIdle()
        vm.fill("18")
        assertTrue(vm.now.canSave)
        assertTrue(store.records.isEmpty())
    }

    // ---------- barang A dan barang B ----------

    @Test fun `jawaban A yang terlambat tidak muncul di B`() = runTest {
        val gate = CompletableDeferred<Unit>()
        server.onSubmit = { apply -> gate.await(); apply() }
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = true)
        runCurrent()
        scan(vm, "b")
        assertEquals("b", vm.now.stock!!.productId)
        vm.fill("8")
        assertEquals(OtherStatus.SENDING, vm.now.others.single().status)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("b", vm.now.stock!!.productId)
        assertEquals("8", vm.now.form.quantity)
        assertNull(vm.now.saved)
        assertNull(vm.now.notice)
        assertNull(vm.now.popup)
        val other = vm.now.others.single()
        assertEquals("Produk a" to OtherStatus.SAVED, other.name to other.status)
        assertEquals("ADJ-a-6", other.number)

        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("b", server.commands.last().productId)
        assertEquals("8" to 5L, server.commands.last().sent)
    }

    @Test fun `penolakan A yang terlambat tidak mengubah B dan isian A tidak hilang`() = runTest {
        val gate = CompletableDeferred<Unit>()
        server.onSubmit = { apply -> gate.await(); apply() }
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = true)
        runCurrent()
        scan(vm, "b")
        vm.fill("8")
        server.sell("a", "1")
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("9", vm.now.stock!!.quantity)
        assertNull(vm.now.change)
        assertNull(vm.now.notice)
        assertEquals(OtherStatus.NOT_SAVED, vm.now.others.single().status)

        vm.edit { AdjustForm() }
        vm.openOther(vm.now.others.single().id)
        advanceUntilIdle()
        assertEquals("a", vm.now.stock!!.productId)
        assertEquals("17", vm.now.form.quantity)
        assertTrue(vm.now.mustAnswerChange)
        assertEquals("Tidak ada kirim ulang", 1, server.commands.size)
    }

    @Test fun `memindai B tepat setelah mengetuk simpan tidak membatalkan A`() = runTest {
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = true)
        vm.requestOpen(AdjustTarget("b"))
        advanceUntilIdle()
        assertEquals("a", server.commands.single().productId)
        assertEquals("b", vm.now.stock!!.productId)
        assertEquals(OtherStatus.SAVED, vm.now.others.single().status)
    }

    @Test fun `muat A yang terlambat tidak menimpa B`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var isFirst = true
        server.onPosition = { read -> if (isFirst) { isFirst = false; gate.await() }; read() }
        val vm = viewModel()
        runCurrent()
        vm.requestOpen(AdjustTarget("b"))
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("b", vm.now.stock!!.productId)
    }

    @Test fun `A belum pasti tidak menghalangi B dan tetap terlihat sampai dipastikan`() = runTest {
        loseReply()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.countAnother()
        advanceUntilIdle()
        assertNull(vm.now.stock)
        assertEquals(OtherStatus.UNCONFIRMED, vm.now.others.single().status)

        server.onSubmit = { it() }
        scan(vm, "b")
        vm.fill("8")
        vm.save(continuesNext = true)
        advanceUntilIdle()
        assertEquals("b", server.commands.last().productId)
        assertEquals("Stok disesuaikan", vm.now.popup?.title)
        assertTrue(vm.now.popup?.detail.orEmpty().startsWith("Produk b, sekarang "))
        val waiting = vm.now.others.single()
        assertEquals("Produk a" to OtherStatus.UNCONFIRMED, waiting.name to waiting.status)

        vm.checkOther(waiting.id)
        advanceUntilIdle()
        assertEquals(OtherStatus.SAVED, vm.now.others.single().status)
        vm.dismissOther(waiting.id)
        advanceUntilIdle()
        assertTrue(vm.now.others.isEmpty())
        assertEquals(2, server.commands.size)
    }

    @Test fun `membuka A yang belum pasti mengembalikan isiannya terkunci`() = runTest {
        loseReply()
        val vm = opened()
        vm.fill("17", notes = "Rak depan")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.countAnother()
        advanceUntilIdle()
        scan(vm, "a")
        assertEquals("17" to "Rak depan", vm.now.form.quantity to vm.now.form.notes)
        assertEquals(AdjustPhase.UNCONFIRMED, vm.now.phase)
        assertFalse(vm.now.canSave)
        assertTrue(vm.now.others.isEmpty())
    }

    // ---------- pemindai ----------

    @Test fun `simpan dan hitung berikutnya menunggu pindaian dengan jenis dan outlet yang sama`() = runTest {
        val vm = opened(AdjustTarget("a", "outlet-2"))
        vm.fill("17")
        vm.save(continuesNext = true)
        advanceUntilIdle()
        assertNull(vm.now.saved)
        assertNull(vm.now.stock)
        assertEquals("", vm.now.form.quantity)
        assertEquals("outlet-2", vm.now.outletId)
        vm.scan("SKU-b")
        advanceUntilIdle()
        assertEquals("outlet-2", stockList.pageCalls.last().query.outletId)
        assertEquals("b", vm.now.stock!!.productId)
    }

    @Test fun `isian yang belum disimpan ditanyakan dulu`() = runTest {
        val vm = opened()
        vm.fill("17")
        scan(vm, "b")
        assertEquals("a", vm.now.stock!!.productId)
        assertEquals("b", vm.now.pendingTarget!!.productId)
        vm.answerSwitch(discard = false)
        assertEquals("17", vm.now.form.quantity)
        scan(vm, "b")
        vm.answerSwitch(discard = true)
        advanceUntilIdle()
        assertEquals("b", vm.now.stock!!.productId)
        assertEquals("", vm.now.form.quantity)
    }

    @Test fun `barcode yang masuk ke kolom jumlah tidak mengubah jumlahnya`() = runTest {
        val vm = opened()
        vm.fill("17")
        val before = vm.now.form
        vm.fill("178991")
        vm.scan("sku-b", before)
        advanceUntilIdle()
        assertEquals("17", vm.now.form.quantity)
        assertEquals("b", vm.now.pendingTarget!!.productId)
        assertTrue(server.commands.isEmpty())
    }

    @Test fun `kode tidak dikenal dan barang yang sama`() = runTest {
        val vm = opened()
        vm.fill("17")
        vm.scan("8999")
        advanceUntilIdle()
        assertEquals("Kode tidak ditemukan", vm.now.popup?.title)
        assertEquals("8999", vm.now.popup?.detail)
        vm.scan("SKU-a")
        advanceUntilIdle()
        assertEquals("Sudah terbuka", vm.now.popup?.title)
        assertEquals("Produk a", vm.now.popup?.detail)
        assertEquals("17", vm.now.form.quantity)
    }

    // ---------- penjualan offline ----------

    private val offlineSales = UnsentSales(saleCount = 1, quantity = BigDecimal(2))

    @Test fun `penjualan belum terkirim - sinkron dulu lalu simpan`() = runTest {
        unsent = offlineSales
        val vm = opened(AdjustTarget("b"))
        vm.fill("7")
        assertTrue(vm.now.mustSyncFirst)
        onSync = { unsent = UnsentSales(); server.sell("b", "2"); SyncResult.Success(1) }
        vm.syncFirst()
        advanceUntilIdle()
        assertTrue(server.commands.isEmpty())
        assertFalse(vm.now.mustSyncFirst)
        assertTrue("Stok ikut berubah karena penjualannya masuk", vm.now.mustAnswerChange)
        vm.answerChange(includesChange = true)
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals(0, BigDecimal(7).compareTo(server.items.getValue("b").quantity))
    }

    @Test fun `simpan tanpa sinkron hanya lewat konfirmasi`() = runTest {
        unsent = offlineSales
        val vm = opened(AdjustTarget("b"))
        vm.fill("7")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertTrue(vm.now.asksUnsent)
        assertTrue(server.commands.isEmpty())
        assertTrue(unsentConsequence(vm.now.stock!!, vm.now.result!!, vm.now.unsent).contains("stok menjadi 5 lembar"))
        vm.answerUnsent(saveAnyway = false)
        advanceUntilIdle()
        assertTrue(server.commands.isEmpty())
        vm.save(continuesNext = false)
        vm.answerUnsent(saveAnyway = true)
        advanceUntilIdle()
        assertEquals("7" to 5L, server.commands.single().sent)
    }

    @Test fun `rusak hanya diperingatkan`() = runTest {
        unsent = offlineSales
        val vm = opened(AdjustTarget("b"))
        vm.fill("2", AdjustType.DAMAGE, "Pecah")
        assertFalse(vm.now.mustSyncFirst)
        vm.save(continuesNext = false)
        advanceUntilIdle()
        assertEquals("7" to 5L, server.commands.single().sent)
    }

    @Test fun `penjualan akun kasir menjelaskan cara mengirimnya`() = runTest {
        unsent = offlineSales.copy(otherAccountCount = 1)
        val vm = opened(AdjustTarget("b"))
        vm.syncFirst()
        advanceUntilIdle()
        assertTrue(vm.now.notice!!.message.contains("Masuk sebagai kasirnya"))
        assertTrue(vm.now.mustSyncFirst)
    }

    // ---------- saldo awal ----------

    @Test fun `saldo awal mengirim tanggal, harga, dan catatan bawaan`() = runTest {
        server.add("c", "0", version = 0, avgCost = null, isNew = true)
        val vm = opened(AdjustTarget("c"))
        vm.edit { it.copy(type = AdjustType.OPENING, quantity = "12", unitCost = "5000") }
        vm.save(continuesNext = false)
        advanceUntilIdle()
        val command = server.commands.single()
        assertEquals("Stok awal", command.notes)
        assertEquals("2026-12-24", command.date.toString())
        assertEquals("12" to null, command.sent)
        assertNotNull(vm.now.saved)
    }

    @Test fun `saldo awal yang jawabannya hilang dikenali, yang didahului orang lain ditawari opname`() = runTest {
        server.add("c", "0", version = 0, avgCost = null, isNew = true)
        loseReply()
        val vm = opened(AdjustTarget("c"))
        vm.edit { it.copy(type = AdjustType.OPENING, quantity = "12", unitCost = "5000") }
        vm.save(continuesNext = false)
        advanceUntilIdle()
        vm.checkAgain()
        advanceUntilIdle()
        assertNotNull(vm.now.saved)

        server.add("c", "0", version = 0, avgCost = null, isNew = true)
        server.onSubmit = { apply ->
            server.user = "user-2"
            server.apply(server.commands.last().copy(quantity = BigDecimal(3)))
            apply()
        }
        val second = opened(AdjustTarget("c"))
        second.edit { it.copy(type = AdjustType.OPENING, quantity = "12", unitCost = "5000") }
        second.save(continuesNext = false)
        advanceUntilIdle()
        assertNull(second.now.saved)
        assertTrue(second.now.notice!!.offersOpname)
        assertEquals("12", second.now.form.quantity)
        assertNotNull(second.now.check.type)
    }

    // ---------- aplikasi ditutup, usaha lain ----------

    @Test fun `ditutup di tengah kirim - dibuka lagi terkunci dan bisa dipastikan`() = runTest {
        server.onSubmit = { apply -> apply(); CompletableDeferred<RepositoryResult<StockAdjustmentRecord>>().await() }
        val saved = SavedStateHandle()
        val first = opened(saved = saved)
        first.fill("17")
        first.save(continuesNext = false)
        advanceUntilIdle()

        val second = opened(saved = SavedStateHandle())
        assertEquals("17", second.now.form.quantity)
        assertEquals(AdjustPhase.UNCONFIRMED, second.now.phase)
        second.checkAgain()
        advanceUntilIdle()
        assertNotNull(second.now.saved)
        assertEquals(1, server.commands.size)
    }

    @Test fun `isian dipulihkan dan perubahan stok sejak itu tetap ditunjukkan`() = runTest {
        val saved = SavedStateHandle()
        opened(AdjustTarget("b"), saved).fill("7", notes = "Rak depan")
        server.sell("b", "2")
        val restored = opened(AdjustTarget("b"), saved)
        assertEquals("7" to "Rak depan", restored.now.form.quantity to restored.now.form.notes)
        assertTrue(restored.now.mustAnswerChange)
        assertEquals(1, restored.now.change!!.lines.size)
    }

    @Test fun `usaha lain tidak melihat kiriman ini`() = runTest {
        loseReply()
        val vm = opened()
        vm.fill("17")
        vm.save(continuesNext = false)
        advanceUntilIdle()
        val other = viewModel(tenant = "usaha-2")
        advanceUntilIdle()
        assertEquals("", other.now.form.quantity)
        assertTrue(other.now.others.isEmpty())
        assertEquals(AdjustPhase.EDITING, other.now.phase)
    }

    @Test fun `gagal memuat bisa dicoba lagi, kembali tanpa isian saat terputus`() = runTest {
        server.onPosition = { RepositoryResult.Exception(UnknownHostException()) }
        val vm = opened()
        assertNull(vm.now.stock)
        assertNotNull(vm.now.loadError)
        server.onPosition = { it() }
        vm.retryLoad()
        advanceUntilIdle()
        assertEquals("20", vm.now.stock!!.quantity)
    }
}
