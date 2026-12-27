package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.PurchaseItemCommand
import id.dagara.app.data.model.Supplier
import id.dagara.app.ui.produk.harga.decimal
import id.dagara.app.ui.produk.harga.toInput
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

internal const val MAX_PURCHASE_ITEMS = 100
internal const val MAX_INVOICE_LENGTH = 100
internal const val MAX_NOTES_LENGTH = 1000
internal const val MAX_DUE_DAYS = 3650L

@Serializable
internal enum class BuyUnit { BASE, SECOND }

/** Data produk saat dipilih; ikut disimpan supaya isian bisa dipulihkan tanpa memuat ulang. */
@Serializable
internal data class FormProduct(
    val id: String,
    val name: String,
    val sku: String,
    val category: String = "",
    val baseUnitId: String? = null,
    val baseUnit: String,
    val secondUnitId: String? = null,
    val secondUnit: String? = null,
    val secondFactor: String? = null,
    /** Stok satuan dasar di [stockOutletId]; `null` = tidak diketahui. */
    val stock: String? = null,
    val stockOutletId: String? = null,
    /** HPP per satuan dasar; `null` atau 0 = belum diisi. */
    val averageCost: Long? = null,
    /** Harga jual per satuan dasar yang berlaku di kasir. */
    val sellingPrice: Long = 0,
    val isActive: Boolean = true,
    /** Sudah tidak ada di server. */
    val isMissing: Boolean = false,
) {
    val factor: BigDecimal? get() = secondFactor?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val hasSecondUnit: Boolean get() = !secondUnitId.isNullOrBlank() && factor != null

    fun unitName(unit: BuyUnit): String = if (unit == BuyUnit.SECOND) secondUnit.orEmpty().ifBlank { "satuan kedua" } else baseUnit
    fun unitId(unit: BuyUnit): String? = if (unit == BuyUnit.SECOND) secondUnitId else baseUnitId
    fun unitFactor(unit: BuyUnit): BigDecimal = if (unit == BuyUnit.SECOND) factor ?: BigDecimal.ONE else BigDecimal.ONE
}

/** Baris nota lama sebagai pembanding saat mencatat ulang. */
@Serializable
internal data class OldLine(
    val quantity: String,
    val unitName: String,
    val price: Long,
    /** Satuan di nota lama sudah tidak dipakai produk ini, jadi jumlah dan harganya tidak disalin. */
    val isUnitGone: Boolean = false,
)

/** [id] hanya pengenal kartu di layar. */
@Serializable
internal data class ItemInput(
    val id: Int,
    val product: FormProduct,
    val unit: BuyUnit = BuyUnit.BASE,
    val quantity: String = "",
    val price: String = "",
    val old: OldLine? = null,
)

@Serializable
internal data class FormSupplier(val id: String, val name: String, val termDays: Int, val isActive: Boolean = true)

@Serializable
internal enum class PayMethod(val label: String, val apiValue: String) {
    CASH("Tunai", "CASH"),
    TRANSFER("Transfer", "TRANSFER"),
    QRIS("QRIS", "QRIS"),
    TEMPO("Tempo", "TEMPO"),
}

/** Isian apa adanya: rupiah berupa angka saja, jumlah boleh memakai koma dan titik, tanggal ISO. */
@Serializable
internal data class BarangMasukForm(
    val date: String,
    val items: List<ItemInput> = emptyList(),
    val supplier: FormSupplier? = null,
    val outletId: String? = null,
    val invoiceNo: String = "",
    val method: PayMethod = PayMethod.CASH,
    /** Selain tempo: kosong (`null`) = dibayar penuh. */
    val paid: String? = null,
    val downPayment: String = "",
    val downPaymentMethod: PayMethod? = null,
    /** `null` = mengikuti tanggal diterima dan termin supplier. */
    val dueDate: String? = null,
    val notes: String = "",
) {
    val receivedOn: LocalDate? get() = date.toDateOrNull()
    val dueOn: LocalDate? get() = dueDate?.toDateOrNull() ?: receivedOn?.plusDays((supplier?.termDays ?: 0).toLong())
    val nextItemId: Int get() = (items.maxOfOrNull { it.id } ?: 0) + 1
}

internal fun String.toDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

internal enum class RecordMode {
    /** Nota lama sudah dibatalkan. */
    AGAIN,

    /** Nota lama masih aktif dan dibatalkan setelah nota yang benar tersimpan. */
    CORRECT,
}

/** Nota lama yang menjadi isian awal. */
@Serializable
internal data class FormSource(
    val purchaseId: String,
    val purchaseNumber: String,
    val supplierName: String,
    val mode: RecordMode,
    /** Isian awal dari nota lama; dipakai mengenali nota yang belum diubah sama sekali. */
    val original: BarangMasukForm,
    /** Waktu persis nota lama, dipakai lagi bila tanggalnya tidak diubah. */
    val occurredAt: String,
)

// ---------- produk dan supplier ----------

internal fun ProductCatalogDetail.toFormProduct(): FormProduct = product.toFormProduct(stock, retail?.price)

internal fun ProductCatalogItem.toFormProduct(): FormProduct = product.toFormProduct(stock, effectiveRetail?.price)

private fun ProductStock.toFormProduct(stock: CatalogStock?, sellingPrice: Long?) = FormProduct(
    id = productId,
    name = productName,
    sku = sku,
    category = categoryName,
    baseUnitId = baseUnitId,
    baseUnit = unitName.trim().ifEmpty { "satuan" },
    secondUnitId = secondaryUnitId?.takeIf { it.isNotBlank() && it != baseUnitId },
    secondUnit = secondaryUnitName,
    secondFactor = secondaryUnitFactor?.takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString(),
    stock = stock?.quantity?.toPlainString(),
    stockOutletId = stock?.outletId,
    averageCost = stock?.avgCost?.takeIf { it > 0L },
    sellingPrice = sellingPrice ?: (priceRetail - discount).setScale(0, RoundingMode.HALF_UP).toLong(),
    isActive = isActive,
)

internal fun Supplier.toFormSupplier() = FormSupplier(id, name, paymentTermDays.coerceAtLeast(0), isActive)

/**
 * Menambah [product]. Server menolak produk dan satuan yang sama dua kali dalam satu nota, jadi satuan lain dipakai
 * bila ada; `null` bila produk ini sudah ada dengan semua satuannya.
 */
internal fun BarangMasukForm.withProduct(product: FormProduct): BarangMasukForm? {
    val used = items.filter { it.product.id == product.id }.map { it.unit }
    val unit = BuyUnit.entries.firstOrNull { it !in used && (it == BuyUnit.BASE || product.hasSecondUnit) } ?: return null
    return copy(items = items + ItemInput(nextItemId, product, unit))
}

/** Data produk terbaru untuk semua barisnya; isian jumlah dan harga tetap. */
internal fun BarangMasukForm.withFreshProduct(product: FormProduct): BarangMasukForm = copy(
    items = items.map { item ->
        when {
            item.product.id != product.id -> item
            item.unit == BuyUnit.SECOND && !product.hasSecondUnit ->
                item.copy(product = product, unit = BuyUnit.BASE, quantity = "", price = "")
            else -> item.copy(product = product)
        }
    },
)

// ---------- perhitungan ----------

/** Angka satu baris memakai pembulatan server; `null` selama isiannya belum lengkap. */
internal data class ItemAmounts(
    val subtotal: Long,
    val baseQuantity: BigDecimal,
    val baseCost: Long,
)

internal fun ItemInput.amounts(): ItemAmounts? {
    val qty = quantity.decimal()?.takeIf { it.signum() > 0 } ?: return null
    val cost = price.toLongOrNull()?.takeIf { it > 0L } ?: return null
    val subtotal = (qty * BigDecimal.valueOf(cost)).setScale(0, RoundingMode.HALF_UP)
    if (subtotal > MAX_AMOUNT) return null
    val baseQuantity = (qty * product.unitFactor(unit)).setScale(2, RoundingMode.HALF_UP)
    if (baseQuantity.signum() <= 0) return null
    return ItemAmounts(
        subtotal = subtotal.toLong(),
        baseQuantity = baseQuantity,
        baseCost = subtotal.divide(baseQuantity, 0, RoundingMode.HALF_UP).toLong(),
    )
}

internal val MAX_AMOUNT: BigDecimal = BigDecimal("999999999999")

internal data class PaymentSummary(val total: Long, val paid: Long, val remaining: Long)

internal fun BarangMasukForm.payment(): PaymentSummary {
    val total = items.sumOf { it.amounts()?.subtotal ?: 0L }
    val paid = when {
        method == PayMethod.TEMPO -> downPayment.toLongOrNull() ?: 0L
        paid == null -> total
        else -> paid.toLongOrNull() ?: 0L
    }
    return PaymentSummary(total, paid, (total - paid).coerceAtLeast(0L))
}

/** Perkiraan stok dan HPP satu baris setelah nota disimpan. */
internal data class ItemEstimate(
    val stockBefore: BigDecimal,
    val stockAfter: BigDecimal,
    val costBefore: Long?,
    val costAfter: Long,
)

// ---------- kirim ----------

@Serializable
internal data class PurchaseLine(val productId: String, val unitId: String?, val quantity: String, val price: Long)

/** Isi permintaan yang dibekukan sebelum dikirim, supaya "Periksa lagi" mengirim hal yang persis sama. */
@Serializable
internal data class PurchaseContent(
    val supplierId: String,
    val outletId: String?,
    val date: String,
    val occurredAt: String,
    val invoiceNo: String?,
    val paymentMethod: String,
    val amountPaid: Long,
    val dueDays: Int?,
    val notes: String?,
    val items: List<PurchaseLine>,
) {
    /** Jam kirim tidak dihitung sebagai perubahan isi. */
    fun hasSameContent(other: PurchaseContent): Boolean = copy(occurredAt = "") == other.copy(occurredAt = "")

    fun toCommand(key: String) = CreatePurchaseCommand(
        supplierId = supplierId,
        invoiceNo = invoiceNo,
        paymentMethod = paymentMethod,
        amountPaid = BigDecimal.valueOf(amountPaid),
        notes = notes,
        dueDays = dueDays,
        items = items.map { PurchaseItemCommand(it.productId, BigDecimal(it.quantity), BigDecimal.valueOf(it.price), it.unitId) },
        idempotencyKey = key,
        outletId = outletId,
        occurredAt = occurredAt,
    )
}

/** Hanya dipanggil untuk isian yang sudah lolos [checkBarangMasuk]. */
internal fun BarangMasukForm.toContent(occurredAt: String): PurchaseContent {
    val payment = payment()
    val date = requireNotNull(receivedOn)
    return PurchaseContent(
        supplierId = requireNotNull(supplier).id,
        outletId = outletId,
        date = date.toString(),
        occurredAt = occurredAt,
        invoiceNo = invoiceNo.trim().ifEmpty { null },
        paymentMethod = (if (method == PayMethod.TEMPO) downPaymentMethod ?: PayMethod.CASH else method).apiValue,
        amountPaid = payment.paid,
        // Tanpa sisa tidak ada hutang, jadi tidak ada jatuh tempo.
        dueDays = if (payment.remaining > 0L) ChronoUnit.DAYS.between(date, requireNotNull(dueOn)).toInt() else null,
        notes = notes.trim().ifEmpty { null },
        items = items.map {
            PurchaseLine(
                productId = it.product.id,
                unitId = it.product.unitId(it.unit),
                quantity = requireNotNull(it.quantity.decimal()).stripTrailingZeros().toPlainString(),
                price = it.price.toLong(),
            )
        },
    )
}

/** Isi yang menentukan nota masih sama persis dengan nota lama; catatan bebas tidak dihitung. */
internal fun BarangMasukForm.isSameAs(other: BarangMasukForm): Boolean {
    fun BarangMasukForm.lines() = items.map { listOf(it.product.id, it.unit, it.quantity.decimal()?.toInput(), it.price) }
        .sortedBy { it.toString() }
    return lines() == other.lines() &&
        supplier?.id == other.supplier?.id &&
        outletId == other.outletId &&
        date == other.date &&
        invoiceNo.trim() == other.invoiceNo.trim() &&
        method == other.method &&
        payment() == other.payment() &&
        (payment().paid == 0L || downPaymentMethod == other.downPaymentMethod || method != PayMethod.TEMPO) &&
        (payment().remaining == 0L || dueOn == other.dueOn)
}

/** Ada isian yang akan hilang bila layar ditutup. */
internal fun BarangMasukForm.hasInputBeyond(initial: BarangMasukForm): Boolean =
    copy(items = items.map { it.copy(product = it.product.copy(stock = null, averageCost = null)) }) !=
        initial.copy(items = initial.items.map { it.copy(product = it.product.copy(stock = null, averageCost = null)) })
