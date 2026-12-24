package id.dagara.app.ui.produk.sesuaikan

import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockAdjustmentRecord
import id.dagara.app.data.model.StockPosition
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockAdjustmentRepository
import java.math.BigDecimal

/** Nasib satu kiriman menurut catatan server. */
internal sealed interface Settlement {
    data class Saved(val number: String) : Settlement

    /** Stok sudah berubah dan kiriman ini tidak tercatat: pasti tidak tersimpan, dan tidak bisa tersimpan lagi. */
    data class StockChanged(val position: StockPosition) : Settlement

    /** Belum tercatat dan versinya masih sama: mengirim isi yang sama aman, server menerima paling banyak satu. */
    data object NotRecorded : Settlement

    /** Saldo awal barang ini sudah diisi orang lain, atau barangnya sudah punya mutasi. */
    data class OpeningClosed(val position: StockPosition, val isTaken: Boolean) : Settlement

    /** Server belum bisa ditanya. */
    data class Unknown(val error: RepositoryResult.Error?) : Settlement
}

/**
 * Memastikan apakah satu kiriman sudah tersimpan. Hanya membaca, tidak pernah mengirim ulang.
 *
 * Server mencatat `expectedVersion` di setiap penyesuaian dan menerima satu versi hanya sekali, jadi versi itulah
 * pengenalnya. Saldo awal tidak membawa versi, tetapi hanya bisa sekali per produk dan outlet.
 */
internal class AdjustmentSettler(
    private val repository: StockAdjustmentRepository,
    private val userId: String?,
) {
    suspend fun settle(content: AdjustContent): Settlement {
        // Stok dibaca lebih dulu. Dengan urutan sebaliknya, kiriman yang baru tiba di antara dua permintaan ini akan
        // terlihat sebagai "stok berubah" padahal kiriman itu sendiri yang mengubahnya.
        val position = when (val result = repository.getPosition(content.productId, content.outletId)) {
            is RepositoryResult.Success -> result.data
            else -> return Settlement.Unknown(result as? RepositoryResult.Error)
        }
        val isOpening = content.type == AdjustType.OPENING
        var page = 1
        while (page <= MAX_PAGES) {
            val records = when (val result = repository.getAdjustments(content.productId, content.outletId, page)) {
                is RepositoryResult.Success -> result.data
                else -> return Settlement.Unknown(result as? RepositoryResult.Error)
            }
            records.records.firstOrNull { it.isFrom(content) }?.let { return Settlement.Saved(it.number) }
            if (isOpening && records.records.any { it.type == StockAdjustmentCommand.OPENING_BALANCE }) {
                return Settlement.OpeningClosed(position, isTaken = true)
            }
            val isPastVersion = records.records.any { (it.expectedVersion ?: Long.MAX_VALUE) < (content.expectedVersion ?: 0L) }
            if (!records.hasMore || isPastVersion) return notFound(content, position)
            page++
        }
        return Settlement.Unknown(null)
    }

    private fun notFound(content: AdjustContent, position: StockPosition): Settlement = when {
        content.expectedVersion == null ->
            if (position.hasStockHistory) Settlement.OpeningClosed(position, isTaken = false) else Settlement.NotRecorded
        position.version > content.expectedVersion -> Settlement.StockChanged(position)
        else -> Settlement.NotRecorded
    }

    private fun StockAdjustmentRecord.isFrom(content: AdjustContent): Boolean {
        val isSameKind = type == content.type.apiValue &&
            quantityAfter.compareTo(BigDecimal(content.quantity)) == 0 &&
            (userId.isNullOrBlank() || createdBy.equals(userId, ignoreCase = true))
        return isSameKind && if (content.expectedVersion != null) {
            expectedVersion == content.expectedVersion
        } else {
            unitCost == content.unitCost && occurredOn?.toString() == content.date
        }
    }

    private companion object {
        const val MAX_PAGES = 10
    }
}
