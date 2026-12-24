package id.dagara.app.data.printer.label

import id.dagara.app.domain.pricing.LabelPrice
import java.util.Locale

/**
 * Semua yang tertulis di satu label. Sengaja tanpa harga beli, supaya tidak mungkin ikut tercetak.
 * [price] kosong = label "Barcode + SKU".
 */
data class LabelContent(
    val storeName: String,
    val productName: String,
    val sku: String,
    val unitName: String,
    val price: LabelPrice?,
    val withBarcode: Boolean = true,
) {
    /** Satuan dasar di belakang harga, mis. "/ sak". */
    val perUnit: String get() = unitName.trim().lowercase(Locale.ROOT).let { if (it.isEmpty()) "" else "/ $it" }
}

/** Nama usaha dan cabangnya di baris pertama label. */
fun labelStoreName(storeName: String, branchLabel: String?): String =
    listOfNotNull(storeName, branchLabel).map(String::trim).filter(String::isNotEmpty).joinToString(" · ")

internal fun labelRupiah(amount: Long): String {
    val digits = amount.toString()
    return "Rp " + digits.reversed().chunked(3).joinToString(".").reversed()
}

/**
 * Bidang cetak satu label. [width] dalam titik printer (thermal) atau poin (PDF). Garis barcode paling tipis
 * [minModule]; [wholeModules] = lebar garis harus titik utuh supaya semua garis sama tebal.
 */
data class LabelPaper(
    val width: Float,
    val minModule: Float,
    val maxModule: Float,
    val wholeModules: Boolean,
) {
    val scale: Float get() = width / LabelLayout.WIDTH
    val height: Float get() = LabelLayout.HEIGHT * scale

    /** Lebar satu garis barcode, atau `null` bila barcode tidak muat dan tidak akan terbaca. */
    fun moduleFor(barcode: LabelBarcode): Float? {
        val widest = minOf(width / barcode.totalModules, maxModule)
        val module = if (wholeModules) kotlin.math.floor(widest) else widest
        return module.takeIf { it >= minModule }
    }

    companion object {
        private const val POINTS_PER_MM = 72f / 25.4f

        val THERMAL_58 = LabelPaper(width = 384f, minModule = 2f, maxModule = 3f, wholeModules = true)
        val THERMAL_80 = LabelPaper(width = 576f, minModule = 2f, maxModule = 4f, wholeModules = true)

        /** Isi satu kotak di lembar A4, sekitar 57 x 40 mm. */
        val A4_CELL = LabelPaper(
            width = 162f,
            minModule = 0.19f * POINTS_PER_MM,
            maxModule = 0.38f * POINTS_PER_MM,
            wholeModules = false,
        )

        fun thermal(paperSize: String): LabelPaper = if (paperSize.equals("80mm", ignoreCase = true)) THERMAL_80 else THERMAL_58
    }
}
