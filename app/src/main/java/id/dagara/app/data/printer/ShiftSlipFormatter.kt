package id.dagara.app.data.printer

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.data.model.cash
import id.dagara.app.data.model.differenceText
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isCashUncounted
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.model.isMatching
import id.dagara.app.data.model.signedText
import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Slip kas shift dan laporannya lewat WhatsApp, dari satu daftar baris sehingga tulisan dan angkanya selalu sama. */
object ShiftSlipFormatter {
    const val NOT_COUNTED = "Belum dihitung"
    const val UNCERTAIN = "Belum pasti"
    const val MATCHING = "Sedang mencocokkan"
    private const val NO_DETAILS = "Belum termuat"

    private data class Row(val label: String, val value: String, val isStrong: Boolean = false)

    private class Report(val title: String, val identity: List<Row>, val cash: List<Row>, val result: List<Row>, val notes: List<String>)

    fun slipBytes(session: CashSession, storeName: String, paperSize: String, zone: ZoneId, printedAt: Instant = Instant.now()): ByteArray {
        val report = session.report(zone)
        val builder = EscPosBuilder(paperSize)
        builder.align(EscPosBuilder.Alignment.CENTER)
        if (storeName.isNotBlank()) builder.bold(true).also { b -> wrap(storeName.trim(), b.maxCharsPerLine).forEach(b::textLine) }.bold(false)
        builder.textLine(report.title)
        builder.lineSeparator('-').align(EscPosBuilder.Alignment.LEFT)
        fun rows(rows: List<Row>) = rows.forEach { builder.bold(it.isStrong).twoColumnOrTwoLines(it.label, it.value).bold(false) }
        rows(report.identity)
        builder.lineSeparator('-')
        rows(report.cash)
        builder.lineSeparator('-')
        rows(report.result)
        if (report.notes.isNotEmpty()) builder.lineSeparator('-')
        report.notes.forEach { note -> wrap(note, builder.maxCharsPerLine).forEach(builder::textLine) }
        builder.feed(1).twoColumn("Kasir", "Pemilik").feed(3).twoColumn("(............)", "(............)").feed(1)
        builder.align(EscPosBuilder.Alignment.CENTER).textLine("Dicetak ${printedAt.atZone(zone).format(TIME)}")
        return builder.feed(3).cutPaper(fullCut = false).build()
    }

    fun whatsAppText(session: CashSession, storeName: String, zone: ZoneId): String {
        val report = session.report(zone)
        fun text(rows: List<Row>) = rows.joinToString("\n") { "${it.label}: ${if (it.isStrong) "*${it.value}*" else it.value}" }
        return listOf(
            listOfNotNull(storeName.trim().takeIf(String::isNotEmpty)?.let { "*$it*" }, "*${report.title}*").joinToString("\n"),
            text(report.identity), text(report.cash), text(report.result), report.notes.joinToString("\n"),
        ).filter(String::isNotEmpty).joinToString("\n\n")
    }

    private fun CashSession.report(zone: ZoneId): Report {
        val isOpen = status.equals("OPEN", ignoreCase = true)
        val figures = cash?.lines
        val details = figures?.map { Row(it.part.label, it.signedText()) }
            ?: listOf(Row(ShiftCashPart.OPENING.label, openingCash.toRupiahText()), Row("Rincian", NO_DETAILS))
        val counted = closingCash
        val isUncounted = isCashUncounted || counted == null
        return Report(
            title = if (isOpen) "Slip kas shift - belum ditutup" else "Slip tutup shift",
            identity = listOfNotNull(
                Row("Nomor shift", sessionNumber?.takeIf(String::isNotBlank) ?: "Belum terkirim"),
                Row("Kasir", userName?.takeIf(String::isNotBlank) ?: "-"),
                terminalCode?.takeIf(String::isNotBlank)?.let { Row("Perangkat", it) },
                Row("Buka", openedAt.timeText(zone)),
                closedAt?.takeUnless { isOpen }?.let { Row("Tutup", it.timeText(zone)) },
                closedByName?.takeIf { !isOpen && it.isNotBlank() && !closedByUserId.isNullOrBlank() && closedByUserId != userId }?.let { Row("Ditutup oleh", it) },
                Row("Jenis", "Shift susulan").takeIf { isRecovered },
            ),
            cash = details,
            result = listOfNotNull(
                Row(if (isEstimate) "Perkiraan kas" else "Kas seharusnya", expectedCash?.toRupiahText() ?: MATCHING, isStrong = true),
                Row("Kas dihitung", if (isUncounted) NOT_COUNTED else counted!!.toRupiahText(), isStrong = true).takeUnless { isOpen },
                Row(
                    "Selisih",
                    when {
                        isUncounted -> NOT_COUNTED
                        isEstimate -> UNCERTAIN
                        else -> differenceText(difference ?: BigDecimal.ZERO)
                    },
                    isStrong = true,
                ).takeUnless { isOpen },
            ),
            notes = listOfNotNull(
                adjustmentsAfterClose?.lastOrNull()?.let {
                    "Kas seharusnya berubah setelah shift ditutup, semula ${it.expectedCashBefore.toRupiahText()}."
                },
                estimate?.takeUnless { isMatching }?.note(zone)?.takeIf(String::isNotEmpty),
                notes?.trim()?.takeIf(String::isNotEmpty)?.let { "Catatan: $it" },
            ),
        )
    }

    /** Dipotong di antara kata; kata yang lebih panjang dari kertas diteruskan ke baris berikutnya. */
    private fun wrap(text: String, width: Int): List<String> {
        val lines = mutableListOf("")
        for (word in text.split(Regex("\\s+")).flatMap { it.chunked(width) }) {
            val last = lines.last()
            if (last.isEmpty()) lines[lines.lastIndex] = word else if (last.length + 1 + word.length <= width) lines[lines.lastIndex] = "$last $word" else lines += word
        }
        return lines
    }

    private fun String.timeText(zone: ZoneId): String =
        runCatching { OffsetDateTime.parse(this).atZoneSameInstant(zone).format(TIME) }.getOrDefault("-")

    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))
}
