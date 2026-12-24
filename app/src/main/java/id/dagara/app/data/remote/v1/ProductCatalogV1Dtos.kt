package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
data class ProductStockDto(
    val outletId: String = "",
    val quantity: String,
    val version: Long = 0L,
    val stockStatus: String,
    val lastCountedAt: String? = null,
    val avgCost: Long? = null,
    val stockValue: Long? = null,
)

@Serializable
data class EffectivePriceDto(
    val price: Long,
    val netPrice: Long,
    val marginPct: String? = null,
    val lowMargin: Boolean? = null,
)

@Serializable
data class EffectiveTierDto(
    val minQty: String,
    val price: Long,
    val netPrice: Long,
    val marginPct: String? = null,
    val lowMargin: Boolean? = null,
)

@Serializable
data class CatalogEffectiveDto(
    val retail: EffectivePriceDto,
    val contractor: EffectivePriceDto? = null,
    val tiers: List<EffectiveTierDto> = emptyList(),
)

@Serializable
private data class CatalogExtrasDto(
    val stock: ProductStockDto? = null,
    val effective: CatalogEffectiveDto? = null,
    val baseUnitLocked: Boolean? = null,
)

/** `ProductData` + `stock` + `effective` (skema `allOf`): isi produknya tetap memakai [ProductDataDto]. */
@Serializable(with = ProductCatalogItemDto.Serializer::class)
data class ProductCatalogItemDto(
    val product: ProductDataDto,
    val stock: ProductStockDto? = null,
    val effective: CatalogEffectiveDto? = null,
    val baseUnitLocked: Boolean? = null,
) {
    internal object Serializer : KSerializer<ProductCatalogItemDto> {
        override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

        override fun deserialize(decoder: Decoder): ProductCatalogItemDto {
            val input = decoder as JsonDecoder
            val element = input.decodeJsonElement()
            val extras = input.json.decodeFromJsonElement<CatalogExtrasDto>(element)
            return ProductCatalogItemDto(
                product = input.json.decodeFromJsonElement(element),
                stock = extras.stock,
                effective = extras.effective,
                baseUnitLocked = extras.baseUnitLocked,
            )
        }

        override fun serialize(encoder: Encoder, value: ProductCatalogItemDto) =
            error("ProductCatalogItemDto hanya untuk respons server.")
    }
}

/** Bentuk detail sama; `contractor` dan `tiers` terisi di `effective`. */
typealias ProductCatalogDetailDto = ProductCatalogItemDto

@Serializable
data class ProductSummaryMetaDto(
    val totalCount: Long,
    val activeCount: Long,
    val inactiveCount: Long,
    val categoryCount: Long,
    val restockCount: Long,
    val avgMarginPct: String? = null,
    val costedCount: Long? = null,
    val noCostCount: Long? = null,
    val lowMarginCount: Long? = null,
)

@Serializable
data class ProductStatusFacetDto(val all: Long, val active: Long, val inactive: Long)

@Serializable
data class ProductStockFacetDto(val all: Long, val restock: Long, val safe: Long)

@Serializable
data class ProductPriceConditionFacetDto(
    val all: Long,
    @SerialName("no_cost") val noCost: Long,
    @SerialName("low_margin") val lowMargin: Long,
)

@Serializable
data class ProductPromoFacetDto(val all: Long, val discount: Long, val tier: Long)

@Serializable
data class ProductCategoryFacetDto(val id: String, val name: String, val count: Long)

@Serializable
data class ProductFacetsMetaDto(
    val status: ProductStatusFacetDto,
    val stockStatus: ProductStockFacetDto,
    val priceCondition: ProductPriceConditionFacetDto? = null,
    val promo: ProductPromoFacetDto? = null,
    val categories: List<ProductCategoryFacetDto> = emptyList(),
)

@Serializable
data class ProductListMetaDto(
    val page: Int,
    val limit: Int,
    val total: Long,
    val totalPages: Int = 0,
    val serverTime: String? = null,
    val summary: ProductSummaryMetaDto? = null,
    val facets: ProductFacetsMetaDto? = null,
)

/** `null` bila meta tidak ada atau tidak sesuai kontrak; pemanggil tidak boleh menebak jumlahnya. */
fun ApiEnvelope<*>.productListMeta(): ProductListMetaDto? = meta?.let { raw ->
    runCatching { ApiEnvelope.DEFAULT_ENVELOPE_JSON.decodeFromJsonElement<ProductListMetaDto>(raw) }.getOrNull()
}

@Serializable
data class CatalogDiscountValueDto(val type: String, val value: String)

@Serializable
data class CatalogPriceHistoryDto(
    val id: String,
    val field: String,
    val tierMinQty: String? = null,
    val oldValue: Long? = null,
    val newValue: Long? = null,
    val source: String? = null,
    val documentNumber: String? = null,
    val oldDiscount: CatalogDiscountValueDto? = null,
    val newDiscount: CatalogDiscountValueDto? = null,
    val changedByName: String? = null,
    val changedAt: String = "",
)
