package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.serialization.encodeToString

/**
 * Penjualan terakhir kasir ini, sampai transaksi baru dimulai. Bukan kiriman: tidak dihitung sebagai data yang belum
 * terkirim, dan hilang saat keluar akun.
 */
internal class CompletedSaleStore(private val store: PendingSubmissionStore?, private val clockMillis: () -> Long) {
    /** `false` bila HP gagal menyimpannya. */
    suspend fun save(sale: CompletedSale): Boolean = store == null || store.save(
        PendingSubmissionRecord(
            scope = PendingSubmissionScopes.LAST_SALE,
            idempotencyKey = sale.orderId,
            intentJson = sale.receiptNumber.ifEmpty { sale.orderId },
            payloadJson = CheckoutPersistenceJson.encodeToString(sale),
            status = PendingSubmissionStatus.IN_FLIGHT,
            createdAt = clockMillis(),
            updatedAt = clockMillis(),
        )
    )

    suspend fun load(): CompletedSale? = store?.load(PendingSubmissionScopes.LAST_SALE)?.payloadJson?.let { raw ->
        runSuspendCatching { CheckoutPersistenceJson.decodeFromString<CompletedSale>(raw) }.getOrNull()
    }

    suspend fun clear() {
        store?.clear(PendingSubmissionScopes.LAST_SALE)
    }
}
