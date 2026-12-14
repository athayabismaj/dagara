package id.dagara.app.ui.cash

import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.model.CashTransaction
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
