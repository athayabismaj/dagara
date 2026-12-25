package id.dagara.app.ui.syncreviews

import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import id.dagara.app.data.repository.v1.SyncReviewSaleItem
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal
import java.time.LocalDate

/** Barang yang dihitung (opname) sesudah terjual: stoknya sudah tidak memuat barang itu, jadi terpotong dua kali. */
data class CountedAfterSale(
    val productId: String,
    val name: String,
    val countedOn: LocalDate,
    /** `null` bila satuan jualnya sudah tidak dikenal, sehingga jumlah satuan dasarnya tidak bisa dihitung. */
    val raiseBy: BigDecimal?,
    val unitName: String,
    val currentStock: BigDecimal,
    /** Urutan jual dan hitung tidak bisa dipastikan (tanggalnya sama, atau jam HP salah). */
    val isOrderUnknown: Boolean,
)

sealed interface SyncReviewStockCheck {
    data object NotNeeded : SyncReviewStockCheck
    data object Loading : SyncReviewStockCheck

    /** [unchecked] berisi nama barang yang riwayat opnamenya gagal dimuat; tidak pernah dianggap aman. */
    data class Done(
        val outletId: String?,
        val counted: List<CountedAfterSale> = emptyList(),
        val unchecked: List<String> = emptyList(),
    ) : SyncReviewStockCheck
}

class SyncReviewStockChecker(
    private val loadProduct: suspend (productId: String, outletId: String) -> ProductCatalogDetail?,
    private val outletOfSession: suspend (sessionId: String) -> String?,
    private val outletIds: suspend () -> List<String>,
) {
    suspend fun check(review: OwnerSyncReviewItem): SyncReviewStockCheck {
        val items = review.summary.sale?.items.orEmpty().filter { it.foundOnServer }
        if (items.isEmpty()) return SyncReviewStockCheck.NotNeeded
        val outletId = withTimeoutOrNull(TIMEOUT_MILLIS) { resolveOutlet(review) }
        val soldAt = review.summary.recordedTime
        if (outletId == null || soldAt == null) {
            return SyncReviewStockCheck.Done(outletId, unchecked = items.map { it.displayName() }.distinct())
        }
        val permits = Semaphore(PARALLEL_LOADS)
        val results = coroutineScope {
            items.groupBy { it.productId }.map { (productId, lines) ->
                async {
                    val detail = withTimeoutOrNull(TIMEOUT_MILLIS) {
                        permits.withPermit { runSuspendCatching { loadProduct(productId, outletId) }.getOrNull() }
                    }
                    lines to detail
                }
            }.awaitAll()
        }
        return SyncReviewStockCheck.Done(
            outletId = outletId,
            counted = results.mapNotNull { (lines, detail) -> detail?.let { countedAfterSale(lines, it, soldAt) } },
            unchecked = results.filter { (_, detail) -> !detail.hasReadableCountDate() }.map { (lines, _) -> lines.first().displayName() },
        )
    }

    /** Outlet dari shift-nya; tanpa shift, hanya pasti bila tokonya punya satu outlet. */
    private suspend fun resolveOutlet(review: OwnerSyncReviewItem): String? {
        val fromSession = review.cashSessionId?.let { id -> runSuspendCatching { outletOfSession(id) }.getOrNull() }
        return fromSession ?: runSuspendCatching { outletIds() }.getOrNull()?.singleOrNull()
    }

    private companion object {
        const val PARALLEL_LOADS = 4
        const val TIMEOUT_MILLIS = 10_000L
    }
}

private fun SyncReviewSaleItem.displayName() = name ?: "Barang tanpa nama"

private fun ProductCatalogDetail?.hasReadableCountDate(): Boolean {
    val stock = this?.stock ?: return false
    return stock.lastCountedAt.isNullOrBlank() || stock.lastCountedAt.toDateOrNull() != null
}

private fun String.toDateOrNull(): LocalDate? = runCatching { LocalDate.parse(trim().take(10)) }.getOrNull()

/** Batas umur shift offline; jam HP yang salah membuat waktu jual sebenarnya berada di suatu tempat dalam rentang ini. */
private const val WRONG_CLOCK_WINDOW_DAYS = 3L

private fun countedAfterSale(
    lines: List<SyncReviewSaleItem>,
    detail: ProductCatalogDetail,
    soldAt: SyncReviewRecordedTime,
): CountedAfterSale? {
    val stock = detail.stock ?: return null
    val countedOn = stock.lastCountedAt?.toDateOrNull() ?: return null
    val earliestSale = if (soldAt.isServerReceiveTime) soldAt.date.minusDays(WRONG_CLOCK_WINDOW_DAYS) else soldAt.date
    if (countedOn < earliestSale) return null
    val quantities = lines.map { it.baseQuantity(detail) }
    return CountedAfterSale(
        productId = lines.first().productId,
        name = lines.first().displayName(),
        countedOn = countedOn,
        raiseBy = if (quantities.any { it == null }) null else quantities.filterNotNull().fold(BigDecimal.ZERO, BigDecimal::add),
        unitName = detail.product.unitName,
        currentStock = stock.quantity,
        isOrderUnknown = countedOn <= soldAt.date,
    )
}

private fun SyncReviewSaleItem.baseQuantity(detail: ProductCatalogDetail): BigDecimal? = when (unitId) {
    null, detail.product.baseUnitId -> quantity
    detail.product.secondaryUnitId -> detail.product.secondaryUnitFactor?.let { quantity?.multiply(it) }
    else -> null
}
