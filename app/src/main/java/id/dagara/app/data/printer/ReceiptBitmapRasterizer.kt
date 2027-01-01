package id.dagara.app.data.printer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

data class RasterMonoImage(
    val widthPx: Int,
    val heightPx: Int,
    val packedBytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RasterMonoImage) return false
        return widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            packedBytes.contentEquals(other.packedBytes)
    }

    override fun hashCode(): Int {
        var result = widthPx
        result = 31 * result + heightPx
        result = 31 * result + packedBytes.contentHashCode()
        return result
    }
}

/**
 * Mengonversi gambar logo toko & QRIS statis menjadi bitmap monokrom 1-bit (`GS v 0`) untuk printer thermal:
 * - Logo dibatasi tingginya (120 px di 58mm, 160 px di 80mm) dan boleh memakai Floyd-Steinberg dithering.
 * - QRIS memakai konversi THRESHOLD (bukan dithering), penskalaan nearest-neighbor kelipatan bulat
 *   agar modul QR tetap tajam, dan margin putih (quiet zone) di semua sisi.
 * - Kegagalan decode/rasterisasi selalu mengembalikan `null` agar pencetakan struk teks tetap berjalan.
 */
object ReceiptBitmapRasterizer {
    private const val WIDTH_58MM_PX = 384
    private const val WIDTH_80MM_PX = 576
    private const val LOGO_MAX_HEIGHT_58MM_PX = 120
    private const val LOGO_MAX_HEIGHT_80MM_PX = 160
    private const val QRIS_MAX_WIDTH_58MM_PX = 320
    private const val QRIS_MAX_WIDTH_80MM_PX = 384
    private const val QRIS_QUIET_ZONE_58MM_PX = 16
    private const val QRIS_QUIET_ZONE_80MM_PX = 20
    private const val LUMINANCE_THRESHOLD = 128

    fun rasterizeLogoFile(file: File?, paperSize: String = "58mm"): RasterMonoImage? {
        if (file == null || !file.isFile || file.length() <= 0L) return null
        val is80 = paperSize.equals("80mm", ignoreCase = true)
        val maxW = if (is80) WIDTH_80MM_PX else WIDTH_58MM_PX
        val maxH = if (is80) LOGO_MAX_HEIGHT_80MM_PX else LOGO_MAX_HEIGHT_58MM_PX
        return decodeFileSafely(file, maxDimension = maxW * 2) { width, height, pixels ->
            rasterizeLogoPixels(width, height, pixels, maxWidthPx = maxW, maxHeightPx = maxH)
        }
    }

    fun rasterizeQrisFile(file: File?, paperSize: String = "58mm"): RasterMonoImage? {
        if (file == null || !file.isFile || file.length() <= 0L) return null
        val is80 = paperSize.equals("80mm", ignoreCase = true)
        val maxW = if (is80) QRIS_MAX_WIDTH_80MM_PX else QRIS_MAX_WIDTH_58MM_PX
        val quietZone = if (is80) QRIS_QUIET_ZONE_80MM_PX else QRIS_QUIET_ZONE_58MM_PX
        return decodeFileSafely(file, maxDimension = maxW * 3) { width, height, pixels ->
            rasterizeQrisPixels(width, height, pixels, maxWidthPx = maxW, quietZonePx = quietZone)
        }
    }

    internal fun rasterizeLogoPixels(
        srcWidth: Int,
        srcHeight: Int,
        argbPixels: IntArray,
        maxWidthPx: Int = WIDTH_58MM_PX,
        maxHeightPx: Int = LOGO_MAX_HEIGHT_58MM_PX,
    ): RasterMonoImage? {
        if (srcWidth <= 0 || srcHeight <= 0 || argbPixels.size < srcWidth * srcHeight) return null
        val scale = min(
            min(maxWidthPx.toFloat() / srcWidth.toFloat(), maxHeightPx.toFloat() / srcHeight.toFloat()),
            1.0f,
        )
        val outW = (srcWidth * scale).roundToInt().coerceIn(1, maxWidthPx)
        val outH = (srcHeight * scale).roundToInt().coerceIn(1, maxHeightPx)

        val gray = FloatArray(outW * outH)
        // Rata-rata seluruh piksel sumber yang diwakili: mengambil satu piksel saja menghilangkan garis tipis.
        for (y in 0 until outH) {
            val top = y * srcHeight / outH
            val bottom = maxOf(top + 1, (y + 1) * srcHeight / outH)
            for (x in 0 until outW) {
                val left = x * srcWidth / outW
                val right = maxOf(left + 1, (x + 1) * srcWidth / outW)
                var sum = 0L
                for (srcY in top until bottom) {
                    for (srcX in left until right) sum += toWhiteCompositedLuminance(argbPixels[srcY * srcWidth + srcX])
                }
                gray[y * outW + x] = sum.toFloat() / ((bottom - top) * (right - left))
            }
        }

        // Floyd-Steinberg dithering untuk logo agar gradasi/teks halus tetap terbaca di thermal.
        val mono = BooleanArray(outW * outH)
        var hasBlackPixel = false
        for (y in 0 until outH) {
            for (x in 0 until outW) {
                val idx = y * outW + x
                val oldVal = gray[idx].coerceIn(0f, 255f)
                val isBlack = oldVal < LUMINANCE_THRESHOLD
                val newVal = if (isBlack) 0f else 255f
                if (isBlack) hasBlackPixel = true
                mono[idx] = isBlack
                val err = oldVal - newVal
                if (x + 1 < outW) gray[idx + 1] += err * (7f / 16f)
                if (y + 1 < outH) {
                    if (x - 1 >= 0) gray[(y + 1) * outW + (x - 1)] += err * (3f / 16f)
                    gray[(y + 1) * outW + x] += err * (5f / 16f)
                    if (x + 1 < outW) gray[(y + 1) * outW + (x + 1)] += err * (1f / 16f)
                }
            }
        }
        if (!hasBlackPixel) return null
        return packMonoBits(outW, outH, mono)
    }

    internal fun rasterizeQrisPixels(
        srcWidth: Int,
        srcHeight: Int,
        argbPixels: IntArray,
        maxWidthPx: Int = QRIS_MAX_WIDTH_58MM_PX,
        quietZonePx: Int = QRIS_QUIET_ZONE_58MM_PX,
    ): RasterMonoImage? {
        if (srcWidth <= 0 || srcHeight <= 0 || argbPixels.size < srcWidth * srcHeight) return null

        // 1. Threshold murni (tanpa dithering) & deteksi bounding box piksel hitam.
        val srcMono = BooleanArray(srcWidth * srcHeight)
        var minX = srcWidth
        var maxX = -1
        var minY = srcHeight
        var maxY = -1
        for (y in 0 until srcHeight) {
            val rowOffset = y * srcWidth
            for (x in 0 until srcWidth) {
                val black = toWhiteCompositedLuminance(argbPixels[rowOffset + x]) < LUMINANCE_THRESHOLD
                srcMono[rowOffset + x] = black
                if (black) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return null

        val trimmedW = maxX - minX + 1
        val trimmedH = maxY - minY + 1
        val safeQuiet = quietZonePx.coerceAtLeast(8)
        val innerMax = (maxWidthPx - safeQuiet * 2).coerceAtLeast(64)

        // 2. Skala kelipatan bulat bila gambar sumber muat; atau nearest-neighbor tajam tanpa anti-aliasing.
        val (scaledW, scaledH) = if (trimmedW <= innerMax && trimmedH <= innerMax) {
            val integerScale = min(innerMax / trimmedW, innerMax / trimmedH).coerceAtLeast(1)
            (trimmedW * integerScale) to (trimmedH * integerScale)
        } else {
            val ratio = min(innerMax.toFloat() / trimmedW.toFloat(), innerMax.toFloat() / trimmedH.toFloat())
            (trimmedW * ratio).roundToInt().coerceIn(1, innerMax) to
                (trimmedH * ratio).roundToInt().coerceIn(1, innerMax)
        }

        val outW = scaledW + safeQuiet * 2
        val outH = scaledH + safeQuiet * 2
        val outMono = BooleanArray(outW * outH) // Default false = putih (quiet zone).

        for (y in 0 until scaledH) {
            val srcY = minY + ((y * trimmedH) / scaledH).coerceIn(0, trimmedH - 1)
            val dstRow = (y + safeQuiet) * outW
            val srcRow = srcY * srcWidth
            for (x in 0 until scaledW) {
                val srcX = minX + ((x * trimmedW) / scaledW).coerceIn(0, trimmedW - 1)
                outMono[dstRow + x + safeQuiet] = srcMono[srcRow + srcX]
            }
        }
        return packMonoBits(outW, outH, outMono)
    }

    private inline fun decodeFileSafely(
        file: File,
        maxDimension: Int,
        transform: (width: Int, height: Int, pixels: IntArray) -> RasterMonoImage?,
    ): RasterMonoImage? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sampleSize = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / (sampleSize * 2) >= maxDimension) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
        try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return@runCatching null
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            transform(w, h, pixels)
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()

    private fun toWhiteCompositedLuminance(argb: Int): Int {
        val alpha = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val blendedR = ((r * alpha) + (255 * (255 - alpha))) / 255
        val blendedG = ((g * alpha) + (255 * (255 - alpha))) / 255
        val blendedB = ((b * alpha) + (255 * (255 - alpha))) / 255
        return (299 * blendedR + 587 * blendedG + 114 * blendedB) / 1000
    }

    internal fun packMonoBits(widthPx: Int, heightPx: Int, mono: BooleanArray): RasterMonoImage {
        val widthBytes = (widthPx + 7) / 8
        val packed = ByteArray(widthBytes * heightPx)
        for (y in 0 until heightPx) {
            val srcRow = y * widthPx
            val dstRow = y * widthBytes
            for (x in 0 until widthPx) {
                if (mono[srcRow + x]) {
                    val byteIdx = dstRow + (x ushr 3)
                    val bitMask = 0x80 ushr (x and 7)
                    packed[byteIdx] = (packed[byteIdx].toInt() or bitMask).toByte()
                }
            }
        }
        return RasterMonoImage(widthPx = widthPx, heightPx = heightPx, packedBytes = packed)
    }
}
