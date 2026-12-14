package id.dagara.app.ui.dashboard

import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult

internal data class ProductStockAggregate(
    val products: List<ProductStock>,
    val totalProducts: Int,
    val isPartial: Boolean = false,
)

internal suspend fun loadAllProductStocks(
    inventoryRepository: InventoryRepository,
    pageSize: Int = 100,
    maxPages: Int = 50,
): RepositoryResult<ProductStockAggregate> {
    var currentPage = 1
    var totalReported = 0L
    var totalPages = 1
    var isPartial = false
    val items = mutableListOf<ProductStock>()

    while (currentPage <= totalPages && currentPage <= maxPages) {
        when (val result = inventoryRepository.getProductStocks(page = currentPage, limit = pageSize)) {
            is RepositoryResult.Success -> {
                val pageData = result.data
                if (currentPage == 1) {
                    totalReported = pageData.total
                    totalPages = pageData.totalPages.coerceAtLeast(1)
                }
                if (pageData.data.isEmpty()) break
                items.addAll(pageData.data)
                currentPage++
            }
            is RepositoryResult.Error -> {
                if (items.isEmpty()) return result
                isPartial = true
                break
            }
            is RepositoryResult.Exception -> {
                if (items.isEmpty()) return result
                isPartial = true
                break
            }
        }
    }

    if (currentPage <= totalPages && currentPage > maxPages) {
        isPartial = true
    }

    val distinctProducts = items.distinctBy { it.productId }
    return RepositoryResult.Success(
        ProductStockAggregate(
            products = distinctProducts,
            totalProducts = totalReported.toInt().coerceAtLeast(distinctProducts.size),
            isPartial = isPartial,
        )
    )
}
