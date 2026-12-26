package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CreateQuotationCommand
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.repository.QuotationRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Beli lagi dari nota dan menyimpan RAB, dikunci sebelum logikanya dipindah dari CheckoutViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutQuotationBehaviorTest {
    private val dispatcher = StandardTestDispatcher()
    private val quotations = FakeQuotations()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openApp() = CheckoutViewModel(
        checkoutRepository = FakeCheckoutServer(),
        inventoryRepository = FakeStockServer(stockOf("A"), stockOf("B", quantity = "3")),
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = FakeOpenShift(),
        quotationRepository = quotations,
    ).also { advanceUntilIdle() }

    private fun receipt(vararg lines: Pair<String, Int>) = CashTransactionDetail(
        id = "tx-1", receiptId = "RCP-1", sessionId = "sess-1", customerId = null, customerName = null, type = "SALE",
        status = "COMPLETED", total = BigDecimal.ZERO, paidAmount = BigDecimal.ZERO, amountTendered = BigDecimal.ZERO,
        changeAmount = BigDecimal.ZERO, createdAt = "2026-12-25T08:00:00+07:00",
        items = lines.map { (sku, quantity) ->
            CashTransactionItem(
                productId = "id-$sku", productName = "Produk $sku", unitId = "", unitName = "pcs",
                quantity = quantity.toBigDecimal(), priceAtTransaction = BigDecimal("10000"), subtotal = BigDecimal("10000"), note = null,
            )
        },
    )

    private fun CheckoutViewModel.rows() = uiState.value.cartItems.map { "${it.sku} ${it.quantity}" }

    @Test fun `beli lagi ke keranjang kosong langsung mengisi, dibatasi stok`() = runTest(dispatcher) {
        val vm = openApp()
        vm.reorderFromTransaction(receipt("A" to 2, "B" to 9))
        advanceUntilIdle()
        assertEquals(listOf("A 2", "B 3"), vm.rows())
        assertFalse(vm.uiState.value.isReordering)
    }

    @Test fun `keranjang yang berisi menunggu pilihan ganti atau tambahkan`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.reorderFromTransaction(receipt("A" to 2, "B" to 1))
        advanceUntilIdle()
        assertEquals(listOf("A 1"), vm.rows())
        vm.resolveReorderConflict(replaceExisting = false)
        assertEquals(listOf("A 3", "B 1"), vm.rows())

        vm.reorderFromTransaction(receipt("B" to 2))
        advanceUntilIdle()
        vm.dismissReorderConflict()
        assertEquals(listOf("A 3", "B 1"), vm.rows())

        vm.reorderFromTransaction(receipt("B" to 2))
        advanceUntilIdle()
        vm.resolveReorderConflict(replaceExisting = true)
        assertEquals(listOf("B 2"), vm.rows())
        assertNull(vm.uiState.value.pendingReorderConflict)
    }

    @Test fun `menyimpan penawaran mengirim isi keranjang dan membiarkan keranjangnya`() = runTest(dispatcher) {
        val vm = openApp()
        vm.openSaveQuotationDialog()
        assertFalse(vm.uiState.value.isSaveQuotationDialogOpen)
        vm.addProduct(posProduct("A"))
        vm.openSaveQuotationDialog()
        vm.onQuotationNotesChanged("Teras")
        vm.submitQuotation()
        advanceUntilIdle()

        assertEquals("Teras", quotations.created.single().notes)
        assertEquals(listOf("A 1"), vm.rows())
        assertFalse(vm.uiState.value.isSaveQuotationDialogOpen || vm.uiState.value.isSavingQuotation)
    }

    @Test fun `gagal menyimpan penawaran membiarkan lembarnya terbuka`() = runTest(dispatcher) {
        quotations.failure = RepositoryResult.Error("VALIDATION", "Belum bisa disimpan.")
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.openSaveQuotationDialog()
        vm.submitQuotation()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSaveQuotationDialogOpen)
        assertEquals("Belum bisa disimpan.", vm.uiState.value.quotationError)
        vm.openSaveQuotationDialog()
        assertNull(vm.uiState.value.quotationError)
    }

    @Test fun `penawaran memakai nama yang diketik, dan nama saja untuk pelanggan yang belum terkirim`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        fun save() {
            vm.openSaveQuotationDialog()
            vm.submitQuotation()
            advanceUntilIdle()
        }
        vm.openSaveQuotationDialog()
        vm.onQuotationNameChanged("  Proyek Ruko ")
        vm.submitQuotation()
        advanceUntilIdle()
        val ratna = Customer("kunci-hp", "Bu Ratna", null, null, false, BigDecimal.ZERO, 0, true, "", "", isUnsent = true)
        vm.selectCustomer(ratna)
        save()
        vm.selectCustomer(ratna.copy(id = "srv-1", isUnsent = false))
        save()
        assertEquals(listOf(null to "Proyek Ruko", null to "Bu Ratna", "srv-1" to null), quotations.created.map { it.customerId to it.customerName })
    }

    private class FakeQuotations : QuotationRepository by unusedProxy<QuotationRepository>() {
        val created = mutableListOf<CreateQuotationCommand>()
        var failure: RepositoryResult<QuotationDetail>? = null

        override suspend fun createQuotation(command: CreateQuotationCommand): RepositoryResult<QuotationDetail> {
            created += command
            return failure ?: RepositoryResult.Success(
                QuotationDetail(
                    id = "rab-1", quotationNumber = "RAB-001", userId = "kasir-1", status = QuotationStatus.DRAFT,
                    grossSubtotal = BigDecimal.ZERO, itemDiscountTotal = BigDecimal.ZERO, totalDiscountAmount = BigDecimal.ZERO,
                    total = BigDecimal.ZERO, createdAt = "", updatedAt = "", items = emptyList(),
                ),
            )
        }
    }
}
