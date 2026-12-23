package id.dagara.app.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

@Serializable
data class DocumentSettingsResponseDto(
    val invoiceTerms: List<String>? = null,
    val invoiceFooter: String? = null,
    val fleetOptions: List<String>? = null,
    val driverInstructions: List<String>? = null,
    val updatedAt: String? = null,
)

@Serializable
data class UpdateDocumentSettingsRequestDto(
    val invoiceTerms: List<String>,
    val invoiceFooter: String?,
    val fleetOptions: List<String>,
    val driverInstructions: List<String>,
) {
    /**
     * Bangun [JsonObject] eksplisit agar keempat field wajib selalu terkirim,
     * termasuk `"invoiceFooter": null` meskipun `NetworkModule.NETWORK_JSON`
     * memakai `explicitNulls = false`.
     */
    fun toExplicitJsonObject(): JsonObject = buildJsonObject {
        put("invoiceTerms", JsonArray(invoiceTerms.map(::JsonPrimitive)))
        put("invoiceFooter", invoiceFooter?.let(::JsonPrimitive) ?: JsonNull)
        put("fleetOptions", JsonArray(fleetOptions.map(::JsonPrimitive)))
        put("driverInstructions", JsonArray(driverInstructions.map(::JsonPrimitive)))
    }
}
