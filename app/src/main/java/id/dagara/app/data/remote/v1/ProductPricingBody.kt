package id.dagara.app.data.remote.v1

import id.dagara.app.data.model.ProductPricingUpdate
import java.math.BigDecimal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Isi `PUT /inventory/products/{id}/pricing`. Disusun sebagai [JsonObject], bukan kelas serializable, karena
 * `NetworkModule.NETWORK_JSON` membuang `null` (`explicitNulls = false`) sedangkan di sini `null` berarti "hapus".
 */
object ProductPricingBody {
    /** Isi tanpa kunci; juga dipakai untuk mengenali apakah isian berubah sejak pengiriman sebelumnya. */
    fun content(update: ProductPricingUpdate): JsonObject = buildJsonObject {
        val pricing = update.pricing
        put("expectedUpdatedAt", update.expectedUpdatedAt)
        put("priceRetail", pricing.retail)
        put("priceContractor", pricing.contractor?.let(::JsonPrimitive) ?: JsonNull)
        put("catalogDiscountType", pricing.discount?.type?.let(::JsonPrimitive) ?: JsonNull)
        put("catalogDiscountValue", pricing.discount?.value?.plain()?.let(::JsonPrimitive) ?: JsonNull)
        put(
            "priceTiers",
            JsonArray(
                pricing.tiers.map { tier ->
                    buildJsonObject {
                        put("minQty", tier.minQty.plain())
                        put("unitPrice", tier.unitPrice)
                    }
                },
            ),
        )
        update.cost?.let { cost ->
            putJsonObject("cost") {
                put("newUnitCost", cost.newUnitCost)
                put("expectedUnitCost", cost.expectedUnitCost)
                put("notes", cost.reason)
            }
        }
    }

    fun withKey(content: JsonObject, idempotencyKey: String): JsonObject =
        JsonObject(mapOf("idempotencyKey" to JsonPrimitive(idempotencyKey)) + content)

    private fun BigDecimal.plain(): String = stripTrailingZeros().toPlainString()
}
