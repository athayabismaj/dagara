package id.dagara.app.data.printer.label

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer

/** Membaca barcode dari gambar, supaya test memeriksa hasil cetaknya dan bukan cara membuatnya. */
internal fun readBarcode(
    width: Int,
    height: Int,
    vararg formats: BarcodeFormat,
    isBlack: (x: Int, y: Int) -> Boolean,
): Result? {
    val pixels = IntArray(width * height) { if (isBlack(it % width, it / width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    val hints = buildMap<DecodeHintType, Any> {
        put(DecodeHintType.TRY_HARDER, true)
        if (formats.isNotEmpty()) put(DecodeHintType.POSSIBLE_FORMATS, formats.toList())
    }
    return try {
        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))), hints)
    } catch (_: NotFoundException) {
        null
    }
}
