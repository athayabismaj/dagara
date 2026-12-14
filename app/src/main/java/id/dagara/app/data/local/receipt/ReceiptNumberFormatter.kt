package id.dagara.app.data.local.receipt

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedReceiptNumber(
    val date: LocalDate,
    val terminalCode: String,
    val sequence: Int,
) {
    val isoDateWib: String
        get() = ReceiptNumberFormatter.isoDateWib(date)
}

object ReceiptNumberFormatter {
    val WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

    private const val MAX_SEQUENCE = 999_999
    private val TERMINAL_CODE_REGEX = Regex("^(0[1-9]|[1-9][0-9])$")
    private val CANONICAL_RECEIPT_REGEX = Regex("^TRX-(\\d{2})(\\d{2})(\\d{4})-(\\d{2})-(\\d{3,6})$")
    private val RECEIPT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("ddMMyyyy", Locale.US)
    private val ISO_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun isValidTerminalCode(code: String?): Boolean {
        val trimmed = code?.trim() ?: return false
        return TERMINAL_CODE_REGEX.matches(trimmed)
    }

    /** Tanggal bisnis di zona usaha (default WIB) untuk counter nota per terminal. */
    fun dateWibFromMillis(epochMillis: Long, zone: ZoneId = WIB_ZONE): LocalDate {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .toLocalDate()
    }

    fun isoDateWib(date: LocalDate): String = date.format(ISO_DATE_FORMATTER)

    fun ddMMyyyy(date: LocalDate): String = date.format(RECEIPT_DATE_FORMATTER)

    fun format(date: LocalDate, terminalCode: String, sequence: Int): String {
        val normalizedCode = terminalCode.trim()
        require(isValidTerminalCode(normalizedCode)) {
            "Kode terminal harus 2 digit angka antara 01 dan 99"
        }
        require(sequence in 1..MAX_SEQUENCE) {
            "Nomor urut nota harus antara 1 dan $MAX_SEQUENCE"
        }
        val seqPart = if (sequence < 1000) {
            sequence.toString().padStart(3, '0')
        } else {
            sequence.toString()
        }
        return "TRX-${ddMMyyyy(date)}-$normalizedCode-$seqPart"
    }

    fun toWibOffsetIso(epochMillis: Long, zone: ZoneId = WIB_ZONE): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .toOffsetDateTime()
            .toString()
    }

    fun parseWibIsoToMillis(iso: String?): Long? {
        val trimmed = iso?.trim()?.takeIf(String::isNotBlank) ?: return null
        return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
            ?: runCatching {
                LocalDateTime.parse(trimmed).atZone(WIB_ZONE).toInstant().toEpochMilli()
            }.getOrNull()
    }

    fun parse(receiptNumber: String?): ParsedReceiptNumber? {
        val trimmed = receiptNumber?.trim() ?: return null
        val match = CANONICAL_RECEIPT_REGEX.matchEntire(trimmed) ?: return null
        val day = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val year = match.groupValues[3].toIntOrNull() ?: return null
        val terminalCode = match.groupValues[4]
        val seqRaw = match.groupValues[5]

        if (!isValidTerminalCode(terminalCode)) return null
        val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        val sequence = seqRaw.toIntOrNull() ?: return null
        if (sequence !in 1..MAX_SEQUENCE) return null
        if (sequence < 1000 && seqRaw.length != 3) return null
        if (sequence >= 1000 && seqRaw.startsWith("0")) return null

        return ParsedReceiptNumber(
            date = date,
            terminalCode = terminalCode,
            sequence = sequence,
        )
    }

    fun isCanonical(receiptNumber: String?): Boolean = parse(receiptNumber) != null

    fun nextAvailableTerminalCode(usedCodes: Set<String>): String? {
        for (i in 1..99) {
            val candidate = i.toString().padStart(2, '0')
            if (candidate !in usedCodes) return candidate
        }
        return null
    }
}
