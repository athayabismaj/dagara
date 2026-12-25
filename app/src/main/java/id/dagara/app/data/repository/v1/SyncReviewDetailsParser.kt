package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.v1.OwnerSyncReviewV1Dto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SyncReviewPriceDiffLine(
    val label: String,
    val clientValue: String,
    val serverValue: String,
)

data class SyncReviewPayloadSummaryLine(
    val label: String,
    val value: String,
)

data class SyncReviewParsedSummary(
    val reasonLabel: String,
    val explanation: String?,
    val payloadSummary: List<SyncReviewPayloadSummaryLine>,
    val priceDiffs: List<SyncReviewPriceDiffLine>,
    val canAcceptClientValues: Boolean,
    val canAcceptAdjustedTime: Boolean,
    /** Nilai rupiah utama data ini, untuk konfirmasi keputusan pemilik. */
    val amountText: String? = null,
)

internal object SyncReviewDetailsParser {
    private val CLIENT_VALUE_REASONS = setOf(
        "OFFLINE_PRICE_CONFLICT",
        "OFFLINE_UNIT_CONFLICT",
        "OFFLINE_TAX_CONFLICT",
        "OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED",
        "PRICE_CHANGED_WHILE_OFFLINE",
        "UNIT_PRICE_MISMATCH",
        "TAX_CHANGED_WHILE_OFFLINE",
        "DISCOUNT_CONFLICT",
        "OFFLINE_PRICE_MISMATCH",
        "MANUAL_DISCOUNT_CONFLICT",
    )

    private val TIME_ADJUST_REASONS = setOf(
        "OFFLINE_TIME_IN_FUTURE",
        "OFFLINE_TIME_BEFORE_SESSION",
        "OFFLINE_AFTER_SESSION_CLOSED",
        "OFFLINE_SESSION_TOO_OLD",
        "RECEIPT_DATE_MISMATCH",
        "SESSION_NUMBER_DATE_MISMATCH",
        "CLOCK_DRIFT",
        "CLOCK_SKEW",
        "OCCURRED_AT_IN_FUTURE",
        "OCCURRED_AT_TOO_OLD",
        "SESSION_CLOSED",
        "TIMESTAMP_OUT_OF_RANGE",
    )

    fun parse(
        dto: OwnerSyncReviewV1Dto,
        zoneId: ZoneId = ZoneId.of("Asia/Jakarta"),
    ): SyncReviewParsedSummary {
        val code = dto.reasonCode.trim().uppercase()
        val details = dto.details
        val payload = dto.payload

        val deactivatedAtFormatted = details?.str("deactivatedAt")?.let { formatTimestamp(it, zoneId) }
        val baseExplanation = details?.str("message") ?: details?.str("reason")
        val explanation = when {
            code == "TERMINAL_INACTIVE" && deactivatedAtFormatted != null && baseExplanation.isNullOrBlank() ->
                "Dinonaktifkan pada $deactivatedAtFormatted"
            else -> baseExplanation
        }
        val reasonLabel = when (code) {
            "TERMINAL_INACTIVE" -> "Terminal dinonaktifkan"
            "OFFLINE_STOCK_INSUFFICIENT", "INSUFFICIENT_STOCK", "OUT_OF_STOCK", "STOCK_INSUFFICIENT" ->
                "Stok tidak mencukupi saat sinkronisasi"
            "OFFLINE_PRICE_CONFLICT", "OFFLINE_UNIT_CONFLICT", "PRICE_CHANGED_WHILE_OFFLINE", "OFFLINE_PRICE_MISMATCH", "UNIT_PRICE_MISMATCH" ->
                "Perbedaan harga atau satuan produk offline"
            "OFFLINE_TAX_CONFLICT", "TAX_CHANGED_WHILE_OFFLINE" ->
                "Perubahan pajak saat perangkat offline"
            "OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED", "DISCOUNT_CONFLICT", "MANUAL_DISCOUNT_CONFLICT" ->
                "Konflik diskon manual offline"
            "OFFLINE_TIME_IN_FUTURE", "OFFLINE_TIME_BEFORE_SESSION", "OFFLINE_SESSION_TOO_OLD", "RECEIPT_DATE_MISMATCH", "SESSION_NUMBER_DATE_MISMATCH",
            "CLOCK_DRIFT", "CLOCK_SKEW", "OCCURRED_AT_IN_FUTURE", "OCCURRED_AT_TOO_OLD", "TIMESTAMP_OUT_OF_RANGE" ->
                "Waktu transaksi tidak sesuai waktu server"
            "OFFLINE_AFTER_SESSION_CLOSED", "SESSION_CLOSED" ->
                "Sesi kasir sudah ditutup di server"
            "CREDIT_LIMIT_EXCEEDED_OFFLINE" -> "Transaksi piutang melewati batas kredit"
            else -> dto.reasonCode.ifBlank { "Perlu peninjauan" }
        }

        val priceDiffs = extractPriceDiffs(details)
        val basePayloadSummary = extractPayloadSummary(dto.kind, payload)
        val payloadSummary = if (deactivatedAtFormatted != null) {
            listOf(SyncReviewPayloadSummaryLine("Waktu dinonaktifkan", deactivatedAtFormatted)) + basePayloadSummary
        } else {
            basePayloadSummary
        }

        val acceptClientByCode = code in CLIENT_VALUE_REASONS || priceDiffs.isNotEmpty()
        val acceptTimeByCode = code in TIME_ADJUST_REASONS ||
            details?.get("adjustedAt") != null

        return SyncReviewParsedSummary(
            reasonLabel = reasonLabel,
            explanation = explanation,
            payloadSummary = payloadSummary,
            priceDiffs = priceDiffs,
            canAcceptClientValues = dto.status.equals("PENDING", ignoreCase = true) && acceptClientByCode,
            canAcceptAdjustedTime = dto.status.equals("PENDING", ignoreCase = true) && acceptTimeByCode,
            amountText = payload?.let(::mainAmount)?.let(::formatRupiahPlain),
        )
    }

    private fun mainAmount(payload: JsonObject): Long? =
        (payload["totals"] as? JsonObject)?.long("total")
            ?: payload.long("amount")
            ?: payload.long("closingCash")
            ?: payload.long("openingCash")

    private fun extractPayloadSummary(kind: String, payload: JsonObject?): List<SyncReviewPayloadSummaryLine> {
        if (payload == null) return emptyList()
        return buildList {
            payload.str("receiptNumber")?.let { add(SyncReviewPayloadSummaryLine("No. Struk", it)) }
            payload.str("occurredAt")?.let { add(SyncReviewPayloadSummaryLine("Waktu", it)) }
            payload.str("openedAt")?.let { add(SyncReviewPayloadSummaryLine("Waktu buka", it)) }
            payload.str("closedAt")?.let { add(SyncReviewPayloadSummaryLine("Waktu tutup", it)) }
            payload.long("amount")?.let { add(SyncReviewPayloadSummaryLine("Nominal", formatRupiahPlain(it))) }
            payload.long("openingCash")?.let { add(SyncReviewPayloadSummaryLine("Kas awal", formatRupiahPlain(it))) }
            payload.long("closingCash")?.let { add(SyncReviewPayloadSummaryLine("Kas fisik", formatRupiahPlain(it))) }
            val totals = payload["totals"] as? JsonObject
            totals?.long("total")?.let { add(SyncReviewPayloadSummaryLine("Total", formatRupiahPlain(it))) }
            val items = payload["items"] as? JsonArray
            if (items != null && items.isNotEmpty()) {
                add(SyncReviewPayloadSummaryLine("Jumlah item", "${items.size} baris"))
            }
            payload.str("category")?.let { add(SyncReviewPayloadSummaryLine("Kategori", it)) }
            payload.str("description")?.let { add(SyncReviewPayloadSummaryLine("Keterangan", it)) }
            payload.str("notes")?.let { add(SyncReviewPayloadSummaryLine("Catatan", it)) }
            payload.str("note")?.let { add(SyncReviewPayloadSummaryLine("Catatan", it)) }
        }
    }

    private fun extractPriceDiffs(details: JsonObject?): List<SyncReviewPriceDiffLine> {
        if (details == null) return emptyList()
        val array = (details["priceDiffs"] as? JsonArray)
            ?: (details["priceDifferences"] as? JsonArray)
            ?: (details["itemConflicts"] as? JsonArray)
            ?: (details["diffs"] as? JsonArray)
            ?: (details["conflicts"] as? JsonArray)
            ?: (details["items"] as? JsonArray)
            ?: return emptyList()

        return array.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = obj.str("productName") ?: obj.str("sku") ?: obj.str("name") ?: "Item"
            val clientPrice = obj.long("clientUnitPrice")
                ?: obj.long("clientPrice")
                ?: obj.long("submittedPrice")
                ?: obj.long("clientGrossAmount")
                ?: obj.long("clientSubtotal")
            val serverPrice = obj.long("serverUnitPrice")
                ?: obj.long("serverPrice")
                ?: obj.long("catalogPrice")
                ?: obj.long("serverGrossAmount")
                ?: obj.long("serverSubtotal")
            if (clientPrice == null && serverPrice == null) return@mapNotNull null
            SyncReviewPriceDiffLine(
                label = name,
                clientValue = clientPrice?.let(::formatRupiahPlain) ?: "-",
                serverValue = serverPrice?.let(::formatRupiahPlain) ?: "-",
            )
        }
    }

    private val TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))

    private fun formatTimestamp(isoString: String, zoneId: ZoneId): String =
        runCatching {
            Instant.parse(isoString.trim()).atZone(zoneId).format(TIMESTAMP_FORMATTER)
        }.getOrElse { isoString }

    private fun formatRupiahPlain(value: Long): String {
        return "Rp %,d".format(java.util.Locale.forLanguageTag("id-ID"), value).replace(',', '.')
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonElement)?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }
}
