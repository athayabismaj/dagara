package id.dagara.app.data.printer

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Satu baris slip. Baris yang sama dipakai untuk kertas dan WhatsApp, sehingga tulisan dan angkanya selalu sama. */
internal data class SlipRow(val label: String, val value: String, val isStrong: Boolean = false)

/** Isi yang tidak muat sebaris turun ke baris berikutnya, tidak dipotong. */
internal fun EscPosBuilder.slipRows(rows: List<SlipRow>): EscPosBuilder = apply {
    rows.forEach { row ->
        bold(row.isStrong)
        if (row.value.length <= maxCharsPerLine) {
            twoColumnOrTwoLines(row.label, row.value)
        } else {
            textLine(row.label)
            wrappedLines(row.value)
        }
        bold(false)
    }
}

internal fun EscPosBuilder.wrappedLines(text: String): EscPosBuilder = apply { wrapSlipText(text, maxCharsPerLine).forEach(::textLine) }

internal fun List<SlipRow>.whatsAppText(): String = joinToString("\n") { "${it.label}: ${if (it.isStrong) "*${it.value}*" else it.value}" }

/** Dipotong di antara kata; kata yang lebih panjang dari kertas diteruskan ke baris berikutnya. */
internal fun wrapSlipText(text: String, width: Int): List<String> {
    val lines = mutableListOf("")
    for (word in text.split(Regex("\\s+")).flatMap { it.chunked(width) }) {
        val last = lines.last()
        if (last.isEmpty()) lines[lines.lastIndex] = word else if (last.length + 1 + word.length <= width) lines[lines.lastIndex] = "$last $word" else lines += word
    }
    return lines
}

internal fun ZonedDateTime.slipTime(): String = format(SLIP_TIME)

internal fun String.slipTime(zone: ZoneId): String = runCatching { OffsetDateTime.parse(this).atZoneSameInstant(zone).slipTime() }.getOrDefault("-")

private val SLIP_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))
