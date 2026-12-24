package id.dagara.app.data.remote.v1

import id.dagara.app.data.model.ProductContent
import id.dagara.app.data.model.ProductCostChange
import java.math.BigDecimal
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Isi `POST /inventory/products` dan `PUT /inventory/products/{id}`; `JsonObject` supaya `null` ikut terkirim. */
object ProductWriteBody {
    /** [initialUnitCost] 0 = harga beli belum diketahui; tidak dikirim. */
    fun create(content: ProductContent, initialUnitCost: Long): JsonObject = buildJsonObject {
        putContent(content)
        if (initialUnitCost > 0L) put("initialUnitCost", initialUnitCost)
    }

    /** [cost] hanya diisi bila harga beli diubah; tanpa itu server tidak menyentuhnya. */
    fun update(content: ProductContent, expectedUpdatedAt: String, cost: ProductCostChange?): JsonObject = buildJsonObject {
        put("expectedUpdatedAt", expectedUpdatedAt)
        putContent(content)
        if (cost != null) {
            putJsonObject("cost") {
                put("newUnitCost", cost.newUnitCost)
                put("expectedUnitCost", cost.expectedUnitCost)
                put("notes", cost.reason)
            }
        }
    }

    private fun JsonObjectBuilder.putContent(content: ProductContent) {
        put("name", content.name)
        if (content.sku.isNotBlank()) put("sku", content.sku)
        put("categoryId", content.categoryId)
        put("baseUnitId", content.baseUnitId)
        put("priceRetail", content.priceRetail)
        put("priceContractor", content.priceContractor ?: 0L)
        put("catalogDiscountType", content.discount?.type?.let(::JsonPrimitive) ?: JsonNull)
        put("catalogDiscountValue", content.discount?.value?.plain()?.let(::JsonPrimitive) ?: JsonNull)
        put("minStock", content.minStock.plain())
        put("secondaryUnitId", content.secondaryUnit?.unitId?.let(::JsonPrimitive) ?: JsonNull)
        put("secondaryUnitFactor", content.secondaryUnit?.factor?.plain()?.let(::JsonPrimitive) ?: JsonNull)
    }

    private fun BigDecimal.plain(): String = if (signum() == 0) "0" else stripTrailingZeros().toPlainString()
}
