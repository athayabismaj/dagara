package id.dagara.app.ui.produk.shared

import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.transaksi.formatCountId
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.abs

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

private const val JUTA = 1_000_000L
private const val MILIAR = 1_000_000_000L

/**
 * Rupiah ringkas, hanya untuk halaman Stok: "Rp 3,52 jt", "Rp 283,1 jt", "Rp 1,25 M". Di bawah 1 juta
 * tetap lengkap.
 */
internal fun formatRupiahRingkas(amount: Long): String {
    val size = abs(amount)
    if (size < JUTA) return formatRupiahFull(amount)
    // 999.950.000 ke atas dibulatkan menjadi 1 M, bukan "1.000 jt".
    val inMillions = shortDecimal(size, JUTA)
    val text = if (size < MILIAR && inMillions < BigDecimal(1_000)) {
        "${formatProdukQty(inMillions)} jt"
    } else {
        "${formatProdukQty(shortDecimal(size, MILIAR))} M"
    }
    return (if (amount < 0) "−" else "") + "Rp $text"
}

/** Dua angka desimal di bawah 10, selebihnya satu. */
private fun shortDecimal(amount: Long, unit: Long): BigDecimal {
    val scale = if (amount < unit * 10) 2 else 1
    return BigDecimal(amount).divide(BigDecimal(unit), scale, RoundingMode.HALF_UP)
}
