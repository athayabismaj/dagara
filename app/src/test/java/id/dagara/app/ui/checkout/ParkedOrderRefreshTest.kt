package id.dagara.app.ui.checkout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.catalog.CatalogSyncReport
import id.dagara.app.data.sync.catalog.DeltaSyncOutcome
import id.dagara.app.ui.kasir.jual.cartProblems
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Harga dan stok yang berubah selama pesanan ada di keranjang, diparkir, atau aplikasinya ditutup. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ParkedOrderRefreshTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private val server = FakeCheckoutServer()
    private var now = 1_800_000_000_000L
    private var isServerReachable = true

    private val budi = Customer(
        id = "cust-budi", name = "Pak Budi", phone = "0812", address = "Jl. Melati 3", isContractor = false,
        creditLimit = BigDecimal.ZERO, paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
    )

    @Before fun setUp() = kotlinx.coroutines.runBlocking {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        LocalAppSettingsDataSource(database.appSettingDao()).run {
            setDeltaCursor("products", "2026-12-25T03:30:00Z")
            setDeltaCursor("stock", "2026-12-25T03:32:00Z")
        }
        save(product("A"), product("B"))
    }

    @After fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private inner class Customers : CustomerRepository by unusedProxy<CustomerRepository>() {
        override suspend fun getUnsentCustomers(search: String?): List<Customer> = emptyList()
        override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) =
            RepositoryResult.Success(CustomerPage(listOf(budi), 1L, page, limit, 1))
        override suspend fun getCustomerById(id: String): RepositoryResult<Customer> = RepositoryResult.Success(budi)
    }

    private fun TestScope.openApp() = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = FakeStockServer(),
        customerRepository = Customers(),
        cashReconciliationRepository = FakeOpenShift(server::byReceiptResult),
        clockMillis = { now },
        pendingSubmissionStore = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(), ownerUserIdProvider = { "kasir-1" }, clockMillis = { now },
        ),
        checkoutDraftStore = RoomCheckoutDraftStore(database.checkoutDraftDao(), { "kasir-1" }, { now }),
        productLocalDataSource = ProductLocalDataSource(database.productDao()),
        posCatalog = PosCatalogRepository(database.productDao(), database.appSettingDao(), ::sync, dispatcher),
    ).also { advanceUntilIdle() }

    private fun sync() = CatalogSyncReport(
        listOf("products", "stock").map {
            if (isServerReachable) DeltaSyncOutcome.Synced(it, false, 0, 0, null) else DeltaSyncOutcome.Failed(it, "NETWORK_UNAVAILABLE", "")
        },
        settingsSynced = isServerReachable,
    )

    private suspend fun save(vararg products: LocalProductEntity) = database.productDao().upsertProducts(products.toList())

    /** Satu palet berisi 40; stoknya cukup kecuali diatur lain. */
    private fun product(sku: String, stock: Long = 500, price: Long = 10_000) = LocalProductEntity(
        serverId = "id-$sku", clientGeneratedId = "id-$sku", name = "Produk $sku", sku = sku, unitName = "sak", unitServerId = "u-sak",
        secondaryUnitServerId = "u-palet", secondaryUnitName = "palet", secondaryUnitFactor = BigDecimal("40"),
        categoryServerId = "c1", categoryName = "Semen", isActive = true,
        priceRetail = ScaledDecimal2.ofWhole(price), stock = ScaledDecimal2.ofWhole(stock), stockUpdatedAt = "2026-12-25T03:00:00Z",
    )

    private suspend fun change(sku: String, edit: LocalProductEntity.() -> LocalProductEntity) =
        save(database.productDao().getByServerId("id-$sku")!!.edit())

    private suspend fun TestScope.setPrice(sku: String, price: Long) {
        change(sku) { copy(priceRetail = ScaledDecimal2.ofWhole(price)) }
        advanceUntilIdle()
    }

    private suspend fun TestScope.setStock(sku: String, stock: Long) {
        change(sku) { copy(stock = ScaledDecimal2.ofWhole(stock)) }
        advanceUntilIdle()
    }

    private fun TestScope.add(vm: CheckoutViewModel, sku: String, quantity: String = "1", palet: Boolean = false) {
        vm.addProduct(vm.uiState.value.products.single { it.sku == sku }, isSecondary = palet)
        val id = if (palet) "id-${sku}__sec" else "id-$sku"
        vm.updateCartQuantity(id, BigDecimal(quantity))
        advanceUntilIdle()
        assertEquals(quantity, vm.uiState.value.cartItems.single { it.cartItemId == id }.quantity.toPlainString())
    }

    private fun TestScope.hold(vm: CheckoutViewModel, note: String = "Titipan") {
        vm.holdCurrentCart(note)
        advanceUntilIdle()
    }

    private fun TestScope.resume(vm: CheckoutViewModel) {
        vm.resumeHeldCart(vm.uiState.value.heldCarts.single().id)
        advanceUntilIdle()
    }

    private fun item(vm: CheckoutViewModel) = vm.uiState.value.cartItems.single()
    private fun parkedItem(vm: CheckoutViewModel) = vm.uiState.value.heldCarts.single().items.single()
    private fun CartItem.oldPrice() = notice?.previousUnitPrice?.toLong()

    // ---------- harga ----------

    @Test fun `harga naik ditandai di keranjang dengan harga lama dan totalnya memakai harga baru`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "2")
        setPrice("A", 12_000)

        assertEquals(10_000L, item(vm).oldPrice())
        assertEquals(12_000L, item(vm).unitPrice.toLong())
        assertEquals(24_000L, vm.uiState.value.finalTotal.toLong())
    }

    @Test fun `harga yang berubah dua kali tetap menunjuk harga yang terakhir dilihat kasir`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A")
        setPrice("A", 12_000)
        setPrice("A", 9_000)
        assertEquals(10_000L, item(vm).oldPrice())
        setPrice("A", 10_000)
        assertNull(item(vm).notice)
    }

    @Test fun `barang parkir ikut ditandai dan totalnya di daftar memakai harga baru`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "2")
        hold(vm)
        setPrice("A", 8_000)

        assertEquals(10_000L, parkedItem(vm).oldPrice())
        assertEquals(16_000L, vm.uiState.value.heldCarts.single().finalTotal.toLong())
        resume(vm)
        assertEquals(10_000L to 8_000L, item(vm).oldPrice() to item(vm).unitPrice.toLong())
    }

    @Test fun `harga yang berubah saat aplikasi tertutup ditandai di keranjang dan di parkir`() = runTest(dispatcher) {
        val first = openApp()
        add(first, "A")
        hold(first)
        add(first, "B")
        setPriceWhileClosed("A", 11_000)
        setPriceWhileClosed("B", 9_500)
        val vm = openApp()

        assertEquals(10_000L to 11_000L, parkedItem(vm).oldPrice() to parkedItem(vm).unitPrice.toLong())
        assertEquals(10_000L to 9_500L, item(vm).oldPrice() to item(vm).unitPrice.toLong())
    }

    /** Layar lama masih hidup di test, jadi harganya diganti tanpa memberinya waktu untuk menyimpan. */
    private suspend fun setPriceWhileClosed(sku: String, price: Long) = change(sku) { copy(priceRetail = ScaledDecimal2.ofWhole(price)) }

    @Test fun `tanda harga bertahan setelah aplikasi ditutup dan hilang setelah barangnya diubah`() = runTest(dispatcher) {
        val first = openApp()
        add(first, "A")
        setPrice("A", 12_000)

        val vm = openApp()
        assertEquals(10_000L, item(vm).oldPrice())
        vm.updateCartQuantity("id-A", BigDecimal("2"))
        assertNull(item(vm).notice)
    }

    @Test fun `diskon toko yang baru dipasang juga ditandai`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "2")
        change("A") { copy(catalogDiscountType = "PERCENTAGE", catalogDiscountValue = BigDecimal.TEN) }
        advanceUntilIdle()
        assertEquals(10_000L to 9_000L, item(vm).oldPrice() to item(vm).shownUnitPrice.toLong())
        assertEquals(18_000L, vm.uiState.value.finalTotal.toLong())
    }

    @Test fun `penyegaran tanpa perubahan harga tidak menyentuh uang yang sudah diketik`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A")
        vm.onAmountPaidChanged("50000")
        setStock("A", 400)
        assertEquals("50000", vm.uiState.value.amountPaidInput)
        setPrice("A", 12_000)
        assertEquals("50000", vm.uiState.value.amountPaidInput)
    }

    // ---------- penawaran ----------

    private fun rab(validUntil: String) = QuotationDetail(
        id = "rab-1", quotationNumber = "RAB-001", userId = "kasir-1", customerId = budi.id, customerName = budi.name,
        status = QuotationStatus.SENT, validUntil = validUntil, grossSubtotal = BigDecimal("16000"), itemDiscountTotal = BigDecimal.ZERO,
        transactionDiscountType = null, transactionDiscountValue = BigDecimal.ZERO,
        totalDiscountAmount = BigDecimal.ZERO, total = BigDecimal("16000"), createdAt = "2026-12-20T00:00:00Z", updatedAt = "2026-12-20T00:00:00Z",
        items = listOf(
            QuotationItemDetail(
                id = "l1", productId = "id-A", productName = "Produk A", unitId = "u-sak", unitName = "sak",
                quantity = BigDecimal("2"), unitPrice = BigDecimal("8000"), subtotal = BigDecimal("16000"),
            ),
        ),
    )

    private fun TestScope.openRab(vm: CheckoutViewModel, validUntil: String) {
        // Detail produk diambil dari daftar yang tampil karena server tiruan tidak punya detailnya.
        vm.reorderFromQuotation(rab(validUntil))
        advanceUntilIdle()
        assertEquals(8_000L, item(vm).unitPrice.toLong())
    }

    @Test fun `harga penawaran yang masih berlaku tidak ikut berubah dan tidak ditandai`() = runTest(dispatcher) {
        val first = openApp()
        openRab(first, validUntil = "2099-12-31")
        hold(first)
        setPrice("A", 15_000)
        val vm = openApp()
        assertNull(parkedItem(vm).notice)
        resume(vm)
        assertEquals(8_000L, item(vm).unitPrice.toLong())
        assertNull(item(vm).notice)
        assertEquals("rab-1", vm.uiState.value.activeQuotationId)
    }

    @Test fun `penawaran yang lewat masa berlakunya saat diparkir memakai harga toko dan ditandai`() = runTest(dispatcher) {
        val first = openApp()
        val lastDay = storeDate(now)
        openRab(first, validUntil = lastDay.toString())
        hold(first)
        assertNull(parkedItem(openApp()).notice)

        now += 24 * 60 * 60_000L
        val vm = openApp()
        assertEquals(8_000L to 10_000L, parkedItem(vm).oldPrice() to parkedItem(vm).unitPrice.toLong())
    }

    // ---------- pesanan belum pasti ----------

    @Test fun `pesanan belum pasti tidak dihitung ulang di keranjang di parkir dan setelah aplikasi dibuka lagi`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "2")
        server.losesNextAnswer = true
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("20000"))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasAmbiguousCheckout)

        setPrice("A", 15_000)
        setStock("A", 1)
        assertUntouched(item(vm), vm.uiState.value.finalTotal)

        val reopened = openApp()
        assertUntouched(item(reopened), reopened.uiState.value.finalTotal)
        hold(reopened)
        assertUntouched(parkedItem(reopened), reopened.uiState.value.heldCarts.single().finalTotal)

        val again = openApp()
        assertUntouched(parkedItem(again), again.uiState.value.heldCarts.single().finalTotal)
        // Yang terkunci juga tidak bisa dimuat ke keranjang sebelum diperiksa.
        resume(again)
        assertUntouched(parkedItem(again), again.uiState.value.heldCarts.single().finalTotal)
    }

    private fun assertUntouched(item: CartItem, total: BigDecimal) {
        assertNull(item.notice)
        assertEquals("2", item.quantity.toPlainString())
        assertEquals(10_000L, item.unitPrice.toLong())
        assertEquals(20_000L, total.toLong())
    }

    @Test fun `pesanan yang dipastikan tidak tersimpan baru mengikuti harga baru`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A")
        server.dropsNextRequest = true
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("10000"))
        advanceUntilIdle()
        setPrice("A", 12_000)
        assertNull(item(vm).notice)

        server.nextAnswer = RepositoryResult.Error("PRICE_CHANGED", "Harga berubah.", httpStatus = 409)
        vm.recheckOrder(vm.uiState.value.activeOrderId)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.uncertainOrderIds.isEmpty())
        assertEquals(10_000L to 12_000L, item(vm).oldPrice() to item(vm).unitPrice.toLong())
    }

    // ---------- stok ----------

    @Test fun `memuat parkir mengurangi jumlah yang melebihi stok dan mencatat jumlah semula`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "10")
        hold(vm)
        setStock("A", 7)
        assertEquals("10", parkedItem(vm).quantity.toPlainString())
        resume(vm)

        assertEquals("7", item(vm).quantity.toPlainString())
        assertEquals(CartItemNotice(previousQuantity = BigDecimal("10"), stockLeft = BigDecimal("7.00")), item(vm).notice)
        assertTrue(vm.uiState.value.cartProblems().isEmpty())
    }

    @Test fun `stok 79 menyisakan satu palet dan stok 80 tetap dua palet`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "2", palet = true)
        hold(vm)
        setStock("A", 80)
        resume(vm)
        assertEquals("2", item(vm).quantity.toPlainString())
        hold(vm)
        setStock("A", 79)
        resume(vm)
        assertEquals("1", item(vm).quantity.toPlainString())
        assertEquals("2", item(vm).notice?.previousQuantity?.toPlainString())
    }

    @Test fun `barang yang habis tetap ada dan bertanda kurang`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A", "3")
        hold(vm)
        setStock("A", 0)
        resume(vm)
        assertEquals("3", item(vm).quantity.toPlainString())
        assertEquals("id-A", vm.uiState.value.cartProblems().single().productId)
    }

    @Test fun `produk yang dinonaktifkan tetap ada dan harus dihapus`() = runTest(dispatcher) {
        val vm = openApp()
        add(vm, "A")
        hold(vm)
        change("A") { copy(isActive = false) }
        advanceUntilIdle()
        resume(vm)
        assertEquals("Produk A sudah tidak dijual. Hapus dari keranjang.", vm.uiState.value.cartProblems().single().message)
        assertEquals(10_000L, item(vm).unitPrice.toLong())
    }

    @Test fun `aplikasi yang dibuka lagi mengurangi keranjang setelah stoknya disegarkan`() = runTest(dispatcher) {
        add(openApp(), "A", "10")
        change("A") { copy(stock = ScaledDecimal2.ofWhole(7)) }
        val vm = openApp()
        assertEquals("7", item(vm).quantity.toPlainString())
        assertEquals("10", item(vm).notice?.previousQuantity?.toPlainString())
    }

    @Test fun `tanpa sambungan ke server stok lama tidak mengurangi keranjang`() = runTest(dispatcher) {
        add(openApp(), "A", "10")
        change("A") { copy(stock = ScaledDecimal2.ofWhole(7)) }
        isServerReachable = false
        assertEquals("10", item(openApp()).quantity.toPlainString())
    }

    // ---------- tahan dan muat ----------

    @Test fun `pesanan yang ditahan kembali persis sama setelah aplikasi ditutup`() = runTest(dispatcher) {
        val first = openApp()
        openRab(first, validUntil = "2099-12-31")
        add(first, "B", "2", palet = true)
        first.setItemNote("id-B__sec", "Potong 3 meter")
        first.updateCartQuantity("id-A", BigDecimal("2.5"))
        first.setItemDiscount("id-B__sec", CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("2.5")))
        advanceUntilIdle()
        first.setTransactionDiscount(CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("1500")))
        advanceUntilIdle()
        first.toggleDelivery(true)
        first.updateDeliveryFee("25000")
        first.updateDeliveryAddress("Jl. Proyek 12")
        advanceUntilIdle()
        val before = first.uiState.value
        hold(first, "Proyek Pak Budi")
        assertTrue(first.uiState.value.cartItems.isEmpty())

        val vm = openApp()
        assertEquals("Proyek Pak Budi", vm.uiState.value.heldCarts.single().note)
        resume(vm)
        val after = vm.uiState.value

        assertEquals(before.cartItems.map(::essence), after.cartItems.map(::essence))
        assertEquals("2.5", after.cartItems.first { it.productId == "id-A" }.quantity.toPlainString())
        assertEquals("Potong 3 meter", after.cartItems.first { it.productId == "id-B" }.note)
        assertEquals(before.finalTotal, after.finalTotal)
        assertEquals(before.transactionDiscount, after.transactionDiscount)
        assertEquals(before.activeOrderId, after.activeOrderId)
        assertEquals(before.selectedCustomer?.id, after.selectedCustomer?.id)
        assertEquals("rab-1" to "RAB-001", after.activeQuotationId to after.activeQuotationNumber)
        assertEquals(before.deliveryOf(), after.deliveryOf())
        assertNotNull(after.selectedCustomer)
    }

    private fun essence(item: CartItem) = listOf(
        item.cartItemId, item.quantity.toPlainString(), item.unitName, item.note, item.unitPrice.toLong(),
        item.discountRequest?.type, item.discountRequest?.value?.toDouble(), item.quotationPrice, item.notice,
    )

    private fun CheckoutUiState.deliveryOf() = listOf(isDeliveryEnabled, deliveryFee.toLong(), deliveryAddress, deliveryRecipientPhone)
}
