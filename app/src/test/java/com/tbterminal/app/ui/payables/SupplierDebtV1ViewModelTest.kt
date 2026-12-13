package com.tbterminal.app.ui.payables

import com.tbterminal.app.data.model.SupplierPayable
import com.tbterminal.app.data.model.SupplierPayablePage
import com.tbterminal.app.data.model.SupplierPayableSummary
import com.tbterminal.app.data.model.SupplierPaymentEntry
import com.tbterminal.app.data.model.SupplierPaymentPage
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SupplierDebtV1ViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun detailViewModelLoadsPaymentsEnforcesReasonMin5AndReversesLatestPayment() = runTest {
        val reversals = mutableListOf<Triple<String, String, String>>()
        val fakeRepo: PurchasingRepository = object : PurchasingRepository by (
            Proxy.newProxyInstance(
                PurchasingRepository::class.java.classLoader,
                arrayOf(PurchasingRepository::class.java),
            ) { _, method, _ -> error("unexpected ${method.name}") } as PurchasingRepository
            ) {
            override suspend fun getPayables(
                page: Int,
                limit: Int,
                supplierId: String?,
                status: String?,
            ): RepositoryResult<SupplierPayablePage> = getPayables(
                page = page,
                limit = limit,
                supplierId = supplierId,
                status = status,
                dueFilter = null,
                number = null,
                search = null,
            )

            override suspend fun getPayables(
                page: Int,
                limit: Int,
                supplierId: String?,
                status: String?,
                dueFilter: String?,
                number: String?,
                search: String?,
            ): RepositoryResult<SupplierPayablePage> = RepositoryResult.Success(
                SupplierPayablePage(
                    data = listOf(
                        SupplierPayable(
                            id = "pay-1",
                            supplierId = "sup-1",
                            supplierName = "PT Baja",
                            purchaseId = "pur-1",
                            amount = BigDecimal("500000"),
                            paidAmount = BigDecimal("200000"),
                            remainingAmount = BigDecimal("300000"),
                            dueDate = "2026-12-20",
                            status = "sebagian",
                            createdAt = "2026-12-10",
                            payableNumber = "OBP-001",
                        )
                    ),
                    total = 1L,
                    page = 1,
                    limit = limit,
                    totalPages = 1,
                )
            )

            override suspend fun getSupplierPayments(
                page: Int,
                limit: Int,
                supplierId: String?,
                payableId: String?,
                startDate: String?,
                endDate: String?,
            ): RepositoryResult<SupplierPaymentPage> = RepositoryResult.Success(
                SupplierPaymentPage(
                    data = listOf(
                        SupplierPaymentEntry(
                            id = "pmt-2",
                            paymentNumber = "SPY-002",
                            payableId = "pay-1",
                            supplierId = "sup-1",
                            supplierName = "PT Baja",
                            entryType = "PAYMENT",
                            isReversed = false,
                            amount = BigDecimal("200000"),
                            method = "tunai",
                            balanceBefore = BigDecimal("500000"),
                            balanceAfter = BigDecimal("300000"),
                            statusAfter = "sebagian",
                            paidAt = "2026-12-12",
                        )
                    ),
                    total = 1L,
                    page = 1,
                    limit = limit,
                    totalPages = 1,
                )
            )

            override suspend fun reverseSupplierPayment(
                paymentId: String,
                reason: String,
                idempotencyKey: String,
            ): RepositoryResult<SupplierPaymentEntry> {
                reversals += Triple(paymentId, reason, idempotencyKey)
                return RepositoryResult.Success(
                    SupplierPaymentEntry(
                        id = "pmt-rev",
                        paymentNumber = "SPY-003",
                        payableId = "pay-1",
                        supplierId = "sup-1",
                        supplierName = "PT Baja",
                        entryType = "REVERSAL",
                        reversesPaymentId = paymentId,
                        amount = BigDecimal("200000"),
                        method = "tunai",
                        balanceBefore = BigDecimal("300000"),
                        balanceAfter = BigDecimal("500000"),
                        statusAfter = "belum_lunas",
                        paidAt = "2026-12-13",
                    )
                )
            }
        }

        val vm = SupplierDebtDetailViewModel(fakeRepo, "sup-1", idempotencyKeyGenerator = { "id-1" })
        advanceUntilIdle()

        assertEquals("pmt-2", vm.uiState.value.latestReversiblePaymentId)
        val entry = vm.uiState.value.payments.single()

        vm.openReversePayment(entry)
        vm.onReverseReasonChanged("abc")
        vm.submitReversePayment()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.reverseErrorMessage)
        assertEquals(0, reversals.size)

        vm.onReverseReasonChanged("Salah input nominal")
        vm.submitReversePayment()
        advanceUntilIdle()

        assertNull(vm.uiState.value.reversingPayment)
        assertEquals(Triple("pmt-2", "Salah input nominal", "rev-id-1"), reversals.single())
    }

    @Test
    fun dueFilterQueriesBackendDueFilterParamAndLoadsSummaries() = runTest {
        val capturedDueFilters = mutableListOf<String?>()
        var summariesRequested = 0
        val fakeRepo: PurchasingRepository = object : PurchasingRepository by (
            Proxy.newProxyInstance(
                PurchasingRepository::class.java.classLoader,
                arrayOf(PurchasingRepository::class.java),
            ) { _, method, _ -> error("unexpected ${method.name}") } as PurchasingRepository
            ) {
            override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?) =
                RepositoryResult.Success(com.tbterminal.app.data.model.SupplierPage(emptyList(), 0, 1, limit, 1))

            override suspend fun getPayableSupplierSummaries(): RepositoryResult<List<SupplierPayableSummary>> {
                summariesRequested++
                return RepositoryResult.Success(emptyList())
            }

            override suspend fun getPayables(
                page: Int,
                limit: Int,
                supplierId: String?,
                status: String?,
                dueFilter: String?,
                number: String?,
                search: String?,
            ): RepositoryResult<SupplierPayablePage> {
                capturedDueFilters += dueFilter
                return RepositoryResult.Success(SupplierPayablePage(emptyList(), 0, 1, limit, 1))
            }
        }

        val vm = SupplierDebtViewModel(fakeRepo)
        advanceUntilIdle()
        assertEquals("ALL", capturedDueFilters.last())

        vm.onDueFilterChanged(SupplierDebtDueFilter.Overdue)
        advanceUntilIdle()
        assertEquals("OVERDUE", capturedDueFilters.last())
        assertEquals(2, summariesRequested)
    }
}
