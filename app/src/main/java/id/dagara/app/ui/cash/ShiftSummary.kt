package id.dagara.app.ui.cash

import id.dagara.app.data.model.ShiftCash
import id.dagara.app.data.model.cash
import java.math.BigDecimal

/**
 * Angka shift untuk layar, dari hitungan yang sama saat online dan offline. Server tidak memisahkan nilai QRIS dan transfer,
 * jadi keduanya satu baris non-tunai.
 */
data class ShiftSummary(
    val omzet: BigDecimal,
    val transactionCount: Long,
    val cash: BigDecimal,
    val nonCash: BigDecimal,
    val unpaid: BigDecimal,
    /** Kas laci; `null` bila rinciannya tidak diketahui. */
    val drawer: ShiftCash?,
)

/** `null` berarti belum diketahui; jangan diganti dengan jumlah dari halaman transaksi yang terpotong atau data HP saja. */
fun CashReconciliationUiState.shiftSummary(): ShiftSummary? {
    val session = activeSession ?: return null
    val omzet = session.totalSales ?: return null
    val cash = session.netCashSales ?: return null
    val nonCash = session.totalNonCashSales ?: return null
    return ShiftSummary(
        omzet = omzet,
        transactionCount = session.transactionCount ?: total,
        cash = cash,
        nonCash = nonCash,
        unpaid = omzet.subtract(cash).subtract(nonCash).coerceAtLeast(BigDecimal.ZERO),
        drawer = session.cash,
    )
}

/** Data mana yang belum masuk angka shift; `null` bila angkanya dari server dan sudah lengkap. */
fun CashReconciliationUiState.shiftDataNote(): String? = activeSession?.estimate?.note()
