package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import id.dagara.app.navigation.observeUncertainOrderCount
import id.dagara.app.ui.common.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pesanan yang belum pasti tersimpan: identitas dan kuncinya sendiri, terkunci, dan tidak pernah terjual dua kali. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckoutUncertainOrdersTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private val server = FakeCheckoutServer()
    private var now = 1_800_000_000_000L
    private var owner = "kasir-1"
    private var receiptAnswer: (String) -> RepositoryResult<List<CashTransaction>> = { RepositoryResult.Success(emptyList()) }
    private val shift = FakeOpenShift { receiptAnswer(it) }

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    /** ViewModel baru di atas penyimpanan yang sama = aplikasi ditutup lalu dibuka lagi. */
    private fun TestScope.openApp(): CheckoutViewModel = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = FakeStockServer(stockOf("A"), stockOf("B")),
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = shift,
        clockMillis = { now },
        pendingSubmissionStore = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(), ownerUserIdProvider = { owner }, clockMillis = { now },
        ),
        checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { owner }, { now }),
    ).also { advanceUntilIdle() }

    private fun TestScope.pay(vm: CheckoutViewModel) {
        vm.prepareCheckout(PaymentMethod.TUNAI, vm.uiState.value.finalTotal)
        advanceUntilIdle()
    }

    private fun soldProducts() = server.sales.map { sale -> sale.command.items.map { it.productId } }

    @Test fun `pesanan belum pasti diparkir lalu pesanan baru punya kunci sendiri`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)

        vm.holdCurrentCart("Pesanan A")
        vm.addProduct(posProduct("B"))
        advanceUntilIdle()
        assertEquals(listOf("id-B"), vm.uiState.value.cartItems.map { it.productId })
        pay(vm)

        assertEquals(listOf(listOf("id-A"), listOf("id-B")), soldProducts())
        assertEquals(2, server.attempts.map { it.idempotencyKey }.distinct().size)
        assertEquals("A tetap ada di daftar parkir", listOf("Pesanan A"), vm.uiState.value.heldCarts.map { it.note })
        assertTrue(vm.uiState.value.cartItems.isEmpty())
    }

    @Test fun `pesanan belum pasti yang diparkir tidak bisa dibuka atau dihapus`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)
        vm.holdCurrentCart("Pesanan A")
        val id = vm.uiState.value.heldCarts.single().id

        vm.resumeHeldCart(id)
        vm.deleteHeldCart(id)
        advanceUntilIdle()

        assertEquals(listOf("Pesanan A"), vm.uiState.value.heldCarts.map { it.note })
        assertTrue(vm.uiState.value.cartItems.isEmpty())
    }

    @Test fun `setelah aplikasi dibuka lagi penjualan baru tidak ditimpa dan pesanan lama tetap terkunci`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)
        vm.holdCurrentCart("Pesanan A")
        vm.addProduct(posProduct("B"))
        advanceUntilIdle()

        val reopened = openApp()
        assertEquals(listOf("id-B"), reopened.uiState.value.cartItems.map { it.productId })
        assertFalse("B bukan pesanan yang belum pasti", reopened.uiState.value.hasAmbiguousCheckout)
        pay(reopened)
        assertEquals(listOf(listOf("id-A"), listOf("id-B")), soldProducts())
    }

    @Test fun `gangguan server beramplop kode tidak dianggap pasti gagal`() = runTest(dispatcher) {
        for (code in listOf("INTERNAL_SERVER_ERROR", "SERVICE_UNAVAILABLE", "RATE_LIMITED", "CONFLICT", "KODE_BARU")) {
            val vm = openApp()
            vm.addProduct(posProduct("A"))
            server.nextAnswer = RepositoryResult.Error(code, "gangguan")
            pay(vm)
            assertTrue("$code harus belum pasti", vm.uiState.value.hasAmbiguousCheckout)
            pay(vm)
            assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        }
        assertEquals(5, server.sales.size)
    }

    @Test fun `isi pembayaran pesanan belum pasti ikut terkunci`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)
        val before = vm.uiState.value

        vm.selectPaymentMethod(PaymentMethod.TRANSFER)
        vm.onAmountPaidChanged("999")
        vm.toggleDelivery(true)
        vm.onCustomerSearchChanged("Budi")
        advanceUntilIdle()

        val after = vm.uiState.value
        assertTrue(after.hasAmbiguousCheckout)
        assertEquals(before.selectedPaymentMethod, after.selectedPaymentMethod)
        assertEquals(before.amountPaidInput, after.amountPaidInput)
        assertEquals(before.isDeliveryEnabled, after.isDeliveryEnabled)
        assertEquals(before.customerSearchQuery, after.customerSearchQuery)
    }

    @Test fun `catatan lama lebih dari 72 jam tidak dihapus`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)
        now += 100L * 60 * 60 * 1000

        val reopened = openApp()
        assertTrue(reopened.uiState.value.hasAmbiguousCheckout)
        assertEquals(1, database.pendingSubmissionDao().getAll().count { it.scope.startsWith(PendingSubmissionScopes.CHECKOUT) })
        assertEquals(0, BigDecimal("10000").compareTo(reopened.uiState.value.finalTotal))
    }

    private fun TestScope.parkUncertainOrderA(vm: CheckoutViewModel): String {
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)
        vm.holdCurrentCart("Pesanan A")
        advanceUntilIdle()
        return vm.uiState.value.heldCarts.single().id
    }

    @Test fun `periksa lagi dari daftar parkir memakai kunci yang sama lalu membuka struknya`() = runTest(dispatcher) {
        val vm = openApp()
        val orderA = parkUncertainOrderA(vm)
        vm.addProduct(posProduct("B"))
        advanceUntilIdle()
        var receipt: CheckoutEvent? = null
        val listener = launch { receipt = vm.checkoutEvents.first() }

        vm.recheckOrder(orderA)
        advanceUntilIdle()

        assertEquals(1, server.sales.size)
        assertEquals(server.attempts[0], server.attempts[1])
        assertEquals(CheckoutEvent.NavigateToReceipt("tx-1"), receipt)
        assertTrue(vm.uiState.value.heldCarts.isEmpty())
        assertTrue(vm.uiState.value.uncertainOrderIds.isEmpty())
        assertEquals("keranjang B tidak tersentuh", listOf("id-B"), vm.uiState.value.cartItems.map { it.productId })
        assertTrue(database.pendingSubmissionDao().getAll().isEmpty())
        listener.cancel()
    }

    @Test fun `kiriman yang tidak pernah sampai tersimpan satu kali saat diperiksa lagi`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.dropsNextRequest = true
        pay(vm)
        assertEquals(0, server.sales.size)
        pay(vm)
        assertEquals(1, server.sales.size)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        assertTrue(vm.uiState.value.cartItems.isEmpty())
    }

    @Test fun `dua ketukan periksa lagi hanya mengirim sekali dan penjualan lain menunggu`() = runTest(dispatcher) {
        val vm = openApp()
        val orderA = parkUncertainOrderA(vm)
        vm.addProduct(posProduct("B"))
        val gate = CompletableDeferred<Unit>().also { server.gate = it }
        vm.recheckOrder(orderA)
        vm.recheckOrder(orderA)
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("10000"))
        runCurrent()
        assertEquals(2, server.attempts.size)
        gate.complete(Unit)
        server.gate = null
        advanceUntilIdle()
        assertEquals(1, server.sales.size)
        assertEquals(listOf("id-B"), vm.uiState.value.cartItems.map { it.productId })
    }

    @Test fun `penolakan yang pasti membuka kunci dan pembayaran berikutnya memakai kunci baru`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.dropsNextRequest = true
        pay(vm)
        vm.holdCurrentCart("Pesanan A")
        val orderA = vm.uiState.value.heldCarts.single().id
        server.nextAnswer = RepositoryResult.Error("STOCK_INSUFFICIENT", "Stok kurang")
        vm.recheckOrder(orderA)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.uncertainOrderIds.isEmpty())
        assertEquals("tetap ada di daftar parkir", orderA, vm.uiState.value.heldCarts.single().id)
        vm.resumeHeldCart(orderA)
        pay(vm)
        assertEquals(1, server.sales.size)
        assertEquals(2, server.attempts.map { it.idempotencyKey }.distinct().size)
    }

    @Test fun `pesanan tidak bisa ditukar selama pembayaran berjalan`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        val gate = CompletableDeferred<Unit>().also { server.gate = it }
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("10000"))
        runCurrent()
        vm.holdCurrentCart("Pesanan A")
        assertTrue(vm.uiState.value.heldCarts.isEmpty())
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.cartItems.isEmpty())
    }

    @Test fun `kasir lain di HP yang sama tidak melihat pesanan ini dan pembuatnya bisa melanjutkan`() = runTest(dispatcher) {
        parkUncertainOrderA(openApp())
        owner = "kasir-2"
        val other = openApp()
        assertTrue(other.uiState.value.heldCarts.isEmpty())
        assertTrue(other.uiState.value.uncertainOrderIds.isEmpty())

        owner = "kasir-1"
        val back = openApp()
        back.recheckOrder(back.uiState.value.heldCarts.single().id)
        advanceUntilIdle()
        assertEquals(1, server.sales.size)
        assertTrue(back.uiState.value.heldCarts.isEmpty())
    }

    // ---------- tutup shift dan keluar akun ----------

    @Test fun `periksa dulu memarkir pesanan yang belum pasti lalu membuka daftar parkir`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        server.losesNextAnswer = true
        pay(vm)

        vm.openUncertainOrders()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isHeldCartsSheetOpen)
        assertTrue(state.cartItems.isEmpty())
        assertEquals(state.uncertainOrderIds, state.heldCarts.map { it.id }.toSet())
    }

    @Test fun `periksa dulu tidak memarkir pesanan biasa di keranjang`() = runTest(dispatcher) {
        val vm = openApp()
        parkUncertainOrderA(vm)
        vm.addProduct(posProduct("B"))
        vm.openUncertainOrders()
        advanceUntilIdle()
        assertEquals(listOf("id-B"), vm.uiState.value.cartItems.map { it.productId })
        assertEquals(1, vm.uiState.value.heldCarts.size)
    }

    @Test fun `pesanan tetap bisa dipastikan setelah shiftnya ditutup`() = runTest(dispatcher) {
        parkUncertainOrderA(openApp())
        shift.session = null
        val vm = openApp()
        vm.recheckOrder(vm.uiState.value.heldCarts.single().id)
        advanceUntilIdle()
        assertEquals(1, server.sales.size)
        assertTrue(vm.uiState.value.heldCarts.isEmpty())
        assertTrue(vm.uiState.value.uncertainOrderIds.isEmpty())
    }

    @Test fun `jumlah pesanan belum pasti hanya milik kasir ini`() = runTest(dispatcher) {
        parkUncertainOrderA(openApp())
        val dao = database.pendingSubmissionDao()
        assertEquals(1, dao.observeUncertainOrderCount("kasir-1").first())
        assertEquals(0, dao.observeUncertainOrderCount("kasir-2").first())
        assertEquals(0, dao.observeUncertainOrderCount(null).first())
    }

    // ---------- data dari versi sebelumnya ----------

    private val legacyNote = "TRX-20122026-01-007"

    /** Bentuk yang ditulis versi sebelumnya: satu catatan `checkout`, tanpa identitas pesanan. */
    private suspend fun writeLegacyRecord(createdAt: Long, sku: String = "A") {
        val item = """{"productId":"id-$sku","cartItemId":"id-$sku","quantity":2,"productName":"Produk $sku","unitName":"pcs",
            "unitPrice":"10000","baseUnitPrice":"10000","retailBaseUnitPrice":"10000"}"""
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1", scope = "checkout", idempotencyKey = "kunci-lama", intentJson = "sidik-lama",
                payloadJson = """{"command":{"idempotencyKey":"kunci-lama","items":[{"productId":"id-$sku","quantity":"2"}],
                    "paymentMethod":"tunai","amountPaid":"20000","receiptNumber":"$legacyNote",
                    "receiptIssuedAt":"2026-12-20T10:00:00+07:00","deviceId":"android-x","clientGeneratedId":"kunci-lama",
                    "expectedTotal":20000},"cartItems":[$item],"selectedPaymentMethod":"TUNAI","amountPaidInput":"20000"}""",
                status = "AMBIGUOUS", schemaVersion = 1, createdAt = createdAt, updatedAt = createdAt,
            )
        )
    }

    private suspend fun writeLegacyDraft(activeSku: String?, activeQty: Int = 2, heldSku: String? = null) {
        fun item(sku: String, qty: Int) = """{"productId":"id-$sku","cartItemId":"id-$sku","quantity":$qty,"productName":"Produk $sku",
            "unitName":"pcs","unitPrice":"10000","baseUnitPrice":"10000","retailBaseUnitPrice":"10000"}"""
        database.checkoutDraftDao().upsert(
            CheckoutDraftEntity(
                ownerUserId = "kasir-1",
                activeCartJson = activeSku?.let { """{"items":[${item(it, activeQty)}]}""" },
                heldCartsJson = heldSku?.let { """{"carts":[{"id":"parkir-1","note":"Titipan","createdAt":5,"items":[${item(it, 2)}]}]}""" },
                schemaVersion = 1, updatedAt = 1L,
            )
        )
    }

    private suspend fun storedCheckouts() = database.pendingSubmissionDao().getAll()

    @Test fun `catatan lama terbawa dengan kunci dan nomor nota yang sama`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 60_000)
        val vm = openApp()

        assertTrue(vm.uiState.value.hasAmbiguousCheckout)
        assertTrue("tidak menjadi dua pesanan", vm.uiState.value.heldCarts.isEmpty())
        val stored = storedCheckouts().single()
        assertEquals("checkout:" + vm.uiState.value.activeOrderId, stored.scope)
        assertEquals("kunci-lama", stored.idempotencyKey)
        assertEquals(now - 60_000, stored.createdAt)

        val again = openApp()
        assertTrue(again.uiState.value.hasAmbiguousCheckout)
        assertTrue(again.uiState.value.heldCarts.isEmpty())
        pay(again)
        assertEquals("kunci-lama", server.attempts.single().idempotencyKey)
        assertEquals(legacyNote, server.attempts.single().receiptNumber)
        assertTrue(storedCheckouts().isEmpty())
    }

    @Test fun `catatan lama milik pesanan parkir tidak mengunci keranjang lain`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "B", heldSku = "A")
        writeLegacyRecord(createdAt = now - 60_000)
        val vm = openApp()
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals(setOf("parkir-1"), vm.uiState.value.uncertainOrderIds)
    }

    @Test fun `catatan lama yang keranjangnya sudah hilang tampil sebagai pesanan parkir`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "B")
        writeLegacyRecord(createdAt = now - 60_000)
        val vm = openApp()
        assertEquals(listOf("id-B"), vm.uiState.value.cartItems.map { it.productId })
        val parked = vm.uiState.value.heldCarts.single()
        assertEquals(listOf("id-A"), parked.items.map { it.productId })
        assertTrue(parked.id in vm.uiState.value.uncertainOrderIds)

        val again = openApp()
        assertEquals("tidak bertambah saat dibuka lagi", 1, again.uiState.value.heldCarts.size)
    }

    private val refusedAsTooOld = RepositoryResult.Error("INVALID_RECEIPT_ISSUED_AT", "di luar batas waktu")

    @Test fun `catatan lama lewat 72 jam yang notanya ada dianggap tersimpan`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 100L * 3_600_000)
        receiptAnswer = { RepositoryResult.Success(listOf(savedTransaction("tx-lama", it, 20_000, issuedAt = "2026-12-20T03:00:00Z"))) }
        val vm = openApp()
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertEquals(listOf(legacyNote), shift.lookups)
        assertTrue(vm.uiState.value.cartItems.isEmpty())
        assertTrue(storedCheckouts().isEmpty())
    }

    @Test fun `catatan lama lewat 72 jam yang notanya tidak ada kembali bisa dibayar`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 100L * 3_600_000)
        val vm = openApp()
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals(listOf("id-A"), vm.uiState.value.cartItems.map { it.productId })
        pay(vm)
        assertEquals(1, server.sales.size)
        assertTrue(server.sales.single().command.idempotencyKey != "kunci-lama")
    }

    @Test fun `nomor nota yang dipakai penjualan lain bukan bukti tersimpan`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 100L * 3_600_000)
        receiptAnswer = { RepositoryResult.Success(listOf(savedTransaction("tx-lain", it, 75_000))) }
        val vm = openApp()
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals("pesanan tidak dibuang", 1, vm.uiState.value.cartItems.size)
    }

    @Test fun `pencarian nota yang gagal membiarkan pesanan terkunci`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 100L * 3_600_000)
        receiptAnswer = { RepositoryResult.Error("NETWORK_TIMEOUT", "putus") }
        val vm = openApp()
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals(1, storedCheckouts().size)
    }

    @Test fun `nota orang lain dengan nomor dan total sama tidak dianggap milik pesanan ini`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 100L * 3_600_000)
        receiptAnswer = { RepositoryResult.Success(listOf(savedTransaction("tx-lain", it, 20_000, issuedAt = "2026-12-20T10:07:00+07:00"))) }
        val vm = openApp()
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals("pesanan tidak dibuang", 1, vm.uiState.value.cartItems.size)
    }

    @Test fun `belum pasti selalu menjelaskan jalan keluarnya`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 60_000)
        val vm = openApp()
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)
        assertEquals(UiText.DynamicString(stillUncertainMessage(isTooEarly = true)), vm.uiState.value.errorEvent)
        now += 5 * 60_000
        server.nextAnswer = refusedAsTooOld
        pay(vm)
        assertFalse(vm.uiState.value.hasAmbiguousCheckout)
    }

    @Test fun `kunci yang sudah dikenal server berarti tersimpan walau notanya tidak bisa ditunjukkan`() = runTest(dispatcher) {
        writeLegacyDraft(activeSku = "A")
        writeLegacyRecord(createdAt = now - 60_000)
        val vm = openApp()
        server.nextAnswer = RepositoryResult.Error("IDEMPOTENCY_KEY_REUSED", "x", httpStatus = 409)
        pay(vm)
        assertTrue("tidak boleh terjual dua kali", vm.uiState.value.cartItems.isEmpty())
        assertTrue(storedCheckouts().isEmpty())
        assertEquals(UiText.DynamicString(knownToServerMessage(legacyNote)), vm.uiState.value.errorEvent)
    }
}
