package id.dagara.app.data.remote.v1

import java.math.BigDecimal
import kotlinx.serialization.Serializable

@Serializable
data class DeletedFlagDataDto(
    val deleted: Boolean = true,
)

@Serializable
data class CategoryV1Request(
    val name: String,
)

@Serializable
data class UpdateCategoryV1Request(
    val name: String,
    val isActive: Boolean? = null,
)

@Serializable
data class UnitV1Request(
    val name: String,
    val symbol: String,
)

@Serializable
data class UpdateUnitV1Request(
    val name: String,
    val symbol: String,
    val isActive: Boolean? = null,
)

@Serializable
data class StockLevelV1Dto(
    val outletId: String = "",
    val productId: String,
    val sku: String = "",
    val productName: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val baseUnitId: String = "",
    val baseUnitName: String = "",
    val baseUnitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val minStock: BigDecimal = BigDecimal.ZERO,
    val priceRetail: Long = 0L,
    val priceContractor: Long = 0L,
    val isActive: Boolean = true,
    @Serializable(with = FlexibleDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ZERO,
    val avgCost: Long? = null,
    val version: Long = 0L,
    val lowStock: Boolean = false,
    val updatedAt: String? = null,
)

@Serializable
data class StockMovementV1Dto(
    val id: String,
    val seq: Long = 0L,
    val movementType: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val qtyChange: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = FlexibleDecimalSerializer::class) val qtyAfter: BigDecimal = BigDecimal.ZERO,
    val unitCost: Long? = null,
    val avgCostAfter: Long? = null,
    val sourceType: String = "",
    val sourceId: String = "",
    /** Hanya dikirim bila `includeSummary=true`. */
    val documentNumber: String? = null,
    val notes: String = "",
    val occurredAt: String = "",
    val createdAt: String = "",
    val createdBy: String? = null,
    val createdByName: String = "",
)

@Serializable
data class StockCardV1Dto(
    val outletId: String = "",
    val productId: String,
    val sku: String = "",
    val productName: String = "",
    val baseUnitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val currentStock: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = FlexibleDecimalSerializer::class) val ledgerBalance: BigDecimal = BigDecimal.ZERO,
    val reconciled: Boolean = true,
    val avgCost: Long? = null,
    val version: Long = 0L,
    val movements: List<StockMovementV1Dto> = emptyList(),
    /** Dua bidang ini hanya dikirim bila `includeSummary=true`. */
    val categoryName: String? = null,
    val summary: StockCardSummaryDto? = null,
)

@Serializable
data class StockAdjustmentV1Dto(
    val id: String,
    val adjustmentNumber: String = "",
    val outletId: String = "",
    val productId: String,
    val sku: String = "",
    val productName: String = "",
    val baseUnitSymbol: String = "",
    val adjustmentType: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val qtyBefore: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = FlexibleDecimalSerializer::class) val qtyAfter: BigDecimal = BigDecimal.ZERO,
    val expectedVersion: Long? = null,
    val unitCost: Long? = null,
    val occurredOn: String = "",
    val notes: String = "",
    val source: String = "",
    val createdAt: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
)

@Serializable
data class StockOpnameV1Request(
    val outletId: String? = null,
    val productId: String,
    val adjustmentType: String,
    val actualQty: String,
    val expectedVersion: Long,
    val unitCost: Long? = null,
    val notes: String? = null,
)

@Serializable
data class OpeningBalanceV1Request(
    val outletId: String? = null,
    val productId: String,
    val date: String,
    val quantity: String,
    val unitCost: Long,
    val note: String,
)
