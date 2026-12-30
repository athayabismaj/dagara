package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.Product as CatalogProduct
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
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

/** Memuat penawaran tidak pernah menghilangkan keranjang yang sedang diisi. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MuatPenawaranTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private val server = FakeCheckoutServer(quotePrices = mapOf("rab-1" to 8_000L, "rab-2" to 8_000L))
    private val stock = FakeStockServer(stockOf("A"), stockOf("B"), stockOf("C", quantity = "3"), stockOf("D", quantity = "0"))
    private val pakBudi = customer("cust-budi", "Pak Budi")
    private var savedCustomers = listOf(customer("cust-sari", "Bu Sari"), pakBudi)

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

    private fun customer(id: String, name: String, active: Boolean = true) = Customer(
        id = id, name = name, phone = "0812", address = "Jl. Melati 1", isContractor = false, creditLimit = BigDecimal.ZERO,
        paymentTermDays = 0, isActive = active, createdAt = "", updatedAt = "",
    )

    private inner class Customers : CustomerRepository by unusedProxy<CustomerRepository>() {
        override suspend fun getUnsentCustomers(search: String?): List<Customer> = emptyList()
        override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) =
            RepositoryResult.Success(CustomerPage(savedCustomers, 2L, page, limit, 1))
        override suspend fun getCustomerById(id: String): RepositoryResult<Customer> =
            RepositoryResult.Success(savedCustomers.first { it.id == id })
    }

    private fun newViewModel() = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = stock,
        customerRepository = Customers(),
        cashReconciliationRepository = FakeOpenShift(server::byReceiptResult),
        clockMillis = { NOW },
        pendingSubmissionStore = RoomPendingSubmissionStore(database.pendingSubmissionDao(), { "kasir-1" }, clockMillis = { NOW }),
        checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }, { NOW }),
    )

    private fun TestScope.openApp() = newViewModel().also { advanceUntilIdle() }

    private fun line(sku: String, quantity: String = "2") = QuotationItemDetail(
        id = "l-$sku", productId = "id-$sku", productName = "Produk $sku", unitId = "", unitName = "pcs",
        quantity = BigDecimal(quantity), unitPrice = BigDecimal("8000"), subtotal = BigDecimal("8000") * BigDecimal(quantity),
    )

    private fun rab(id: String = "rab-1", vararg lines: QuotationItemDetail = arrayOf(line("A")), validUntil: String = "2099-12-31") = QuotationDetail(
        id = id, quotationNumber = id.uppercase(), userId = "kasir-1", customerId = "cust-sari", customerName = "Bu Sari",
        status = QuotationStatus.SENT, validUntil = validUntil, grossSubtotal = BigDecimal("16000"), itemDiscountTotal = BigDecimal.ZERO,
        totalDiscountAmount = BigDecimal.ZERO, total = BigDecimal("16000"), createdAt = "", updatedAt = "", items = lines.toList(),
    )

    private fun TestScope.load(vm: CheckoutViewModel, quotation: QuotationDetail = rab()) {
        vm.reorderFromQuotation(quotation)
        advanceUntilIdle()
    }

    private fun CheckoutViewModel.rows() = uiState.value.cartItems.map { "${it.productName} ${it.quantity}" }

    /** Keranjang milik pembeli lain: dua barang, pelanggan, diskon nota, dan pengiriman. */
    private fun fillCart(vm: CheckoutViewModel) {
        vm.addProduct(posProduct("B"))
        vm.addProduct(posProduct("B"))
        vm.selectCustomer(pakBudi)
        vm.toggleDelivery(true)
        vm.updateDeliveryFee("25000")
        vm.setTransactionDiscount(CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("1000")))
    }

    @Test fun `keranjang yang berisi ditahan lengkap lalu penawaran dimuat`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        advanceUntilIdle()
        val before = vm.uiState.value
        load(vm)

        val now = vm.uiState.value
        assertEquals("rab-1", now.activeQuotationId)
        assertEquals(listOf("Produk A 2"), vm.rows())
        assertEquals(16_000L, now.finalTotal.toLong())
        assertEquals("Bu Sari", now.selectedCustomer?.name)
        assertEquals(false, now.isDeliveryEnabled)
        assertNull(now.transactionDiscount)

        vm.resumeHeldCart(now.heldCarts.single().id)
        val back = vm.uiState.value
        assertEquals(before.cartItems, back.cartItems)
        assertEquals(before.activeOrderId, back.activeOrderId)
        assertEquals(pakBudi.id, back.selectedCustomer?.id)
        assertEquals(before.transactionDiscount, back.transactionDiscount)
        assertEquals(before.deliveryFee to true, back.deliveryFee to back.isDeliveryEnabled)
        assertEquals("rab-1", back.heldCarts.single().quotationId)
    }

    @Test fun `keranjang yang ditahan tetap ada setelah aplikasi mati`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        load(vm)

        val reopened = openApp()
        assertEquals("rab-1", reopened.uiState.value.activeQuotationId)
        assertEquals(listOf("Pak Budi"), reopened.uiState.value.heldCarts.map { it.customer?.name })
    }

    @Test fun `keranjang yang masih dibaca dari HP tidak tertimpa`() = runTest(dispatcher) {
        fillCart(openApp())
        advanceUntilIdle()

        val vm = newViewModel()
        load(vm)
        assertEquals("rab-1", vm.uiState.value.activeQuotationId)
        assertEquals(listOf("Pak Budi"), vm.uiState.value.heldCarts.map { it.customer?.name })
    }

    @Test fun `penawaran yang sama tidak dimuat dua kali`() = runTest(dispatcher) {
        val vm = openApp()
        load(vm)
        vm.updateCartQuantity(vm.uiState.value.cartItems.single().cartItemId, 5)
        load(vm)
        assertEquals("yang di keranjang dipakai lagi", listOf("Produk A 5") to 0, vm.rows() to vm.uiState.value.heldCarts.size)

        vm.holdCurrentCart("Bu Sari")
        vm.addProduct(posProduct("B"))
        load(vm)
        assertEquals("yang diparkir dibuka", listOf("Produk A 5"), vm.rows())
        assertEquals(listOf(null), vm.uiState.value.heldCarts.map { it.quotationId })
    }

    @Test fun `penawaran lain menahan penawaran yang sedang terbuka`() = runTest(dispatcher) {
        val vm = openApp()
        load(vm)
        load(vm, rab("rab-2", line("B")))
        assertEquals("rab-2" to listOf("Produk B 2"), vm.uiState.value.activeQuotationId to vm.rows())
        assertEquals(listOf("rab-1"), vm.uiState.value.heldCarts.map { it.quotationId })
    }

    @Test fun `pesanan yang belum pasti ikut diparkir dan tetap terkunci`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        server.losesNextAnswer = true
        vm.prepareCheckout()
        advanceUntilIdle()
        val uncertain = vm.uiState.value.activeOrderId
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)

        load(vm)
        val now = vm.uiState.value
        assertEquals("rab-1", now.activeQuotationId)
        assertEquals(listOf(uncertain), now.heldCarts.map { it.id })
        assertTrue(uncertain in now.uncertainOrderIds)
        assertEquals("tidak ada kiriman baru", 1, server.sales.size)
    }

    @Test fun `pesanan yang sedang dikirim tidak diganti`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("B"))
        val gate = CompletableDeferred<Unit>().also { server.gate = it }
        vm.prepareCheckout()
        advanceUntilIdle()
        load(vm)
        assertEquals(listOf("Produk B 1"), vm.rows())
        assertNull(vm.uiState.value.activeQuotationId)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, server.sales.size)
    }

    @Test fun `koneksi putus saat memuat membiarkan keranjang dan tidak membuang barang diam-diam`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        val rows = vm.rows()
        stock.details["id-Z"] = RepositoryResult.Exception(IOException("putus"))
        load(vm, rab(lines = arrayOf(line("A"), line("Z"))))
        assertEquals(rows, vm.rows())
        assertNull(vm.uiState.value.activeQuotationId)
        assertTrue(vm.uiState.value.heldCarts.isEmpty())
        assertTrue(vm.uiState.value.failure != null)
    }

    private fun detailOf(sku: String, active: Boolean) = RepositoryResult.Success(
        ProductDetail(
            product = CatalogProduct(
                id = "id-$sku", categoryId = "", baseUnitId = "", sku = sku, name = "Produk $sku", priceBuy = BigDecimal.ZERO,
                priceRetail = BigDecimal("10000"), priceContractor = BigDecimal.ZERO, discount = BigDecimal.ZERO,
                minStock = BigDecimal.ZERO, isActive = active,
            ),
            stock = stockOf(sku),
        ),
    )

    @Test fun `barang nonaktif, hilang, habis, atau kurang stok disebut satu per satu`() = runTest(dispatcher) {
        stock.details["id-B"] = detailOf("B", active = false)
        stock.details["id-E"] = RepositoryResult.Error("PRODUCT_NOT_FOUND", "tidak ada")
        val vm = openApp()
        load(vm, rab(lines = arrayOf(line("A"), line("B"), line("C", "7.5"), line("D"), line("E"))))

        assertEquals(listOf("Produk A 2", "Produk C 3"), vm.rows())
        assertEquals(
            listOf(
                "Produk B: nonaktif, tidak dimuat",
                "Produk D: stok habis, tidak dimuat",
                "Produk E: sudah tidak ada, tidak dimuat",
                "Produk C: 7,5 → 3 pcs (stok tidak cukup)",
            ),
            vm.uiState.value.loadedOrderNotice?.problems,
        )
        vm.quotations.dismissLoadedOrderNotice()
        assertNull(vm.uiState.value.loadedOrderNotice)
    }

    @Test fun `semua barang tidak bisa dimuat, keranjang tidak berubah`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        load(vm, rab(lines = arrayOf(line("D"))))
        assertEquals(listOf("Produk B 2") to 0, vm.rows() to vm.uiState.value.heldCarts.size)
        assertEquals(listOf("Produk D: stok habis, tidak dimuat"), vm.uiState.value.loadedOrderNotice?.problems)
    }

    @Test fun `pelanggan yang nonaktif disebut dan tidak ikut dimuat`() = runTest(dispatcher) {
        savedCustomers = listOf(customer("cust-sari", "Bu Sari", active = false))
        val vm = openApp()
        load(vm)
        assertNull(vm.uiState.value.selectedCustomer)
        assertTrue(vm.uiState.value.loadedOrderNotice!!.problems.single().startsWith("Bu Sari sudah nonaktif"))
    }

    @Test fun `penawaran yang kedaluwarsa memakai harga hari ini dan mengatakannya`() = runTest(dispatcher) {
        val vm = openApp()
        load(vm, rab(validUntil = "2026-12-18"))
        assertEquals(20_000L, vm.uiState.value.finalTotal.toLong())
        assertEquals("Masa berlakunya sudah habis. Harga dan diskon mengikuti hari ini.", vm.uiState.value.loadedOrderNotice?.note)
    }

    @Test fun `keranjang lama yang diparkir tanpa masalah lain cukup dikabarkan pop up`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        load(vm)
        assertNull(vm.uiState.value.loadedOrderNotice)
        assertEquals("Keranjang tadi diparkir", vm.uiState.value.notice?.title)
    }

    @Test fun `pemberitahuan menyebut pesanan yang ditahan dan membuka daftarnya`() = runTest(dispatcher) {
        val vm = openApp()
        fillCart(vm)
        stock.details["id-Z"] = detailOf("Z", active = false)
        load(vm, rab(lines = arrayOf(line("A"), line("Z"))))
        assertEquals("Pesanan Pak Budi", vm.uiState.value.loadedOrderNotice?.parkedNote)
        vm.quotations.openParkedFromNotice()
        assertTrue(vm.uiState.value.isHeldCartsSheetOpen)
        assertNull(vm.uiState.value.loadedOrderNotice)
    }

    private fun TestScope.refusedAtPayment(): CheckoutViewModel {
        val vm = openApp()
        load(vm)
        server.nextAnswer = RepositoryResult.Error("QUOTATION_NOT_CONVERTIBLE", "x", httpStatus = 409)
        vm.prepareCheckout()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isQuotationRefused)
        assertEquals(listOf("Produk A 2"), vm.rows())
        return vm
    }

    @Test fun `penawaran yang ditolak bisa dilanjutkan dengan harga hari ini`() = runTest(dispatcher) {
        val vm = refusedAtPayment()
        vm.quotations.continueWithoutQuotation()
        assertNull(vm.uiState.value.activeQuotationId)
        assertEquals(20_000L, vm.uiState.value.finalTotal.toLong())
        vm.prepareCheckout()
        advanceUntilIdle()
        assertNull(server.sales.single().command.quotationId)
    }

    @Test fun `penawaran yang ditolak bisa dikosongkan`() = runTest(dispatcher) {
        val vm = refusedAtPayment()
        vm.quotations.discardRefusedOrder()
        assertTrue(vm.uiState.value.cartItems.isEmpty())
        assertNull(vm.uiState.value.activeQuotationId)
        assertEquals(false, vm.uiState.value.isQuotationRefused)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
