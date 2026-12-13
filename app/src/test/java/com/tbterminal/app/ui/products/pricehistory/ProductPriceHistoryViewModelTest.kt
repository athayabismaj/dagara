package com.tbterminal.app.ui.products.pricehistory

import com.tbterminal.app.data.model.PriceHistoryEntry
import com.tbterminal.app.data.model.PriceHistoryPage
import com.tbterminal.app.data.model.Product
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProductPriceHistoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val recordedFields = mutableListOf<String?>()

    private val fakeRepo: InventoryRepository = object : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        override suspend fun getProduct(id: String): RepositoryResult<Product> {
            return RepositoryResult.Success(
                Product(
                    id = id,
                    categoryId = "c-1",
                    baseUnitId = "u-1",
                    sku = "PRD-01",
                    name = "Semen 50kg",
                    priceBuy = BigDecimal("50000"),
                    priceRetail = BigDecimal("65000"),
                    priceContractor = BigDecimal("63000"),
                    discount = BigDecimal.ZERO,
                    minStock = BigDecimal("5"),
                    isActive = true,
                )
            )
        }

        override suspend fun getProductPriceHistory(
            productId: String,
            field: String?,
            page: Int,
            limit: Int,
        ): RepositoryResult<PriceHistoryPage> {
            recordedFields += field
            return RepositoryResult.Success(
                PriceHistoryPage(
                    data = listOf(
                        PriceHistoryEntry(
                            id = "ph-$page-${field ?: "all"}",
                            productId = productId,
                            field = field ?: "RETAIL",
                            oldValue = BigDecimal("60000"),
                            newValue = BigDecimal("65000"),
                            changedBy = "u-owner",
                            changedByName = "Owner Demo",
                            changedAt = "2026-12-13T10:00:00Z",
                        )
                    ),
                    total = 2L,
                    page = page,
                    limit = limit,
                    totalPages = 2,
                )
            )
        }
    }

    @Test
    fun loadsInitialHistoryChangesFilterAndPaginates() = runTest {
        val vm = ProductPriceHistoryViewModel(fakeRepo, "p-1")
        advanceUntilIdle()

        assertEquals("Semen 50kg", vm.uiState.value.product?.name)
        assertEquals(1, vm.uiState.value.entries.size)
        assertNull(recordedFields.first())

        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.entries.size)

        vm.selectFilter(PriceHistoryFieldFilter.CONTRACTOR)
        advanceUntilIdle()
        assertEquals("CONTRACTOR", recordedFields.last())
        assertEquals(1, vm.uiState.value.entries.size)
        assertEquals(PriceHistoryFieldFilter.CONTRACTOR, vm.uiState.value.selectedFilter)
    }
}
