package id.dagara.app.data.local.stock

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.dao.TransactionItemDao
import id.dagara.app.data.local.dao.UnsentStockLine
import id.dagara.app.data.local.model.AppSettingKeys
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.OfflineSyncCoordinator
import id.dagara.app.data.sync.catalog.DeltaSyncPolicy
import id.dagara.app.data.sync.v1.V1SyncEngine
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant

/**
 * Stok di HP = stok server − penjualan offline yang belum terkirim. Angka server tidak pernah disimpan mentah selama masih
 * ada penjualan di HP ini yang belum dikenal server.
 */
class UnsentStockReader(
    private val itemDao: () -> TransactionItemDao,
    private val isSending: () -> Boolean = { OfflineSyncCoordinator.isSyncing.value },
) {
    /** Baca sebelum bertanya ke server, lalu cocokkan jawabannya dengan [reconcile]. */
    suspend fun read(): UnsentStock = UnsentStock(
        itemDao().getAllUnsentStockLines(rejectedCode = V1SyncEngine.REVIEW_DISMISSED_CODE).distinctBy { it.itemLocalId },
    )

    /** [before] dibaca sebelum jawaban server diminta. */
    suspend fun reconcile(before: UnsentStock): StockReconciliation {
        val after = read()
        val isSending = isSending()
        val stillUnsent = after.lines.mapTo(HashSet()) { it.transactionLocalId }
        val settledMeanwhile = before.lines.filter { it.transactionLocalId !in stillUnsent }
        val maybeCounted = after.lines.filter { it.mayAlreadyBeCounted(isSending) }
        return StockReconciliation(
            unsentByProduct = after.quantities,
            undecided = (settledMeanwhile + maybeCounted).mapNotNullTo(HashSet()) { it.productServerId },
        )
    }

    /** Kirimannya pernah berangkat tanpa jawaban yang pasti, jadi server bisa saja sudah memotong stoknya. */
    private fun UnsentStockLine.mayAlreadyBeCounted(isSending: Boolean): Boolean = when (status) {
        SyncStatus.SYNCING -> true
        SyncStatus.PENDING -> isSending || (retryCount > 0 && httpStatus !in CERTAIN_REFUSALS)
        else -> false
    }

    private companion object {
        val CERTAIN_REFUSALS = setOf(409, 429)
    }
}

class UnsentStock(internal val lines: List<UnsentStockLine>) {
    /** Satuan dasar per produk. */
    val quantities: Map<String, BigDecimal> by lazy {
        lines.filter { it.productServerId != null }.groupBy { it.productServerId!! }
            .mapValues { (_, rows) -> rows.sumOf { it.inBaseUnit() } }
    }

    private fun UnsentStockLine.inBaseUnit(): BigDecimal =
        baseQuantity ?: quantity.toBigDecimal().multiply(conversionFactor ?: BigDecimal.ONE)
}

class StockReconciliation(
    private val unsentByProduct: Map<String, BigDecimal>,
    /** Belum pasti angka server sudah memuat penjualan HP ini atau belum: angka di HP dipertahankan. */
    private val undecided: Set<String>,
) {
    fun keepsLocalStock(productId: String): Boolean = productId in undecided

    fun stockFor(productId: String, serverStock: BigDecimal): BigDecimal =
        serverStock - (unsentByProduct[productId] ?: BigDecimal.ZERO)
}

/**
 * Sinkron stok hanya meminta yang berubah sejak sinkron terakhir. Stok yang sempat dilewati atau baru pasti belakangan
 * harus diminta lagi walau sudah lama berubah; batas waktunya dicatat di sini.
 */
class StockRecheck(private val settings: AppSettingDao) {
    suspend fun since(): String? = settings.getValue(KEY)?.takeIf(String::isNotBlank)

    suspend fun request(since: Instant) {
        val current = DeltaSyncPolicy.parseInstant(since())
        if (current != null && current <= since) return
        settings.upsert(AppSettingEntity(key = KEY, value = since.toString(), updatedAt = System.currentTimeMillis()))
    }

    /** Penjualan ini sudah diputuskan server; stoknya di server berubah paling cepat saat penjualan itu dibuat. */
    suspend fun requestSinceSale(occurredAtMillis: Long) =
        request(Instant.ofEpochMilli(occurredAtMillis.coerceAtLeast(0L)).minus(CLOCK_MARGIN))

    /** Semua stok diminta ulang: yang tidak jadi dicatat tidak pernah mengubah stok server, jadi tidak punya waktu perubahan. */
    suspend fun requestAll() = request(Instant.EPOCH)

    /** Selesai diminta ulang; permintaan baru yang datang sementara itu tetap disimpan. */
    suspend fun clear(handled: String?) {
        if (handled != null && since() == handled) settings.deleteByKeys(listOf(KEY))
    }

    private companion object {
        // Berawalan sama dengan penanda sinkron lain, jadi ikut terhapus saat pindah usaha.
        const val KEY = AppSettingKeys.DELTA_CURSOR_PREFIX + "stock_recheck"
        val CLOCK_MARGIN: Duration = Duration.ofHours(1)
    }
}
