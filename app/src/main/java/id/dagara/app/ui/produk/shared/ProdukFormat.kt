package id.dagara.app.ui.produk.shared

import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.transaksi.formatCountId
import java.math.BigDecimal
import java.time.LocalDate

/** Jumlah stok gaya Indonesia: "1.200", "2,5". */
internal fun formatProdukQty(quantity: BigDecimal): String {
    val plain = quantity.abs().stripTrailingZeros().toPlainString()
    val whole = plain.substringBefore('.')
    val fraction = plain.substringAfter('.', "")
    val grouped = whole.reversed().chunked(3).joinToString(".").reversed()
    val sign = if (quantity.signum() < 0) "-" else ""
    return sign + grouped + if (fraction.isEmpty()) "" else ",$fraction"
}

internal fun formatProdukQtyUnit(quantity: BigDecimal, unit: String): String =
    listOf(formatProdukQty(quantity), unit.trim()).filter(String::isNotEmpty).joinToString(" ")

internal fun formatProdukCount(count: Long): String = "${formatCountId(count)} produk"

/** "Data per 10.32", atau "Data per 22 Des 2026, 10.32" bila bukan hari ini. */
internal fun formatDataAsOf(savedAt: String?, today: LocalDate): String {
    val time = parseLocalDateTime(savedAt) ?: return "Waktu data tidak diketahui"
    val clock = "%02d.%02d".format(time.hour, time.minute)
    return if (time.toLocalDate() == today) "Data per $clock"
    else "Data per ${formatDateWithYear(time.toLocalDate())}, $clock"
}
