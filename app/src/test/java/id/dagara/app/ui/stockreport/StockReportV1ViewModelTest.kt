package id.dagara.app.ui.stockreport

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.model.StockCard
import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.dashboard.owner.StockCardProductRow
import id.dagara.app.ui.theme.DagaraTheme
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class StockReportV1ViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private data class StockQuery(val outletId: String?, val lowStock: Boolean?)

    private class FakeReportRepo : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        val stockQueries = mutableListOf<StockQuery>()
        var cardOutletId: String? = null
        var includeAvgCost: Boolean = true

        override suspend fun getOutlets(): RepositoryResult<List<OutletSummary>> = RepositoryResult.Success(
            listOf(
                OutletSummary("out-1", "MAIN", "Pusat", true),
                OutletSummary("out-2", "BR-1", "Cabang", true),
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
            stockQueries += StockQuery(outletId, lowStock)
            return RepositoryResult.Success(
                ProductStockPage(
                    data = listOf(
                        ProductStock(
                            productId = "p-1",
                            sku = "PRD-01",
                            productName = "Cat Tembok",
                            categoryName = "Cat",
                            unitName = "kaleng",
                            quantity = BigDecimal("4"),
                            minStock = BigDecimal("5"),
                            priceBuy = if (includeAvgCost) BigDecimal("55000") else BigDecimal.ZERO,
                            priceRetail = BigDecimal("72000"),
                            priceContractor = BigDecimal("69000"),
                            discount = BigDecimal.ZERO,
                            isActive = true,
                            avgCost = if (includeAvgCost) BigDecimal("55000") else null,
                            outletId = outletId,
                            version = 2L,
                            lowStock = true,
                        )
                    ),
                    total = 1L,
                    page = 1,
                    limit = limit,
                    totalPages = 1,
                )
            )
        }

        override suspend fun getStockCard(
            page: Int,
            limit: Int,
            productId: String?,
            search: String?,
            type: String?,
            startDate: String?,
            endDate: String?,
            outletId: String?,
        ): RepositoryResult<StockCard> {
            cardOutletId = outletId
            return RepositoryResult.Success(
                StockCard(
                    data = listOf(
                        StockMovement(
                            id = "m-1",
                            productId = "p-1",
                            sku = "PRD-01",
                            productName = "Cat Tembok",
                            unitName = "kaleng",
                            type = "PURCHASE",
                            balanceBefore = BigDecimal.ZERO,
                            qtyIn = BigDecimal("4"),
                            qtyOut = BigDecimal.ZERO,
                            balanceAfter = BigDecimal("4"),
                            referenceType = "PURCHASE",
                            referenceNumber = "PO-001",
                            occurredAt = "2026-12-13T09:00:00Z",
                            unitCost = BigDecimal("55000"),
                            avgCostAfter = BigDecimal("55000"),
                        )
                    ),
                    total = 1L,
                    page = 1,
                    limit = limit,
                    totalPages = 1,
                    currentStock = BigDecimal("4"),
                    ledgerBalance = BigDecimal("4"),
                    reconciled = true,
                    avgCost = BigDecimal("55000"),
                    version = 2L,
                    outletId = outletId,
                )
            )
        }
    }

    @Test
    fun filtersByOutletAndLowStockAndLoadsStockCardReconciliation() = runTest {
        val repo = FakeReportRepo()
        val vm = StockReportViewModel(repo)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasAnyHpp)

        vm.onOutletSelected("out-2")
        vm.onLowStockFilterChanged(true)
        vm.selectProduct("p-1")
        advanceUntilIdle()

        assertEquals(StockQuery("out-2", true), repo.stockQueries.last())
        assertEquals("out-2", repo.cardOutletId)
        assertEquals(true, vm.uiState.value.cardReconciled)
        assertEquals(0, BigDecimal("55000").compareTo(vm.uiState.value.cardAvgCost))
    }

    @Test
    fun initialLowStockFilterFromNavigationIsUsedOnFirstLoad() = runTest {
        val repo = FakeReportRepo()
        val vm = StockReportViewModel(repo, initialLowStockOnly = true)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.lowStockOnly)
        assertEquals(true, repo.stockQueries.first().lowStock)
        assertEquals(1, repo.stockQueries.size)
    }

    @Test
    fun defaultNavigationKeepsLowStockFilterOff() = runTest {
        val repo = FakeReportRepo()
        val vm = StockReportViewModel(repo)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.lowStockOnly)
        assertEquals(null, repo.stockQueries.first().lowStock)
    }

    @Test
    fun stockCardRowHidesHppAndNeverRendersRp0WhenAvgCostAbsent() {
        val cashierStock = ProductStock(
            productId = "p-cashier",
            sku = "PRD-01",
            productName = "Paku Beton",
            categoryName = "Material",
            unitName = "kg",
            quantity = BigDecimal("4"),
            minStock = BigDecimal("5"),
            priceBuy = BigDecimal.ZERO,
            priceRetail = BigDecimal("25000"),
            priceContractor = BigDecimal("23000"),
            discount = BigDecimal.ZERO,
            isActive = true,
            avgCost = null,
        )
        assertFalse(StockReportUiState(stocks = listOf(cashierStock)).hasAnyHpp)

        composeRule.setContent {
            DagaraTheme {
                StockCardProductRow(stock = cashierStock, onClick = {})
            }
        }
        composeRule.onAllNodesWithText("HPP", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Rp 0", substring = true).assertCountEquals(0)
    }
}
