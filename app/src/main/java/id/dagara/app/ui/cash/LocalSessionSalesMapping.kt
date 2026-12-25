package id.dagara.app.ui.cash

import id.dagara.app.data.local.cashsession.LocalSessionSales
import id.dagara.app.data.local.cashsession.serverCopyAt
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.model.CashTransaction
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Transaksi offline sesi kas lokal → baris ringkasan shift (omzet & jumlah transaksi). */
internal fun LocalTransactionEntity.toCashTransaction(sessionId: String): CashTransaction = CashTransaction(
    id = serverId ?: "LOCAL-TRX-$localId",
    receiptId = transactionCode,
    sessionId = sessionId,
    customerId = customerServerId,
    customerName = null,
    cashierId = cashierUserId.orEmpty(),
    type = "SALE",
    status = status,
    total = total.toBigDecimal(),
    paidAmount = paidAmount.toBigDecimal(),
    remainingAmount = remainingAmount.toBigDecimal(),
    createdAt = Instant.ofEpochMilli(occurredAt).atZone(ZoneId.of("Asia/Jakarta")).toOffsetDateTime().toString(),
)

/**
 * Perubahan laci dari data HP ini yang belum ada di `expectedCash` sesi. Yang sudah terhitung di salinan server
 * tidak ditambahkan lagi, supaya estimasi laci tidak dobel saat koneksi putus lagi.
 */
internal fun LocalCashSessionEntity.drawerChangeSinceServerCopy(
    sales: LocalSessionSales?,
    movements: List<LocalCashExpenseEntity>,
): BigDecimal {
    val serverCopyAt = serverCopyAt()
    val pending = movements.filter { movement ->
        val syncedAt = movement.syncedAt
        serverCopyAt == null || syncedAt == null || syncedAt >= serverCopyAt
    }
    return (sales?.cashSalesSinceServerCopy ?: BigDecimal.ZERO).subtract(pending.totalExpenses()).add(pending.totalCashIn())
}
