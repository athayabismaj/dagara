package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.dao.CategoryDao
import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.local.dao.UnitDao
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.mapper.toLocalCategoryEntity
import id.dagara.app.data.local.mapper.toLocalProductEntity
import id.dagara.app.data.local.mapper.toLocalUnitEntity
import id.dagara.app.data.local.mapper.toProductCategory as toCachedProductCategory
import id.dagara.app.data.local.mapper.toProductUnit as toCachedProductUnit
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductCategoryPage
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.ProductPage
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.ProductUnitPage
import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CategoryDataDto
import id.dagara.app.data.remote.v1.CategoryV1Request
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.UnitDataDto
import id.dagara.app.data.remote.v1.UnitV1Request
import id.dagara.app.data.remote.v1.UpdateCategoryV1Request
import id.dagara.app.data.remote.v1.UpdateUnitV1Request
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Implementasi `/api/v1` penuh untuk Inventori, Katalog, Harga/Tier/Riwayat Harga, Foto, dan Stok.
 * Backend menyertakan `avgCost` khusus untuk OWNER dan menghilangkannya untuk KASIR sehingga kasir
 * tidak pernah melihat nilai HPP (`avgCost == null`).
 */
class V1InventoryRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
    private val outletApiProvider: () -> OutletV1Api = { error("OutletV1Api not configured") },
    private val productDao: ProductDao,
    private val categoryDao: CategoryDao? = null,
    private val unitDao: UnitDao? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : InventoryRepository {

    override suspend fun getOutlets(): RepositoryResult<List<OutletSummary>> {
        return safeApiCall { outletApiProvider().listOutlets() }.toRepositoryResult { envelope ->
            val items = envelope.data.orEmpty().map { dto ->
                OutletSummary(
                    id = dto.id,
                    code = dto.code,
                    name = dto.name,
                    isActive = dto.isActive,
                )
            }
            RepositoryResult.Success(items)
        }
    }

    override suspend fun getProductStocks(
        page: Int,
        limit: Int,
        search: String?,
    ): RepositoryResult<ProductStockPage> = getProductStocks(
        page = page,
        limit = limit,
        search = search,
        outletId = null,
        categoryId = null,
        lowStock = null,
        isActive = null,
    )

    override suspend fun getProductStocks(
        page: Int,
        limit: Int,
        search: String?,
        outletId: String?,
        categoryId: String?,
        lowStock: Boolean?,
        isActive: Boolean?,
    ): RepositoryResult<ProductStockPage> {
        val query = search?.trim()?.takeIf(String::isNotEmpty)
        val safeLimit = limit.coerceIn(1, 100)
        val remote = safeApiCall {
            inventoryApiProvider().listStock(
                page = page,
                limit = safeLimit,
                outletId = outletId?.takeIf(String::isNotBlank),
                search = query,
                categoryId = categoryId?.takeIf(String::isNotBlank),
                lowStock = lowStock,
                isActive = isActive,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val rows = envelope.data.orEmpty()
            val now = clockMillis()
            val items = rows.map { dto ->
                val local = runSuspendCatching { productDao.getByServerId(dto.productId) }.getOrNull()
                // Katalog perangkat dipakai kasir; stok outlet yang diminta khusus tidak boleh menimpanya.
                if (local != null && outletId.isNullOrBlank()) storeStockBestEffort(local, dto.quantity, dto.avgCost, now)
                dto.toProductStock(local)
            }
            RepositoryResult.Success(
                ProductStockPage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
        if (remote is RepositoryResult.Success || !ServerUnavailabilityClassifier.isServerUnavailable(remote)) {
            return remote
        }
        if (outletId == null && lowStock == null && categoryId == null) {
            return runSuspendCatching { localStockPage(page, safeLimit, query, isActive) }.getOrNull() ?: remote
        }
        return remote
    }

    override suspend fun getPurchaseMovements(productId: String, limit: Int): RepositoryResult<List<StockMovement>> =
        safeApiCall {
            inventoryApiProvider().getStockCard(productId = productId, type = "PURCHASE", limit = limit, includeSummary = true)
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Data kartu stok kosong.")
            RepositoryResult.Success(dto.toDomain(page = 1, limit = limit, total = null, totalPages = null).data)
        }

    override suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail> {
        val productRes = safeApiCall { inventoryApiProvider().getProduct(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("PRODUCT_NOT_FOUND", "Produk tidak ditemukan.")
            cacheProductDtoBestEffort(dto)
            RepositoryResult.Success(dto)
        }
        return when (productRes) {
            is RepositoryResult.Success -> {
                val dto = productRes.data
                val stock = resolveProductStockBestEffort(dto)
                val product = dto.toDomain().let { p ->
                    val hpp = stock?.avgCost
                    if (hpp != null) p.copy(priceBuy = hpp) else p
                }
                RepositoryResult.Success(ProductDetail(product = product, stock = stock))
            }
            is RepositoryResult.Error,
            is RepositoryResult.Exception -> productRes
        }
    }

    override suspend fun getProductsPage(
        page: Int,
        limit: Int,
        search: String?,
    ): RepositoryResult<ProductPage> {
        val query = search?.trim()?.takeIf(String::isNotEmpty)
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            inventoryApiProvider().listProducts(page = page, limit = safeLimit, search = query)
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val dtos = envelope.data.orEmpty()
            val now = clockMillis()
            runSuspendCatching {
                dtos.forEach { dto ->
                    val existing = productDao.getByServerId(dto.id)
                    productDao.upsert(dto.toLocalProductEntity(existing, now))
                }
            }
            val items = dtos.map { it.toDomain() }
            RepositoryResult.Success(
                ProductPage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun deleteProduct(id: String): RepositoryResult<Unit> {
        return safeApiCall { inventoryApiProvider().deleteProduct(id) }.toRepositoryResult {
            runSuspendCatching {
                productDao.getByServerId(id)?.let { existing ->
                    productDao.upsert(existing.copy(isActive = false, updatedAt = clockMillis()))
                }
            }
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun activateProduct(id: String): RepositoryResult<Product> {
        return safeApiCall { inventoryApiProvider().activateProduct(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons aktivasi produk kosong.")
            cacheProductDtoBestEffort(dto)
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getCategories(): RepositoryResult<List<ProductCategory>> {
        val remote = safeApiCall {
            inventoryApiProvider().listCategories(page = 1, limit = 100, isActive = true)
        }.toRepositoryResult { envelope ->
            val dtos = envelope.data.orEmpty()
            cacheCategoriesBestEffort(dtos)
            RepositoryResult.Success(dtos.map { it.toDomain() })
        }
        if (remote is RepositoryResult.Success || !ServerUnavailabilityClassifier.isServerUnavailable(remote)) {
            return remote
        }
        val cached = runSuspendCatching {
            categoryDao?.getCachedCategories()?.filter { it.isActive }?.map { it.toCachedProductCategory() }
        }.getOrNull()
        return if (!cached.isNullOrEmpty()) RepositoryResult.Success(cached) else remote
    }

    override suspend fun getCategoryPage(
        page: Int,
        limit: Int,
        search: String?,
    ): RepositoryResult<ProductCategoryPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            inventoryApiProvider().listCategories(
                page = page,
                limit = safeLimit,
                search = search?.trim()?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val dtos = envelope.data.orEmpty()
            cacheCategoriesBestEffort(dtos)
            RepositoryResult.Success(
                ProductCategoryPage(
                    data = dtos.map { it.toDomain() },
                    total = meta?.total ?: dtos.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun createCategory(name: String): RepositoryResult<ProductCategory> {
        return safeApiCall {
            inventoryApiProvider().createCategory(CategoryV1Request(name = name.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons kategori kosong.")
            cacheCategoriesBestEffort(listOf(dto))
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun updateCategory(id: String, name: String): RepositoryResult<ProductCategory> {
        return safeApiCall {
            inventoryApiProvider().updateCategory(id, UpdateCategoryV1Request(name = name.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons kategori kosong.")
            cacheCategoriesBestEffort(listOf(dto))
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun deleteCategory(id: String): RepositoryResult<Unit> {
        return safeApiCall { inventoryApiProvider().deleteCategory(id) }.toRepositoryResult {
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun getUnits(): RepositoryResult<List<ProductUnit>> {
        val remote = safeApiCall {
            inventoryApiProvider().listUnits(page = 1, limit = 100, isActive = true)
        }.toRepositoryResult { envelope ->
            val dtos = envelope.data.orEmpty()
            cacheUnitsBestEffort(dtos)
            RepositoryResult.Success(dtos.map { it.toDomain() })
        }
        if (remote is RepositoryResult.Success || !ServerUnavailabilityClassifier.isServerUnavailable(remote)) {
            return remote
        }
        val cached = runSuspendCatching {
            unitDao?.getCachedUnits()?.filter { it.isActive }?.map { it.toCachedProductUnit() }
        }.getOrNull()
        return if (!cached.isNullOrEmpty()) RepositoryResult.Success(cached) else remote
    }

    override suspend fun getUnitPage(
        page: Int,
        limit: Int,
        search: String?,
    ): RepositoryResult<ProductUnitPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            inventoryApiProvider().listUnits(
                page = page,
                limit = safeLimit,
                search = search?.trim()?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val dtos = envelope.data.orEmpty()
            cacheUnitsBestEffort(dtos)
            RepositoryResult.Success(
                ProductUnitPage(
                    data = dtos.map { it.toDomain() },
                    total = meta?.total ?: dtos.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun createUnit(name: String, symbol: String): RepositoryResult<ProductUnit> {
        return safeApiCall {
            inventoryApiProvider().createUnit(UnitV1Request(name = name.trim(), symbol = symbol.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons satuan kosong.")
            cacheUnitsBestEffort(listOf(dto))
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun updateUnit(id: String, name: String, symbol: String): RepositoryResult<ProductUnit> {
        return safeApiCall {
            inventoryApiProvider().updateUnit(id, UpdateUnitV1Request(name = name.trim(), symbol = symbol.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons satuan kosong.")
            cacheUnitsBestEffort(listOf(dto))
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun deleteUnit(id: String): RepositoryResult<Unit> {
        return safeApiCall { inventoryApiProvider().deleteUnit(id) }.toRepositoryResult {
            RepositoryResult.Success(Unit)
        }
    }

    private suspend fun resolveProductStockBestEffort(dto: ProductDataDto): ProductStock? {
        val local = runSuspendCatching { productDao.getByServerId(dto.id) }.getOrNull()
        val stockDto = runSuspendCatching {
            val res = safeApiCall {
                inventoryApiProvider().listStock(
                    page = 1,
                    limit = 50,
                    search = dto.sku.takeIf(String::isNotBlank),
                    isActive = null,
                )
            }
            if (res is NetworkResult.Success) {
                res.data.data.orEmpty().firstOrNull { it.productId == dto.id }
            } else {
                null
            }
        }.getOrNull()
        if (stockDto != null) return stockDto.toProductStock(local)

        val cardDto = runSuspendCatching {
            val res = safeApiCall { inventoryApiProvider().getStockCard(productId = dto.id, page = 1, limit = 1) }
            if (res is NetworkResult.Success) res.data.data else null
        }.getOrNull() ?: return null

        val retail = BigDecimal.valueOf(dto.priceRetail)
        val discountType = dto.catalogDiscountType
        val discountValue = dto.catalogDiscountValue?.toBigDecimalOrNull()
        return ProductStock(
            productId = dto.id,
            sku = dto.sku,
            productName = dto.name,
            categoryName = dto.categoryName,
            unitName = dto.baseUnitName.ifBlank { dto.baseUnitSymbol },
            quantity = cardDto.currentStock,
            minStock = dto.minStock,
            priceBuy = cardDto.avgCost?.let(BigDecimal::valueOf) ?: BigDecimal.ZERO,
            priceRetail = retail,
            priceContractor = BigDecimal.valueOf(dto.priceContractor),
            discount = catalogUnitDiscount(discountType, discountValue, retail),
            isActive = dto.isActive,
            secondaryUnitId = dto.secondaryUnitId,
            secondaryUnitName = dto.secondaryUnitName ?: dto.secondaryUnitSymbol,
            secondaryUnitFactor = dto.secondaryUnitFactor?.toBigDecimalOrNull(),
            priceTiers = dto.priceTiers.map { it.toDomain() },
            photoUrl = dto.photoUrl,
            baseUnitId = dto.baseUnitId,
            catalogDiscountType = discountType,
            catalogDiscountValue = discountValue,
            avgCost = cardDto.avgCost?.let(BigDecimal::valueOf),
            outletId = cardDto.outletId.takeIf(String::isNotBlank),
            version = cardDto.version,
            lowStock = cardDto.currentStock <= dto.minStock,
        )
    }

    private suspend fun storeStockBestEffort(
        local: LocalProductEntity,
        quantity: BigDecimal,
        avgCost: Long?,
        now: Long,
    ) {
        val scaledQty = runCatching { ScaledDecimal2.ofExact(quantity.setScale(2, RoundingMode.HALF_UP)) }.getOrNull() ?: return
        val nextPriceBuy = avgCost?.let { ScaledDecimal2.ofWhole(it) } ?: local.priceBuy
        if (scaledQty == local.stock && nextPriceBuy == local.priceBuy) return
        runSuspendCatching {
            productDao.upsert(local.copy(stock = scaledQty, priceBuy = nextPriceBuy, updatedAt = now))
        }
    }

    private suspend fun cacheProductDtoBestEffort(dto: ProductDataDto) {
        val now = clockMillis()
        runSuspendCatching {
            val existing = productDao.getByServerId(dto.id)
            productDao.upsert(dto.toLocalProductEntity(existing, now))
        }
    }

    private suspend fun cacheCategoriesBestEffort(dtos: List<CategoryDataDto>) {
        val dao = categoryDao ?: return
        val now = clockMillis()
        runSuspendCatching {
            dtos.forEach { dto ->
                val existing = dao.getByServerId(dto.id)
                dao.upsert(dto.toLocalCategoryEntity(existing, now))
            }
        }
    }

    private suspend fun cacheUnitsBestEffort(dtos: List<UnitDataDto>) {
        val dao = unitDao ?: return
        val now = clockMillis()
        runSuspendCatching {
            dtos.forEach { dto ->
                val existing = dao.getByServerId(dto.id)
                dao.upsert(dto.toLocalUnitEntity(existing, now))
            }
        }
    }

    private suspend fun localStockPage(
        page: Int,
        limit: Int,
        query: String?,
        isActive: Boolean?,
    ): RepositoryResult<ProductStockPage> {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceAtLeast(1)
        val total = productDao.countCachedProducts(query)
        val rows = productDao.getCachedProducts(query = query, limit = safeLimit, offset = (safePage - 1) * safeLimit)
        val items = rows
            .filter { it.serverId != null && (isActive == null || it.isActive == isActive) }
            .map { it.toProductStock() }
        val totalPages = ((total + safeLimit - 1) / safeLimit).toInt().coerceAtLeast(1)
        return RepositoryResult.Success(ProductStockPage(items, total.toLong(), safePage, safeLimit, totalPages))
    }
}
