package id.dagara.app.data.printer

import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.ReceivablePaymentProof
import id.dagara.app.data.model.paidNotes
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.keuangan.shared.paymentMethodDisplay
import java.time.Instant
import java.time.ZoneId

/** Bukti bayar piutang di kertas struk kasir dan pesan WhatsApp-nya, dari satu daftar baris. Bukti A5 pemilik terpisah. */
object ReceivablePaymentSlipFormatter {
    private class Slip(val store: List<String>, val identity: List<SlipRow>, val notes: List<List<SlipRow>>, val totals: List<SlipRow>, val remarks: List<String>, val footer: String?)

    fun slipBytes(
        proof: ReceivablePaymentProof,
        debt: CustomerDebt,
        paperSize: String,
        zone: ZoneId,
        isReprint: Boolean,
        printedAt: Instant = Instant.now(),
    ): ByteArray {
        val slip = slip(proof, debt, zone)
        val builder = EscPosBuilder(paperSize)
        builder.align(EscPosBuilder.Alignment.CENTER)
        slip.store.forEachIndexed { index, line -> builder.bold(index == 0).wrappedLines(line).bold(false) }
        builder.lineSeparator('-').bold(true).textLine(TITLE)
        if (proof.payment.isReversed) builder.textLine(REVERSED_MARK)
        builder.bold(false)
        if (isReprint) builder.bold(true).textLine(REPRINT_MARK).bold(false)
        builder.align(EscPosBuilder.Alignment.LEFT).slipRows(slip.identity).lineSeparator('-')
        builder.textLine("Nota yang dibayar")
        slip.notes.forEach(builder::slipRows)
        builder.lineSeparator('-').slipRows(slip.totals)
        if (slip.remarks.isNotEmpty()) builder.lineSeparator('-')
        slip.remarks.forEach(builder::wrappedLines)
        builder.feed(1).align(EscPosBuilder.Alignment.CENTER)
        slip.footer?.let(builder::wrappedLines)
        builder.textLine("Dicetak ${printedAt.atZone(zone).slipTime()}")
        return builder.feed(3).cutPaper(fullCut = false).build()
    }

    fun whatsAppText(proof: ReceivablePaymentProof, debt: CustomerDebt, zone: ZoneId): String {
        val slip = slip(proof, debt, zone)
        return listOf(
            listOfNotNull(slip.store.firstOrNull()?.let { "*$it*" }, "*$TITLE*", "*$REVERSED_MARK*".takeIf { proof.payment.isReversed }).joinToString("\n"),
            slip.identity.whatsAppText(),
            "Nota yang dibayar\n" + slip.notes.joinToString("\n") { it.whatsAppText() },
            slip.totals.whatsAppText(),
            slip.remarks.joinToString("\n"),
            slip.footer.orEmpty(),
        ).filter(String::isNotEmpty).joinToString("\n\n")
    }

    private fun slip(proof: ReceivablePaymentProof, debt: CustomerDebt, zone: ZoneId): Slip {
        val payment = proof.payment
        return Slip(
            store = listOfNotNull(
                proof.storeName.trim(),
                proof.outletName.trim().takeUnless { it.equals(proof.storeName.trim(), ignoreCase = true) },
                proof.address?.trim(),
                proof.phone?.trim(),
                proof.header?.trim()?.takeUnless { it.equals(proof.storeName.trim(), ignoreCase = true) },
            ).filter(String::isNotEmpty),
            identity = listOfNotNull(
                SlipRow("Nomor", payment.paymentNumber),
                SlipRow("Waktu", payment.paidAt.slipTime(zone)),
                SlipRow("Pelanggan", payment.customerName.ifBlank { "-" }),
                SlipRow("Diterima oleh", payment.receivedByName.ifBlank { "-" }),
                SlipRow("Cara bayar", paymentMethodDisplay(payment.method)),
                payment.reference?.trim()?.takeIf(String::isNotEmpty)?.let { SlipRow("Referensi", it) },
            ),
            notes = payment.paidNotes().map { note ->
                listOfNotNull(
                    SlipRow(note.number, note.paid.toRupiahText()),
                    // Setelah dibatalkan, sisa saat dibayar tidak berlaku lagi.
                    SlipRow("  Sisa nota", if (note.remaining.signum() == 0) "Lunas" else note.remaining.toRupiahText()).takeUnless { payment.isReversed },
                )
            },
            totals = listOfNotNull(
                SlipRow("Total dibayar", payment.amount.toRupiahText(), isStrong = true),
                SlipRow("Sisa piutang saat ini", debt.remaining.toRupiahText(), isStrong = true),
                parseLocalDate(debt.nearestDueDate)?.let { SlipRow("Tempo terdekat", formatDateWithYear(it)) },
            ),
            remarks = listOfNotNull(
                payment.notes?.trim()?.takeIf(String::isNotEmpty)?.let { "Catatan: $it" },
                "Pembayaran ini sudah dibatalkan dan tidak dihitung lagi.".takeIf { payment.isReversed },
                payment.reversalReason?.trim()?.takeIf { payment.isReversed && it.isNotEmpty() }?.let { "Alasan: $it" },
            ),
            footer = proof.footer?.trim()?.takeIf(String::isNotEmpty),
        )
    }

    private const val TITLE = "Bukti bayar piutang"
    private const val REVERSED_MARK = "DIBATALKAN"
}
