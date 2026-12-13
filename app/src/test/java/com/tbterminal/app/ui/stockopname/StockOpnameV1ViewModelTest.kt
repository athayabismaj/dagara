package com.tbterminal.app.ui.stockopname

import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.ProductStockPage
import com.tbterminal.app.data.model.StockAdjustment
import com.tbterminal.app.data.model.StockAdjustmentPage
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.repository.InventoryRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StockOpnameV1ViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private data class OpnameCall(
        val productId: String,
        val adjustmentType: String,
        val actualQty: BigDecimal,
        val expectedVersion: Long,
        val outletId: String?,
        val unitCost: Long?,
        val notes: String?,
    )

    private data class OpeningCall(
        val productId: String,
        val date: String,
        val quantity: BigDecimal,
        val unitCost: Long,
        val note: String,
        val outletId: String?,
    )

    private class FakeStockRepo : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        var currentVersion = 3L
        var currentQty = BigDecimal("10")
        val opnameCalls = mutableListOf<OpnameCall>()
        val openingCalls = mutableListOf<OpeningCall>()
        var nextOpnameErrorCode: String? = null
        var nextOpeningErrorCode: String? = null
        val requestedOutletIds = mutableListOf<String?>()

        override suspend fun getOutlets(): RepositoryResult<List<OutletSummary>> = RepositoryResult.Success(
            listOf(
                OutletSummary("out-1", "MAIN", "Toko Pusat", true),
                OutletSummary("out-2", "BR-1", "Cabang Selatan", true),
            )
        )

        override suspend fun getCategories(): RepositoryResult<List<ProductCategory>> =
            RepositoryResult.Success(emptyList())

        override suspend fun getProductStocks(
            page: Int,
            limit: Int,
            search: String?,
            outletId: String?,
            categoryId: String?,
            lowStock: Boolean?,
            isActive: Boolean?,
        ): RepositoryResult<ProductStockPage> {
            requestedOutletIds += outletId
            return RepositoryResult.Success(
                ProductStockPage(
                    data = listOf(
                        ProductStock(
                            productId = "p-1",
                            sku = "PRD-01",
                            productName = "Semen 50kg",
                            categoryName = "Material",
                            unitName = "sak",
                            quantity = currentQty,
                            minStock = BigDecimal("5"),
                            priceBuy = BigDecimal("50000"),
                            priceRetail = BigDecimal("65000"),
                            priceContractor = BigDecimal("62000"),
                            discount = BigDecimal.ZERO,
                            isActive = true,
                            avgCost = BigDecimal("50000"),
                            outletId = outletId ?: "out-1",
                            version = currentVersion,
                        )
                    ),
                    total = 1L,
                    page = 1,
                    limit = limit,
                    totalPages = 1,
                )
            )
        }

        override suspend fun getStockAdjustments(
            page: Int,
            limit: Int,
            search: String?,
            type: String?,
            outletId: String?,
            productId: String?,
            number: String?,
            startDate: String?,
            endDate: String?,
        ): RepositoryResult<StockAdjustmentPage> {
            return RepositoryResult.Success(StockAdjustmentPage(emptyList(), 0L, 1, limit, 1))
        }

        override suspend fun executeStockOpnameV1(
            productId: String,
            adjustmentType: String,
            actualQty: BigDecimal,
            expectedVersion: Long,
            outletId: String?,
            unitCost: Long?,
            notes: String?,
        ): RepositoryResult<StockAdjustment> {
            opnameCalls += OpnameCall(productId, adjustmentType, actualQty, expectedVersion, outletId, unitCost, notes)
            nextOpnameErrorCode?.let { code ->
                nextOpnameErrorCode = null
                currentVersion = 4L
                currentQty = BigDecimal("12")
                return RepositoryResult.Error(code, "Stok berubah di server. Silakan cek versi terbaru.")
            }
            currentQty = actualQty
            currentVersion += 1
            return RepositoryResult.Success(
                StockAdjustment(
                    id = "adj-1",
                    productId = productId,
                    sku = "PRD-01",
                    productName = "Semen 50kg",
                    categoryName = "Material",
                    unitName = "sak",
                    adjustmentType = adjustmentType,
                    adjustmentTypeLabel = "Opname",
                    qtyBefore = BigDecimal("10"),
                    qtyAfter = actualQty,
                    difference = actualQty.subtract(BigDecimal("10")),
                    reason = notes.orEmpty(),
                    userId = "u-1",
                    source = "MANUAL",
                    occurredOn = "2026-12-13",
                    createdByName = "Owner",
                    createdAt = "2026-12-13T10:00:00Z",
                    adjustmentNumber = "ADJ-13122026-01-001",
                )
            )
        }

        override suspend fun createOpeningStockV1(
            productId: String,
            date: String,
            quantity: BigDecimal,
            unitCost: Long,
            note: String,
            outletId: String?,
        ): RepositoryResult<StockAdjustment> {
            openingCalls += OpeningCall(productId, date, quantity, unitCost, note, outletId)
            nextOpeningErrorCode?.let { code ->
                nextOpeningErrorCode = null
                return RepositoryResult.Error(code, "Saldo awal sudah pernah dicatat.")
            }
            return RepositoryResult.Success(
                StockAdjustment(
                    id = "adj-ob",
                    productId = productId,
                    sku = "PRD-01",
                    productName = "Semen 50kg",
                    categoryName = "Material",
                    unitName = "sak",
                    adjustmentType = "OPENING_BALANCE",
                    adjustmentTypeLabel = "Saldo Awal",
                    qtyBefore = BigDecimal.ZERO,
                    qtyAfter = quantity,
                    difference = quantity,
                    reason = note,
                    userId = "u-1",
                    source = "OPENING_BALANCE",
                    occurredOn = "2026-12-13",
                    createdByName = "Owner",
                    createdAt = "2026-12-13T10:00:00Z",
                    adjustmentNumber = "ADJ-13122026-01-002",
                )
            )
        }
    }

    @Test
    fun opnameIncreaseHandlesVersionConflictReloadsVersionAndOptionalUnitCost() = runTest {
        val repo = FakeStockRepo()
        val vm = StockOpnameViewModel(repo, initialProductId = "p-1")
        advanceUntilIdle()

        assertEquals("out-1", vm.uiState.value.selectedOutletId)
        assertEquals(3L, vm.uiState.value.selectedProduct?.version)

        // Blank unitCost on stock increase sends null (server reuses current avgCost)
        vm.onActualQtyChanged("15")
        assertTrue(vm.uiState.value.allowsOptionalUnitCost)
        repo.nextOpnameErrorCode = ApiErrorCodes.STOCK_VERSION_CONFLICT
        vm.submitOpname()
        advanceUntilIdle()

        assertEquals(3L, repo.opnameCalls.single().expectedVersion)
        assertNull(repo.opnameCalls.single().unitCost)
        assertNotNull(vm.uiState.value.versionConflictMessage)
        // Reload refreshed stock to version 4 and qty 12
        assertEquals(4L, vm.uiState.value.selectedProduct?.version)
        assertEquals(0, BigDecimal("12").compareTo(vm.uiState.value.selectedProduct?.quantity))

        // Retry with updated version and explicit unitCost
        vm.onActualQtyChanged("20")
        vm.onUnitCostChanged("55000")
        vm.submitOpname()
        advanceUntilIdle()

        val retryCall = repo.opnameCalls.last()
        assertEquals(4L, retryCall.expectedVersion)
        assertEquals(55000L, retryCall.unitCost)
        assertTrue(vm.uiState.value.message?.contains("ADJ-13122026-01-001") == true)
    }

    @Test
    fun openingBalanceRequiresUnitCostAndHandlesConflict() = runTest {
        val repo = FakeStockRepo().apply { currentQty = BigDecimal.ZERO }
        val vm = StockOpnameViewModel(repo, initialProductId = "p-1")
        advanceUntilIdle()

        vm.onAdjustmentTypeChanged(StockAdjustmentType.OPENING_BALANCE)
        vm.onActualQtyChanged("10")
        vm.onNotesChanged("Saldo awal gudang")
        vm.submitOpname()
        advanceUntilIdle()
        assertTrue(repo.openingCalls.isEmpty())
        assertFalse(vm.uiState.value.errorMessage.isNullOrBlank())

        vm.onUnitCostChanged("48000")
        repo.nextOpeningErrorCode = ApiErrorCodes.OPENING_BALANCE_EXISTS
        vm.submitOpname()
        advanceUntilIdle()
        assertEquals(48000L, repo.openingCalls.single().unitCost)
        assertEquals("Saldo awal sudah pernah dicatat.", vm.uiState.value.errorMessage)
    }
}
