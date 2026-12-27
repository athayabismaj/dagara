package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.mapper.toLocalProductEntity
import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CachedCatalogCounts
import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.data.model.CatalogDiscount
import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogEffectiveTier
import id.dagara.app.data.model.CatalogPriceChange
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.data.model.CatalogPriceHistoryPage
import id.dagara.app.data.model.CatalogPricingSummary
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CatalogDiscountValueDto
import id.dagara.app.data.remote.v1.CatalogPriceHistoryDto
import id.dagara.app.data.remote.v1.EffectivePriceDto
import id.dagara.app.data.remote.v1.EffectiveTierDto
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.ProductCatalogItemDto
import id.dagara.app.data.remote.v1.ProductFacetsMetaDto
import id.dagara.app.data.remote.v1.ProductStockDto
import id.dagara.app.data.remote.v1.ProductSummaryMetaDto
import id.dagara.app.data.remote.v1.productListMeta
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import java.math.BigDecimal

class V1ProductCatalogRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
    private val productDao: ProductDao,
    /** `serverTime` sinkron stok terakhir; `null` bila perangkat belum pernah memuat katalog dan stok. */
    private val lastStockSyncProvider: suspend () -> String?,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ProductCatalogRepository {

    override suspend fun getPage(
        query: ProductCatalogQuery,
        page: Int,
        limit: Int,
        includeSummary: Boolean,
        includeFacets: Boolean,
    ): RepositoryResult<ProductCatalogPage> = safeApiCall {
        inventoryApiProvider().listCatalogProducts(
            page = page.coerceAtLeast(1),
            limit = limit.coerceIn(1, MAX_PAGE_SIZE),
            search = query.search.trim().takeIf(String::isNotEmpty),
            categoryId = query.categoryId?.takeIf(String::isNotBlank),
            status = query.status.apiValue,
            stockStatus = query.stock.apiValue,
            sort = query.sort.apiValue,
            includeStock = true,
            includeSummary = includeSummary,
            includeFacets = includeFacets,
            priceCondition = query.priceCondition.apiValue,
            promo = query.promo.apiValue,
        )
    }.toRepositoryResult { envelope ->
        val meta = envelope.productListMeta()
        val rows = envelope.data
        if (meta == null || rows == null) {
            // Tanpa meta jumlah halaman tidak diketahui; lebih baik gagal daripada daftar terpotong diam-diam.
            RepositoryResult.Error(INVALID_RESPONSE, "Daftar produk dari server tidak lengkap. Coba lagi.")
        } else {
            RepositoryResult.Success(
                ProductCatalogPage(
                    items = rows.map(ProductCatalogItemDto::toItem),
                    total = meta.total,
                    page = meta.page,
                    totalPages = meta.totalPages.coerceAtLeast(1),
                    summary = meta.summary?.toDomain(),
                    facets = meta.facets?.toDomain(),
                )
            )
        }
    }

    override suspend fun getDetail(
        productId: String,
        outletId: String?,
    ): RepositoryResult<ProductCatalogDetail> = safeApiCall {
        inventoryApiProvider().getCatalogProduct(productId, includeStock = true, outletId = outletId?.takeIf(String::isNotBlank))
    }.toRepositoryResult { envelope ->
        val dto = envelope.data
            ?: return@toRepositoryResult RepositoryResult.Error("PRODUCT_NOT_FOUND", "Produk tidak ditemukan.")
        runSuspendCatching {
            productDao.upsert(dto.product.toLocalProductEntity(productDao.getByServerId(dto.product.id), clockMillis()))
        }
        RepositoryResult.Success(dto.toDetail())
    }

    override suspend fun getPriceHistory(
        productId: String,
        fields: Set<CatalogPriceField>,
        page: Int,
        limit: Int,
    ): RepositoryResult<CatalogPriceHistoryPage> {
        val requested = CatalogPriceField.entries.filter {
            it != CatalogPriceField.UNKNOWN && (fields.isEmpty() || it in fields)
        }
        return safeApiCall {
            inventoryApiProvider().getCatalogPriceHistory(
                id = productId,
                fields = requested.joinToString(",") { it.name },
                page = page.coerceAtLeast(1),
                limit = limit.coerceIn(1, MAX_HISTORY_PAGE_SIZE),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.productListMeta()
            val rows = envelope.data
            if (meta == null || rows == null) {
                RepositoryResult.Error(INVALID_RESPONSE, "Riwayat harga dari server tidak lengkap. Coba lagi.")
            } else {
                RepositoryResult.Success(
                    CatalogPriceHistoryPage(
                        items = rows.map(CatalogPriceHistoryDto::toDomain),
                        total = meta.total,
                        page = meta.page,
                        totalPages = meta.totalPages.coerceAtLeast(1),
                    )
                )
            }
        }
    }

    override suspend fun cachedPage(search: String, page: Int, limit: Int): CachedCatalog<ProductCatalogPage>? =
        runSuspendCatching {
            if (productDao.countCachedProducts(null) == 0L) return@runSuspendCatching null
            val query = search.trim().takeIf(String::isNotEmpty)
            val safePage = page.coerceAtLeast(1)
            val safeLimit = limit.coerceAtLeast(1)
            val total = productDao.countCachedProducts(query)
            val rows = productDao.getCachedProducts(query, safeLimit, (safePage - 1) * safeLimit)
            CachedCatalog(
                data = ProductCatalogPage(
                    items = rows.filter { it.serverId != null }.map {
                        ProductCatalogItem(it.toProductStock(), it.cachedStock(), effectiveRetail = null)
                    },
                    total = total,
                    page = safePage,
                    totalPages = ((total + safeLimit - 1) / safeLimit).toInt().coerceAtLeast(1),
                ),
                savedAt = lastStockSyncProvider(),
            )
        }.getOrNull()

    override suspend fun cachedDetail(productId: String): CachedCatalog<ProductCatalogDetail>? = runSuspendCatching {
        productDao.getByServerId(productId)?.let { local ->
            CachedCatalog(
                data = ProductCatalogDetail(local.toProductStock(), local.cachedStock(), retail = null),
                savedAt = lastStockSyncProvider(),
            )
        }
    }.getOrNull()

    override suspend fun cachedCounts(): CachedCatalog<CachedCatalogCounts>? = runSuspendCatching {
        if (productDao.countCachedProducts(null) == 0L) return@runSuspendCatching null
        val savedAt = lastStockSyncProvider()
        CachedCatalog(
            data = CachedCatalogCounts(
                activeCount = productDao.countCachedActiveProducts(),
                restockCount = if (savedAt == null) null else productDao.countCachedRestockProducts(),
            ),
            savedAt = savedAt,
        )
    }.getOrNull()

    override suspend fun cachedRestock(): CachedCatalog<List<ProductCatalogItem>>? = runSuspendCatching {
        val savedAt = lastStockSyncProvider() ?: return@runSuspendCatching null
        val rows = productDao.getLowStockProducts().sortedBy(LocalProductEntity::stockRatio)
        CachedCatalog(rows.map { ProductCatalogItem(it.toProductStock(), it.cachedStock(), effectiveRetail = null) }, savedAt)
    }.getOrNull()

    companion object {
        const val MAX_PAGE_SIZE = 200
        const val MAX_HISTORY_PAGE_SIZE = 100
        const val INVALID_RESPONSE = "INVALID_RESPONSE"
    }
}

/** Sisa stok dibanding minimumnya; 0 berarti habis. */
private fun LocalProductEntity.stockRatio(): Double =
    if (minimumStock.isPositive) stock.minorUnits.toDouble() / minimumStock.minorUnits else 0.0

/** Jumlah stok baru dianggap diketahui setelah baris ini pernah disinkronkan dari server. */
private fun LocalProductEntity.cachedStock(): CatalogStock? {
    if (stockUpdatedAt == null) return null
    val quantity = stock.toBigDecimal()
    return CatalogStock(
        outletId = null,
        quantity = quantity,
        version = 0L,
        status = when {
            quantity.signum() <= 0 -> CatalogStockStatus.OUT
            quantity <= minimumStock.toBigDecimal() -> CatalogStockStatus.LOW
            else -> CatalogStockStatus.SAFE
        },
    )
}

private fun ProductStockDto.toDomain(): CatalogStock? {
    val amount = quantity.toBigDecimalOrNull() ?: return null
    return CatalogStock(
        outletId = outletId.takeIf(String::isNotBlank),
        quantity = amount,
        version = version,
        status = when (stockStatus) {
            "out" -> CatalogStockStatus.OUT
            "low" -> CatalogStockStatus.LOW
            "safe" -> CatalogStockStatus.SAFE
            else -> return null
        },
        lastCountedAt = lastCountedAt,
        avgCost = avgCost,
        stockValue = stockValue,
    )
}

private fun effective(price: Long, netPrice: Long, marginPct: String?, lowMargin: Boolean?) =
    CatalogEffectivePrice(price, netPrice, marginPct?.toBigDecimalOrNull(), lowMargin)

private fun EffectivePriceDto.toDomain() = effective(price, netPrice, marginPct, lowMargin)

private fun EffectiveTierDto.toDomain(): CatalogEffectiveTier? = minQty.toBigDecimalOrNull()?.let {
    CatalogEffectiveTier(it, effective(price, netPrice, marginPct, lowMargin))
}

private fun ProductCatalogItemDto.toProductStock(): ProductStock {
    val retail = BigDecimal.valueOf(product.priceRetail)
    val discountValue = product.catalogDiscountValue?.toBigDecimalOrNull()
    val cost = stock?.avgCost?.let(BigDecimal::valueOf)
    return ProductStock(
        productId = product.id,
        sku = product.sku,
        productName = product.name,
        categoryName = product.categoryName,
        unitName = product.baseUnitName.ifBlank { product.baseUnitSymbol },
        quantity = stock?.quantity?.toBigDecimalOrNull() ?: BigDecimal.ZERO,
        minStock = product.minStock,
        priceBuy = cost ?: BigDecimal.ZERO,
        priceRetail = retail,
        priceContractor = BigDecimal.valueOf(product.priceContractor),
        discount = catalogUnitDiscount(product.catalogDiscountType, discountValue, retail),
        isActive = product.isActive,
        secondaryUnitId = product.secondaryUnitId,
        secondaryUnitName = product.secondaryUnitName ?: product.secondaryUnitSymbol,
        secondaryUnitFactor = product.secondaryUnitFactor?.toBigDecimalOrNull(),
        priceTiers = product.priceTiers.map { it.toDomain() },
        photoUrl = product.photoUrl,
        baseUnitId = product.baseUnitId,
        catalogDiscountType = product.catalogDiscountType,
        catalogDiscountValue = discountValue,
        avgCost = cost,
        outletId = stock?.outletId?.takeIf(String::isNotBlank),
        version = stock?.version ?: 0L,
        lowStock = stock?.stockStatus == "low" || stock?.stockStatus == "out",
    )
}

private fun ProductCatalogItemDto.toItem() = ProductCatalogItem(
    product = toProductStock(),
    stock = stock?.toDomain(),
    effectiveRetail = effective?.retail?.toDomain(),
)

internal fun ProductCatalogItemDto.toDetail() = ProductCatalogDetail(
    product = toProductStock(),
    stock = stock?.toDomain(),
    retail = effective?.retail?.toDomain(),
    contractor = effective?.contractor?.toDomain(),
    tiers = effective?.tiers.orEmpty().mapNotNull(EffectiveTierDto::toDomain).sortedBy { it.minQty },
    updatedAt = product.updatedAt,
    baseUnitLocked = baseUnitLocked,
    categoryId = product.categoryId,
)

private fun ProductSummaryMetaDto.toDomain() =
    ProductCatalogSummary(totalCount, activeCount, inactiveCount, categoryCount, restockCount, pricingSummary())

private fun ProductSummaryMetaDto.pricingSummary(): CatalogPricingSummary? {
    return CatalogPricingSummary(
        avgMarginPct = avgMarginPct?.toBigDecimalOrNull(),
        costedCount = costedCount ?: return null,
        noCostCount = noCostCount ?: return null,
        lowMarginCount = lowMarginCount ?: return null,
    )
}

private fun ProductFacetsMetaDto.toDomain() = ProductCatalogFacets(
    statusAll = status.all,
    statusActive = status.active,
    statusInactive = status.inactive,
    stockAll = stockStatus.all,
    stockRestock = stockStatus.restock,
    stockSafe = stockStatus.safe,
    categories = categories.map { CatalogCategoryFacet(it.id, it.name, it.count) },
    priceConditions = priceCondition?.let {
        mapOf(
            CatalogPriceCondition.ALL to it.all,
            CatalogPriceCondition.NO_COST to it.noCost,
            CatalogPriceCondition.LOW_MARGIN to it.lowMargin,
        )
    }.orEmpty(),
    promos = promo?.let {
        mapOf(CatalogPromoFilter.ALL to it.all, CatalogPromoFilter.DISCOUNT to it.discount, CatalogPromoFilter.TIER to it.tier)
    }.orEmpty(),
)

private fun CatalogDiscountValueDto.toDomain(): CatalogDiscount? =
    value.toBigDecimalOrNull()?.let { CatalogDiscount(type, it) }

private fun CatalogPriceHistoryDto.toDomain() = CatalogPriceChange(
    id = id,
    field = CatalogPriceField.entries.firstOrNull { it.name == field } ?: CatalogPriceField.UNKNOWN,
    tierMinQty = tierMinQty?.toBigDecimalOrNull(),
    oldValue = oldValue,
    newValue = newValue,
    source = source,
    documentNumber = documentNumber?.takeIf(String::isNotBlank),
    oldDiscount = oldDiscount?.toDomain(),
    newDiscount = newDiscount?.toDomain(),
    changedByName = changedByName.orEmpty(),
    changedAt = changedAt,
)
