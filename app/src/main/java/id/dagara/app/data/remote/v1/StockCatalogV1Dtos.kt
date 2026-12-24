package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
data class StockOpnameResultDto(
    val status: String,
    val lastCountedAt: String? = null,
    val countedQty: String? = null,
    val difference: String? = null,
    val differenceValue: Long? = null,
    val adjustmentNumber: String? = null,
)

/** Baris daftar stok yang diperluas (`status`, `sort`, atau `includeSummary` dikirim). */
@Serializable
data class StockListItemDto(
    val outletId: String,
    val productId: String,
    val sku: String,
    val productName: String,
    val categoryName: String = "",
    val baseUnitName: String = "",
    val baseUnitSymbol: String = "",
    val minStock: String,
    val quantity: String,
    val isActive: Boolean,
    val stockStatus: String,
    val stockValue: Long? = null,
    val opname: StockOpnameResultDto? = null,
)

@Serializable
data class StockOpnameSummaryDto(
    val countedCount: Long,
    val differenceCount: Long,
    val shortageValue: Long? = null,
    val surplusValue: Long? = null,
)

@Serializable
data class StockSummaryMetaDto(
    val totalCount: Long,
    val restockCount: Long,
    val lowCount: Long,
    val outCount: Long,
    val stockValue: Long? = null,
    val opname: StockOpnameSummaryDto,
)

@Serializable
data class StockConditionFacetDto(val all: Long, val restock: Long, val low: Long, val out: Long, val safe: Long)

@Serializable
data class StockOpnameFacetDto(val all: Long, val uncounted: Long, val matched: Long, val difference: Long)

@Serializable
data class StockFacetsMetaDto(
    val status: ProductStatusFacetDto,
    val stockStatus: StockConditionFacetDto,
    val opnameStatus: StockOpnameFacetDto,
    val categories: List<ProductCategoryFacetDto> = emptyList(),
)

@Serializable
data class StockListMetaDto(
    val total: Long,
    val summary: StockSummaryMetaDto? = null,
    val facets: StockFacetsMetaDto? = null,
)

/** `null` bila meta tidak ada atau tidak sesuai kontrak; pemanggil tidak boleh menebak jumlahnya. */
fun ApiEnvelope<*>.stockListMeta(): StockListMetaDto? = meta?.let { raw ->
    runCatching { ApiEnvelope.DEFAULT_ENVELOPE_JSON.decodeFromJsonElement<StockListMetaDto>(raw) }.getOrNull()
}

@Serializable
data class StockCardSummaryDto(
    val inQty: String,
    val outQty: String,
    val netQty: String,
    val movementCount: Long,
)
