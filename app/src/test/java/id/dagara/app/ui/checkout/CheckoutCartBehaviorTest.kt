package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.kasir.jual.searchAllProducts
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Perilaku mengisi dan mengubah keranjang, dikunci sebelum logikanya dipindah dari CheckoutViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutCartBehaviorTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeCheckoutServer(catalogPrice = 1_000L)

    /** 1 palet = 40 sak. */
    private val semen = posProduct("SMN", stock = "100", price = "1000").copy(
        unitName = "sak", secondaryUnitId = "u-palet", secondaryUnitName = "palet", secondaryUnitFactor = BigDecimal("40"),
    )

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openApp() = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = FakeStockServer(stockOf("A")),
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = FakeOpenShift(),
    ).also { advanceUntilIdle() }

    private val CheckoutViewModel.state get() = uiState.value
    private fun CheckoutViewModel.rows() = state.cartItems.map { "${it.quantity} ${it.unitName}" }
    private fun CheckoutViewModel.total() = state.finalTotal.toLong()
    private fun CheckoutViewModel.message() = state.errorEvent.toString()

    @Test fun `mengetuk produk yang sama menambah satu, satuan kedua menjadi baris sendiri`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(2) { vm.addProduct(semen) }
        vm.addProduct(semen, isSecondary = true)
        assertEquals(listOf("2 sak", "1 palet"), vm.rows())
        assertEquals(42_000L, vm.total())
    }

    @Test fun `stok dihitung dari semua baris produk itu dalam satuan dasar`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(2) { vm.addProduct(semen, isSecondary = true) }
        repeat(21) { vm.addProduct(semen) }
        assertEquals(listOf("2 palet", "20 sak"), vm.rows())
        assertTrue(vm.message().contains("tidak cukup"))
        vm.updateCartQuantity("id-SMN__sec", 3)
        assertEquals(listOf("2 palet", "20 sak"), vm.rows())
    }

    @Test fun `mencari dari Notifikasi atau Kalkulator membuka semua barang dan tidak menyentuh keranjang`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(2) { vm.addProduct(semen) }
        vm.selectCategory("kategori-lain")
        vm.setProductFilter(onlyInStock = true, sort = vm.state.catalog.sort)
        vm.searchAllProducts("Pasir Pasang")
        advanceUntilIdle()
        assertEquals("Pasir Pasang", vm.state.searchQuery)
        assertNull(vm.state.catalog.categoryId)
        assertFalse(vm.state.catalog.onlyInStock)
        assertEquals(listOf("2 sak"), vm.rows())
    }

    @Test fun `stok habis tidak bisa ditambah saat online`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(semen.copy(stockQty = BigDecimal.ZERO))
        assertTrue(vm.state.cartItems.isEmpty())
        assertTrue(vm.message().contains("kosong"))
    }

    @Test fun `ganti satuan memakai harga satuan itu dan kembali seperti semula`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(2) { vm.addProduct(semen) }
        vm.toggleCartItemUnit("id-SMN", toSecondary = true)
        assertEquals(listOf("2 palet"), vm.rows())
        assertEquals(80_000L, vm.total())
        vm.toggleCartItemUnit("id-SMN__sec", toSecondary = false)
        assertEquals(listOf("2 sak"), vm.rows())
        assertEquals(2_000L, vm.total())
    }

    @Test fun `ganti satuan menyatu dengan baris satuan itu yang sudah ada`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(semen, isSecondary = true)
        vm.addProduct(semen)
        vm.toggleCartItemUnit("id-SMN", toSecondary = true)
        assertEquals(listOf("2 palet"), vm.rows())
    }

    @Test fun `dua palet delapan puluh sak ditolak saat stok 79 dan diterima saat stok 80`() = runTest(dispatcher) {
        listOf("79" to listOf("2 sak"), "80" to listOf("2 palet")).forEach { (stock, expected) ->
            val vm = openApp()
            repeat(2) { vm.addProduct(semen.copy(stockQty = BigDecimal(stock))) }
            vm.toggleCartItemUnit("id-SMN", toSecondary = true)
            assertEquals("stok $stock", expected, vm.rows())
            assertEquals(stock == "79", vm.message().contains("Stok hanya cukup untuk 1 palet"))
        }
    }

    @Test fun `mengetik dua palet dihitung delapan puluh sak`() = runTest(dispatcher) {
        listOf("79" to "1 palet", "80" to "2 palet").forEach { (stock, expected) ->
            val vm = openApp()
            vm.addProduct(semen.copy(stockQty = BigDecimal(stock)), isSecondary = true)
            vm.typeCartQuantity("id-SMN__sec", BigDecimal("2"))
            assertEquals(listOf("2 palet"), vm.rows())
            vm.finishTypingCartQuantity("id-SMN__sec")
            assertEquals("stok $stock", listOf(expected), vm.rows())
        }
    }

    @Test fun `ganti satuan menghitung ulang diskon persen dan melepas potongan rupiah`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(2) { vm.addProduct(semen) }
        vm.setItemDiscount("id-SMN", CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal.TEN))
        advanceUntilIdle()
        assertEquals(1_800L, vm.total())
        vm.toggleCartItemUnit("id-SMN", toSecondary = true)
        assertEquals(72_000L, vm.total())

        vm.setItemDiscount("id-SMN__sec", CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("5000")))
        advanceUntilIdle()
        vm.toggleCartItemUnit("id-SMN__sec", toSecondary = false)
        assertEquals(2_000L, vm.total())
        assertTrue(vm.message().contains("dihapus karena satuannya diganti"))
    }

    @Test fun `diskon katalog tetap dihitung mesin setelah ganti satuan`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(semen.copy(catalogDiscountType = "FIXED_AMOUNT", catalogDiscountValue = BigDecimal("100")))
        assertEquals(900L, vm.total())
        vm.toggleCartItemUnit("id-SMN", toSecondary = true)
        assertEquals(36_000L, vm.total())
        assertFalse(vm.message().contains("dihapus"))
    }

    @Test fun `baris yang menyatu menyimpan kedua catatannya`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(semen, isSecondary = true)
        vm.addProduct(semen)
        vm.setItemNote("id-SMN__sec", "kirim pagi")
        vm.setItemNote("id-SMN", "ambil sendiri")
        vm.toggleCartItemUnit("id-SMN", toSecondary = true)
        assertEquals("kirim pagi; ambil sendiri", vm.state.cartItems.single().note)
    }

    @Test fun `jumlah nol saat mengetik tidak menghapus barang`() = runTest(dispatcher) {
        val vm = openApp()
        repeat(3) { vm.addProduct(semen) }
        vm.typeCartQuantity("id-SMN", BigDecimal.ZERO)
        vm.finishTypingCartQuantity("id-SMN")
        assertEquals(listOf("3 sak"), vm.rows())
        vm.typeCartQuantity("id-SMN", BigDecimal("2.5"))
        assertEquals(listOf("2.5 sak"), vm.rows())
        assertEquals(2_500L, vm.total())
    }

    @Test fun `diskon barang dan diskon nota mengurangi total`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.setItemDiscount("id-A", CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal.TEN))
        advanceUntilIdle()
        assertEquals(9_000L, vm.total())
        vm.setTransactionDiscount(CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("500")))
        advanceUntilIdle()
        assertEquals(8_500L, vm.total())
        vm.setItemDiscount("id-A", null)
        advanceUntilIdle()
        vm.setTransactionDiscount(null)
        advanceUntilIdle()
        assertEquals(10_000L, vm.total())
    }

    @Test fun `diskon yang melebihi harga ditolak`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.setItemDiscount("id-A", CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("10001")))
        advanceUntilIdle()
        vm.setTransactionDiscount(CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("101")))
        advanceUntilIdle()
        assertEquals(10_000L, vm.total())
        assertNull(vm.state.transactionDiscount)
    }

    @Test fun `mengurangi sampai nol menghapus barang dan mengosongkan pesanan`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.toggleDelivery(true)
        vm.updateCartQuantity("id-A", 0)
        assertTrue(vm.state.cartItems.isEmpty())
        assertEquals("", vm.state.activeOrderId)
        assertFalse(vm.state.isDeliveryEnabled)
    }

    @Test fun `pesanan yang belum pasti tidak bisa diubah dari keranjang`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(semen)
        server.losesNextAnswer = true
        vm.prepareCheckout()
        advanceUntilIdle()
        assertTrue(vm.state.hasAmbiguousCheckout)
        val total = vm.total()

        vm.addProduct(semen)
        vm.updateCartQuantity("id-SMN", 5)
        vm.toggleCartItemUnit("id-SMN", toSecondary = true)
        vm.setItemDiscount("id-SMN", CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal.ONE))
        advanceUntilIdle()
        vm.setTransactionDiscount(CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal.ONE))
        advanceUntilIdle()
        vm.setItemNote("id-SMN", "potong")
        vm.replaceCart(emptyList())

        assertEquals(listOf("1 sak"), vm.rows())
        assertEquals(total, vm.total())
        assertNull(vm.state.cartItems.single().note)
    }
}
