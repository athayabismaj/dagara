package id.dagara.app.data.printer.label

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.oned.Code128Writer
import com.google.zxing.oned.EAN13Writer

enum class LabelSymbology { CODE_128, EAN_13 }

/** Barcode satu SKU sebagai deretan modul hitam (`true`) dan putih, tanpa ruang kosong di tepinya. */
class LabelBarcode private constructor(val sku: String, val symbology: LabelSymbology, val bars: BooleanArray) {

    /** Lebar termasuk ruang kosong wajib di kiri dan kanan, dalam modul. */
    val totalModules: Int get() = bars.size + QUIET_MODULES * 2

    companion object {
        /** Code 128 butuh 10 modul kosong, EAN-13 butuh 11. */
        const val QUIET_MODULES = 11
        private val NO_MARGIN = mapOf(EncodeHintType.MARGIN to 0)

        /** `null` bila SKU kosong atau memuat karakter yang tidak bisa dijadikan barcode. */
        fun of(sku: String): LabelBarcode? {
            if (!isPrintable(sku)) return null
            val symbology = symbologyOf(sku)
            val bars = when (symbology) {
                LabelSymbology.EAN_13 -> EAN13Writer().encode(sku, BarcodeFormat.EAN_13, 0, 1, NO_MARGIN)
                LabelSymbology.CODE_128 -> Code128Writer().encode(sku, BarcodeFormat.CODE_128, 0, 1, NO_MARGIN)
            }
            return LabelBarcode(sku, symbology, BooleanArray(bars.width) { bars[it, 0] })
        }

        fun isPrintable(sku: String): Boolean = sku.isNotEmpty() && sku.length <= MAX_LENGTH && sku.all { it in ' '..'~' }

        /**
         * EAN-13 hanya untuk 13 angka dengan angka pemeriksa yang benar. Yang berawalan nol tetap Code 128:
         * banyak pemindai membacanya sebagai UPC-A dan membuang nol itu, jadi tidak sama lagi dengan SKU.
         */
        fun symbologyOf(sku: String): LabelSymbology =
            if (isEan13(sku) && sku[0] != '0') LabelSymbology.EAN_13 else LabelSymbology.CODE_128

        internal fun isEan13(code: String): Boolean {
            if (code.length != 13 || !code.all { it in '0'..'9' }) return false
            val sum = (0 until 12).sumOf { (code[it] - '0') * if (it % 2 == 0) 1 else 3 }
            return code[12] - '0' == (10 - sum % 10) % 10
        }

        private const val MAX_LENGTH = 80
    }
}
