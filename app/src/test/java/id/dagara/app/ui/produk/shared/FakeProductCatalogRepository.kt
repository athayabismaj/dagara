package id.dagara.app.ui.produk.shared

import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CachedCatalogCounts
import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.data.model.CatalogPriceHistoryPage
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import java.math.BigDecimal

internal data class CatalogPageCall(
    val query: ProductCatalogQuery,
    val page: Int,
    val limit: Int,
    val includeSummary: Boolean,
    val includeFacets: Boolean,
)

/** Repository palsu: jawaban diatur lewat lambda, setiap panggilan dicatat. */
internal class FakeProductCatalogRepository : ProductCatalogRepository {
    val pageCalls = mutableListOf<CatalogPageCall>()
    val detailCalls = mutableListOf<String>()
    val detailOutlets = mutableListOf<String?>()
    val historyCalls = mutableListOf<Triple<Set<CatalogPriceField>, Int, Int>>()

    var onPage: suspend (CatalogPageCall) -> RepositoryResult<ProductCatalogPage> = { offline() }
    var onDetail: suspend (String) -> RepositoryResult<ProductCatalogDetail> = { offline() }
    var onHistory: suspend (Set<CatalogPriceField>, Int) -> RepositoryResult<CatalogPriceHistoryPage> =
        { _, _ -> offline() }
    var onCachedPage: (String, Int, Int) -> CachedCatalog<ProductCatalogPage>? = { _, _, _ -> null }
    var cachedDetailValue: CachedCatalog<ProductCatalogDetail>? = null
    var cachedCountsValue: CachedCatalog<CachedCatalogCounts>? = null
    var cachedRestockValue: CachedCatalog<List<ProductCatalogItem>>? = null

    override suspend fun getPage(
        query: ProductCatalogQuery,
        page: Int,
        limit: Int,
        includeSummary: Boolean,
        includeFacets: Boolean,
    ): RepositoryResult<ProductCatalogPage> {
        val call = CatalogPageCall(query, page, limit, includeSummary, includeFacets)
        pageCalls += call
        return onPage(call)
    }

    override suspend fun getDetail(productId: String, outletId: String?): RepositoryResult<ProductCatalogDetail> {
        detailCalls += productId
        detailOutlets += outletId
        return onDetail(productId)
    }

    override suspend fun getPriceHistory(
        productId: String,
        fields: Set<CatalogPriceField>,
        page: Int,
        limit: Int,
    ): RepositoryResult<CatalogPriceHistoryPage> {
        historyCalls += Triple(fields, page, limit)
        return onHistory(fields, page)
    }

    override suspend fun cachedPage(search: String, page: Int, limit: Int) = onCachedPage(search, page, limit)

    override suspend fun cachedDetail(productId: String) = cachedDetailValue

    override suspend fun cachedCounts() = cachedCountsValue

    override suspend fun cachedRestock() = cachedRestockValue
}

internal fun <T> offline(): RepositoryResult<T> = RepositoryResult.Exception(IOException("putus"))

internal fun testProduct(
    id: String,
    name: String = "Produk $id",
    active: Boolean = true,
    priceBuy: String = "80000",
    priceRetail: String = "100000",
    priceContractor: String = "0",
): ProductStock = ProductStock(
    productId = id,
    sku = "SKU-$id",
    productName = name,
    categoryName = "Semen & Perekat",
    unitName = "sak",
    quantity = BigDecimal.ZERO,
    minStock = BigDecimal("10"),
    priceBuy = BigDecimal(priceBuy),
    priceRetail = BigDecimal(priceRetail),
    priceContractor = BigDecimal(priceContractor),
    discount = BigDecimal.ZERO,
    isActive = active,
)

internal fun testStock(
    quantity: String = "40",
    status: CatalogStockStatus = CatalogStockStatus.SAFE,
): CatalogStock = CatalogStock(outletId = "outlet-1", quantity = BigDecimal(quantity), version = 1, status = status)

internal fun testItem(
    id: String,
    name: String = "Produk $id",
    active: Boolean = true,
    stock: CatalogStock? = testStock(),
): ProductCatalogItem = ProductCatalogItem(
    product = testProduct(id, name, active),
    stock = stock,
    effectiveRetail = CatalogEffectivePrice(price = 100_000, netPrice = 100_000),
)
