package id.dagara.app.data.media

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream

/**
 * Menyiapkan gambar pilihan pemilik menjadi logo struk yang muat di batas server: tegak, berlatar putih
 * (bagian transparan tidak menjadi hitam di JPEG maupun cetakan), dan dikecilkan.
 * Selalu dikodekan ulang, jadi data EXIF seperti lokasi foto tidak ikut terkirim.
 */
class ReceiptLogoPreparer(
    private val contentResolver: ContentResolver,
    private val maxBytes: Int = ReceiptMediaKind.LOGO.maxBytes,
) {
    /** `null` bila [uri] tidak bisa dibaca sebagai gambar (bukan gambar, rusak, atau tidak bisa dibuka). */
    fun prepare(uri: Uri): PreparedReceiptLogo? {
        val decoded = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(uri) else decodeBeforePie(uri)
        } catch (_: Exception) {
            null
        } ?: return null

        var image = flatten(decoded)
        while (true) {
            encode(image)?.let { return it }
            val next = scale(image, maxOf(image.width, image.height) * 3 / 4)
            image.recycle()
            image = next
        }
    }

    /** `ImageDecoder` sudah memutar sesuai EXIF, dan menolak berkas yang terpotong. */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    private fun decode(uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (width, height) = fit(info.size.width, info.size.height, MAX_DIMENSION_PX)
            decoder.setTargetSize(width, height)
        }

    private fun decodeBeforePie(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_DIMENSION_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null

        val orientation = contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = orientationMatrix(orientation)
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (upright !== decoded) decoded.recycle()
        if (maxOf(upright.width, upright.height) <= MAX_DIMENSION_PX) return upright
        return scale(upright, MAX_DIMENSION_PX).also { upright.recycle() }
    }

    private fun orientationMatrix(orientation: Int) = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
        }
    }

    private fun flatten(source: Bitmap): Bitmap {
        val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        source.recycle()
        return flat
    }

    private fun scale(source: Bitmap, maxDimension: Int): Bitmap {
        val (width, height) = fit(source.width, source.height, maxDimension)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    /** PNG lebih dulu supaya tepi logo tetap tajam; foto yang terlalu besar sebagai PNG dikirim sebagai JPEG. */
    private fun encode(image: Bitmap): PreparedReceiptLogo? {
        compress(image, Bitmap.CompressFormat.PNG, 100)?.let { return PreparedReceiptLogo(it, "receipt-logo.png") }
        for (quality in JPEG_QUALITIES) {
            compress(image, Bitmap.CompressFormat.JPEG, quality)?.let { return PreparedReceiptLogo(it, "receipt-logo.jpg") }
        }
        return null
    }

    private fun compress(image: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        if (!image.compress(format, quality, output)) return null
        return output.toByteArray().takeIf { it.size <= maxBytes }
    }

    private fun fit(width: Int, height: Int, maxDimension: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= maxDimension) return width to height
        fun shrink(side: Int) = ((side.toLong() * maxDimension + longest / 2) / longest).toInt().coerceAtLeast(1)
        return shrink(width) to shrink(height)
    }

    companion object {
        const val MAX_DIMENSION_PX = 1024
        private val JPEG_QUALITIES = intArrayOf(90, 80, 70)
    }
}

class PreparedReceiptLogo(val bytes: ByteArray, val fileName: String)
