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
import java.net.SocketTimeoutException
import java.net.UnknownHostException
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

    @Test fun `keranjang yang berisi menunggu pilihan tahan atau tambahkan`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.reorderFromTransaction(receipt("A" to 2, "B" to 1))
        advanceUntilIdle()
        assertEquals(listOf("A 1"), vm.rows())
        vm.quotations.resolveReorderConflict(holdCurrent = false)
        assertEquals(listOf("A 3", "B 1"), vm.rows())

        vm.reorderFromTransaction(receipt("B" to 2))
        advanceUntilIdle()
        vm.quotations.dismissReorderConflict()
        assertEquals(listOf("A 3", "B 1"), vm.rows())

        vm.reorderFromTransaction(receipt("B" to 2))
        advanceUntilIdle()
        vm.quotations.resolveReorderConflict(holdCurrent = true)
        assertEquals(listOf("B 2"), vm.rows())
        assertEquals("yang lama ditahan, bukan dibuang", listOf("A 3", "B 1"), vm.uiState.value.heldCarts.single().items.map { "${it.sku} ${it.quantity}" })
        assertNull(vm.uiState.value.pendingReorderConflict)
    }

    @Test fun `menyimpan penawaran mengirim isi keranjang dan membiarkan keranjangnya`() = runTest(dispatcher) {
        val vm = openApp()
        vm.quotationSaving.open()
        assertFalse(vm.uiState.value.isSaveQuotationDialogOpen)
        vm.addProduct(posProduct("A"))
        vm.quotationSaving.open()
        vm.quotationSaving.onNotesChanged("Teras")
        vm.quotationSaving.submit()
        advanceUntilIdle()

        assertEquals("Teras", quotations.created.single().notes)
        assertEquals(listOf("A 1"), vm.rows())
        assertFalse(vm.uiState.value.isSaveQuotationDialogOpen || vm.uiState.value.isSavingQuotation)
    }

    @Test fun `gagal menyimpan penawaran membiarkan lembarnya terbuka`() = runTest(dispatcher) {
        quotations.failure = RepositoryResult.Error("VALIDATION_ERROR", "Belum bisa disimpan.", httpStatus = 400)
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.quotationSaving.open()
        vm.quotationSaving.submit()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSaveQuotationDialogOpen)
        assertEquals("Belum bisa disimpan.", vm.uiState.value.quotationError)
        vm.quotationSaving.open()
        assertNull(vm.uiState.value.quotationError)
    }

    @Test fun `dua ketukan simpan hanya mengirim satu penawaran`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.quotationSaving.open()
        vm.quotationSaving.submit()
        vm.quotationSaving.submit()
        advanceUntilIdle()
        assertEquals(1, quotations.created.size)
    }

    @Test fun `jawaban yang hilang tidak dikirim ulang dan disebut belum pasti`() = runTest(dispatcher) {
        val unclear = listOf(
            RepositoryResult.Exception(SocketTimeoutException("lama")),
            RepositoryResult.Error("HTTP_502", "gangguan", httpStatus = 502),
        )
        unclear.forEach { answer ->
            quotations.created.clear()
            quotations.failure = answer
            val vm = openApp()
            vm.addProduct(posProduct("A"))
            vm.quotationSaving.open()
            vm.quotationSaving.submit()
            advanceUntilIdle()
            assertEquals(1, quotations.created.size)
            assertTrue(vm.uiState.value.isQuotationSaveUncertain && vm.uiState.value.isSaveQuotationDialogOpen)

            vm.quotationSaving.onListOpened()
            assertFalse(vm.uiState.value.isQuotationSaveUncertain || vm.uiState.value.isSaveQuotationDialogOpen)
        }
    }

    @Test fun `koneksi yang tidak pernah tersambung pasti belum tersimpan`() = runTest(dispatcher) {
        quotations.failure = RepositoryResult.Exception(UnknownHostException("mati"))
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        vm.quotationSaving.open()
        vm.quotationSaving.submit()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isQuotationSaveUncertain)
        assertEquals("Belum tersimpan. Menyimpan penawaran butuh internet.", vm.uiState.value.quotationError)
    }

    @Test fun `penawaran memakai nama yang diketik, dan nama saja untuk pelanggan yang belum terkirim`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(posProduct("A"))
        fun save() {
            vm.quotationSaving.open()
            vm.quotationSaving.submit()
            advanceUntilIdle()
        }
        vm.quotationSaving.open()
        vm.quotationSaving.onNameChanged("  Proyek Ruko ")
        vm.quotationSaving.submit()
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
