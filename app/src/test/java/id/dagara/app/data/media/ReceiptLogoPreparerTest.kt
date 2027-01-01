package id.dagara.app.data.media

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** API 26 memakai `BitmapFactory` + EXIF, API 28 ke atas memakai `ImageDecoder`; keduanya diuji. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26, 34], application = Application::class)
class ReceiptLogoPreparerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val preparer = ReceiptLogoPreparer(resolver)

    @Test
    fun `foto beberapa MB dikecilkan sampai muat di batas server`() {
        val photo = file("foto.jpg", noise(2400, 1600), Bitmap.CompressFormat.JPEG)
        assertTrue("foto uji harus besar: ${photo.length()}", photo.length() > 2 * 1024 * 1024)

        val logo = preparer.prepare(Uri.fromFile(photo))!!

        assertTrue(logo.bytes.size <= ReceiptMediaKind.LOGO.maxBytes)
        assertTrue(ReceiptMediaValidator.validate(logo.bytes, ReceiptMediaKind.LOGO, logo.fileName) is ReceiptMediaValidationResult.Valid)
        val result = decode(logo)
        assertEquals(ReceiptLogoPreparer.MAX_DIMENSION_PX, result.width)
        assertEquals(1600.0 / 2400, result.height.toDouble() / result.width, 0.01)
    }

    @Test
    fun `batas yang sangat kecil tetap dipenuhi dengan mengecilkan ukuran`() {
        val photo = file("foto.jpg", noise(800, 600), Bitmap.CompressFormat.JPEG)

        val logo = ReceiptLogoPreparer(resolver, maxBytes = 20 * 1024).prepare(Uri.fromFile(photo))!!

        assertTrue(logo.bytes.size <= 20 * 1024)
        assertTrue(decode(logo).width < 800)
    }

    @Test
    fun `latar transparan menjadi putih dan gambar kecil tidak diperbesar`() {
        val source = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        Canvas(source).drawRect(50f, 25f, 150f, 75f, Paint().apply { color = Color.BLACK })

        val logo = preparer.prepare(Uri.fromFile(file("logo.png", source, Bitmap.CompressFormat.PNG)))!!

        val result = decode(logo)
        assertEquals("receipt-logo.png", logo.fileName)
        assertEquals(200 to 100, result.width to result.height)
        assertEquals(Color.WHITE, result.getPixel(5, 5))
        assertEquals(Color.BLACK, result.getPixel(100, 50))
    }

    @Test
    fun `foto yang disimpan miring menurut EXIF dikirim tegak`() {
        // Tersimpan mendatar (kiri merah, kanan biru) dengan tanda "putar 90 derajat".
        val source = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        Canvas(source).apply {
            drawColor(Color.BLUE)
            drawRect(0f, 0f, 100f, 100f, Paint().apply { color = Color.RED })
        }
        val photo = file("miring.jpg", source, Bitmap.CompressFormat.JPEG)
        val jpeg = photo.readBytes()
        // Disisipkan sendiri setelah penanda awal JPEG: `saveAttributes` di API 26 menolaknya.
        // Ekor kosong: Android 8.0 tidak membaca EXIF berkas di bawah 5000 byte, sedangkan foto sungguhan jauh lebih besar.
        val exif = exifOrientation(ExifInterface.ORIENTATION_ROTATE_90)
        photo.writeBytes(jpeg.copyOf(2) + exif + jpeg.copyOfRange(2, jpeg.size) + ByteArray(5000))

        val result = decode(preparer.prepare(Uri.fromFile(photo))!!)

        assertEquals(100 to 200, result.width to result.height)
        assertTrue(Color.red(result.getPixel(50, 40)) > 200)
        assertTrue(Color.blue(result.getPixel(50, 160)) > 200)
    }

    @Test
    fun `berkas bukan gambar, rusak, kosong, atau hilang ditolak`() {
        val text = folder.newFile("catatan.png").apply { writeText("ini bukan gambar") }
        val empty = folder.newFile("kosong.jpg")
        val broken = folder.newFile("rusak.png").apply {
            writeBytes(file("utuh.png", noise(50, 50), Bitmap.CompressFormat.PNG).readBytes().copyOf(20))
        }

        assertNull(preparer.prepare(Uri.fromFile(text)))
        assertNull(preparer.prepare(Uri.fromFile(empty)))
        assertNull(preparer.prepare(Uri.fromFile(broken)))
        assertNull(preparer.prepare(Uri.fromFile(File(folder.root, "tidak-ada.png"))))
        assertNotNull(preparer.prepare(Uri.fromFile(File(folder.root, "utuh.png"))))
    }

    /** Segmen APP1 berisi satu tag TIFF: orientasi (0x0112). */
    private fun exifOrientation(value: Int) = byteArrayOf(
        -1, -31, 0, 34, // FFE1, panjang
        'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0,
        'M'.code.toByte(), 'M'.code.toByte(), 0, 42, 0, 0, 0, 8,
        0, 1,
        1, 18, 0, 3, 0, 0, 0, 1, 0, value.toByte(), 0, 0,
        0, 0, 0, 0,
    )

    private fun noise(width: Int, height: Int): Bitmap {
        val random = Random(7)
        val pixels = IntArray(width * height) { random.nextInt() or (0xFF shl 24) }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun file(name: String, bitmap: Bitmap, format: Bitmap.CompressFormat): File =
        File(folder.root, name).apply { outputStream().use { assertTrue(bitmap.compress(format, 100, it)) } }

    private fun decode(logo: PreparedReceiptLogo): Bitmap = BitmapFactory.decodeByteArray(logo.bytes, 0, logo.bytes.size)
}
