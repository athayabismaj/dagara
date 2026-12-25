package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.v1.OwnerSyncReviewV1Dto
import id.dagara.app.data.remote.v1.ProductDataDto
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Server tidak menyimpan bahwa seorang pelanggan semula dibuat kasir sebagai kontraktor. Petunjuk
 * yang tersisa: pelanggannya dibuat offline (`customerRef.clientGeneratedId`) dan setiap baris yang
 * berselisih dibayar tepat dengan harga kontraktor produk itu.
 */
internal object ContractorOriginCheck {
    data class PaidLine(
        val productId: String,
        val unitId: String?,
        val quantity: BigDecimal,
        val paidAmount: Long,
        val serverAmount: Long,
    )

    /** Baris yang perlu dicocokkan; kosong bila tinjauan ini bukan soal harga pelanggan offline. */
    fun linesToCheck(review: OwnerSyncReviewV1Dto): List<PaidLine> {
        if (!review.kind.equals("CHECKOUT", ignoreCase = true) ||
            !review.status.equals("PENDING", ignoreCase = true) ||
            !review.reasonCode.trim().equals("OFFLINE_PRICE_CONFLICT", ignoreCase = true)
        ) {
            return emptyList()
        }
        val customerRef = review.payload?.get("customerRef") as? JsonObject ?: return emptyList()
        if (customerRef.text("clientGeneratedId") == null) return emptyList()
        val diffs = review.details?.get("diffs") as? JsonArray ?: return emptyList()
        val lines = diffs.map { (it as? JsonObject)?.toPaidLine() ?: return emptyList() }
        return lines.takeIf { all -> all.any { it.paidAmount != it.serverAmount } }.orEmpty()
    }

    fun isContractorPrice(line: PaidLine, product: ProductDataDto): Boolean {
        if (product.priceContractor <= 0L) return false
        val unitFactor = when (line.unitId) {
            null, product.baseUnitId -> BigDecimal.ONE
            product.secondaryUnitId -> product.secondaryUnitFactor?.toBigDecimalOrNull() ?: return false
            else -> return false
        }
        val expected = BigDecimal.valueOf(product.priceContractor)
            .multiply(unitFactor)
            .multiply(line.quantity)
            .setScale(0, RoundingMode.HALF_UP)
        return expected.compareTo(BigDecimal.valueOf(line.paidAmount)) == 0
    }

    private fun JsonObject.toPaidLine(): PaidLine? {
        return PaidLine(
            productId = text("productId") ?: return null,
            unitId = text("unitId"),
            quantity = text("quantity")?.toBigDecimalOrNull() ?: return null,
            paidAmount = text("clientGrossAmount")?.toLongOrNull() ?: return null,
            serverAmount = text("serverGrossAmount")?.toLongOrNull() ?: return null,
        )
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
}
