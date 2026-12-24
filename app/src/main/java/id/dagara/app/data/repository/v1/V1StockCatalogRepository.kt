package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListFacets
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.model.StockListPage
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockListSummary
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationQuery
import id.dagara.app.data.model.StockMutationSummary
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.data.model.StockOpnameResult
import id.dagara.app.data.model.StockOpnameStatus
import id.dagara.app.data.model.StockOpnameSummary
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.StockCardSummaryDto
import id.dagara.app.data.remote.v1.StockCardV1Dto
import id.dagara.app.data.remote.v1.StockFacetsMetaDto
import id.dagara.app.data.remote.v1.StockListItemDto
import id.dagara.app.data.remote.v1.StockMovementV1Dto
import id.dagara.app.data.remote.v1.StockOpnameResultDto
import id.dagara.app.data.remote.v1.StockSummaryMetaDto
import id.dagara.app.data.remote.v1.stockListMeta
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.data.repository.toRepositoryResult
import java.time.LocalDate

class V1StockCatalogRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
) : StockCatalogRepository {

    override suspend fun getPage(
        query: StockListQuery,
        page: Int,
        limit: Int,
        includeSummary: Boolean,
        includeFacets: Boolean,
    ): RepositoryResult<StockListPage> = safeApiCall {
        inventoryApiProvider().listStockItems(
            page = page.coerceAtLeast(1),
            limit = limit.coerceIn(1, MAX_PAGE_SIZE),
            outletId = query.outletId?.takeIf(String::isNotBlank),
            search = query.search.trim().takeIf(String::isNotEmpty),
            categoryId = query.categoryId?.takeIf(String::isNotBlank),
            status = query.status.apiValue,
            stockStatus = query.condition.apiValue,
            opnameStatus = query.opname.apiValue,
            sort = query.sort.apiValue,
            includeSummary = includeSummary,
            includeFacets = includeFacets,
        )
    }.toRepositoryResult { envelope ->
        val meta = envelope.stockListMeta()
        val items = envelope.data?.map { it.toDomain() }
        if (meta == null || items == null || items.any { it == null }) {
            invalid("Daftar stok dari server tidak lengkap. Coba lagi.")
        } else {
            RepositoryResult.Success(
                StockListPage(items.filterNotNull(), meta.total, meta.summary?.toDomain(), meta.facets?.toDomain()),
            )
        }
    }

    override suspend fun getMutations(
        query: StockMutationQuery,
        page: Int,
        limit: Int,
    ): RepositoryResult<StockMutationPage> = safeApiCall {
        inventoryApiProvider().getStockCard(
            productId = query.productId,
            outletId = query.outletId?.takeIf(String::isNotBlank),
            startDate = query.startDate?.toString(),
            endDate = query.endDate?.toString(),
            page = page.coerceAtLeast(1),
            limit = limit.coerceIn(1, MAX_PAGE_SIZE),
            includeSummary = true,
        )
    }.toRepositoryResult { envelope ->
        val total = envelope.stockListMeta()?.total
        val card = envelope.data
        if (total == null || card == null) {
            invalid("Mutasi stok dari server tidak lengkap. Coba lagi.")
        } else {
            RepositoryResult.Success(card.toDomain(total))
        }
    }

    private fun invalid(message: String) = RepositoryResult.Error(V1ProductCatalogRepository.INVALID_RESPONSE, message)

    companion object {
        const val MAX_PAGE_SIZE = 200
    }
}

/** `null` bila angkanya tidak terbaca; stok tidak boleh ditebak menjadi 0. */
private fun StockListItemDto.toDomain(): StockListItem? {
    return StockListItem(
        productId = productId,
        outletId = outletId,
        sku = sku,
        name = productName,
        categoryName = categoryName,
        unitName = baseUnitName.ifBlank { baseUnitSymbol },
        minStock = minStock.toBigDecimalOrNull() ?: return null,
        quantity = quantity.toBigDecimalOrNull() ?: return null,
        isActive = isActive,
        status = when (stockStatus) {
            "out" -> CatalogStockStatus.OUT
            "low" -> CatalogStockStatus.LOW
            "safe" -> CatalogStockStatus.SAFE
            else -> return null
        },
        stockValue = stockValue,
        opname = opname?.toDomain(),
    )
}

private fun StockOpnameResultDto.toDomain(): StockOpnameResult? {
    return StockOpnameResult(
        status = when (status) {
            "uncounted" -> StockOpnameStatus.UNCOUNTED
            "matched" -> StockOpnameStatus.MATCHED
            "difference" -> StockOpnameStatus.DIFFERENCE
            else -> return null
        },
        lastCountedAt = lastCountedAt?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
        countedQty = countedQty?.toBigDecimalOrNull(),
        difference = difference?.toBigDecimalOrNull(),
        differenceValue = differenceValue,
        adjustmentNumber = adjustmentNumber?.takeIf(String::isNotBlank),
    )
}

private fun StockSummaryMetaDto.toDomain() = StockListSummary(
    totalCount = totalCount,
    restockCount = restockCount,
    lowCount = lowCount,
    outCount = outCount,
    stockValue = stockValue,
    opname = opname.let { StockOpnameSummary(it.countedCount, it.differenceCount, it.shortageValue, it.surplusValue) },
)

private fun StockFacetsMetaDto.toDomain() = StockListFacets(
    status = mapOf(
        CatalogStatusFilter.ALL to status.all,
        CatalogStatusFilter.ACTIVE to status.active,
        CatalogStatusFilter.INACTIVE to status.inactive,
    ),
    conditions = mapOf(
        StockCondition.ALL to stockStatus.all,
        StockCondition.RESTOCK to stockStatus.restock,
        StockCondition.LOW to stockStatus.low,
        StockCondition.OUT to stockStatus.out,
        StockCondition.SAFE to stockStatus.safe,
    ),
    opname = mapOf(
        StockOpnameFilter.ALL to opnameStatus.all,
        StockOpnameFilter.UNCOUNTED to opnameStatus.uncounted,
        StockOpnameFilter.MATCHED to opnameStatus.matched,
        StockOpnameFilter.DIFFERENCE to opnameStatus.difference,
    ),
    categories = categories.map { CatalogCategoryFacet(it.id, it.name, it.count) },
)

private fun StockCardV1Dto.toDomain(total: Long) = StockMutationPage(
    outletId = outletId,
    sku = sku,
    productName = productName,
    categoryName = categoryName.orEmpty(),
    unitName = baseUnitSymbol,
    currentStock = currentStock,
    ledgerBalance = ledgerBalance,
    reconciled = reconciled,
    mutations = movements.map(StockMovementV1Dto::toMutation),
    total = total,
    summary = summary?.toDomain(),
)

internal fun StockMovementV1Dto.toMutation() = StockMutation(
    id = id,
    seq = seq,
    type = movementType,
    change = qtyChange,
    balanceAfter = qtyAfter,
    documentNumber = documentNumber?.takeIf(String::isNotBlank),
    notes = notes.takeIf(String::isNotBlank),
    occurredAt = occurredAt,
    createdByName = createdByName.takeIf(String::isNotBlank),
)

private fun StockCardSummaryDto.toDomain(): StockMutationSummary? {
    return StockMutationSummary(
        inQty = inQty.toBigDecimalOrNull() ?: return null,
        outQty = outQty.toBigDecimalOrNull() ?: return null,
        netQty = netQty.toBigDecimalOrNull() ?: return null,
        count = movementCount,
    )
}
