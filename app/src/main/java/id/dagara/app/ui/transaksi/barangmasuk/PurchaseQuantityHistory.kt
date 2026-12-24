package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.PURCHASE_VOIDED_STATUS
import java.math.BigDecimal

/**
 * Jumlah beli yang biasa, dalam satuan dasar, untuk peringatan salah ketik. Pembelian yang sudah dibatalkan tidak ikut.
 * `null` bila tidak bisa dipastikan; form tetap bisa disimpan tanpa peringatan jumlah.
 */
internal class PurchaseQuantityHistory(
    private val inventoryRepository: InventoryRepository,
    private val purchasingRepository: PurchasingRepository,
) {
    /** [excludedNumber] = nota yang sedang diganti; masih aktif tetapi sudah diketahui salah. */
    suspend fun load(productId: String, excludedNumber: String?): List<BigDecimal>? {
        val movements = (inventoryRepository.getPurchaseMovements(productId, MOVEMENT_LIMIT) as? RepositoryResult.Success)?.data
            ?: return null
        val purchases = movements.filter { it.qtyIn.signum() > 0 }
        // Tanpa nomor nota tidak ketahuan mana yang sudah dibatalkan.
        if (purchases.any { it.referenceNumber.isNullOrBlank() }) return null
        val byNumber = purchases.groupBy { it.referenceNumber.orEmpty() }.filterKeys { it != excludedNumber }
        if (byNumber.size < MIN_PURCHASE_HISTORY) return emptyList()
        val voided = voidedNumbers(purchases) ?: return null
        return byNumber.filterKeys { it !in voided }.values.take(MAX_PURCHASE_HISTORY)
            .map { lines -> lines.fold(BigDecimal.ZERO) { sum, line -> sum + line.qtyIn } }
    }

    private suspend fun voidedNumbers(purchases: List<StockMovement>): Set<String>? {
        // Selisih zona waktu server dan toko bisa menggeser tanggal satu hari.
        val since = purchases.minOf { it.occurredAt }.take(ISO_DATE_LENGTH).toDateOrNull()?.minusDays(1) ?: return null
        val page = purchasingRepository.getPurchases(
            page = 1,
            limit = VOIDED_LIMIT,
            startDate = since.toString(),
            status = PURCHASE_VOIDED_STATUS,
            sort = null,
            includeSummary = false,
            includeVoided = true,
        )
        val result = (page as? RepositoryResult.Success)?.data ?: return null
        if (result.total > result.data.size) return null
        return result.data.mapTo(mutableSetOf()) { it.purchaseNumber }
    }

    private companion object {
        const val MOVEMENT_LIMIT = 30
        const val VOIDED_LIMIT = 100
        const val ISO_DATE_LENGTH = 10
    }
}
