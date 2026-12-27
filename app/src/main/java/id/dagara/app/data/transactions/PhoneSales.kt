package id.dagara.app.data.transactions

import id.dagara.app.data.local.database.OfflineHistoryFilter
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

enum class PhoneSaleState {
    NOT_SENT,

    /** Ditahan server sampai pemilik memutuskan. */
    IN_REVIEW,

    /** Sudah diterima server, tetapi daftar server yang termuat belum memuatnya. */
    JUST_SENT,
}

/** Penjualan yang tersimpan di HP dan belum ada di daftar server. */
data class PhoneSale(
    val localId: Long,
    val sale: CashTransaction,
    val state: PhoneSaleState,
    val shiftLocalId: Long? = null,
    val shiftServerId: String? = null,
) {
    /** Nota yang sama di server. Nomor yang diganti server (`-S1`) tetap dikenali lewat nomor lamanya. */
    fun isSameAs(server: CashTransaction): Boolean =
        server.id == sale.id || listOfNotNull(server.receiptId, server.originalReceiptId).any {
            it.isNotBlank() && it.trim().equals(sale.receiptId.trim(), ignoreCase = true)
        }
}

/**
 * Satu baris per nota: baris server selalu dipakai bila ada. Urutan server tidak diubah; nota di HP disisipkan sebelum baris server
 * pertama yang seharusnya tampil sesudahnya.
 */
fun mergeSales(
    server: List<CashTransaction>,
    phone: List<PhoneSale>,
    comesBefore: (phoneSale: CashTransaction, serverSale: CashTransaction) -> Boolean,
): List<CashTransaction> {
    val waiting = phone.filter { mine -> server.none(mine::isSameAs) }.map { it.sale }.toMutableList()
    if (waiting.isEmpty()) return server
    return buildList {
        server.forEach { row ->
            while (waiting.isNotEmpty() && comesBefore(waiting.first(), row)) add(waiting.removeAt(0))
            add(row)
        }
        addAll(waiting)
    }
}

/** Penjualan kasir ini yang tersimpan di HP. */
class PhoneSalesReader(
    private val dao: TransactionDao,
    private val loader: OfflineTransactionHistoryLoader,
    private val cashierId: () -> String?,
) {
    /** Yang belum diterima server, tanpa batas jumlah, terbaru dulu. Yang diputuskan "Jangan catat" tidak ikut. */
    fun observeUnsent(): Flow<List<PhoneSale>> {
        val owner = cashierId()?.trim()?.takeIf(String::isNotEmpty) ?: return flowOf(emptyList())
        return dao.observeUnsentOfCashier(owner).distinctUntilChanged().map { rows -> rows.mapNotNull { toPhoneSale(it) } }
    }

    suspend fun find(localId: Long): PhoneSale? = dao.getByLocalId(localId)?.let { toPhoneSale(it) }

    suspend fun load(filter: OfflineHistoryFilter) = loader.loadList(filter)

    fun matches(sale: PhoneSale, filter: OfflineHistoryFilter): Boolean = loader.matches(sale.sale, filter)

    /** Nota yang dibatalkan atau direfund di tempat lain ikut berubah di HP, supaya laporan offline tidak menghitungnya. */
    suspend fun copyStatuses(server: List<CashTransaction>, now: Long) = server.forEach { copyStatus(it.id, it.status, now) }

    suspend fun copyStatus(serverId: String, serverStatus: String, now: Long) {
        val status = serverStatus.trim().uppercase().takeIf(String::isNotEmpty) ?: return
        runSuspendCatching { dao.updateStatusByServerId(serverId, status, now) }
    }

    private suspend fun toPhoneSale(row: LocalTransactionEntity): PhoneSale? {
        val state = when (row.syncStatus) {
            SyncStatus.PENDING, SyncStatus.SYNCING, SyncStatus.FAILED, SyncStatus.CONFLICT -> PhoneSaleState.NOT_SENT
            SyncStatus.IN_REVIEW -> PhoneSaleState.IN_REVIEW
            SyncStatus.SYNCED -> PhoneSaleState.JUST_SENT
            SyncStatus.DISMISSED -> return null
        }
        return PhoneSale(row.localId, loader.summaryOf(row), state, row.cashSessionLocalId, row.cashSessionServerId?.takeIf(String::isNotBlank))
    }
}
