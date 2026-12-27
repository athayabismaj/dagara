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
import java.time.ZoneId

/** Slip kas shift dan laporannya lewat WhatsApp, dari satu daftar baris sehingga tulisan dan angkanya selalu sama. */
object ShiftSlipFormatter {
    const val NOT_COUNTED = "Belum dihitung"
    const val UNCERTAIN = "Belum pasti"
    const val MATCHING = "Sedang mencocokkan"
    private const val NO_DETAILS = "Belum termuat"

    private class Report(val title: String, val identity: List<SlipRow>, val cash: List<SlipRow>, val result: List<SlipRow>, val notes: List<String>)

    fun slipBytes(session: CashSession, storeName: String, paperSize: String, zone: ZoneId, printedAt: Instant = Instant.now()): ByteArray {
        val report = session.report(zone)
        val builder = EscPosBuilder(paperSize)
        builder.align(EscPosBuilder.Alignment.CENTER)
        if (storeName.isNotBlank()) builder.bold(true).wrappedLines(storeName.trim()).bold(false)
        builder.textLine(report.title)
        builder.lineSeparator('-').align(EscPosBuilder.Alignment.LEFT)
        builder.slipRows(report.identity)
        builder.lineSeparator('-')
        builder.slipRows(report.cash)
        builder.lineSeparator('-')
        builder.slipRows(report.result)
        if (report.notes.isNotEmpty()) builder.lineSeparator('-')
        report.notes.forEach(builder::wrappedLines)
        builder.feed(1).twoColumn("Kasir", "Pemilik").feed(3).twoColumn("(............)", "(............)").feed(1)
        builder.align(EscPosBuilder.Alignment.CENTER).textLine("Dicetak ${printedAt.atZone(zone).slipTime()}")
        return builder.feed(3).cutPaper(fullCut = false).build()
    }

    fun whatsAppText(session: CashSession, storeName: String, zone: ZoneId): String {
        val report = session.report(zone)
        return listOf(
            listOfNotNull(storeName.trim().takeIf(String::isNotEmpty)?.let { "*$it*" }, "*${report.title}*").joinToString("\n"),
            report.identity.whatsAppText(), report.cash.whatsAppText(), report.result.whatsAppText(), report.notes.joinToString("\n"),
        ).filter(String::isNotEmpty).joinToString("\n\n")
    }

    private fun CashSession.report(zone: ZoneId): Report {
        val isOpen = status.equals("OPEN", ignoreCase = true)
        val figures = cash?.lines
        val details = figures?.map { SlipRow(it.part.label, it.signedText()) }
            ?: listOf(SlipRow(ShiftCashPart.OPENING.label, openingCash.toRupiahText()), SlipRow("Rincian", NO_DETAILS))
        val counted = closingCash
        val isUncounted = isCashUncounted || counted == null
        return Report(
            title = if (isOpen) "Slip kas shift - belum ditutup" else "Slip tutup shift",
            identity = listOfNotNull(
                SlipRow("Nomor shift", sessionNumber?.takeIf(String::isNotBlank) ?: "Belum terkirim"),
                SlipRow("Kasir", userName?.takeIf(String::isNotBlank) ?: "-"),
                terminalCode?.takeIf(String::isNotBlank)?.let { SlipRow("Perangkat", it) },
                SlipRow("Buka", openedAt.slipTime(zone)),
                closedAt?.takeUnless { isOpen }?.let { SlipRow("Tutup", it.slipTime(zone)) },
                closedByName?.takeIf { !isOpen && it.isNotBlank() && !closedByUserId.isNullOrBlank() && closedByUserId != userId }?.let { SlipRow("Ditutup oleh", it) },
                SlipRow("Jenis", "Shift susulan").takeIf { isRecovered },
            ),
            cash = details,
            result = listOfNotNull(
                SlipRow(if (isEstimate) "Perkiraan kas" else "Kas seharusnya", expectedCash?.toRupiahText() ?: MATCHING, isStrong = true),
                SlipRow("Kas dihitung", if (isUncounted) NOT_COUNTED else counted!!.toRupiahText(), isStrong = true).takeUnless { isOpen },
                SlipRow(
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
}
