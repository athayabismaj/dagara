package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.mapper.decodePriceTiers
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.StockAdjustment
import id.dagara.app.data.model.StockCard
import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.remote.v1.CategoryDataDto
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.ProductPriceTierDto
import id.dagara.app.data.remote.v1.StockAdjustmentV1Dto
import id.dagara.app.data.remote.v1.StockCardV1Dto
import id.dagara.app.data.remote.v1.StockLevelCashierDto
import id.dagara.app.data.remote.v1.StockLevelV1Dto
import id.dagara.app.data.remote.v1.UnitDataDto
import java.math.BigDecimal
import java.math.RoundingMode

/** Diskon katalog per satuan dasar untuk estimasi tampilan keranjang (server tetap penentu). */
internal fun catalogUnitDiscount(type: String?, value: BigDecimal?, priceRetail: BigDecimal): BigDecimal {
    if (value == null || value.signum() <= 0) return BigDecimal.ZERO
    return when (type) {
        "FIXED_AMOUNT" -> value.min(priceRetail)
        "PERCENTAGE" -> priceRetail.multiply(value).divide(BigDecimal(100), 0, RoundingMode.HALF_UP)
        else -> BigDecimal.ZERO
    }
}

private fun LocalProductEntity?.tiers(): List<ProductPriceTier> =
    decodePriceTiers(this?.priceTiersJson).map {
        ProductPriceTier(minQty = BigDecimal(it.minQty), unitPrice = BigDecimal.valueOf(it.unitPrice))
    }

internal fun StockLevelCashierDto.toProductStock(local: LocalProductEntity?): ProductStock {
    val retail = BigDecimal.valueOf(priceRetail)
    return ProductStock(
        productId = productId,
        sku = sku,
        productName = productName,
        categoryName = categoryName,
        unitName = baseUnitName.ifBlank { baseUnitSymbol },
        quantity = quantity,
        minStock = minStock,
        priceBuy = BigDecimal.ZERO,
        priceRetail = retail,
        priceContractor = BigDecimal.valueOf(priceContractor),
        discount = catalogUnitDiscount(local?.catalogDiscountType, local?.catalogDiscountValue, retail),
        isActive = isActive,
        secondaryUnitId = local?.secondaryUnitServerId,
        secondaryUnitName = local?.secondaryUnitName,
        secondaryUnitFactor = local?.secondaryUnitFactor,
        priceTiers = local.tiers(),
        photoUrl = local?.photoUrl,
        baseUnitId = baseUnitId.ifBlank { null },
        catalogDiscountType = local?.catalogDiscountType,
        catalogDiscountValue = local?.catalogDiscountValue,
        avgCost = null,
        outletId = outletId.takeIf(String::isNotBlank),
        version = version,
        lowStock = lowStock,
    )
}

internal fun StockLevelV1Dto.toProductStock(local: LocalProductEntity?): ProductStock {
    val retail = BigDecimal.valueOf(priceRetail)
    val avgCostDecimal = avgCost?.let(BigDecimal::valueOf)
    return ProductStock(
        productId = productId,
        sku = sku,
        productName = productName,
        categoryName = categoryName,
        unitName = baseUnitName.ifBlank { baseUnitSymbol },
        quantity = quantity,
        minStock = minStock,
        priceBuy = avgCostDecimal ?: BigDecimal.ZERO,
        priceRetail = retail,
        priceContractor = BigDecimal.valueOf(priceContractor),
        discount = catalogUnitDiscount(local?.catalogDiscountType, local?.catalogDiscountValue, retail),
        isActive = isActive,
        secondaryUnitId = local?.secondaryUnitServerId,
        secondaryUnitName = local?.secondaryUnitName,
        secondaryUnitFactor = local?.secondaryUnitFactor,
        priceTiers = local.tiers(),
        photoUrl = local?.photoUrl,
        baseUnitId = baseUnitId.ifBlank { null },
        catalogDiscountType = local?.catalogDiscountType,
        catalogDiscountValue = local?.catalogDiscountValue,
        avgCost = avgCostDecimal,
        outletId = outletId.takeIf(String::isNotBlank),
        version = version,
        lowStock = lowStock,
    )
}

internal fun LocalProductEntity.toProductStock(): ProductStock {
    val retail = priceRetail.toBigDecimal()
    return ProductStock(
        productId = serverId.orEmpty(),
        sku = sku.orEmpty(),
        productName = name,
        categoryName = categoryName.orEmpty(),
        unitName = unitName ?: baseUnitSymbol.orEmpty(),
        quantity = stock.toBigDecimal(),
        minStock = minimumStock.toBigDecimal(),
        priceBuy = BigDecimal.ZERO,
        priceRetail = retail,
        priceContractor = priceContractor.toBigDecimal(),
        discount = catalogUnitDiscount(catalogDiscountType, catalogDiscountValue, retail),
        isActive = isActive,
        secondaryUnitId = secondaryUnitServerId,
        secondaryUnitName = secondaryUnitName,
        secondaryUnitFactor = secondaryUnitFactor,
        priceTiers = tiers(),
        photoUrl = photoUrl,
        baseUnitId = unitServerId,
        catalogDiscountType = catalogDiscountType,
        catalogDiscountValue = catalogDiscountValue,
        avgCost = null,
    )
}

internal fun CategoryDataDto.toDomain(): ProductCategory = ProductCategory(
    id = id,
    name = name,
    createdAt = createdAt,
    isActive = isActive,
    productCount = productCount,
)

internal fun UnitDataDto.toDomain(): ProductUnit = ProductUnit(
    id = id,
    name = name,
    symbol = symbol,
    createdAt = createdAt,
    isActive = isActive,
    productCount = productCount,
)

internal fun ProductPriceTierDto.toDomain(): ProductPriceTier = ProductPriceTier(
    id = id,
    minQty = minQty,
    unitPrice = BigDecimal.valueOf(unitPrice),
)

internal fun ProductDataDto.toDomain(): Product {
    val retail = BigDecimal.valueOf(priceRetail)
    val discountValue = catalogDiscountValue?.toBigDecimalOrNull()
    return Product(
        id = id,
        categoryId = categoryId,
        baseUnitId = baseUnitId,
        sku = sku,
        name = name,
        priceBuy = BigDecimal.ZERO,
        priceRetail = retail,
        priceContractor = BigDecimal.valueOf(priceContractor),
        discount = catalogUnitDiscount(catalogDiscountType, discountValue, retail),
        minStock = minStock,
        photoUrl = photoUrl,
        isActive = isActive,
        secondaryUnitId = secondaryUnitId,
        secondaryUnitFactor = secondaryUnitFactor?.toBigDecimalOrNull(),
        priceTiers = priceTiers.map { it.toDomain() },
        catalogDiscountType = catalogDiscountType,
        catalogDiscountValue = discountValue,
    )
}

internal fun StockAdjustmentV1Dto.toDomain(): StockAdjustment {
    val diff = qtyAfter.subtract(qtyBefore)
    val label = when (adjustmentType.uppercase()) {
        "OPNAME" -> "Opname"
        "CORRECTION" -> "Koreksi"
        "DAMAGE" -> "Rusak/Retur"
        "OPENING_BALANCE" -> "Saldo Awal"
        else -> adjustmentType
    }
    return StockAdjustment(
        id = id,
        productId = productId,
        sku = sku,
        productName = productName,
        categoryName = "",
        unitName = baseUnitSymbol,
        adjustmentType = adjustmentType,
        adjustmentTypeLabel = label,
        qtyBefore = qtyBefore,
        qtyAfter = qtyAfter,
        difference = diff,
        reason = notes,
        userId = createdByName.ifBlank { createdBy },
        source = source,
        occurredOn = occurredOn,
        createdAt = createdAt,
        adjustmentNumber = adjustmentNumber.takeIf(String::isNotBlank),
        unitCost = unitCost?.let(BigDecimal::valueOf),
        createdByName = createdByName.takeIf(String::isNotBlank),
    )
}

internal fun StockCardV1Dto.toDomain(
    page: Int,
    limit: Int,
    total: Long?,
    totalPages: Int?,
): StockCard {
    val mappedMovements = movements.map { m ->
        val qtyIn = if (m.qtyChange > BigDecimal.ZERO) m.qtyChange else BigDecimal.ZERO
        val qtyOut = if (m.qtyChange < BigDecimal.ZERO) m.qtyChange.abs() else BigDecimal.ZERO
        val balanceBefore = m.qtyAfter.subtract(m.qtyChange)
        StockMovement(
            id = m.id,
            productId = productId,
            sku = sku,
            productName = productName,
            unitName = baseUnitSymbol,
            type = m.movementType,
            balanceBefore = balanceBefore,
            qtyIn = qtyIn,
            qtyOut = qtyOut,
            balanceAfter = m.qtyAfter,
            referenceType = m.sourceType,
            referenceNumber = m.documentNumber?.takeIf(String::isNotBlank),
            occurredAt = m.occurredAt,
            unitCost = m.unitCost?.let(BigDecimal::valueOf),
            avgCostAfter = m.avgCostAfter?.let(BigDecimal::valueOf),
            notes = m.notes.takeIf(String::isNotBlank),
            createdByName = m.createdByName.takeIf(String::isNotBlank),
        )
    }
    return StockCard(
        data = mappedMovements,
        total = total ?: mappedMovements.size.toLong(),
        page = page,
        limit = limit,
        totalPages = totalPages?.coerceAtLeast(1) ?: 1,
        currentStock = currentStock,
        ledgerBalance = ledgerBalance,
        reconciled = reconciled,
        avgCost = avgCost?.let(BigDecimal::valueOf),
        version = version,
        outletId = outletId.takeIf(String::isNotBlank),
    )
}
