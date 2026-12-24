package id.dagara.app.ui.produk.sesuaikan

import id.dagara.app.data.costing.MovingAverageCalculator
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockPosition
import id.dagara.app.ui.produk.harga.FieldIssue
import id.dagara.app.ui.produk.harga.decimal
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Jenis penyesuaian. [apiValue] sama dengan `adjustmentType` server. */
@Serializable
internal enum class AdjustType(val apiValue: String, val label: String) {
    /** Hasil hitung semua barang; menetapkan stok. */
    OPNAME("OPNAME", "Opname"),

    /** Membetulkan catatan yang salah; menetapkan stok. */
    CORRECTION("CORRECTION", "Koreksi"),

    /** Yang diisi jumlah yang berkurang, yang dikirim sisa stoknya. */
    DAMAGE("DAMAGE", "Rusak / retur"),

    /** Hanya untuk barang yang belum punya mutasi. */
    OPENING(StockAdjustmentCommand.OPENING_BALANCE, "Saldo awal"),
    ;

    /** Pengguna mengisi jumlah barang yang ada, bukan jumlah yang berkurang. */
    val setsStock: Boolean get() = this != DAMAGE
}

/** Isian apa adanya: jumlah boleh memakai koma, rupiah angka saja, tanggal ISO. */
@Serializable
internal data class AdjustForm(
    val type: AdjustType = AdjustType.OPNAME,
    val quantity: String = "",
    /** [quantity] dalam satuan kedua produk. */
    val inSecondUnit: Boolean = false,
    /** Harga beli per satuan dasar. */
    val unitCost: String = "",
    /** Tanggal saldo awal. */
    val date: String = "",
    val notes: String = "",
) {
    /** Ada ketikan yang hilang bila barang diganti. Jenis dan tanggal cukup dipilih lagi. */
    val hasInput: Boolean get() = quantity.isNotEmpty() || unitCost.isNotEmpty() || notes.isNotBlank()
}

/**
 * Stok yang dilihat pengguna saat mengisi. Ikut disimpan bersama kiriman supaya isian bisa dipulihkan dan perubahan
 * sesudahnya bisa dijelaskan.
 */
@Serializable
internal data class StockBasis(
    val productId: String,
    val outletId: String,
    val name: String,
    val sku: String,
    val category: String,
    val unit: String,
    val quantity: String,
    val version: Long,
    /** `null` atau 0 = belum diisi atau tidak boleh dilihat. */
    val avgCost: Long? = null,
    /** Sudah punya mutasi selain koreksi harga beli, jadi saldo awal tidak berlaku lagi. */
    val hasHistory: Boolean = true,
    val lastMutation: String? = null,
    /** Kapan stok ini diambil, jam usaha: "10.32". */
    val takenAt: String = "",
    val secondUnit: String? = null,
    val secondFactor: String? = null,
    val photoUrl: String? = null,
) {
    val stock: BigDecimal get() = BigDecimal(quantity)
    val cost: Long? get() = avgCost?.takeIf { it > 0L }
    val factor: BigDecimal? get() = secondFactor?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val hasSecondUnit: Boolean get() = !secondUnit.isNullOrBlank() && factor != null

    fun withProduct(product: ProductStock) = copy(
        unit = product.unitName.trim().ifEmpty { unit },
        category = product.categoryName.ifBlank { category },
        secondUnit = product.secondaryUnitName?.takeIf { product.secondaryUnitId != null && product.secondaryUnitId != product.baseUnitId },
        secondFactor = product.secondaryUnitFactor?.takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString(),
        photoUrl = product.photoUrl,
    )

    /** Satuan dan foto tidak ikut dalam jawaban stok, jadi diambil dari [older]. */
    fun withProductOf(older: StockBasis) = copy(
        unit = older.unit,
        category = older.category,
        secondUnit = older.secondUnit,
        secondFactor = older.secondFactor,
        photoUrl = older.photoUrl,
    )
}

private const val COST_ADJUSTMENT = "COST_ADJUSTMENT"

/** Mutasi yang tidak ikut termuat dianggap ada; server tetap memeriksanya lagi. */
internal val StockPosition.hasStockHistory: Boolean
    get() = mutations.any { it.type != COST_ADJUSTMENT } || mutationCount > mutations.size

internal fun StockPosition.toBasis(takenAt: String, lastMutation: String?) = StockBasis(
    productId = productId,
    outletId = outletId,
    name = name,
    sku = sku,
    category = categoryName,
    unit = unitName.trim().ifEmpty { "satuan" },
    quantity = quantity.toPlainString(),
    version = version,
    avgCost = avgCost,
    hasHistory = hasStockHistory,
    lastMutation = lastMutation,
    takenAt = takenAt,
)

/** Hasil hitungan isian terhadap satu posisi stok, dalam satuan dasar. */
internal data class AdjustResult(
    val before: BigDecimal,
    /** Stok akhir; angka inilah yang dikirim ke server, juga untuk barang rusak. */
    val after: BigDecimal,
    /** Harga beli yang berlaku untuk selisihnya; `null` = belum diketahui. */
    val cost: Long?,
    /** Harga beli rata-rata sesudah disimpan, hanya bila stok bertambah. */
    val costAfter: Long?,
) {
    val difference: BigDecimal get() = after - before
    val value: Long?
        get() = cost?.let { (difference * BigDecimal.valueOf(it)).setScale(0, RoundingMode.HALF_UP).toLong() }
}

/** Jumlah dalam satuan dasar, dua angka di belakang koma seperti server; `null` bila belum diisi. */
internal fun AdjustForm.baseQuantity(stock: StockBasis): BigDecimal? {
    val typed = quantity.decimal() ?: return null
    val factor = stock.factor.takeIf { inSecondUnit && stock.hasSecondUnit } ?: BigDecimal.ONE
    return (typed * factor).setScale(2, RoundingMode.HALF_UP)
}

internal fun AdjustForm.result(stock: StockBasis): AdjustResult? {
    val quantity = baseQuantity(stock) ?: return null
    val before = stock.stock
    val after = if (type.setsStock) quantity else before - quantity
    val added = after - before
    val typedCost = unitCost.toLongOrNull()?.takeIf { it > 0L && added.signum() > 0 }
    val incoming = typedCost ?: stock.cost
    val costAfter = if (added.signum() > 0 && incoming != null) {
        MovingAverageCalculator.calculateNewCogs(
            existingStock = before,
            existingCogs = BigDecimal.valueOf(stock.cost ?: 0L),
            incomingQuantity = added,
            incomingPrice = BigDecimal.valueOf(incoming),
            scale = 0,
        ).toLong()
    } else {
        null
    }
    return AdjustResult(before, after, incoming, costAfter)
}

/** Isian harga beli hanya berguna bila stok bertambah. */
internal fun AdjustForm.showsCost(stock: StockBasis): Boolean = when (type) {
    AdjustType.OPENING -> true
    AdjustType.DAMAGE -> false
    AdjustType.OPNAME, AdjustType.CORRECTION -> (result(stock)?.difference?.signum() ?: 0) > 0
}

internal data class AdjustCheck(
    val type: FieldIssue? = null,
    val quantity: FieldIssue? = null,
    val unitCost: FieldIssue? = null,
    val date: FieldIssue? = null,
    val notes: FieldIssue? = null,
) {
    private val issues get() = listOfNotNull(type, quantity, unitCost, date, notes)

    /** Yang salah disebut lebih dulu daripada yang belum diisi. */
    val firstIssue: FieldIssue? get() = issues.firstOrNull { !it.isMissing } ?: issues.firstOrNull()
    val isValid: Boolean get() = issues.isEmpty()
}

internal const val MIN_REASON_LENGTH = 3

/** Server menghitung batas catatan per byte, bukan per huruf. */
internal const val MAX_NOTES_BYTES = 500

private val MAX_QUANTITY = BigDecimal("9999999999.99")

internal fun checkAdjustment(form: AdjustForm, stock: StockBasis, today: LocalDate): AdjustCheck {
    val quantity = form.baseQuantity(stock)
    val cost = form.unitCost.toLongOrNull()
    val date = form.date.toDate()
    val isOpening = form.type == AdjustType.OPENING
    return AdjustCheck(
        type = if (isOpening && stock.hasHistory) FieldIssue("Barang ini sudah punya mutasi. Pakai Opname.") else null,
        quantity = when {
            quantity == null -> FieldIssue(
                when (form.type) {
                    AdjustType.OPNAME -> "Isi jumlah hasil hitung."
                    AdjustType.CORRECTION -> "Isi jumlah yang benar."
                    AdjustType.DAMAGE -> "Isi jumlah yang rusak atau diretur."
                    AdjustType.OPENING -> "Isi stok awal."
                },
                isMissing = true,
            )
            quantity > MAX_QUANTITY -> FieldIssue("Jumlahnya terlalu besar.")
            form.type == AdjustType.DAMAGE && quantity.signum() <= 0 -> FieldIssue("Jumlah rusak harus lebih dari 0.")
            form.type == AdjustType.DAMAGE && quantity > stock.stock ->
                FieldIssue("Melebihi stok sistem. Isi yang rusak saja, bukan sisanya.")
            isOpening && quantity.signum() <= 0 -> FieldIssue("Stok awal harus lebih dari 0.")
            else -> null
        },
        unitCost = when {
            isOpening && cost == null -> FieldIssue("Isi harga beli.", isMissing = true)
            cost == null || !form.showsCost(stock) -> null
            cost <= 0L -> FieldIssue(if (isOpening) "Harga beli tidak boleh Rp 0." else "Isi lebih dari Rp 0, atau kosongkan.")
            else -> null
        },
        date = when {
            !isOpening -> null
            date == null -> FieldIssue("Pilih tanggal saldo awal.", isMissing = true)
            date.isAfter(today) -> FieldIssue("Tanggal saldo awal tidak boleh di masa depan.")
            else -> null
        },
        notes = when {
            form.type != AdjustType.CORRECTION && form.type != AdjustType.DAMAGE -> null
            form.notes.trim().length < MIN_REASON_LENGTH -> FieldIssue("Tulis alasannya, minimal 3 huruf.", isMissing = true)
            else -> null
        },
    )
}

/** Kemungkinan salah hitung; tidak menghalangi simpan. */
internal enum class AdjustWarning { WRONG_UNIT, LARGE_DIFFERENCE, LARGE_VALUE, MOSTLY_DAMAGED }

private val WRONG_UNIT_RATIO = BigDecimal(5)
private val LARGE_SHARE = BigDecimal("0.30")
private val LARGE_QUANTITY = BigDecimal(5)
private val HALF = BigDecimal("0.5")
private const val LARGE_VALUE = 1_000_000L

/** Paling banyak satu, urut dari yang paling mungkin salah ketik. */
internal fun adjustmentWarning(form: AdjustForm, stock: StockBasis): AdjustWarning? {
    val result = form.result(stock) ?: return null
    if (form.type == AdjustType.OPENING || result.after.signum() < 0) return null
    val before = result.before
    val size = result.difference.abs()
    val counts = form.type != AdjustType.DAMAGE && before.signum() > 0
    return when {
        // Hasil 0 berarti barangnya habis, bukan salah satuan.
        counts && result.after >= before * WRONG_UNIT_RATIO -> AdjustWarning.WRONG_UNIT
        counts && result.after.signum() > 0 && result.after * WRONG_UNIT_RATIO <= before -> AdjustWarning.WRONG_UNIT
        counts && size > before * LARGE_SHARE && size >= LARGE_QUANTITY -> AdjustWarning.LARGE_DIFFERENCE
        (result.value?.let { kotlin.math.abs(it) } ?: 0L) >= LARGE_VALUE -> AdjustWarning.LARGE_VALUE
        form.type == AdjustType.DAMAGE && size > before * HALF -> AdjustWarning.MOSTLY_DAMAGED
        else -> null
    }
}

/** Isi permintaan yang dibekukan sebelum dikirim; "Kirim lagi" memakai isi dan versi yang sama persis. */
@Serializable
internal data class AdjustContent(
    val productId: String,
    val outletId: String,
    val type: AdjustType,
    val quantity: String,
    val expectedVersion: Long?,
    val unitCost: Long?,
    val notes: String,
    val date: String?,
) {
    fun toCommand() = StockAdjustmentCommand(
        productId = productId,
        outletId = outletId,
        type = type.apiValue,
        quantity = BigDecimal(quantity),
        expectedVersion = expectedVersion,
        unitCost = unitCost,
        notes = notes,
        date = date?.toDate(),
    )
}

/** Hanya untuk isian yang sudah lolos [checkAdjustment]. */
internal fun AdjustForm.toContent(stock: StockBasis): AdjustContent {
    val isOpening = type == AdjustType.OPENING
    return AdjustContent(
        productId = stock.productId,
        outletId = stock.outletId,
        type = type,
        quantity = requireNotNull(result(stock)).after.stripTrailingZeros().toPlainString(),
        expectedVersion = stock.version.takeUnless { isOpening },
        unitCost = unitCost.toLongOrNull()?.takeIf { showsCost(stock) },
        // Server mewajibkan catatan untuk saldo awal.
        notes = notes.trim().ifEmpty { if (isOpening) "Stok awal" else "" },
        date = date.takeIf { isOpening },
    )
}

internal fun String.toDate(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

/** Memotong di batas huruf, bukan di tengah emoji. */
internal fun String.limitedToBytes(max: Int = MAX_NOTES_BYTES): String {
    if (toByteArray().size <= max) return this
    var end = 0
    var size = 0
    while (end < length) {
        val next = offsetByCodePoints(end, 1)
        size += substring(end, next).toByteArray().size
        if (size > max) break
        end = next
    }
    return substring(0, end)
}
