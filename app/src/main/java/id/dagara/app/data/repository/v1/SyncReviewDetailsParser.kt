package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.v1.OfflineSaleSummaryV1Dto
import id.dagara.app.data.remote.v1.OwnerSyncReviewV1Dto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Mengubah tinjauan mentah menjadi isi yang siap dibaca pemilik. Bentuk `details` mengikuti server, bukan tebakan. */
internal object SyncReviewDetailsParser {
    private val CLIENT_VALUE_REASONS = setOf(
        "OFFLINE_PRICE_CONFLICT",
        "OFFLINE_UNIT_CONFLICT",
        "OFFLINE_TAX_CONFLICT",
        "OFFLINE_MANUAL_DISCOUNT_NOT_ALLOWED",
    )

    private val TIME_ADJUST_REASONS = setOf(
        "OFFLINE_TIME_IN_FUTURE",
        "OFFLINE_TIME_BEFORE_SESSION",
        "OFFLINE_AFTER_SESSION_CLOSED",
        "OFFLINE_SESSION_TOO_OLD",
        "RECEIPT_DATE_MISMATCH",
    )

    /** Sama dengan `syncClockSkew` server: HP yang maju sedikit masih memakai waktunya sendiri. */
    private val CLOCK_SKEW: Duration = Duration.ofMinutes(5)

    private val totalPairs = listOf(
        Triple("Subtotal", "clientGrossSubtotal", "serverGrossSubtotal"),
        Triple("Diskon", "clientDiscountTotal", "serverDiscountTotal"),
        Triple("Dasar pajak", "clientTaxableBase", "serverTaxableBase"),
        Triple("Pajak", "clientTaxAmount", "serverTaxAmount"),
        Triple("Pembulatan", "clientRoundingAmount", "serverRoundingAmount"),
        Triple("Dibayar", "clientPaidAmount", "serverPaidAmount"),
        Triple("Kembali", "clientChangeAmount", "serverChangeAmount"),
        Triple("Sisa tagihan", "clientRemainingAmount", "serverRemainingAmount"),
        Triple("Total nota", "clientTotal", "serverTotal"),
    )

    fun parse(
        dto: OwnerSyncReviewV1Dto,
        zoneId: ZoneId = ZoneId.of("Asia/Jakarta"),
    ): SyncReviewParsedSummary {
        val code = dto.reasonCode.trim()
        val kind = dto.kind.trim().uppercase(Locale.ROOT)
        val reason = SyncReviewReasons.of(code)
        val isPending = dto.status.equals("PENDING", ignoreCase = true)
        val sale = if (kind == "CHECKOUT") dto.saleSummary?.toSale(dto.payload) else null

        return SyncReviewParsedSummary(
            reasonLabel = reason.label,
            explanation = dto.details?.text("message"),
            payloadSummary = payloadSummary(dto.payload, dto.details, zoneId),
            priceDiffs = valueDiffs(dto.details, sale),
            canAcceptClientValues = isPending && code in CLIENT_VALUE_REASONS,
            canAcceptAdjustedTime = isPending && code in TIME_ADJUST_REASONS,
            amountText = mainAmount(sale, dto.payload)?.let(::rupiah),
            reason = reason,
            problems = SyncReviewProblems.describe(dto.details),
            recordedTime = recordedTime(kind, dto, zoneId),
            sale = sale,
            cashChange = cashChange(kind, sale, dto.payload),
        )
    }

    /**
     * Waktu asli dari HP dipertahankan server, kecuali tidak terbaca atau lebih maju dari saat kiriman diterima.
     * Omzet masuk ke tanggal ini, jadi pemilik harus melihatnya sebelum menerima.
     */
    private fun recordedTime(kind: String, dto: OwnerSyncReviewV1Dto, zoneId: ZoneId): SyncReviewRecordedTime? {
        val field = when (kind) {
            "CASH_SESSION_OPEN" -> "openedAt"
            "CASH_SESSION_CLOSE" -> "closedAt"
            else -> "occurredAt"
        }
        val rawPhoneTime = dto.payload?.text(field) ?: dto.saleSummary?.occurredAt?.trim()?.takeIf(String::isNotEmpty)
        val phoneTime = rawPhoneTime?.let(::parseInstant)
        val receivedAt = parseInstant(dto.createdAt)
        val usesPhoneTime = phoneTime != null && (receivedAt == null || phoneTime <= receivedAt.plus(CLOCK_SKEW))
        val used = (if (usesPhoneTime) phoneTime else receivedAt) ?: return null
        return SyncReviewRecordedTime(
            date = used.atZone(zoneId).toLocalDate(),
            text = formatTime(used, zoneId),
            replacedPhoneTime = phoneTime?.takeUnless { usesPhoneTime }?.let { formatTime(it, zoneId) },
            isServerReceiveTime = !usesPhoneTime,
        )
    }

    private fun cashChange(kind: String, sale: SyncReviewSale?, payload: JsonObject?): Long? = when (kind) {
        "CHECKOUT" -> sale?.cashIntoDrawer
        "CASH_EXPENSE" -> payload?.long("amount")?.let { -it }
        else -> null
    }

    private fun mainAmount(sale: SyncReviewSale?, payload: JsonObject?): Long? =
        (payload?.get("totals") as? JsonObject)?.long("total")
            ?: payload?.long("amount")
            ?: payload?.long("closingCash")
            ?: payload?.long("openingCash")
            ?: sale?.total?.takeIf { it > 0L }

    private fun payloadSummary(payload: JsonObject?, details: JsonObject?, zoneId: ZoneId): List<SyncReviewPayloadSummaryLine> {
        fun time(source: JsonObject?, key: String): String? =
            source?.text(key)?.let { raw -> parseInstant(raw)?.let { formatTime(it, zoneId) } ?: raw }

        fun money(key: String): String? = payload?.long(key)?.let(::rupiah)
        return listOf(
            "Waktu dinonaktifkan" to time(details, "deactivatedAt"),
            "No. nota" to payload?.text("receiptNumber"),
            "No. shift" to payload?.text("sessionNumber"),
            "Waktu di HP kasir" to time(payload, "occurredAt"),
            "Waktu buka" to time(payload, "openedAt"),
            "Waktu tutup" to time(payload, "closedAt"),
            "Nominal" to money("amount"),
            "Kas awal" to money("openingCash"),
            "Uang yang dihitung kasir" to money("closingCash"),
            "Total" to (payload?.get("totals") as? JsonObject)?.long("total")?.let(::rupiah),
            "Kategori" to payload?.text("category"),
            "Keterangan" to payload?.text("description"),
            "Catatan" to (payload?.text("notes") ?: payload?.text("note")),
        ).mapNotNull { (label, value) -> value?.let { SyncReviewPayloadSummaryLine(label, it) } }
    }

    private fun valueDiffs(details: JsonObject?, sale: SyncReviewSale?): List<SyncReviewPriceDiffLine> {
        if (details == null) return emptyList()
        val lines = (details["diffs"] as? JsonArray).orEmpty().mapNotNull { row ->
            val diff = row as? JsonObject ?: return@mapNotNull null
            val name = sale?.items?.firstOrNull { it.productId == diff.text("productId") }?.name ?: "Barang tanpa nama"
            diffLine(name, diff.long("clientSubtotal"), diff.long("serverSubtotal"))
                ?: diffLine(name, diff.long("clientGrossAmount"), diff.long("serverGrossAmount"))
        }
        val totals = totalPairs.mapNotNull { (label, client, server) -> diffLine(label, details.long(client), details.long(server)) }
        return lines + totals
    }

    private fun diffLine(label: String, client: Long?, server: Long?): SyncReviewPriceDiffLine? =
        if (client == null || server == null || client == server) null
        else SyncReviewPriceDiffLine(label, rupiah(client), rupiah(server))

    private fun OfflineSaleSummaryV1Dto.toSale(payload: JsonObject?): SyncReviewSale {
        // Server menyusun ringkasan dari baris yang sama dan urutan yang sama dengan payload.
        val rows = (payload?.get("items") as? JsonArray).orEmpty().takeIf { it.size == items.size }
        return SyncReviewSale(
            receiptNumber = receiptNumber.orNullIfBlank(),
            paymentType = paymentType.orNullIfBlank(),
            customerName = customerName.orNullIfBlank(),
            total = total,
            paidAmount = paidAmount,
            changeAmount = changeAmount,
            remainingAmount = remainingAmount,
            notes = notes.orNullIfBlank(),
            payments = payments.map { SyncReviewPayment(it.method.trim(), it.amount, it.reference.orNullIfBlank()) },
            items = items.mapIndexed { index, item ->
                SyncReviewSaleItem(
                    productId = item.productId,
                    name = item.productName.orNullIfBlank(),
                    foundOnServer = item.productFound,
                    unitId = (rows?.get(index) as? JsonObject)?.text("unitId"),
                    unitSymbol = item.unitSymbol.orEmpty(),
                    quantity = item.qty.trim().toBigDecimalOrNull(),
                    discountAmount = item.discountAmount,
                    subtotal = item.subtotal,
                    note = item.note.orNullIfBlank(),
                )
            },
        )
    }

    private val TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))

    private fun parseInstant(raw: String): Instant? =
        runCatching { OffsetDateTime.parse(raw.trim()).toInstant() }.getOrNull()

    private fun formatTime(at: Instant, zoneId: ZoneId): String = at.atZone(zoneId).format(TIMESTAMP_FORMATTER)

    private fun rupiah(value: Long): String {
        val digits = "%,d".format(Locale.US, kotlin.math.abs(value)).replace(',', '.')
        return if (value < 0L) "−Rp $digits" else "Rp $digits"
    }

    private fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf(String::isNotEmpty)

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull.orNullIfBlank()

    private fun JsonObject.long(key: String): Long? = text(key)?.toLongOrNull()
}
