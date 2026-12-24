package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.harga.toInput
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

internal sealed interface PrefillResult {
    data class Ready(val source: FormSource) : PrefillResult

    /** [error] `null` = koneksi. */
    data class Failed(val error: RepositoryResult.Error?) : PrefillResult
}

/** Isian awal dari nota lama, dengan data produk dan supplier terbaru dari server. */
internal class PurchasePrefill(
    private val purchasingRepository: PurchasingRepository,
    private val catalogRepository: ProductCatalogRepository,
    private val zone: ZoneId,
) {
    suspend fun load(purchaseId: String, mode: RecordMode): PrefillResult {
        val purchase = when (val result = purchasingRepository.getPurchaseById(purchaseId)) {
            is RepositoryResult.Success -> result.data
            else -> return result.failed()
        }
        val supplier = when (val result = purchasingRepository.getSupplierById(purchase.supplierId)) {
            is RepositoryResult.Success -> result.data.toFormSupplier()
            is RepositoryResult.Error -> {
                if (result.httpStatus != 404) return result.failed()
                FormSupplier(purchase.supplierId, purchase.supplierName, termDays = 0, isActive = false)
            }
            else -> return result.failed()
        }
        val products = loadProducts(purchase.items) ?: return PrefillResult.Failed(null)
        val receivedAt = parseInstant(purchase.receivedAt.ifBlank { purchase.createdAt })
        val date = receivedAt?.atZone(zone)?.toLocalDate() ?: return PrefillResult.Failed(null)
        val lines = purchase.items.take(MAX_PURCHASE_ITEMS).mapIndexed { index, item ->
            item.toInput(index + 1, products.getValue(item.productId))
        }
        val isTempo = purchase.amountPaid < purchase.total
        val method = methodOf(purchase.paymentMethod)
        // Selisih hari dipakai, bukan tanggalnya, supaya jatuh tempo tetap benar dihitung dari tanggal diterima.
        val dueDays = purchase.debtDate?.toDateOrNull()?.let { from ->
            purchase.debtDueDate?.toDateOrNull()?.let { ChronoUnit.DAYS.between(from, it) }
        }
        val form = BarangMasukForm(
            date = date.toString(),
            items = lines,
            supplier = supplier,
            outletId = purchase.outletId,
            invoiceNo = purchase.supplierInvoiceNo.orEmpty(),
            method = if (isTempo) PayMethod.TEMPO else method ?: PayMethod.CASH,
            downPayment = purchase.amountPaid.takeIf { isTempo && it.signum() > 0 }?.rupiahInput().orEmpty(),
            downPaymentMethod = method.takeIf { isTempo },
            dueDate = dueDays?.takeIf { isTempo && it >= 0 && it != supplier.termDays.toLong() }?.let { date.plusDays(it).toString() },
            notes = purchase.notes.orEmpty(),
        )
        return PrefillResult.Ready(
            FormSource(
                purchaseId = purchaseId,
                purchaseNumber = purchase.purchaseNumber,
                supplierName = purchase.supplierName,
                mode = mode,
                original = form,
                occurredAt = purchase.receivedAt.ifBlank { purchase.createdAt },
            ),
        )
    }

    /** `null` bila ada yang gagal karena koneksi. Produk yang sudah tidak ada tetap ditampilkan supaya bisa dihapus. */
    private suspend fun loadProducts(items: List<PurchaseItemDetail>): Map<String, FormProduct>? {
        val byId = items.associateBy { it.productId }
        val loaded = mutableMapOf<String, FormProduct>()
        byId.keys.chunked(PARALLEL_LOADS).forEach { ids ->
            val results = coroutineScope { ids.map { id -> async { id to catalogRepository.getDetail(id) } }.awaitAll() }
            results.forEach { (id, result) ->
                loaded[id] = when {
                    result is RepositoryResult.Success -> result.data.toFormProduct()
                    result is RepositoryResult.Error && result.httpStatus == 404 -> byId.getValue(id).toMissingProduct()
                    else -> return null
                }
            }
        }
        return loaded
    }

    private companion object {
        const val PARALLEL_LOADS = 5
    }
}

private fun RepositoryResult<*>.failed() = PrefillResult.Failed(this as? RepositoryResult.Error)

private fun PurchaseItemDetail.toMissingProduct() = FormProduct(
    id = productId,
    name = productName,
    sku = "",
    baseUnitId = unitId,
    baseUnit = unitSymbol.ifBlank { "satuan" },
    isMissing = true,
)

private fun PurchaseItemDetail.toInput(id: Int, product: FormProduct): ItemInput {
    val price = priceAtTransaction.setScale(0, RoundingMode.HALF_UP)
    val unit = when {
        product.isMissing || unitId == null -> BuyUnit.BASE
        unitId == product.baseUnitId -> BuyUnit.BASE
        // Isi kemasan bisa berubah sejak nota lama; jumlah dan harga lamanya sudah tidak setara.
        unitId == product.secondUnitId && product.factor?.compareTo(unitFactor) == 0 -> BuyUnit.SECOND
        else -> null
    }
    val old = OldLine(quantity.toInput(), unitSymbol.ifBlank { product.baseUnit }, price.toLong(), isUnitGone = unit == null)
    return if (unit == null) ItemInput(id, product, old = old)
    else ItemInput(id, product, unit, quantity.toInput(), price.toPlainString(), old)
}

private fun methodOf(raw: String?): PayMethod? = when (raw?.trim()?.lowercase()) {
    "cash", "tunai" -> PayMethod.CASH
    "transfer" -> PayMethod.TRANSFER
    "qris" -> PayMethod.QRIS
    else -> null
}

private fun BigDecimal.rupiahInput(): String = setScale(0, RoundingMode.HALF_UP).toPlainString()

internal fun parseInstant(raw: String): Instant? =
    runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull() ?: runCatching { Instant.parse(raw) }.getOrNull()
