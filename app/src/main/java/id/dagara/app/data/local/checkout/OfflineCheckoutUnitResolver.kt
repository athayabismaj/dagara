package id.dagara.app.data.local.checkout

import java.math.BigDecimal

fun normalizeExactDecimal(value: BigDecimal): BigDecimal {
    return if (value.compareTo(BigDecimal.ZERO) == 0) {
        BigDecimal.ZERO
    } else {
        value.stripTrailingZeros()
    }
}

fun exceedsMaxBaseQuantityScale(baseQuantity: BigDecimal): Boolean {
    return normalizeExactDecimal(baseQuantity).scale() > 2
}

/** Server menghitung stok dan harga paling banyak dua angka di belakang koma, jadi isi satuan kedua juga. */
const val MAX_UNIT_FACTOR_DECIMALS = 2

fun hasTooPreciseUnitFactor(factor: BigDecimal): Boolean = exceedsMaxBaseQuantityScale(factor)

/** Produk lama yang isi satuan keduanya terlalu rinci: tetap bisa dijual dalam satuan dasar sampai pemilik membetulkannya. */
internal fun secondUnitNotSellable(productName: String): String =
    "Satuan kedua $productName belum bisa dipakai karena isinya lebih dari $MAX_UNIT_FACTOR_DECIMALS angka di belakang koma. " +
        "Jual dalam satuan dasar, dan minta pemilik membetulkan isinya di Edit produk."

sealed interface OfflineItemUnitResolution {
    data class Success(
        val unitServerId: String?,
        val baseQuantity: BigDecimal,
        val conversionFactor: BigDecimal
    ) : OfflineItemUnitResolution

    data class Error(val reason: String) : OfflineItemUnitResolution
}

/**
 * Resolves the authoritative sold unitId, exact unrounded baseQuantity, and conversion factor
 * for an offline checkout item, enforcing the backend rule of at most 2 decimal places for
 * secondary unit conversions.
 */
fun resolveOfflineCheckoutItemUnit(
    productName: String,
    quantity: BigDecimal,
    isSecondaryUnit: Boolean,
    cartBaseUnitId: String?,
    cartSecondaryUnitId: String?,
    cartSecondaryUnitFactor: BigDecimal?,
    cachedBaseUnitId: String?,
    cachedSecondaryUnitId: String?,
    cachedSecondaryUnitFactor: BigDecimal?
): OfflineItemUnitResolution {
    if (quantity.signum() <= 0) {
        return OfflineItemUnitResolution.Error("Jumlah $productName belum benar.")
    }

    if (isSecondaryUnit) {
        val factor = cartSecondaryUnitFactor?.takeIf { it > BigDecimal.ZERO }
            ?: cachedSecondaryUnitFactor?.takeIf { it > BigDecimal.ZERO }
            ?: return OfflineItemUnitResolution.Error(
                "Isi satuan kedua $productName belum ada. Muat ulang daftar produk saat ada internet."
            )
        val unitId = cartSecondaryUnitId?.trim()?.takeIf(String::isNotBlank)
            ?: cachedSecondaryUnitId?.trim()?.takeIf(String::isNotBlank)
            ?: return OfflineItemUnitResolution.Error(
                "Data satuan kedua $productName belum lengkap. Muat ulang daftar produk saat ada internet."
            )
        val baseQuantity = normalizeExactDecimal(quantity.multiply(factor))
        if (exceedsMaxBaseQuantityScale(baseQuantity)) {
            if (hasTooPreciseUnitFactor(factor)) return OfflineItemUnitResolution.Error(secondUnitNotSellable(productName))
            return OfflineItemUnitResolution.Error(
                "Jumlah $productName (${baseQuantity.toPlainString()}) paling banyak 2 angka di belakang koma. Ubah jumlahnya."
            )
        }
        return OfflineItemUnitResolution.Success(
            unitServerId = unitId,
            baseQuantity = baseQuantity,
            conversionFactor = normalizeExactDecimal(factor)
        )
    }

    val baseUnitId = cartBaseUnitId?.trim()?.takeIf(String::isNotBlank)
        ?: cachedBaseUnitId?.trim()?.takeIf(String::isNotBlank)
    return OfflineItemUnitResolution.Success(
        unitServerId = baseUnitId,
        baseQuantity = normalizeExactDecimal(quantity),
        conversionFactor = BigDecimal.ONE
    )
}
