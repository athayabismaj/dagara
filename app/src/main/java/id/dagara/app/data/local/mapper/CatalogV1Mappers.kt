package id.dagara.app.data.local.mapper

import id.dagara.app.data.local.entity.LocalCategoryEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.LocalUnitEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.v1.CategoryDataDto
import id.dagara.app.data.remote.v1.CustomerDataDto
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.ProductPriceTierDto
import id.dagara.app.data.remote.v1.StockLevelCashierDto
import id.dagara.app.data.remote.v1.UnitDataDto
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/*
 * Pemetaan katalog Go `/api/v1` → Room (v13). Baris lokal yang sudah ada mempertahankan
 * localId/clientGeneratedId (dirujuk transaksi offline) dan stok terakhir (stok datang dari
 * `/inventory/stock`, bukan dari daftar produk). Item nonaktif disimpan sebagai `isActive=false`.
 * Harga backend = rupiah bulat; disimpan sebagai ScaledDecimal2 tanpa pecahan.
 */

@Serializable
data class StoredPriceTier(val minQty: String, val unitPrice: Long)

private val tierJson = Json { ignoreUnknownKeys = true }

fun encodePriceTiers(tiers: List<ProductPriceTierDto>): String? {
    if (tiers.isEmpty()) return null
    val stored = tiers.map { StoredPriceTier(it.minQty.setScale(2, RoundingMode.HALF_UP).toPlainString(), it.unitPrice) }
    return tierJson.encodeToString(ListSerializer(StoredPriceTier.serializer()), stored)
}

fun decodePriceTiers(raw: String?): List<StoredPriceTier> {
    val trimmed = raw?.trim()?.takeIf(String::isNotEmpty) ?: return emptyList()
    return runCatching { tierJson.decodeFromString(ListSerializer(StoredPriceTier.serializer()), trimmed) }
        .getOrDefault(emptyList())
}

fun normalizeDiscountType(raw: String?): String? = when (raw?.trim()?.uppercase(Locale.ROOT)) {
    "PERCENTAGE" -> "PERCENTAGE"
    "FIXED_AMOUNT" -> "FIXED_AMOUNT"
    else -> null
}

private fun String?.blankToNull(): String? = this?.trim()?.takeIf(String::isNotEmpty)

internal fun BigDecimal.toScaled2(): ScaledDecimal2 =
    ScaledDecimal2.ofExact(setScale(2, RoundingMode.HALF_UP))

fun ProductDataDto.toLocalProductEntity(existing: LocalProductEntity?, now: Long): LocalProductEntity {
    val discountType = normalizeDiscountType(catalogDiscountType)
    val discountValue = catalogDiscountValue.blankToNull()?.toBigDecimalOrNull()
        ?.takeIf { discountType != null && it.signum() > 0 }
    val secondaryId = secondaryUnitId.blankToNull()
    val base = existing ?: LocalProductEntity(
        serverId = id,
        clientGeneratedId = "server-product-$id",
        name = name,
    )
    return base.copy(
        serverId = id,
        name = name,
        sku = sku.blankToNull(),
        barcode = base.barcode ?: sku.blankToNull(),
        categoryServerId = categoryId.blankToNull(),
        categoryName = categoryName.blankToNull(),
        unitServerId = baseUnitId.blankToNull(),
        unitName = baseUnitName.blankToNull() ?: baseUnitSymbol.blankToNull(),
        baseUnitSymbol = baseUnitSymbol.blankToNull(),
        secondaryUnitServerId = secondaryId,
        secondaryUnitName = if (secondaryId != null) secondaryUnitName.blankToNull() ?: secondaryUnitSymbol.blankToNull() else null,
        secondaryUnitSymbol = if (secondaryId != null) secondaryUnitSymbol.blankToNull() else null,
        secondaryUnitFactor = if (secondaryId != null) secondaryUnitFactor.blankToNull()?.toBigDecimalOrNull() else null,
        priceSell = ScaledDecimal2.ofWhole(priceRetail),
        priceRetail = ScaledDecimal2.ofWhole(priceRetail),
        priceContractor = ScaledDecimal2.ofWhole(priceContractor),
        // Kolom lama `discount` = diskon nominal per satuan dasar (dipakai alur offline lama).
        discount = if (discountType == "FIXED_AMOUNT" && discountValue != null) discountValue.toScaled2() else ScaledDecimal2.ZERO,
        catalogDiscountType = if (discountValue != null) discountType else null,
        catalogDiscountValue = discountValue,
        priceTiersJson = encodePriceTiers(priceTiers),
        minimumStock = minStock.toScaled2(),
        photoUrl = photoUrl.blankToNull(),
        photoFilename = photoUrl.blankToNull() ?: base.photoFilename,
        isActive = isActive,
        syncStatus = SyncStatus.SYNCED,
        remoteCreatedAt = createdAt.blankToNull() ?: base.remoteCreatedAt,
        remoteUpdatedAt = updatedAt.blankToNull(),
        updatedAt = now,
        deletedAt = null,
    )
}

fun CategoryDataDto.toLocalCategoryEntity(existing: LocalCategoryEntity?, now: Long): LocalCategoryEntity {
    val base = existing ?: LocalCategoryEntity(serverId = id, clientGeneratedId = "server-category-$id", name = name)
    return base.copy(
        serverId = id,
        name = name,
        isActive = isActive,
        syncStatus = SyncStatus.SYNCED,
        remoteCreatedAt = createdAt.blankToNull() ?: base.remoteCreatedAt,
        remoteUpdatedAt = updatedAt.blankToNull(),
        updatedAt = now,
        deletedAt = null,
    )
}

fun UnitDataDto.toLocalUnitEntity(existing: LocalUnitEntity?, now: Long): LocalUnitEntity {
    val base = existing ?: LocalUnitEntity(serverId = id, clientGeneratedId = "server-unit-$id", name = name, symbol = symbol)
    return base.copy(
        serverId = id,
        name = name,
        symbol = symbol.ifBlank { name },
        isActive = isActive,
        syncStatus = SyncStatus.SYNCED,
        remoteCreatedAt = createdAt.blankToNull() ?: base.remoteCreatedAt,
        remoteUpdatedAt = updatedAt.blankToNull(),
        updatedAt = now,
        deletedAt = null,
    )
}

fun CustomerDataDto.toLocalCustomerEntity(existing: LocalCustomerEntity?, now: Long): LocalCustomerEntity {
    val base = existing ?: LocalCustomerEntity(serverId = id, clientGeneratedId = "server-customer-$id", name = name)
    return base.copy(
        serverId = id,
        code = code.blankToNull(),
        name = name,
        phone = phone.blankToNull(),
        address = address.blankToNull(),
        isContractor = isContractor,
        creditAllowed = creditLimit > 0,
        creditLimit = ScaledDecimal2.ofWhole(creditLimit),
        paymentTermDays = paymentTermDays,
        outstandingAmount = ScaledDecimal2.ofWhole(outstandingAmount),
        isActive = isActive,
        syncStatus = SyncStatus.SYNCED,
        remoteCreatedAt = createdAt.blankToNull() ?: base.remoteCreatedAt,
        remoteUpdatedAt = updatedAt.blankToNull(),
        updatedAt = now,
        deletedAt = null,
    )
}

/**
 * Pemetaan delta `/api/v1/inventory/stock` → Room. Harga beli hanya disimpan bila [storesCost], yaitu saat pemilik yang
 * masuk; selain itu [LocalProductEntity.priceBuy] yang ada dipertahankan (atau 0 untuk entri baru).
 */
fun StockLevelCashierDto.toLocalProductEntity(
    existing: LocalProductEntity?,
    now: Long,
    storesCost: Boolean = false,
): LocalProductEntity {
    val cost = avgCost?.takeIf { storesCost }?.let(ScaledDecimal2::ofWhole)
    val resolvedStockUpdatedAt = updatedAt.blankToNull() ?: existing?.stockUpdatedAt
    if (existing != null) {
        return existing.copy(
            stock = quantity.toScaled2(),
            minimumStock = minStock.toScaled2(),
            priceBuy = cost ?: existing.priceBuy,
            priceSell = ScaledDecimal2.ofWhole(priceRetail),
            priceRetail = ScaledDecimal2.ofWhole(priceRetail),
            priceContractor = ScaledDecimal2.ofWhole(priceContractor),
            isActive = isActive,
            stockUpdatedAt = resolvedStockUpdatedAt,
            syncStatus = SyncStatus.SYNCED,
            updatedAt = now,
            deletedAt = null,
        )
    }
    return LocalProductEntity(
        serverId = productId,
        clientGeneratedId = "server-product-$productId",
        name = productName.ifBlank { sku.ifBlank { productId } },
        sku = sku.blankToNull(),
        barcode = sku.blankToNull(),
        categoryServerId = categoryId.blankToNull(),
        categoryName = categoryName.blankToNull(),
        unitServerId = baseUnitId.blankToNull(),
        unitName = baseUnitName.blankToNull() ?: baseUnitSymbol.blankToNull(),
        baseUnitSymbol = baseUnitSymbol.blankToNull(),
        priceSell = ScaledDecimal2.ofWhole(priceRetail),
        priceBuy = cost ?: ScaledDecimal2.ZERO,
        priceRetail = ScaledDecimal2.ofWhole(priceRetail),
        priceContractor = ScaledDecimal2.ofWhole(priceContractor),
        stock = quantity.toScaled2(),
        minimumStock = minStock.toScaled2(),
        isActive = isActive,
        syncStatus = SyncStatus.SYNCED,
        stockUpdatedAt = resolvedStockUpdatedAt,
        createdAt = now,
        updatedAt = now,
    )
}
