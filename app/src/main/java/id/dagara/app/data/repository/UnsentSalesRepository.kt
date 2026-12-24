package id.dagara.app.data.repository

import id.dagara.app.data.local.dao.TransactionItemDao
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.V1SyncEngine
import java.math.BigDecimal

/** Penjualan offline satu produk yang belum mengurangi stok di server. Penjualan di perangkat lain tidak diketahui. */
data class UnsentSales(
    val saleCount: Int = 0,
    /** Satuan dasar. */
    val quantity: BigDecimal = BigDecimal.ZERO,
    /** Bagian [saleCount] yang hanya bisa dikirim dari akun kasir lain. */
    val otherAccountCount: Int = 0,
    /** Bagian [saleCount] yang sudah di server dan menunggu keputusan pemilik. */
    val reviewCount: Int = 0,
) {
    val isEmpty: Boolean get() = saleCount == 0

    /** Bisa dikirim sekarang dari akun yang sedang masuk. */
    val sendableCount: Int get() = saleCount - otherAccountCount - reviewCount
}

fun interface UnsentSalesRepository {
    suspend fun getUnsentSales(productId: String): UnsentSales
}

/** Hanya membaca antrean di perangkat; tidak mengubah atau mengirim apa pun. */
class LocalUnsentSalesRepository(
    private val itemDao: () -> TransactionItemDao,
    private val activeUserId: () -> String?,
) : UnsentSalesRepository {
    override suspend fun getUnsentSales(productId: String): UnsentSales = runSuspendCatching {
        val sales = itemDao().getUnsentSaleLines(productId, rejectedCode = V1SyncEngine.REVIEW_DISMISSED_CODE)
            .distinctBy { it.itemLocalId }
            .groupBy { it.transactionLocalId }
            .values
        val userId = activeUserId()?.trim()
        val (review, waiting) = sales.partition { it.first().status == SyncStatus.IN_REVIEW }
        UnsentSales(
            saleCount = sales.size,
            quantity = sales.flatten().sumOf { line ->
                line.baseQuantity ?: line.quantity.toBigDecimal().multiply(line.conversionFactor ?: BigDecimal.ONE)
            },
            otherAccountCount = waiting.count { it.first().ownerUserId?.trim() != userId },
            reviewCount = review.size,
        )
    }.getOrElse { UnsentSales() }
}
