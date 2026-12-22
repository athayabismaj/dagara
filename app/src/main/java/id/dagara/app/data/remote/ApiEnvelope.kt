package id.dagara.app.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ApiEnvelope<T>(
    val data: T? = null,
    val meta: JsonObject? = null,
) {
    fun paginationMeta(json: Json = DEFAULT_ENVELOPE_JSON): PaginationMetaDto? {
        val rawMeta = meta ?: return null
        return runCatching { json.decodeFromJsonElement<PaginationMetaDto>(rawMeta) }.getOrNull()
    }

    fun isIdempotentReplay(): Boolean {
        return meta?.get("idempotentReplay")?.jsonPrimitive?.booleanOrNull == true
    }

    companion object {
        val DEFAULT_ENVELOPE_JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}

@Serializable
data class HistorySummaryMetaDto(
    val totalAmount: Long = 0L,
    val transactionCount: Long = 0L,
    val voidedCount: Long = 0L,
    val unpaidAmount: Long = 0L,
    val unpaidCount: Long = 0L,
)

@Serializable
data class DailyTotalMetaDto(
    val date: String = "",
    val totalAmount: Long = 0L,
    val transactionCount: Long = 0L,
    val voidedCount: Long = 0L,
)

@Serializable
data class PaginationMetaDto(
    val page: Int = 1,
    val limit: Int = 20,
    val total: Long = 0L,
    val totalPages: Int = 0,
    val serverTime: String? = null,
    val summary: HistorySummaryMetaDto? = null,
    val dailyTotals: List<DailyTotalMetaDto>? = null,
)

@Serializable
data class IdempotentMetaDto(
    val idempotentReplay: Boolean = false,
)

@Serializable
data class ApiErrorBody(
    val code: String = "",
    val message: String = "",
    val details: JsonObject? = null,
)

@Serializable
data class ApiErrorEnvelope(
    val error: ApiErrorBody? = null,
    val requestId: String? = null,
)
