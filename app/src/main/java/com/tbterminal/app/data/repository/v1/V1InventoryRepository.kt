package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.dao.CategoryDao
import com.tbterminal.app.data.local.dao.ProductDao
import com.tbterminal.app.data.local.dao.UnitDao
import com.tbterminal.app.data.local.entity.LocalProductEntity
import com.tbterminal.app.data.local.mapper.encodePriceTiers
import com.tbterminal.app.data.local.mapper.toLocalCategoryEntity
import com.tbterminal.app.data.local.mapper.toLocalProductEntity
import com.tbterminal.app.data.local.mapper.toLocalUnitEntity
import com.tbterminal.app.data.local.mapper.toProduct as toCachedProduct
import com.tbterminal.app.data.local.mapper.toProductCategory as toCachedProductCategory
import com.tbterminal.app.data.local.mapper.toProductUnit as toCachedProductUnit
import com.tbterminal.app.data.local.model.ScaledDecimal2
import com.tbterminal.app.data.model.CreateProductCommand
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.PriceHistoryEntry
import com.tbterminal.app.data.model.PriceHistoryPage
import com.tbterminal.app.data.model.Product
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductCategoryPage
import com.tbterminal.app.data.model.ProductCsvImportResult
import com.tbterminal.app.data.model.ProductCsvPreview
import com.tbterminal.app.data.model.ProductCsvRowPreview
import com.tbterminal.app.data.model.ProductDetail
import com.tbterminal.app.data.model.ProductPage
import com.tbterminal.app.data.model.ProductPriceTier
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.ProductStockPage
import com.tbterminal.app.data.model.ProductUnit
import com.tbterminal.app.data.model.ProductUnitPage
import com.tbterminal.app.data.model.StockAdjustment
import com.tbterminal.app.data.model.StockAdjustmentPage
import com.tbterminal.app.data.model.StockCard
import com.tbterminal.app.data.model.UpdateProductCommand
import com.tbterminal.app.data.remote.NetworkResult
import com.tbterminal.app.data.remote.ServerUnavailabilityClassifier
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.safeUnitApiCall
import com.tbterminal.app.data.remote.v1.CategoryDataDto
import com.tbterminal.app.data.remote.v1.CategoryV1Request
import com.tbterminal.app.data.remote.v1.ImportV1Api
import com.tbterminal.app.data.remote.v1.InventoryV1Api
import com.tbterminal.app.data.remote.v1.OpeningBalanceV1Request
import com.tbterminal.app.data.remote.v1.OutletV1Api
import com.tbterminal.app.data.remote.v1.PriceTierInputItemDto
import com.tbterminal.app.data.remote.v1.ProductCsvImportV1Request
import com.tbterminal.app.data.remote.v1.ProductDataDto
import com.tbterminal.app.data.remote.v1.ProductV1Request
import com.tbterminal.app.data.remote.v1.ReplacePriceTiersV1Request
import com.tbterminal.app.data.remote.v1.StockOpnameV1Request
import com.tbterminal.app.data.remote.v1.UnitDataDto
import com.tbterminal.app.data.remote.v1.UnitV1Request
import com.tbterminal.app.data.remote.v1.UpdateCategoryV1Request
import com.tbterminal.app.data.remote.v1.UpdateUnitV1Request
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import com.tbterminal.app.data.sync.runSuspendCatching
import java.math.BigDecimal
import java.math.RoundingMode
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Implementasi `/api/v1` penuh untuk Inventori, Katalog, Harga/Tier/Riwayat Harga, Foto, dan Stok.
 * Backend menyertakan `avgCost` khusus untuk OWNER dan menghilangkannya untuk KASIR sehingga kasir
 * tidak pernah melihat nilai HPP (`avgCost == null`).
 */
class V1InventoryRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
    private val outletApiProvider: () -> OutletV1Api = { error("OutletV1Api not configured") },
    private val importApiProvider: () -> ImportV1Api = { error("ImportV1Api not configured") },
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
        val safeLimit = limit.coerceIn(1, 200)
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
                if (local != null) storeStockBestEffort(local, dto.quantity, dto.avgCost, now)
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

    override suspend fun getStockAdjustments(
        page: Int,
        limit: Int,
        search: String?,
        type: String?,
    ): RepositoryResult<StockAdjustmentPage> = getStockAdjustments(
        page = page,
        limit = limit,
        search = search,
        type = type,
        outletId = null,
        productId = null,
        number = null,
        startDate = null,
        endDate = null,
    )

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
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            inventoryApiProvider().listStockAdjustments(
                page = page,
                limit = safeLimit,
                outletId = outletId?.takeIf(String::isNotBlank),
                productId = productId?.takeIf(String::isNotBlank),
                type = type?.takeIf(String::isNotBlank),
                number = number?.takeIf(String::isNotBlank),
                search = search?.trim()?.takeIf(String::isNotBlank),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toDomain() }
            RepositoryResult.Success(
                StockAdjustmentPage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun getStockCard(
        page: Int,
        limit: Int,
        productId: String?,
        search: String?,
        type: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<StockCard> = getStockCard(
        page = page,
        limit = limit,
        productId = productId,
        search = search,
        type = type,
        startDate = startDate,
        endDate = endDate,
        outletId = null,
    )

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
        val resolvedProductId = productId?.takeIf(String::isNotBlank)
            ?: return RepositoryResult.Error("VALIDATION_ERROR", "Produk wajib dipilih untuk melihat kartu stok.")
        val safeLimit = limit.coerceIn(1, 200)
        return safeApiCall {
            inventoryApiProvider().getStockCard(
                productId = resolvedProductId,
                outletId = outletId?.takeIf(String::isNotBlank),
                type = type?.takeIf(String::isNotBlank),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
                page = page,
                limit = safeLimit,
            )
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Data kartu stok kosong.")
            val meta = envelope.paginationMeta()
            RepositoryResult.Success(dto.toDomain(meta?.page ?: page, meta?.limit ?: safeLimit, meta?.total, meta?.totalPages))
        }
    }

    override suspend fun getProduct(id: String): RepositoryResult<Product> {
        val productRes = safeApiCall { inventoryApiProvider().getProduct(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("PRODUCT_NOT_FOUND", "Produk tidak ditemukan.")
            cacheProductDtoBestEffort(dto)
            RepositoryResult.Success(dto.toDomain())
        }
        return when (productRes) {
            is RepositoryResult.Success -> {
                val product = productRes.data
                val avgCost = resolveAvgCostForProductBestEffort(product.id, product.sku)
                if (avgCost != null) {
                    RepositoryResult.Success(product.copy(priceBuy = avgCost))
                } else {
                    productRes
                }
            }
            is RepositoryResult.Error,
            is RepositoryResult.Exception -> {
                if (ServerUnavailabilityClassifier.isServerUnavailable(productRes)) {
                    val cached = runSuspendCatching { productDao.getByServerId(id) }.getOrNull()
                    if (cached != null) return RepositoryResult.Success(cached.toCachedProduct())
                }
                productRes
            }
        }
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
        val safeLimit = limit.coerceIn(1, 200)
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

    override suspend fun createProduct(command: CreateProductCommand): RepositoryResult<Product> {
        val discount = resolveCatalogDiscountRequest(command.catalogDiscountType, command.catalogDiscountValue, command.discount)
        val request = ProductV1Request(
            categoryId = command.categoryId,
            baseUnitId = command.baseUnitId,
            sku = command.sku.trim().takeIf(String::isNotEmpty),
            name = command.name.trim(),
            priceRetail = command.priceRetail.setScale(0, RoundingMode.HALF_UP).toLong(),
            priceContractor = command.priceContractor.setScale(0, RoundingMode.HALF_UP).toLong(),
            catalogDiscountType = discount.first,
            catalogDiscountValue = discount.second,
            minStock = command.minStock.stripTrailingZeros().toPlainString(),
            secondaryUnitId = command.secondaryUnitId?.takeIf(String::isNotBlank),
            secondaryUnitFactor = command.secondaryUnitFactor?.stripTrailingZeros()?.toPlainString(),
        )
        return safeApiCall { inventoryApiProvider().createProduct(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembuatan produk kosong.")
            cacheProductDtoBestEffort(dto)
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun updateProduct(
        id: String,
        command: UpdateProductCommand,
    ): RepositoryResult<Product> {
        val resolvedSku = command.sku?.trim()?.takeIf(String::isNotBlank)
            ?: runSuspendCatching { productDao.getByServerId(id)?.sku }.getOrNull()?.takeIf(String::isNotBlank)
            ?: when (val fetched = safeApiCall { inventoryApiProvider().getProduct(id) }) {
                is NetworkResult.Success -> fetched.data.data?.sku?.takeIf(String::isNotBlank)
                else -> null
            }
        val discount = resolveCatalogDiscountRequest(command.catalogDiscountType, command.catalogDiscountValue, command.discount)
        val request = ProductV1Request(
            categoryId = command.categoryId,
            baseUnitId = command.baseUnitId,
            sku = resolvedSku,
            name = command.name.trim(),
            priceRetail = command.priceRetail.setScale(0, RoundingMode.HALF_UP).toLong(),
            priceContractor = command.priceContractor.setScale(0, RoundingMode.HALF_UP).toLong(),
            catalogDiscountType = discount.first,
            catalogDiscountValue = discount.second,
            minStock = command.minStock.stripTrailingZeros().toPlainString(),
            secondaryUnitId = command.secondaryUnitId?.takeIf(String::isNotBlank),
            secondaryUnitFactor = command.secondaryUnitFactor?.stripTrailingZeros()?.toPlainString(),
        )
        val updatedResult = safeApiCall { inventoryApiProvider().updateProduct(id, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembaruan produk kosong.")
            cacheProductDtoBestEffort(dto)
            RepositoryResult.Success(dto)
        }
        val dto = when (updatedResult) {
            is RepositoryResult.Success -> updatedResult.data
            is RepositoryResult.Error -> return updatedResult
            is RepositoryResult.Exception -> return updatedResult
        }

        val requestedTiers = command.priceTiers ?: return RepositoryResult.Success(dto.toDomain())
        return when (val tiersResult = updateProductPriceTiers(id, requestedTiers)) {
            is RepositoryResult.Success -> RepositoryResult.Success(dto.toDomain().copy(priceTiers = tiersResult.data))
            is RepositoryResult.Error -> tiersResult
            is RepositoryResult.Exception -> tiersResult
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

    override suspend fun getProductPriceTiers(productId: String): RepositoryResult<List<ProductPriceTier>> {
        return safeApiCall { inventoryApiProvider().getPriceTiers(productId) }.toRepositoryResult { envelope ->
            val tiers = envelope.data.orEmpty().map { it.toDomain() }
            RepositoryResult.Success(tiers)
        }
    }

    override suspend fun updateProductPriceTiers(
        productId: String,
        tiers: List<ProductPriceTier>,
    ): RepositoryResult<List<ProductPriceTier>> {
        val request = ReplacePriceTiersV1Request(
            tiers = tiers.map { tier ->
                PriceTierInputItemDto(
                    minQty = tier.minQty.stripTrailingZeros().toPlainString(),
                    unitPrice = tier.unitPrice.setScale(0, RoundingMode.HALF_UP).toLong(),
                )
            }
        )
        return safeApiCall { inventoryApiProvider().replacePriceTiers(productId, request) }.toRepositoryResult { envelope ->
            val updatedDtos = envelope.data.orEmpty()
            runSuspendCatching {
                productDao.getByServerId(productId)?.let { existing ->
                    productDao.upsert(
                        existing.copy(
                            priceTiersJson = encodePriceTiers(updatedDtos),
                            updatedAt = clockMillis(),
                        )
                    )
                }
            }
            RepositoryResult.Success(updatedDtos.map { it.toDomain() })
        }
    }

    override suspend fun getProductPriceHistory(
        productId: String,
        field: String?,
        page: Int,
        limit: Int,
    ): RepositoryResult<PriceHistoryPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            inventoryApiProvider().getPriceHistory(
                id = productId,
                field = field?.takeIf(String::isNotBlank),
                page = page,
                limit = safeLimit,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val entries = envelope.data.orEmpty().map { dto ->
                PriceHistoryEntry(
                    id = dto.id,
                    productId = dto.productId,
                    field = dto.field,
                    tierMinQty = dto.tierMinQty?.toBigDecimalOrNull(),
                    oldValue = dto.oldValue?.let(BigDecimal::valueOf),
                    newValue = dto.newValue?.let(BigDecimal::valueOf),
                    changedBy = dto.changedBy,
                    changedByName = dto.changedByName,
                    changedAt = dto.changedAt,
                )
            }
            RepositoryResult.Success(
                PriceHistoryPage(
                    data = entries,
                    total = meta?.total ?: entries.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun uploadProductPhoto(
        productId: String,
        bytes: ByteArray,
        fileName: String,
    ): RepositoryResult<String> {
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = fileName.ifBlank { "product.jpg" },
            body = bytes.toRequestBody("image/jpeg".toMediaType()),
        )
        return safeApiCall { inventoryApiProvider().uploadProductPhoto(productId, part) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons unggah foto kosong.")
            cacheProductDtoBestEffort(dto)
            RepositoryResult.Success(dto.photoUrl.orEmpty())
        }
    }

    override suspend fun deleteProductPhoto(productId: String): RepositoryResult<Unit> {
        return safeUnitApiCall { inventoryApiProvider().deleteProductPhoto(productId) }.toRepositoryResult {
            runSuspendCatching {
                productDao.getByServerId(productId)?.let { existing ->
                    productDao.upsert(
                        existing.copy(
                            photoUrl = null,
                            photoFilename = null,
                            updatedAt = clockMillis(),
                        )
                    )
                }
            }
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun executeStockOpname(
        productId: String,
        adjustmentType: String,
        actualQty: BigDecimal,
        notes: String?,
    ): RepositoryResult<Unit> {
        return when (
            val res = executeStockOpnameV1(
                productId = productId,
                adjustmentType = adjustmentType,
                actualQty = actualQty,
                expectedVersion = 0L,
                notes = notes,
            )
        ) {
            is RepositoryResult.Success -> RepositoryResult.Success(Unit)
            is RepositoryResult.Error -> res
            is RepositoryResult.Exception -> res
        }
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
        val request = StockOpnameV1Request(
            outletId = outletId?.takeIf(String::isNotBlank),
            productId = productId,
            adjustmentType = adjustmentType,
            actualQty = actualQty.stripTrailingZeros().toPlainString(),
            expectedVersion = expectedVersion,
            unitCost = unitCost,
            notes = notes?.trim()?.takeIf(String::isNotBlank),
        )
        return safeApiCall { inventoryApiProvider().executeStockOpname(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons penyesuaian stok kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun createOpeningStock(
        productId: String,
        date: String,
        quantity: BigDecimal,
        note: String,
    ): RepositoryResult<Unit> {
        return when (
            val res = createOpeningStockV1(
                productId = productId,
                date = date,
                quantity = quantity,
                unitCost = 0L,
                note = note,
            )
        ) {
            is RepositoryResult.Success -> RepositoryResult.Success(Unit)
            is RepositoryResult.Error -> res
            is RepositoryResult.Exception -> res
        }
    }

    override suspend fun createOpeningStockV1(
        productId: String,
        date: String,
        quantity: BigDecimal,
        unitCost: Long,
        note: String,
        outletId: String?,
    ): RepositoryResult<StockAdjustment> {
        val request = OpeningBalanceV1Request(
            outletId = outletId?.takeIf(String::isNotBlank),
            productId = productId,
            date = date.trim(),
            quantity = quantity.stripTrailingZeros().toPlainString(),
            unitCost = unitCost,
            note = note.trim(),
        )
        return safeApiCall { inventoryApiProvider().createOpeningBalance(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons saldo awal stok kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun previewProductCsv(csv: String): RepositoryResult<ProductCsvPreview> {
        return safeApiCall {
            importApiProvider().previewProductsCsv(ProductCsvImportV1Request(csv = csv))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons preview CSV kosong.")
            RepositoryResult.Success(
                ProductCsvPreview(
                    totalRows = dto.totalRows,
                    validRows = dto.validRows,
                    invalidRows = dto.invalidRows,
                    rows = dto.errors.map { err ->
                        ProductCsvRowPreview(
                            rowNumber = err.row,
                            sku = err.sku,
                            name = "",
                            category = "",
                            unit = "",
                            errors = listOf(err.message),
                        )
                    },
                )
            )
        }
    }

    override suspend fun commitProductCsv(csv: String): RepositoryResult<ProductCsvImportResult> {
        return safeApiCall {
            importApiProvider().commitProductsCsv(ProductCsvImportV1Request(csv = csv))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons impor CSV kosong.")
            RepositoryResult.Success(
                ProductCsvImportResult(
                    importedProducts = dto.importedProducts,
                    openingBalances = dto.openingBalances,
                )
            )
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

    private suspend fun resolveAvgCostForProductBestEffort(productId: String, sku: String): BigDecimal? {
        val byStock = runSuspendCatching {
            val res = safeApiCall {
                inventoryApiProvider().listStock(
                    page = 1,
                    limit = 50,
                    search = sku.takeIf(String::isNotBlank),
                    isActive = null,
                )
            }
            if (res is NetworkResult.Success) {
                res.data.data.orEmpty().firstOrNull { it.productId == productId }?.avgCost
            } else {
                null
            }
        }.getOrNull()
        if (byStock != null) return BigDecimal.valueOf(byStock)

        val cardAvg = runSuspendCatching {
            val res = safeApiCall {
                inventoryApiProvider().getStockCard(productId = productId, page = 1, limit = 1)
            }
            if (res is NetworkResult.Success) {
                res.data.data?.avgCost
            } else {
                null
            }
        }.getOrNull()
        return cardAvg?.let(BigDecimal::valueOf)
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

private fun resolveCatalogDiscountRequest(
    type: String?,
    value: BigDecimal?,
    legacyFixedDiscount: BigDecimal,
): Pair<String?, String?> {
    val normalizedType = type?.trim()?.uppercase()?.takeIf { it == "PERCENTAGE" || it == "FIXED_AMOUNT" }
    if (normalizedType != null && value != null && value > BigDecimal.ZERO) {
        return normalizedType to value.stripTrailingZeros().toPlainString()
    }
    if (normalizedType == null && legacyFixedDiscount > BigDecimal.ZERO) {
        return "FIXED_AMOUNT" to legacyFixedDiscount.setScale(0, RoundingMode.HALF_UP).toPlainString()
    }
    return null to null
}
