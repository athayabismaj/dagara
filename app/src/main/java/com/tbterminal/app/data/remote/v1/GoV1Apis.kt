package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.BigDecimalStringSerializer
import java.math.BigDecimal
import kotlinx.serialization.Serializable

@Serializable
data class ProductPriceTierV1Dto(
    val id: String? = null,
    @Serializable(with = BigDecimalStringSerializer::class) val minQty: BigDecimal,
    val unitPrice: Long,
)

@Serializable
data class ProductV1Dto(
    val id: String,
    val sku: String,
    val name: String,
    val isActive: Boolean = true,
    val priceRetail: Long = 0L,
    val priceContractor: Long = 0L,
    @Serializable(with = BigDecimalStringSerializer::class) val minStock: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val secondaryUnitFactor: BigDecimal? = null,
    val priceTiers: List<ProductPriceTierV1Dto> = emptyList(),
    val updatedAt: String = "",
)

