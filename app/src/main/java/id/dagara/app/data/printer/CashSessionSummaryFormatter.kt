package id.dagara.app.data.printer

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.data.model.cash
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isCashUncounted
import id.dagara.app.data.model.isEstimate
import id.dagara.app.ui.common.AppBranding
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formatter untuk mencetak Slip Rekapitulasi Penutupan Kas / Shift Kasir (Shift Settlement)
 * pada printer thermal Bluetooth / USB (ESC/POS) dan format laporan teks WhatsApp ke Pemilik Toko (Owner).
 */
object CashSessionSummaryFormatter {
    const val CASH_SALES_UNAVAILABLE = "Belum termuat"
    const val DIFFERENCE_UNCERTAIN = "Belum pasti"
    private const val WHATSAPP_LABEL_WIDTH = 21
    const val NOT_COUNTED = "Belum dihitung"
    const val ESTIMATE_LABEL = "Perkiraan"
    private fun formatMoney(amount: BigDecimal?): String {
        val safeAmount = amount ?: BigDecimal.ZERO
        val symbols = DecimalFormatSymbols(Locale("id", "ID")).apply {
            groupingSeparator = '.'
        }
        val formatter = DecimalFormat("#,##0", symbols)
        return "Rp " + formatter.format(safeAmount)
    }

    /** Bagian kas shift yang sama dengan Rincian di layar. */
    private fun cashLines(session: CashSession): List<Pair<String, String>> = session.cash?.lines?.map { line ->
        val sign = when {
            line.part == ShiftCashPart.OPENING || line.part == ShiftCashPart.CASH_SALES -> ""
            line.part.isOut -> "- "
            else -> "+ "
        }
        line.part.label to sign + formatMoney(line.amount)
    } ?: listOf(ShiftCashPart.OPENING.label to formatMoney(session.openingCash), "Rincian" to CASH_SALES_UNAVAILABLE)

    /** Angka shift ini berbeda dari slip yang dicetak saat tutup shift. */
    private fun changedAfterCloseText(session: CashSession): String? = session.adjustmentsAfterClose?.lastOrNull()?.let { first ->
        "Kas seharusnya berubah setelah shift ditutup, semula ${formatMoney(first.expectedCashBefore)}."
    }

    private fun formatTimestamp(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return "-"
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            val outputFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))
            val date = inputFormat.parse(isoDate.take(19)) ?: Date()
            outputFormat.format(date)
        } catch (_: Exception) {
            isoDate.take(16).replace('T', ' ')
        }
    }

    /**
     * Membangun byte command ESC/POS untuk dicetak ke printer thermal 58mm / 80mm.
     */
    fun buildShiftSettlementBytes(
        session: CashSession,
        storeName: String = "",
        paperSize: String = "58mm"
    ): ByteArray {
        val builder = EscPosBuilder(paperSize)
        val isOpen = session.status.equals("OPEN", ignoreCase = true)

        // 1. Header Rekapitulasi Shift
        builder.reset()
        builder.align(EscPosBuilder.Alignment.CENTER)
        if (storeName.isNotBlank()) {
            builder.bold(true)
                .doubleSize(true)
                .textLine(storeName.trim().uppercase())
                .doubleSize(false)
                .bold(false)
        }

        builder.lineSeparator('=')
        builder.bold(true)
        builder.textLine(if (isOpen) "SLIP KAS SHIFT - BELUM DITUTUP" else "*** REKAPITULASI TUTUP SHIFT ***")
        builder.bold(false)
        builder.lineSeparator('=')

        // 2. Info Kasir & Waktu
        builder.align(EscPosBuilder.Alignment.LEFT)
        builder.twoColumn("Kasir", session.userName?.takeIf(String::isNotBlank) ?: "-")
        builder.twoColumn("ID Sesi", session.id.take(12))
        builder.twoColumn("Waktu Buka", formatTimestamp(session.openedAt))
        if (!isOpen) builder.twoColumn("Waktu Tutup", formatTimestamp(session.closedAt))
        builder.twoColumn("Status", session.status.uppercase())
        if (session.isRecovered) builder.twoColumn("Jenis", "Shift susulan")

        builder.lineSeparator('-')

        // 3. Rincian Saldo Kas
        cashLines(session).forEach { (label, amount) -> builder.twoColumnOrTwoLines(label, amount) }
        val systemCash = session.expectedCash ?: BigDecimal.ZERO

        builder.lineSeparator('-')
        builder.bold(true)
        builder.twoColumn(if (session.isEstimate) ESTIMATE_LABEL else "Kas seharusnya", formatMoney(systemCash))
        if (!isOpen) builder.twoColumn("Kas dihitung", if (session.isCashUncounted) NOT_COUNTED else formatMoney(session.closingCash ?: systemCash))
        builder.bold(false)

        // Shift yang masih berjalan belum dihitung, jadi tidak ada selisih yang bisa ditulis.
        if (!isOpen) {
            val difference = session.difference ?: BigDecimal.ZERO
            val diffLabel = when {
                difference.compareTo(BigDecimal.ZERO) > 0 -> "LEBIH (+)"
                difference.compareTo(BigDecimal.ZERO) < 0 -> "KURANG (-)"
                else -> "PAS / SESUAI"
            }

            builder.lineSeparator('-')
            builder.bold(true)
            builder.twoColumn(
                "Selisih Kas",
                when {
                    session.isCashUncounted -> NOT_COUNTED
                    session.isEstimate -> DIFFERENCE_UNCERTAIN
                    else -> "$diffLabel ${formatMoney(difference.abs())}"
                },
            )
            builder.bold(false)
        }
        changedAfterCloseText(session)?.let(builder::textLine)
        session.estimate?.let { builder.textLine("$ESTIMATE_LABEL: ${it.note()}") }

        if (!session.notes.isNullOrBlank()) {
            builder.lineSeparator('-')
            builder.textLine("Catatan Kasir: ${session.notes}")
        }

        builder.feed(1)

        // 4. Kolom Tanda Tangan
        builder.align(EscPosBuilder.Alignment.CENTER)
        builder.textLine("LEMBAR PERTANGGUNGJAWABAN:")
        builder.feed(1)

        if (paperSize.equals("80mm", ignoreCase = true)) {
            builder.twoColumn("   Kasir Bertugas   ", "Supervisor / Owner")
            builder.feed(2)
            builder.twoColumn(" (................) ", " (................) ")
        } else {
            builder.align(EscPosBuilder.Alignment.LEFT)
            builder.twoColumn("1. Kasir Shift", ": (..............)")
            builder.twoColumn("2. Verifikator", ": (..............)")
        }

        builder.feed(2)
        builder.align(EscPosBuilder.Alignment.CENTER)
        builder.textLine("Dicetak: ${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("id", "ID")).format(Date())}")
        builder.feed(3)
        builder.cutPaper(fullCut = false)

        return builder.build()
    }

    /**
     * Membangun pesan WhatsApp ringkasan shift untuk dikirim ke Owner.
     */
    fun buildShiftSettlementWhatsAppText(
        session: CashSession,
        storeName: String = ""
    ): String {
        val cashier = session.userName?.takeIf(String::isNotBlank) ?: "-"
        val systemCash = session.expectedCash ?: BigDecimal.ZERO
        val closingCash = session.closingCash ?: systemCash
        val difference = session.difference ?: BigDecimal.ZERO
        val diffStatus = when {
            session.isCashUncounted -> NOT_COUNTED
            session.isEstimate -> DIFFERENCE_UNCERTAIN
            difference.compareTo(BigDecimal.ZERO) > 0 -> "LEBIH (+) " + formatMoney(difference.abs())
            difference.compareTo(BigDecimal.ZERO) < 0 -> "KURANG (-) " + formatMoney(difference.abs())
            else -> "SESUAI / BALANCE (Rp 0)"
        }

        val sb = StringBuilder()
        val cleanStore = storeName.trim()
        val header = if (cleanStore.isNotBlank()) "*$cleanStore - LAPORAN TUTUP SHIFT KASIR*" else "*LAPORAN TUTUP SHIFT KASIR*"
        sb.appendLine(header)
        sb.appendLine("ID Sesi      : ${session.id}")
        if (session.isRecovered) sb.appendLine("Jenis        : Shift susulan")
        sb.appendLine("Kasir        : $cashier")
        sb.appendLine("Waktu Buka   : ${formatTimestamp(session.openedAt)}")
        sb.appendLine("Waktu Tutup  : ${formatTimestamp(session.closedAt)}")
        sb.appendLine("--------------------------------")
        sb.appendLine("*RINGKASAN ARUS KAS:*")
        cashLines(session).forEach { (label, amount) -> sb.appendLine("• ${label.padEnd(WHATSAPP_LABEL_WIDTH)}: $amount") }
        val expectedLabel = if (session.isEstimate) ESTIMATE_LABEL else "Kas seharusnya"
        sb.appendLine("• ${expectedLabel.padEnd(WHATSAPP_LABEL_WIDTH)}: ${formatMoney(systemCash)}")
        sb.appendLine("• ${"Kas dihitung".padEnd(WHATSAPP_LABEL_WIDTH)}: *${if (session.isCashUncounted) NOT_COUNTED else formatMoney(closingCash)}*")
        sb.appendLine("--------------------------------")
        sb.appendLine("*STATUS SELISIH KAS : $diffStatus*")
        changedAfterCloseText(session)?.let(sb::appendLine)
        session.estimate?.let { sb.appendLine("$ESTIMATE_LABEL: ${it.note()}") }
        if (!session.notes.isNullOrBlank()) {
            sb.appendLine("Catatan Shift       : ${session.notes}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("Laporan dikirim otomatis dari ${AppBranding.PRODUCT_NAME}.")

        return sb.toString().trimEnd()
    }
}
