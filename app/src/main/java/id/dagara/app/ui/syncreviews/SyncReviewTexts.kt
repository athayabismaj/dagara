package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.SyncReviewCashImpact
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import id.dagara.app.data.validation.charCount
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.transaksi.formatQtyClean
import java.math.BigDecimal
import java.util.Locale

internal const val MIN_DISMISS_REASON = 5

internal enum class SyncReviewKind(val code: String, val label: String, val phrase: String) {
    CHECKOUT("CHECKOUT", "Penjualan", "penjualan ini"),
    CASH_EXPENSE("CASH_EXPENSE", "Pengeluaran", "pengeluaran ini"),
    CASH_IN("CASH_IN", "Kas masuk", "kas masuk ini"),
    SESSION_OPEN("CASH_SESSION_OPEN", "Buka shift", "buka shift ini"),
    SESSION_CLOSE("CASH_SESSION_CLOSE", "Tutup shift", "tutup shift ini"),
    OTHER("", "Data kasir", "data ini"),
    ;

    companion object {
        fun of(code: String): SyncReviewKind = entries.firstOrNull { it.code == code.trim().uppercase(Locale.ROOT) } ?: OTHER
    }
}

internal val OwnerSyncReviewItem.isPending: Boolean get() = status.trim().uppercase(Locale.ROOT) == "PENDING"

internal fun OwnerSyncReviewItem.cashierLabel(): String = cashierName.trim().ifEmpty { "Kasir" }

internal fun syncReviewStatusLabel(status: String): String = when (status.trim().uppercase(Locale.ROOT)) {
    "PENDING" -> "Menunggu"
    "ACCEPTED" -> "Diterima"
    "DISMISSED" -> "Tidak dicatat"
    else -> "Status lain"
}

internal fun recordedDateText(time: SyncReviewRecordedTime?): String = time?.date?.let(::formatDateWithYear) ?: "Belum diketahui"

/** Hanya saat tanggal dari HP kasir tidak dipakai server. */
internal fun recordedDateNote(time: SyncReviewRecordedTime?): String? {
    if (time == null || !time.isServerReceiveTime) return null
    val phone = time.replacedPhoneTime
    return if (phone == null) {
        "Waktu di HP kasir tidak terbaca. Yang dipakai adalah saat data ini sampai di server."
    } else {
        "Jam HP kasir salah (tertulis $phone). Yang dipakai adalah saat data ini sampai di server."
    }
}

internal fun acceptConsequences(review: OwnerSyncReviewItem): List<String> {
    val summary = review.summary
    val amount = summary.amount?.let(::formatRupiahFull)
    val date = summary.recordedTime?.date?.let(::formatDateWithYear)
    return when (SyncReviewKind.of(review.kind)) {
        SyncReviewKind.CHECKOUT -> buildList {
            add("Omzet ${date ?: "di tanggal jual"} bertambah" + amount?.let { " dari nota $it." }.orEmpty().ifEmpty { "." })
            add("Stok barang di nota ini berkurang.")
            add(shiftCashText(summary.cashChange, date))
            summary.sale?.remainingAmount?.takeIf { it > 0L }?.let { add("Sisa ${formatRupiahFull(it)} dicatat sebagai piutang pelanggan.") }
        }
        SyncReviewKind.CASH_EXPENSE, SyncReviewKind.CASH_IN -> listOf("Omzet dan stok tidak berubah.", shiftCashText(summary.cashChange, date))
        SyncReviewKind.SESSION_OPEN -> listOf(
            "Omzet dan stok tidak berubah.",
            "Kas awal shift dicatat${amount?.let { " $it" }.orEmpty()}.",
        )
        SyncReviewKind.SESSION_CLOSE -> listOf(
            "Omzet dan stok tidak berubah.",
            "Uang yang dihitung kasir${amount?.let { ", $it," }.orEmpty()} dipakai untuk menghitung selisih kas shift itu.",
        )
        SyncReviewKind.OTHER -> listOf("Data ini dicatat seperti dikirim HP kasir.")
    }
}

private fun shiftCashText(change: Long?, date: String?): String {
    val shift = "Kas shift" + date?.let { " $it" }.orEmpty()
    return when {
        change == null -> "$shift mengikuti uang tunai yang tercatat di data ini."
        change > 0L -> "$shift bertambah ${formatRupiahFull(change)} uang tunai."
        change < 0L -> "$shift berkurang ${formatRupiahFull(-change)}."
        else -> "$shift tidak berubah, karena tidak ada uang tunai yang masuk."
    }
}

internal fun dismissConsequences(review: OwnerSyncReviewItem): List<String> {
    val amount = review.summary.amount?.let { " ${formatRupiahFull(it)}" }.orEmpty()
    return when (SyncReviewKind.of(review.kind)) {
        SyncReviewKind.CHECKOUT -> buildList {
            add("Penjualan$amount tidak masuk omzet, dan stok barangnya tidak berkurang.")
            if (review.summary.cashChange != 0L) {
                add("Uang tunai yang sudah diterima kasir akan terlihat sebagai selisih kas.")
            }
        }
        SyncReviewKind.CASH_EXPENSE -> listOf(
            "Pengeluaran$amount tidak masuk laporan.",
            "Uang yang sudah keluar akan terlihat sebagai selisih kas.",
        )
        SyncReviewKind.CASH_IN -> listOf(
            "Kas masuk$amount tidak dicatat di shift itu.",
            "Uang yang sudah masuk laci akan terlihat sebagai selisih kas.",
        )
        SyncReviewKind.SESSION_OPEN -> listOf(
            "Shift ini tidak dibuka di server.",
            "Penjualan dan pengeluaran di shift itu akan masuk ke daftar ini satu per satu untuk kamu putuskan.",
        )
        SyncReviewKind.SESSION_CLOSE -> listOf("Uang$amount yang dihitung kasir tidak dipakai. Shift di server tidak berubah.")
        SyncReviewKind.OTHER -> listOf("Data$amount tidak akan dicatat.")
    }
}

internal fun countedAfterSaleText(item: CountedAfterSale): String {
    val counted = "${item.name} sudah dihitung (opname) ${formatDateWithYear(item.countedOn)}"
    val whenSold = if (item.isOrderUnknown) ", mungkin sesudah barang ini terjual." else ", sesudah barang ini terjual."
    val raise = item.raiseBy?.let { "${formatQtyClean(it)} ${item.unitName}" } ?: "sebanyak yang terjual di nota ini"
    val stock = "Stok sekarang ${formatQtyClean(item.currentStock)} ${item.unitName}."
    return "$counted$whenSold Naikkan stoknya $raise dulu supaya tidak terpotong dua kali. $stock".replace("  ", " ")
}

internal const val STOCK_UNCHECKED_NOTE =
    "Riwayat opname belum bisa diperiksa, jadi belum tahu apakah stoknya akan terpotong dua kali."

/** Kalimat hasil dari angka server, bukan dari catatan teks server. */
internal fun decisionResultLines(result: OwnerSyncReviewActionResult): List<String> = buildList {
    val number = result.receiptNumber
    val oldNumber = result.originalReceiptNumber
    if (number != null && oldNumber != null) {
        add("Nota disimpan dengan nomor baru $number. Nomor lama $oldNumber tetap bisa dicari.")
    } else if (number != null) {
        add("Nota tersimpan dengan nomor $number.")
    }
    result.recoveredSessionNumber?.let { add("Masuk ke shift susulan $it. Uang di shift itu belum dihitung.") }
    result.cashImpact?.let(::dismissedCashLine)?.let(::add)
}

private fun dismissedCashLine(impact: SyncReviewCashImpact): String? = when {
    impact.cashSalesImpact != 0L -> "Uang tunai ${formatRupiahFull(kotlin.math.abs(impact.cashSalesImpact))} tidak masuk kas shift."
    impact.cashExpenseImpact != 0L ->
        "Pengeluaran ${formatRupiahFull(kotlin.math.abs(impact.cashExpenseImpact))} tidak mengurangi kas shift."
    impact.cashInImpact != 0L -> "Kas masuk ${formatRupiahFull(kotlin.math.abs(impact.cashInImpact))} tidak menambah kas shift."
    else -> null
}

internal fun canSendAccept(note: String): Boolean = note.isNotBlank()

internal fun canSendDismiss(reason: String): Boolean = reason.trim().charCount() >= MIN_DISMISS_REASON

internal fun itemQuantityText(quantity: BigDecimal?, unit: String): String =
    listOf(quantity?.let(::formatQtyClean) ?: "Jumlah tidak terbaca", unit).filter(String::isNotBlank).joinToString(" ")
