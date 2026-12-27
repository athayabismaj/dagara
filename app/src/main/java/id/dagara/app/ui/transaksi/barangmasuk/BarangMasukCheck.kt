package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.costing.MovingAverageCalculator
import id.dagara.app.ui.common.UNREADABLE_NUMBER
import id.dagara.app.ui.common.isUnreadableNumber
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.harga.FieldIssue
import id.dagara.app.ui.produk.harga.decimal
import id.dagara.app.ui.transaksi.formatQtyClean
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal data class ItemCheck(
    val product: FieldIssue? = null,
    val quantity: FieldIssue? = null,
    val price: FieldIssue? = null,
) {
    val first: FieldIssue? get() = listOfNotNull(product, quantity, price).let { all -> all.firstOrNull { !it.isMissing } ?: all.firstOrNull() }
}

internal data class BarangMasukCheck(
    val items: Map<Int, ItemCheck> = emptyMap(),
    val noItems: FieldIssue? = null,
    val supplier: FieldIssue? = null,
    val outlet: FieldIssue? = null,
    val date: FieldIssue? = null,
    val paid: FieldIssue? = null,
    val downPaymentMethod: FieldIssue? = null,
    val due: FieldIssue? = null,
) {
    private val issues: List<FieldIssue>
        get() = (listOf(noItems) + items.values.map { it.first } + listOf(supplier, outlet, date, paid, downPaymentMethod, due))
            .filterNotNull()

    /** Yang perlu dibetulkan, urut dari atas layar; isian yang salah disebut lebih dulu daripada yang belum diisi. */
    val firstIssue: FieldIssue? get() = issues.firstOrNull { !it.isMissing } ?: issues.firstOrNull()
    val firstBlocker: String? get() = firstIssue?.message

    val isValid: Boolean get() = issues.isEmpty()
}

/**
 * Aturan yang sama dengan server. [needsOutlet] = usaha punya lebih dari satu outlet, sehingga tujuannya harus dipilih.
 */
internal fun checkBarangMasuk(form: BarangMasukForm, today: LocalDate, needsOutlet: Boolean): BarangMasukCheck {
    val payment = form.payment()
    val received = form.receivedOn
    val isPriced = form.items.isNotEmpty() && form.items.all { it.amounts() != null }
    return BarangMasukCheck(
        items = form.items.associate { it.id to checkItem(it, form) },
        noItems = if (form.items.isEmpty()) FieldIssue("Tambahkan barang dulu.", isMissing = true) else null,
        supplier = when {
            form.supplier == null -> FieldIssue("Pilih supplier.", isMissing = true)
            !form.supplier.isActive -> FieldIssue("Supplier ini nonaktif. Pilih supplier lain.")
            else -> null
        },
        outlet = if (needsOutlet && form.outletId.isNullOrBlank()) FieldIssue("Pilih outlet tujuan.", isMissing = true) else null,
        date = when {
            received == null -> FieldIssue("Pilih tanggal diterima.", isMissing = true)
            received.isAfter(today) -> FieldIssue("Tanggal diterima tidak boleh di masa depan.")
            else -> null
        },
        paid = if (isPriced) checkPaid(form, payment) else null,
        downPaymentMethod = if (form.method == PayMethod.TEMPO && payment.paid > 0L && form.downPaymentMethod == null) {
            FieldIssue("Pilih DP dibayar lewat apa.", isMissing = true)
        } else {
            null
        },
        due = if (isPriced && payment.remaining > 0L) checkDue(form) else null,
    )
}

private fun checkItem(item: ItemInput, form: BarangMasukForm): ItemCheck {
    val quantity = item.quantity.decimal()
    val price = item.price.toLongOrNull()
    val isDuplicate = form.items.any { it.id < item.id && it.product.id == item.product.id && it.unit == item.unit }
    val base = item.product.baseUnit
    return ItemCheck(
        product = when {
            item.product.isMissing -> FieldIssue("${item.product.name} sudah tidak ada. Hapus dari nota.")
            !item.product.isActive -> FieldIssue("${item.product.name} nonaktif. Aktifkan dulu produknya, atau hapus dari nota.")
            isDuplicate -> FieldIssue("${item.product.name} dengan satuan ini sudah ada di nota. Gabungkan jumlahnya.")
            else -> null
        },
        quantity = when {
            isUnreadableNumber(item.quantity) -> FieldIssue(UNREADABLE_NUMBER)
            quantity == null -> FieldIssue("Isi jumlah ${item.product.name}.", isMissing = true)
            quantity.signum() <= 0 -> FieldIssue("Jumlah harus lebih dari 0.")
            (quantity * item.product.unitFactor(item.unit)).setScale(2, RoundingMode.HALF_UP).signum() <= 0 ->
                FieldIssue("Jumlahnya terlalu kecil.")
            else -> null
        },
        price = when {
            price == null -> FieldIssue("Isi harga ${item.product.name}.", isMissing = true)
            price <= 0L -> FieldIssue("Harga tidak boleh Rp 0. Untuk barang bonus, bagi total nota ke semua barang.")
            quantity == null || quantity.signum() <= 0 -> null
            quantity * BigDecimal.valueOf(price) > MAX_AMOUNT -> FieldIssue("Totalnya terlalu besar. Periksa jumlah dan harganya.")
            (item.amounts()?.baseCost ?: 1L) < 1L -> FieldIssue("Harga per $base kurang dari Rp 1. Periksa jumlah dan satuannya.")
            else -> null
        },
    )
}

private fun checkPaid(form: BarangMasukForm, payment: PaymentSummary): FieldIssue? = when {
    form.method == PayMethod.TEMPO && payment.paid >= payment.total ->
        FieldIssue("DP harus di bawah total. Kalau sudah lunas, pilih Tunai, Transfer, atau QRIS.")
    form.method == PayMethod.TEMPO -> null
    payment.paid <= 0L -> FieldIssue("Isi jumlah dibayar, atau pilih Tempo bila belum dibayar.", isMissing = true)
    payment.paid > payment.total -> FieldIssue("Jumlah dibayar melebihi total ${formatRupiahFull(payment.total)}.")
    else -> null
}

private fun checkDue(form: BarangMasukForm): FieldIssue? {
    val received = form.receivedOn ?: return null
    val due = form.dueOn ?: return FieldIssue("Pilih jatuh tempo.", isMissing = true)
    return when {
        due.isBefore(received) -> FieldIssue("Jatuh tempo tidak boleh sebelum tanggal diterima.")
        ChronoUnit.DAYS.between(received, due) > MAX_DUE_DAYS -> FieldIssue("Jatuh tempo paling lama 10 tahun.")
        else -> null
    }
}

/** Jatuh tempo sah tetapi sudah lewat, misalnya nota lama yang baru dicatat sekarang. */
internal fun BarangMasukForm.isDuePassed(today: LocalDate): Boolean {
    val received = receivedOn ?: return false
    val due = dueOn ?: return false
    return payment().remaining > 0L && !due.isBefore(received) && due.isBefore(today)
}

// ---------- perkiraan ----------

/**
 * Perkiraan "Stok 9 → 19, HPP …" memakai rumus server, berurutan untuk produk yang muncul dua kali dengan satuan
 * berbeda. Barang yang stoknya tidak diketahui untuk outlet tujuan tidak punya perkiraan.
 */
internal fun BarangMasukForm.estimates(): Map<Int, ItemEstimate> {
    val positions = mutableMapOf<String, Pair<BigDecimal, Long>>()
    return buildMap {
        items.forEach { item ->
            val product = item.product
            val amounts = item.amounts() ?: return@forEach
            val isOtherOutlet = outletId != null && product.stockOutletId != null && outletId != product.stockOutletId
            val known = product.stock?.toBigDecimalOrNull()?.takeUnless { isOtherOutlet } ?: return@forEach
            val (stock, cost) = positions[product.id] ?: (known to (product.averageCost ?: 0L))
            val estimate = ItemEstimate(
                stockBefore = stock,
                stockAfter = stock + amounts.baseQuantity,
                costBefore = cost.takeIf { it > 0L },
                costAfter = MovingAverageCalculator.calculateNewCogs(
                    existingStock = stock,
                    existingCogs = BigDecimal.valueOf(cost),
                    incomingQuantity = amounts.baseQuantity,
                    incomingPrice = BigDecimal.valueOf(amounts.baseCost),
                    scale = 0,
                ).toLong(),
            )
            positions[product.id] = estimate.stockAfter to estimate.costAfter
            put(item.id, estimate)
        }
    }
}

// ---------- peringatan ----------

private val FAR_PRICE_DIFFERENCE = BigDecimal("0.30")
private val WRONG_UNIT_RATIO = BigDecimal(5)
private val UNUSUAL_QUANTITY_RATIO = BigDecimal(3)
internal const val MIN_PURCHASE_HISTORY = 3
internal const val MAX_PURCHASE_HISTORY = 5

/**
 * Peringatan salah ketik, tidak pernah menghalangi simpan. [history] = jumlah satuan dasar beberapa pembelian terakhir
 * per produk; produk yang riwayatnya gagal dimuat atau kurang dari [MIN_PURCHASE_HISTORY] tidak diperingatkan.
 */
internal fun BarangMasukForm.warnings(history: Map<String, List<BigDecimal>>): Map<Int, List<String>> {
    val totals = items.groupBy { it.product.id }
        .mapValues { (_, lines) -> lines.fold(BigDecimal.ZERO) { sum, line -> sum + (line.amounts()?.baseQuantity ?: BigDecimal.ZERO) } }
    return items.mapNotNull { item ->
        val amounts = item.amounts() ?: return@mapNotNull null
        val messages = listOfNotNull(
            priceWarning(item.product, amounts.baseCost),
            sellingPriceWarning(item.product, amounts.baseCost),
            quantityWarning(item.product, totals.getValue(item.product.id), history[item.product.id].orEmpty()),
        )
        (item.id to messages).takeIf { messages.isNotEmpty() }
    }.toMap()
}

private fun priceWarning(product: FormProduct, baseCost: Long): String? {
    val average = product.averageCost?.takeIf { it > 0L } ?: return null
    val cost = BigDecimal.valueOf(baseCost)
    val usual = BigDecimal.valueOf(average)
    val compared = "${formatRupiahFull(baseCost)} per ${product.baseUnit}, HPP sekarang ${formatRupiahFull(average)}."
    if (cost >= usual * WRONG_UNIT_RATIO || cost * WRONG_UNIT_RATIO <= usual) {
        return "$compared Mungkin salah satuan atau kelebihan nol."
    }
    val difference = (cost - usual).divide(usual, 4, RoundingMode.HALF_UP)
    if (difference.abs() <= FAR_PRICE_DIFFERENCE) return null
    val percent = (difference.abs() * BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toPlainString()
    return "$compared Lebih ${if (difference.signum() > 0) "mahal" else "murah"} $percent%, periksa lagi harganya."
}

private fun sellingPriceWarning(product: FormProduct, baseCost: Long): String? {
    if (product.sellingPrice <= 0L || baseCost < product.sellingPrice) return null
    val relation = if (baseCost == product.sellingPrice) "sama dengan" else "di atas"
    return "Harga beli ${formatRupiahFull(baseCost)} per ${product.baseUnit} $relation harga jual ${formatRupiahFull(product.sellingPrice)}."
}

private fun quantityWarning(product: FormProduct, quantity: BigDecimal, history: List<BigDecimal>): String? {
    if (history.size < MIN_PURCHASE_HISTORY) return null
    val usual = median(history.take(MAX_PURCHASE_HISTORY))
    if (usual.signum() <= 0 || quantity <= usual * UNUSUAL_QUANTITY_RATIO) return null
    return "Jumlahnya ${formatQtyClean(quantity)} ${product.baseUnit}, biasanya sekitar ${formatQtyClean(usual)} ${product.baseUnit} sekali beli."
}

internal fun median(values: List<BigDecimal>): BigDecimal {
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle]
    else (sorted[middle - 1] + sorted[middle]).divide(BigDecimal(2), 2, RoundingMode.HALF_UP)
}
