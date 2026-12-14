package id.dagara.app.ui.payables

import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.SupplierPaymentReceipt
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SupplierDebtViewModelPaginationTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadNextPageAppendsHandlesErrorRetryAndAppliesOwnerFilters() = runTest(dispatcher) {
        val item1 = samplePayable("sp-1", "sup-1", "PT Semen Nusantara", "sebagian")
        val item2 = samplePayable("sp-2", "sup-2", "CV Baja Makmur", "lunas")
        val repo = FakePagedPurchasingRepository(
            pageResponses = mutableMapOf(
                1 to RepositoryResult.Success(SupplierPayablePage(listOf(item1), total = 2L, page = 1, limit = 100, totalPages = 2)),
                2 to RepositoryResult.Error("TIMEOUT", "Koneksi timeout")
            )
        )

        val vm = SupplierDebtViewModel(repo)
        advanceUntilIdle()

        assertEquals(listOf("sp-1"), vm.uiState.value.payables.map { it.id })
        assertEquals(1, vm.uiState.value.page)
        assertEquals(2, vm.uiState.value.totalPages)

        vm.loadNextPage()
        advanceUntilIdle()

        assertEquals("Koneksi timeout", vm.uiState.value.loadMoreError)
        assertFalse(vm.uiState.value.isLoadingMore)
        assertEquals(listOf("sp-1"), vm.uiState.value.payables.map { it.id })

        repo.pageResponses[2] = RepositoryResult.Success(
            SupplierPayablePage(listOf(item2), total = 2L, page = 2, limit = 100, totalPages = 2)
        )
        vm.retryLoadMore(2)
        advanceUntilIdle()

        assertNull(vm.uiState.value.loadMoreError)
        assertEquals(listOf("sp-1", "sp-2"), vm.uiState.value.payables.map { it.id })
        assertEquals(2, vm.uiState.value.page)

        repo.pageResponses[1] = RepositoryResult.Success(
            SupplierPayablePage(listOf(item2), total = 1L, page = 1, limit = 100, totalPages = 1)
        )
        vm.applyFilters(
            status = SupplierDebtStatusFilter.Paid,
            due = SupplierDebtDueFilter.Overdue,
            sort = SupplierDebtSortOrder.HighestAmount
        )
        advanceUntilIdle()

        assertEquals("lunas", repo.lastStatus)
        assertEquals(SupplierDebtDueFilter.Overdue, vm.uiState.value.dueFilter)
        assertEquals(SupplierDebtSortOrder.HighestAmount, vm.uiState.value.sortOrder)
        assertEquals(listOf("sp-2"), vm.uiState.value.payables.map { it.id })
    }

    private fun samplePayable(
        id: String,
        supplierId: String,
        supplierName: String,
        status: String
    ) = SupplierPayable(
        id = id,
        supplierId = supplierId,
        supplierName = supplierName,
        purchaseId = "PO-$id",
        amount = BigDecimal("1000000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1000000"),
        dueDate = "2026-12-10",
        status = status,
        createdAt = "2026-12-01T08:00:00Z"
    )

    private class FakePagedPurchasingRepository(
        val pageResponses: MutableMap<Int, RepositoryResult<SupplierPayablePage>>
    ) : PurchasingRepository {
        var lastStatus: String? = null

        override suspend fun getSuppliers(
            page: Int,
            limit: Int,
            search: String?,
            status: String?
        ): RepositoryResult<SupplierPage> = RepositoryResult.Success(SupplierPage(emptyList(), 0, 1, limit, 1))

        override suspend fun getPayables(
            page: Int,
            limit: Int,
            supplierId: String?,
            status: String?
        ): RepositoryResult<SupplierPayablePage> {
            lastStatus = status
            return pageResponses[page] ?: RepositoryResult.Error("MISSING", "No stub for page $page")
        }

        override suspend fun getSupplierById(id: String, includeInactive: Boolean) = error("unused")
        override suspend fun activateSupplier(id: String) = error("unused")
        override suspend fun createSupplier(name: String, phone: String?, address: String?, paymentTermDays: Int) = error("unused")
        override suspend fun updateSupplier(id: String, name: String, phone: String?, address: String?, paymentTermDays: Int) = error("unused")
        override suspend fun deleteSupplier(id: String) = error("unused")
        override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> = error("unused")
        override suspend fun getPurchases(page: Int, limit: Int, supplierId: String?, startDate: String?, endDate: String?): RepositoryResult<PurchaseSummaryPage> = error("unused")
        override suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail> = error("unused")
        override suspend fun getPayableById(id: String) = error("unused")
        override suspend fun createSupplierPayment(command: CreateSupplierPaymentCommand): RepositoryResult<SupplierPaymentReceipt> = error("unused")
        override suspend fun createOpeningBalance(command: CreateOpeningPayableCommand) = error("unused")
        override suspend fun createAdjustment(command: CreatePayableAdjustmentCommand) = error("unused")
    }
}
