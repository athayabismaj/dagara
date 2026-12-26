package id.dagara.app.data.local.customer

import id.dagara.app.data.local.dao.ReceivableDao
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.sync.v1.V1SyncEngine
import java.math.BigDecimal

/**
 * Piutang satu pelanggan sejauh yang diketahui HP ini. Server tetap yang memutuskan; offline, ini satu-satunya patokan.
 */
data class CustomerCredit(
    val customerId: String,
    /** 0 = toko tidak membatasi pelanggan ini. */
    val limit: BigDecimal,
    /** Menurut server pada [dataAtMillis]. */
    val outstanding: BigDecimal,
    /** Penjualan tempo dan DP di HP ini yang belum terhitung di [outstanding]. */
    val unsent: BigDecimal,
    val dataAtMillis: Long,
    /** [outstanding] baru saja dijawab server. */
    val isFresh: Boolean = false,
) {
    val hasLimit: Boolean get() = limit.signum() > 0
    val used: BigDecimal get() = outstanding + unsent
    val left: BigDecimal get() = (limit - used).coerceAtLeast(BigDecimal.ZERO)

    fun isExceededBy(newDebt: BigDecimal): Boolean = hasLimit && newDebt.signum() > 0 && used + newDebt > limit

    /** Aturan yang sama dengan server, yang belum mengenal penjualan di [unsent]. */
    fun isRefusedByServer(newDebt: BigDecimal): Boolean = isFresh && hasLimit && newDebt.signum() > 0 && outstanding + newDebt > limit
}

class CustomerCreditReader(
    private val customers: CustomerLocalDataSource,
    private val receivableDao: () -> ReceivableDao,
) {
    /** [customerId] adalah id di layar: id server, atau kunci pembuatannya selama belum terkirim. `null` bila tidak dikenal HP. */
    suspend fun read(customerId: String): CustomerCredit? {
        val customer = customers.getCachedCustomerByServerId(customerId) ?: customers.getByClientGeneratedId(customerId) ?: return null
        val unsent = receivableDao().getUncountedDebts(
            customerLocalId = customer.localId,
            customerServerId = customer.serverId,
            countedUntil = customer.updatedAt,
            rejectedCode = V1SyncEngine.REVIEW_DISMISSED_CODE,
        )
        return CustomerCredit(
            customerId = customerId,
            limit = customer.creditLimit.toBigDecimal(),
            outstanding = customer.outstandingAmount.toBigDecimal(),
            unsent = unsent.fold(BigDecimal.ZERO) { sum, debt -> sum + debt.toBigDecimal() },
            dataAtMillis = customer.updatedAt,
        )
    }
}
