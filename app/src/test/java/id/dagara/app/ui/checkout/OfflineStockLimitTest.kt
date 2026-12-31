package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.kasir.jual.cartProblems
import java.math.BigDecimal
import java.net.ConnectException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

private const val REFRESH = "Sambungkan internet untuk memperbarui stok"
private const val NINE_LEFT = "Stok tinggal 9 lembar · $REFRESH"
private const val EMPTY = "Stok habis · $REFRESH"

/** Saat offline, penjualan dibatasi stok terakhir di HP lewat semua jalan masuk keranjang. Seng: 9 lembar, satu dus isi 4. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineStockLimitTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var phone: CheckoutPhone
    private val app get() = phone.app
    private val state get() = app.uiState.value

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        phone.close()
        Dispatchers.resetMain()
    }

    private fun seng(stock: String, recordedAt: String? = "2026-12-25T03:00:00Z") = LocalProductEntity(
        serverId = "seng", clientGeneratedId = "seng", name = "Seng", sku = "SNG-1", unitName = "Lembar", unitServerId = "u-lembar",
        secondaryUnitServerId = "u-dus", secondaryUnitName = "Dus", secondaryUnitFactor = BigDecimal("4"), isActive = true,
        priceSell = money("10000"), priceRetail = money("10000"), stock = money(stock), stockUpdatedAt = recordedAt, syncStatus = SyncStatus.SYNCED,
    )

    private suspend fun TestScope.openPhone(stock: String = "9", recordedAt: String? = "2026-12-25T03:00:00Z", online: Boolean = false) {
        phone = CheckoutPhone(this, hasCatalog = true)
        phone.database.productDao().upsert(seng(stock, recordedAt))
        phone.open()
        if (!online) phone.goOffline()
        assertEquals(!online, state.isOfflineMode)
    }

    private suspend fun setStock(stock: String) {
        val saved = phone.database.productDao().getByServerId("seng")!!
        phone.database.productDao().upsert(saved.copy(stock = money(stock)))
        phone.settle()
    }

    private suspend fun stock(): BigDecimal = phone.database.productDao().getByServerId("seng")!!.stock.toBigDecimal()

    private fun shown() = state.products.single { it.productId == "seng" }

    private fun tap(times: Int = 1, dus: Boolean = false) = repeat(times) {
        app.addProduct(shown(), isSecondary = dus)
        phone.settle()
    }

    private fun rows() = state.cartItems.map { "${it.quantity.toPlainString()} ${it.unitName.lowercase()}" }

    private fun pay() {
        app.onAmountPaidChanged("10000000")
        phone.press()
    }

    private fun assertRefused(rows: List<String>, message: String = NINE_LEFT) {
        assertEquals(rows, rows())
        assertEquals(message, state.noticeText)
        assertEquals(NotifKind.TERTAHAN, state.notice?.kind)
    }

    private fun receipt(quantity: String) = CashTransactionDetail(
        id = "tx-1", receiptId = "RCP-1", sessionId = "sess-1", customerId = null, customerName = null, type = "SALE",
        status = "COMPLETED", total = BigDecimal.ZERO, paidAmount = BigDecimal.ZERO, amountTendered = BigDecimal.ZERO,
        changeAmount = BigDecimal.ZERO, createdAt = "2026-12-25T08:00:00+07:00",
        items = listOf(
            CashTransactionItem(
                productId = "seng", productName = "Seng", unitId = "u-lembar", unitName = "Lembar", quantity = BigDecimal(quantity),
                priceAtTransaction = BigDecimal("10000"), subtotal = BigDecimal("10000"),
            ),
        ),
    )

    private fun quotation(quantity: String) = QuotationDetail(
        id = "rab-1", quotationNumber = "RAB-001", userId = "kasir-1", status = QuotationStatus.SENT, validUntil = "2099-12-31",
        grossSubtotal = BigDecimal.ZERO, itemDiscountTotal = BigDecimal.ZERO, totalDiscountAmount = BigDecimal.ZERO,
        total = BigDecimal.ZERO, createdAt = "2026-12-20T00:00:00Z", updatedAt = "2026-12-20T00:00:00Z",
        items = listOf(
            QuotationItemDetail(
                id = "l1", productId = "seng", productName = "Seng", unitId = "u-lembar", unitName = "Lembar",
                quantity = BigDecimal(quantity), unitPrice = BigDecimal("8000"), subtotal = BigDecimal("8000"),
            ),
        ),
    )

    // ---------- tiap jalan masuk ----------

    @Test fun `ketuk barang berhenti di stok dan pesannya tidak menumpuk`() = runTest(dispatcher) {
        openPhone()
        tap(times = 10)
        assertRefused(listOf("9 lembar"))
        val first = state.notice
        tap(times = 5)
        assertRefused(listOf("9 lembar"))
        assertEquals("pesan yang sama mengganti yang tadi, tidak menambah antrean", first, state.notice)
    }

    @Test fun `ketuk barang yang stoknya nol ditolak`() = runTest(dispatcher) {
        openPhone(stock = "0")
        tap()
        assertRefused(emptyList(), EMPTY)
    }

    @Test fun `tombol tambah berhenti di stok`() = runTest(dispatcher) {
        openPhone()
        tap()
        repeat(12) { app.stepCartQuantity("seng", 1) }
        assertRefused(listOf("9 lembar"))
    }

    @Test fun `jumlah yang diketik dikurangi sampai muat`() = runTest(dispatcher) {
        openPhone()
        tap()
        app.typeCartQuantity("seng", BigDecimal("45"))
        assertEquals("seng", state.cartProblems().single().productId)
        app.finishTypingCartQuantity("seng")
        assertRefused(listOf("9 lembar"))
    }

    @Test fun `ganti satuan ditolak bila isinya melebihi stok`() = runTest(dispatcher) {
        openPhone()
        tap(times = 3)
        app.toggleCartItemUnit("seng", toSecondary = true)
        assertRefused(listOf("3 lembar"))
    }

    @Test fun `dus dan lembar dihitung bersama`() = runTest(dispatcher) {
        openPhone()
        tap(times = 2, dus = true)
        tap(times = 2)
        assertRefused(listOf("2 dus", "1 lembar"))
        tap(dus = true)
        assertRefused(listOf("2 dus", "1 lembar"))
    }

    @Test fun `pindai barcode berhenti di stok`() = runTest(dispatcher) {
        openPhone(stock = "2")
        repeat(3) {
            app.onScanBarcode("SNG-1")
            phone.settle()
        }
        assertRefused(listOf("2 lembar"), "Stok tinggal 2 lembar · $REFRESH")
        assertEquals(state.noticeText, state.lastScan?.problem)
    }

    @Test fun `beli lagi hanya memuat sampai stok`() = runTest(dispatcher) {
        openPhone()
        app.reorderFromTransaction(receipt("45"))
        phone.settle()
        assertEquals(listOf("9 lembar"), rows())
        assertEquals(listOf("Seng: 45 → 9 Lembar (stok tidak cukup)"), state.loadedOrderNotice?.problems)
        assertEquals("$REFRESH.", state.loadedOrderNotice?.note)
    }

    @Test fun `beli lagi yang digabung ikut menghitung isi keranjang`() = runTest(dispatcher) {
        openPhone()
        tap(times = 5)
        app.reorderFromTransaction(receipt("6"))
        phone.settle()
        app.quotations.resolveReorderConflict(holdCurrent = false)
        phone.settle()
        assertEquals(listOf("9 lembar"), rows())
        assertEquals("$REFRESH.", state.loadedOrderNotice?.note)
    }

    @Test fun `penawaran hanya memuat sampai stok`() = runTest(dispatcher) {
        openPhone()
        app.reorderFromQuotation(quotation("45"))
        phone.settle()
        assertEquals(listOf("9 lembar"), rows())
        assertEquals("$REFRESH.", state.loadedOrderNotice?.note)
    }

    @Test fun `transaksi parkir dikurangi bila stoknya sudah terjual`() = runTest(dispatcher) {
        openPhone()
        tap(times = 6)
        app.holdCurrentCart("Titipan")
        phone.settle()
        tap(times = 5)
        pay()
        assertEquals(BigDecimal("4.00"), stock())
        app.startNewSale()

        app.resumeHeldCart(state.heldCarts.single().id)
        phone.settle()
        assertRefused(listOf("4 lembar"), "Stok tinggal 4 lembar · $REFRESH")
    }

    @Test fun `transaksi parkir yang stoknya habis tetap ada tetapi tidak bisa dibayar`() = runTest(dispatcher) {
        openPhone()
        tap(times = 6)
        app.holdCurrentCart("Titipan")
        phone.settle()
        tap(times = 9)
        pay()
        app.startNewSale()

        app.resumeHeldCart(state.heldCarts.single().id)
        phone.settle()
        assertRefused(listOf("6 lembar"), EMPTY)
        pay()
        assertEquals(1, phone.queuedSales().size)
    }

    @Test fun `penawaran yang masih diparkir juga memberi tahu stoknya kurang`() = runTest(dispatcher) {
        openPhone()
        app.reorderFromQuotation(quotation("9"))
        phone.settle()
        app.holdCurrentCart("RAB")
        phone.settle()
        setStock("4")
        app.reorderFromQuotation(quotation("9"))
        phone.settle()
        assertRefused(listOf("4 lembar"), "Stok tinggal 4 lembar · $REFRESH")
    }

    @Test fun `keranjang yang diisi saat online tertahan setelah internet mati`() = runTest(dispatcher) {
        openPhone(online = true)
        tap(times = 9)
        assertEquals(listOf("9 lembar"), rows())
        setStock("5")
        phone.goOffline()

        assertEquals("seng", state.cartProblems().single().productId)
        app.stepCartQuantity("seng", 1)
        assertRefused(listOf("9 lembar"), "Stok tinggal 5 lembar · $REFRESH")
        pay()
        assertRefused(listOf("9 lembar"), "Stok tinggal 5 lembar · $REFRESH")
        assertEquals(emptyList<Any>(), phone.queuedSales())
        assertEquals(BigDecimal("5.00"), stock())
    }

    // ---------- diperiksa lagi saat membayar ----------

    @Test fun `tombol bayar menolak jumlah yang belum selesai diketik`() = runTest(dispatcher) {
        openPhone()
        tap()
        app.typeCartQuantity("seng", BigDecimal("45"))
        pay()

        assertRefused(listOf("45 lembar"))
        assertTrue(!state.isLoading && !state.hasAmbiguousCheckout && state.failure == null)
        assertEquals(emptyList<Any>(), phone.queuedSales())
        assertEquals(BigDecimal("9.00"), stock())
        app.finishTypingCartQuantity("seng")
        pay()
        assertEquals(1, phone.queuedSales().size)
        assertEquals(BigDecimal("0.00"), stock())
    }

    @Test fun `internet mati persis saat mengirim tidak menyimpan jumlah yang melebihi stok`() = runTest(dispatcher) {
        openPhone(online = true)
        tap()
        app.typeCartQuantity("seng", BigDecimal("45"))
        phone.server.catalogPrice = 10_000L
        phone.server.nextAnswer = RepositoryResult.Exception(ConnectException("refused"))
        pay()

        assertEquals(emptyList<Any>(), phone.queuedSales())
        assertEquals(listOf("45 lembar"), rows())
        assertTrue("kiriman ini tidak pernah berangkat, jadi pesanannya tidak terkunci", state.uncertainOrderIds.isEmpty())
        assertEquals(emptyList<Any>(), phone.uncertainRecords())
        assertEquals("Stok tinggal 9 lembar", state.notice?.title)
        app.finishTypingCartQuantity("seng")
        assertEquals(listOf("9 lembar"), rows())
    }

    // ---------- jumlah desimal, stok yang sudah terpotong, dan catatan lama ----------

    @Test fun `stok desimal dihitung tepat`() = runTest(dispatcher) {
        openPhone(stock = "2.5")
        tap()
        app.updateCartQuantity("seng", BigDecimal("2.5"))
        assertEquals(listOf("2.5 lembar"), rows())
        app.updateCartQuantity("seng", BigDecimal("2.51"))
        assertRefused(listOf("2.5 lembar"), "Stok tinggal 2,5 lembar · $REFRESH")
        pay()
        assertEquals(BigDecimal("0.00"), stock())
    }

    @Test fun `penjualan yang belum terkirim memotong stok sekali saja`() = runTest(dispatcher) {
        openPhone()
        tap(times = 5)
        pay()
        app.startNewSale()
        phone.settle()

        assertEquals(BigDecimal("4.00"), stock())
        assertEquals("4", shown().stockQty.toQuantityText())
        tap(times = 5)
        assertRefused(listOf("4 lembar"), "Stok tinggal 4 lembar · $REFRESH")
    }

    @Test fun `nota lama yang melebihi stok tetap menunggu dan tidak berubah`() = runTest(dispatcher) {
        openPhone(stock = "45")
        tap()
        app.updateCartQuantity("seng", BigDecimal("45"))
        pay()
        app.startNewSale()
        // Aplikasi versi lama membolehkan 45 terjual dari stok 9.
        setStock("-36")
        val before = phone.database.syncQueueDao().getAllNonSynced()

        phone.restart()
        phone.settle()
        tap()
        assertRefused(emptyList(), EMPTY)
        assertEquals(before, phone.database.syncQueueDao().getAllNonSynced())
        assertEquals(BigDecimal("45"), phone.queuedSales().single().items.single().qty.stripTrailingZeros())
        assertEquals(1, phone.localSales())
        assertEquals(BigDecimal("-36.00"), stock())
    }

    @Test fun `barang yang stoknya belum pernah dicatat tetap bisa dijual berkali-kali`() = runTest(dispatcher) {
        openPhone(stock = "0", recordedAt = null)
        repeat(2) {
            tap(times = 3)
            assertEquals(listOf("3 lembar"), rows())
            assertNull(state.notice)
            assertTrue(state.cartProblems().isEmpty())
            pay()
            app.startNewSale()
            phone.settle()
        }
        assertEquals(2, phone.queuedSales().size)
    }

    @Test fun `saat online pesannya menyebut nama barang`() = runTest(dispatcher) {
        openPhone(online = true)
        tap(times = 10)
        assertRefused(listOf("9 lembar"), "Stok tinggal 9 lembar · Seng")
    }
}
