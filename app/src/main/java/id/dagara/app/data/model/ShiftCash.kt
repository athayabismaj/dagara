package id.dagara.app.data.model

import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Bagian kas shift, dalam urutan dan tulisan yang sama di layar, slip, WhatsApp, dan halaman pemilik. */
enum class ShiftCashPart(val label: String, val isOut: Boolean = false, private val isAlwaysShown: Boolean = false) {
    OPENING("Uang awal", isAlwaysShown = true),
    CASH_SALES("Penjualan tunai", isAlwaysShown = true),
    RECEIVABLE("Cicilan piutang tunai"),
    CASH_IN("Kas masuk"),
    CASH_OUT("Kas keluar", isOut = true),
    RETURNED("Uang dikembalikan", isOut = true);

    internal fun isShown(amount: BigDecimal): Boolean = isAlwaysShown || amount.signum() != 0
}

data class ShiftCashLine(val part: ShiftCashPart, val amount: BigDecimal)

/**
 * Kas satu shift. Satu-satunya tempat rumus kas seharusnya ditulis di aplikasi, sama dengan rumus server:
 * uang awal + penjualan tunai + cicilan piutang tunai + kas masuk − kas keluar − uang dikembalikan.
 */
data class ShiftCash(
    val opening: BigDecimal = BigDecimal.ZERO,
    /** Sebelum [returned] dikurangkan. */
    val cashSales: BigDecimal = BigDecimal.ZERO,
    val receivable: BigDecimal = BigDecimal.ZERO,
    val cashIn: BigDecimal = BigDecimal.ZERO,
    val cashOut: BigDecimal = BigDecimal.ZERO,
    val returned: BigDecimal = BigDecimal.ZERO,
) {
    val expected: BigDecimal get() = opening + cashSales + receivable + cashIn - cashOut - returned

    /** Yang nilainya 0 tidak ditulis, kecuali uang awal dan penjualan tunai. */
    val lines: List<ShiftCashLine>
        get() = listOf(
            ShiftCashLine(ShiftCashPart.OPENING, opening),
            ShiftCashLine(ShiftCashPart.CASH_SALES, cashSales),
            ShiftCashLine(ShiftCashPart.RECEIVABLE, receivable),
            ShiftCashLine(ShiftCashPart.CASH_IN, cashIn),
            ShiftCashLine(ShiftCashPart.CASH_OUT, cashOut),
            ShiftCashLine(ShiftCashPart.RETURNED, returned),
        ).filter { it.part.isShown(it.amount) }

    operator fun plus(other: ShiftCash) = ShiftCash(
        opening + other.opening, cashSales + other.cashSales, receivable + other.receivable,
        cashIn + other.cashIn, cashOut + other.cashOut, returned + other.returned,
    )
}

/** `null` bila rinciannya tidak diketahui atau tidak berjumlah sama dengan kas seharusnya; jangan diganti angka sebagian atau 0. */
val CashSession.cash: ShiftCash?
    get() = ShiftCash(openingCash, totalCashSales, totalReceivableCash, totalManualCashIn, totalExpenses, totalCashOutReversal)
        .takeIf { !isMatching && (systemCash == null || it.expected.compareTo(systemCash) == 0) }

/** Belum pasti data HP mana yang sudah ada di angka server, jadi tidak ada angka yang boleh ditampilkan. */
val CashSession.isMatching: Boolean get() = estimate?.isMatching == true

/** Kas seharusnya: angka server atau perkiraan HP apa adanya. `null` selama [isMatching]. */
val CashSession.expectedCash: BigDecimal? get() = if (isMatching) null else systemCash ?: cash?.expected ?: openingCash

/** Data shift di HP ini yang belum masuk server. */
data class UnsentShiftData(
    val saleCount: Int = 0,
    val saleTotal: BigDecimal = BigDecimal.ZERO,
    val cashInCount: Int = 0,
    val cashOutCount: Int = 0,
) {
    val isEmpty: Boolean get() = saleCount == 0 && cashInCount == 0 && cashOutCount == 0
}

/** Kas shift dihitung di HP, jadi belum pasti sama dengan server. */
data class ShiftEstimate(
    /** Kapan angka server terakhir diambil; `null` bila shiftnya belum dikenal server. */
    val serverCopyAt: Long? = null,
    /** Angka server baru saja diambil, jadi yang kurang hanya data di HP ini. */
    val isServerCopyCurrent: Boolean = false,
    val unsent: UnsentShiftData = UnsentShiftData(),
    /** Ada data HP yang mungkin sudah, mungkin belum, masuk angka server. Kasnya tidak dihitung supaya tidak ada yang terhitung dua kali. */
    val isMatching: Boolean = false,
) {
    /** Data mana yang belum masuk server atau belum diketahui HP ini. */
    fun note(zone: ZoneId = ZoneId.systemDefault()): String {
        val counts = listOfNotNull(
            unsent.saleCount.takeIf { it > 0 }?.let { "$it penjualan (${unsent.saleTotal.toRupiahText()})" },
            unsent.cashInCount.takeIf { it > 0 }?.let { "$it kas masuk" },
            unsent.cashOutCount.takeIf { it > 0 }?.let { "$it kas keluar" },
        )
        val waiting = counts.takeIf { it.isNotEmpty() }?.let {
            (if (it.size > 1) "${it.dropLast(1).joinToString(", ")} dan ${it.last()}" else it.single()) + " belum masuk server."
        }
        val unknown = when {
            serverCopyAt == null -> "Shift ini belum masuk server.".takeIf { waiting == null }
            isServerCopyCurrent -> null
            else -> "Penjualan online setelah ${COPY_TIME.format(Instant.ofEpochMilli(serverCopyAt).atZone(zone))} belum termasuk."
        }
        return listOfNotNull(waiting, unknown).joinToString(" ")
    }

    private companion object {
        val COPY_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM HH.mm", Locale.forLanguageTag("id-ID"))
    }
}
