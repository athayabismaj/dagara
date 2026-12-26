package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.math.BigDecimal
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

/** RAB hanya milik pesanannya: tautan, harga, diskon, dan pelanggannya tidak pernah terbawa ke pembeli berikutnya. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class QuotationOrderTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private val server = FakeCheckoutServer(quotePrices = mapOf("rab-1" to 8_000L))
    private var now = 1_800_000_000_000L

    private val buSari = customer("cust-sari", "Bu Sari")
    private val pakBudi = customer("cust-budi", "Pak Budi")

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

    private fun customer(id: String, name: String) = Customer(
        id = id, name = name, phone = null, address = null, isContractor = false,
        creditLimit = BigDecimal.ZERO, paymentTermDays = 0, isActive = true,
        createdAt = "2026-12-01T00:00:00Z", updatedAt = "2026-12-01T00:00:00Z",
    )

    private inner class Customers : CustomerRepository by unusedProxy<CustomerRepository>() {
    override suspend fun getUnsentCustomers(search: String?): List<Customer> = emptyList()
        override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) =
            RepositoryResult.Success(CustomerPage(listOf(buSari, pakBudi), 2L, page, limit, 1))
        override suspend fun getCustomerById(id: String): RepositoryResult<Customer> =
            RepositoryResult.Success(listOf(buSari, pakBudi).first { it.id == id })
    }

    private fun TestScope.openApp(): CheckoutViewModel = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = FakeStockServer(stockOf("A"), stockOf("B")),
        customerRepository = Customers(),
        cashReconciliationRepository = FakeOpenShift(server::byReceiptResult),
        clockMillis = { now },
        pendingSubmissionStore = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(), ownerUserIdProvider = { "kasir-1" }, clockMillis = { now },
        ),
        checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }, { now }),
    ).also { advanceUntilIdle() }

    private fun rab(discount: String? = null, validUntil: String = "2099-12-31") = QuotationDetail(
        id = "rab-1", quotationNumber = "RAB-001", userId = "kasir-1", customerId = buSari.id, customerName = buSari.name,
        status = QuotationStatus.SENT, validUntil = validUntil, grossSubtotal = BigDecimal("16000"), itemDiscountTotal = BigDecimal.ZERO,
        transactionDiscountType = discount?.let { DiscountType.FIXED_AMOUNT },
        transactionDiscountValue = discount?.toBigDecimal() ?: BigDecimal.ZERO,
        totalDiscountAmount = BigDecimal.ZERO, total = BigDecimal("16000"),
        createdAt = "2026-12-20T00:00:00Z", updatedAt = "2026-12-20T00:00:00Z",
        items = listOf(
            QuotationItemDetail(
                id = "l1", productId = "id-A", productName = "Produk A", unitId = "", unitName = "pcs",
                quantity = BigDecimal("2"), unitPrice = BigDecimal("8000"), subtotal = BigDecimal("16000"),
            ),
        ),
    )

    private fun TestScope.openRab(vm: CheckoutViewModel, quotation: QuotationDetail = rab()) {
        vm.reorderFromQuotation(quotation)
        advanceUntilIdle()
        assertEquals("rab-1", vm.uiState.value.activeQuotationId)
    }

    private fun TestScope.pay(vm: CheckoutViewModel) {
        vm.prepareCheckout(PaymentMethod.TUNAI, vm.uiState.value.finalTotal)
        advanceUntilIdle()
    }

    private fun TestScope.assertNextBuyerIsClean(vm: CheckoutViewModel) {
        val empty = vm.uiState.value
        assertTrue(empty.cartItems.isEmpty())
        assertNull(empty.activeQuotationId)
        assertNull(empty.activeQuotationNumber)
        assertNull(empty.selectedCustomer)
        assertNull(empty.transactionDiscount)
        assertEquals("", empty.customerSearchQuery)
        vm.addProduct(posProduct("A"))
        pay(vm)
        val sale = server.sales.last()
        assertNull(sale.command.quotationId)
        assertNull(sale.command.customerId)
        assertNull(sale.command.transactionDiscount)
        assertEquals(10_000L, sale.total)
    }

    private fun price(state: CheckoutUiState) = state.cartItems.single().unitPrice.toLong()

    @Test fun `selesai membayar RAB pembeli berikutnya bersih`() = runTest(dispatcher) {
        val vm = openApp()
        openRab(vm)
        pay(vm)
        assertEquals("rab-1", server.sales.single().command.quotationId)
        assertNextBuyerIsClean(vm)
    }

    @Test fun `RAB diparkir pembeli berikutnya bersih`() = runTest(dispatcher) {
        val vm = openApp()
        openRab(vm, rab(discount = "1000"))
        vm.holdCurrentCart("RAB Bu Sari")
        assertNextBuyerIsClean(vm)
    }

    @Test fun `keranjang RAB dikosongkan pembeli berikutnya bersih`() = runTest(dispatcher) {
        val vm = openApp()
        openRab(vm, rab(discount = "1000"))
        vm.replaceCart(emptyList())
        assertNextBuyerIsClean(vm)
    }

    @Test fun `barang terakhir RAB dihapus pembeli berikutnya bersih`() = runTest(dispatcher) {
        val vm = openApp()
        openRab(vm, rab(discount = "1000"))
        vm.updateCartQuantity(vm.uiState.value.cartItems.single().cartItemId, 0)
        assertNextBuyerIsClean(vm)
    }

    @Test fun `mengosongkan pesanan biasa juga membuang pelanggan dan pengiriman`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.selectCustomer(pakBudi)
        vm.toggleDelivery(true)
        vm.replaceCart(emptyList())
        assertNull(vm.uiState.value.selectedCustomer)
        assertEquals(false, vm.uiState.value.isDeliveryEnabled)
    }

    @Test fun `harga RAB tampil di keranjang sebelum layar bayar`() = runTest(dispatcher) {
        val vm = openApp()
        openRab(vm)
        assertEquals(8_000L, price(vm.uiState.value))
        assertEquals(16_000L, vm.uiState.value.finalTotal.toLong())
    }

    @Test fun `RAB yang sudah lewat masa berlaku memakai harga biasa`() = runTest(dispatcher) {
        val vm = openApp()
        openRab(vm, rab(discount = "1000", validUntil = "2020-01-01"))
        assertEquals(10_000L, price(vm.uiState.value))
        assertNull(vm.uiState.value.transactionDiscount)
    }

    @Test fun `pesanan parkir RAB kembali lengkap setelah pembeli lain dan setelah aplikasi ditutup`() = runTest(dispatcher) {
        val first = openApp()
        openRab(first, rab(discount = "1000"))
        first.holdCurrentCart("RAB Bu Sari")
        first.addProduct(posProduct("B"))
        pay(first)
        advanceUntilIdle()

        val vm = openApp()
        vm.resumeHeldCart(vm.uiState.value.heldCarts.single().id)
        advanceUntilIdle()
        val back = vm.uiState.value
        assertEquals("rab-1" to "RAB-001", back.activeQuotationId to back.activeQuotationNumber)
        assertEquals(buSari.id, back.selectedCustomer?.id)
        assertEquals(1_000L, back.transactionDiscount?.value?.toLong())
        assertEquals(8_000L, price(back))
        assertEquals(15_000L, back.finalTotal.toLong())
        pay(vm)
        assertEquals("rab-1" to buSari.id, server.sales.last().command.run { quotationId to customerId })
    }

    @Test fun `menukar RAB dengan pesanan biasa tidak mencampur keduanya`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.selectCustomer(pakBudi)
        vm.holdCurrentCart("Pak Budi")
        openRab(vm)
        vm.resumeHeldCart(vm.uiState.value.heldCarts.single().id)
        assertNull(vm.uiState.value.activeQuotationId)
        assertEquals(10_000L, price(vm.uiState.value))
        assertEquals(pakBudi.id, vm.uiState.value.selectedCustomer?.id)

        vm.resumeHeldCart(vm.uiState.value.heldCarts.single().id)
        assertEquals("rab-1", vm.uiState.value.activeQuotationId)
        assertEquals(8_000L, price(vm.uiState.value))
        assertEquals(buSari.id, vm.uiState.value.selectedCustomer?.id)
    }

    // ---------- data dari versi sebelumnya ----------

    private fun legacyItem(sku: String) = """{"productId":"id-$sku","cartItemId":"id-$sku","quantity":1,"productName":"Produk $sku",
        "unitName":"pcs","unitPrice":"10000","baseUnitPrice":"10000","retailBaseUnitPrice":"10000"}"""

    private suspend fun writeLegacyDraft(active: String?, held: String?) = database.checkoutDraftDao().upsert(
        CheckoutDraftEntity(ownerUserId = "kasir-1", activeCartJson = active, heldCartsJson = held, schemaVersion = 1, updatedAt = 1L),
    )

    @Test fun `tautan RAB lama di keranjang kosong dibuang saat aplikasi dibuka`() = runTest(dispatcher) {
        writeLegacyDraft(
            active = """{"items":[],"customer":{"id":"cust-sari","name":"Bu Sari"},"customerSearchQuery":"Bu Sari",
                "transactionDiscountType":"FIXED_AMOUNT","transactionDiscountValue":"1000",
                "activeQuotationId":"rab-1","activeQuotationNumber":"RAB-001"}""",
            held = null,
        )
        assertNextBuyerIsClean(openApp())
    }

    @Test fun `pesanan parkir lama tanpa catatan RAB terbuka sebagai pesanan biasa`() = runTest(dispatcher) {
        writeLegacyDraft(active = null, held = """{"carts":[{"id":"p1","note":"Titipan","createdAt":5,"items":[${legacyItem("A")}]}]}""")
        val vm = openApp()
        vm.resumeHeldCart("p1")
        assertNull(vm.uiState.value.activeQuotationId)
        assertEquals(10_000L, price(vm.uiState.value))
    }

    // ---------- gabungan ----------

    @Test fun `A belum pasti diparkir lalu B dari RAB dibayar lalu aplikasi ditutup dan A diperiksa menghasilkan dua nota`() =
        gabungan(answerLost = true)

    @Test fun `hasilnya tetap dua nota bila kiriman A tidak pernah sampai ke server`() = gabungan(answerLost = false)

    private fun gabungan(answerLost: Boolean) = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.selectCustomer(pakBudi)
        if (answerLost) server.losesNextAnswer = true else server.dropsNextRequest = true
        pay(vm)
        vm.holdCurrentCart("Pak Budi")

        openRab(vm)
        pay(vm)
        advanceUntilIdle()

        val reopened = openApp()
        val parked = reopened.uiState.value.heldCarts.single()
        assertTrue(parked.id in reopened.uiState.value.uncertainOrderIds)
        reopened.recheckOrder(parked.id)
        advanceUntilIdle()

        val a = server.sales.single { it.command.customerId == pakBudi.id }
        val b = server.sales.single { it.command.customerId == buSari.id }
        assertEquals(2, server.sales.size)
        assertEquals(null to 10_000L, a.command.quotationId to a.total)
        assertEquals("rab-1" to 16_000L, b.command.quotationId to b.total)
        val done = reopened.uiState.value
        assertTrue(done.heldCarts.isEmpty() && done.cartItems.isEmpty() && done.uncertainOrderIds.isEmpty())
    }
}
