package id.dagara.app.ui.cash

import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal

/** Data shift di HP ini yang belum masuk server, jadi belum ikut di angka server. */
data class UnsentShiftData(val saleCount: Int = 0, val saleTotal: BigDecimal = BigDecimal.ZERO, val expenseCount: Int = 0) {
    val isEmpty: Boolean get() = saleCount == 0 && expenseCount == 0
}

/**
 * Angka shift. Online: ringkasan server untuk SELURUH shift. Offline: hanya transaksi yang ada di HP ini.
 * Server tidak memisahkan nilai QRIS dan transfer, jadi keduanya satu baris non-tunai.
 */
data class ShiftSummary(
    val omzet: BigDecimal,
    val transactionCount: Long,
    val cash: BigDecimal,
    val nonCash: BigDecimal,
    val unpaid: BigDecimal,
    /** Uang tunai yang masuk laci dari penjualan, sebelum [returnedCash] dikurangkan. */
    val drawerCashSales: BigDecimal,
    val returnedCash: BigDecimal,
    val cashIn: BigDecimal,
    val cashOut: BigDecimal,
)

/** `null` berarti ringkasan server belum termuat; jangan diganti dengan jumlah dari halaman transaksi yang terpotong. */
fun CashReconciliationUiState.shiftSummary(): ShiftSummary? {
    val session = activeSession ?: return null
    if (isUsingLocalActiveSession) {
        val sales = transactions.filterNot { it.status.uppercase() in CANCELLED_STATUSES }
        val paid = sales.sumOf { it.paidAmount }
        return ShiftSummary(
            omzet = sales.sumOf { it.total },
            transactionCount = sales.size.toLong(),
            cash = localCashSales,
            nonCash = paid.subtract(localCashSales).coerceAtLeast(BigDecimal.ZERO),
            unpaid = sales.mapNotNull { it.remainingAmount }.fold(BigDecimal.ZERO, BigDecimal::add),
            drawerCashSales = localCashSales,
            returnedCash = BigDecimal.ZERO,
            cashIn = totalCashIn,
            cashOut = totalCashOut,
        )
    }
    val omzet = session.totalSales ?: return null
    val cash = session.netCashSales ?: return null
    val nonCash = session.totalNonCashSales ?: return null
    return ShiftSummary(
        omzet = omzet,
        transactionCount = session.transactionCount ?: total,
        cash = cash,
        nonCash = nonCash,
        unpaid = omzet.subtract(cash).subtract(nonCash).coerceAtLeast(BigDecimal.ZERO),
        drawerCashSales = session.totalCashSales,
        returnedCash = session.totalCashOutReversal,
        cashIn = session.totalCashIn,
        cashOut = session.totalExpenses,
    )
}

/** Data mana yang belum masuk angka shift; `null` bila angkanya sudah lengkap. */
fun CashReconciliationUiState.shiftDataNote(): String? = when {
    activeSession == null -> null
    isUsingLocalActiveSession && activeSession.id.startsWith("LOCAL-") -> "Hanya data di HP ini, belum masuk server."
    isUsingLocalActiveSession -> "Hanya data di HP ini. Penjualan online pada shift ini belum termasuk."
    unsentShiftData.isEmpty -> null
    else -> {
        val sales = unsentShiftData.takeIf { it.saleCount > 0 }?.let { "${it.saleCount} penjualan (${it.saleTotal.toRupiahText()})" }
        val expenses = unsentShiftData.expenseCount.takeIf { it > 0 }?.let { "$it pengeluaran" }
        "${listOfNotNull(sales, expenses).joinToString(" dan ")} belum masuk server, jadi belum termasuk angka ini."
    }
}

internal fun unsentShiftData(sales: List<LocalTransactionEntity>, expenses: List<LocalCashExpenseEntity>): UnsentShiftData {
    val unsentSales = sales.filter { it.syncStatus != SyncStatus.SYNCED && it.deletedAt == null }
    return UnsentShiftData(
        saleCount = unsentSales.size,
        saleTotal = unsentSales.sumOf { it.total.toBigDecimal() },
        expenseCount = expenses.count { it.syncStatus != SyncStatus.SYNCED && it.deletedAt == null },
    )
}

private val CANCELLED_STATUSES = setOf("VOIDED", "VOID", "REFUNDED", "REFUND")
