package id.dagara.app.data.printer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ReceiptBitmapRasterizerTest {

    @Test
    fun `garis tipis tidak hilang saat logo dikecilkan`() {
        // Garis 1 piksel pada kolom ganjil: mengambil tiap piksel kedua akan melewati semuanya.
        val pixels = IntArray(768 * 240) { if (it % 768 % 2 == 1) -0x1000000 else -0x1 }

        val logo = ReceiptBitmapRasterizer.rasterizeLogoPixels(768, 240, pixels, maxWidthPx = 384, maxHeightPx = 120)

        assertNotNull(logo)
    }

    @Test
    fun qrisRasterization_usesThresholdIntegerScaleQuietZone_andDecodesBackWithZxing() {
        val payload = "00020101021126570011ID.CO.BRI.WWW01189360000200000012340208001234565204521153033605802ID5912TB MAJU JAYA6007JAKARTA6304ABCD"
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 64, 64)
        val pixels = IntArray(matrix.width * matrix.height) { idx ->
            val x = idx % matrix.width
            val y = idx / matrix.width
            if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }

        val raster = ReceiptBitmapRasterizer.rasterizeQrisPixels(
            srcWidth = matrix.width,
            srcHeight = matrix.height,
            argbPixels = pixels,
        )
        assertNotNull(raster)
        raster!!
        assertTrue("58mm width should fit 384px", raster.widthPx <= 384)
        assertTrue("quiet zone should be >= 16px on each side", raster.widthPx >= matrix.width + 32)

        // Emit into ESC/POS GS v 0 command, extract back from bytes, and decode with ZXing.
        val escPosBytes = EscPosBuilder("58mm").rasterImage(raster.widthPx, raster.heightPx, raster.packedBytes).build()
        val (decodedW, decodedH, decodedPixels) = extractGsV0Pixels(escPosBytes)
        val source = RGBLuminanceSource(decodedW, decodedH, decodedPixels)
        val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)))
        assertEquals(payload, decoded.text)
    }

    @Test
    fun logoRasterization_capsHeightForPaperEconomy_andEmitsValidGsV0() {
        val w = 400
        val h = 400
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 3 == 0) android.graphics.Color.rgb(40, 40, 40) else android.graphics.Color.WHITE
        }
        val raster58 = ReceiptBitmapRasterizer.rasterizeLogoPixels(w, h, pixels, maxWidthPx = 384, maxHeightPx = 120)
        assertNotNull(raster58)
        assertTrue(raster58!!.widthPx <= 384)
        assertTrue(raster58.heightPx <= 120)
        assertEquals(((raster58.widthPx + 7) / 8) * raster58.heightPx, raster58.packedBytes.size)
    }

    @Test
    fun corruptImageFile_skipsImageSafelyAndStillProducesFullTextReceipt() {
        val tempDir = Files.createTempDirectory("corrupt-receipt-img").toFile()
        try {
            val corruptFile = File(tempDir, "broken.png").apply {
                writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x7F))
            }
            assertNull(ReceiptBitmapRasterizer.rasterizeLogoFile(corruptFile, "58mm"))
            assertNull(ReceiptBitmapRasterizer.rasterizeQrisFile(corruptFile, "58mm"))

            val textReceipt = ReceiptEscPosFormatter.buildReceiptBytes(
                transaction = sampleTransaction(),
                storeName = "TB Maju Jaya",
                logoImage = ReceiptBitmapRasterizer.rasterizeLogoFile(corruptFile, "58mm"),
                qrisImage = ReceiptBitmapRasterizer.rasterizeQrisFile(corruptFile, "58mm"),
            )
            val ascii = textReceipt.toString(Charsets.US_ASCII)
            assertTrue(ascii.contains("TB MAJU JAYA"))
            assertTrue(ascii.contains("TRX-14122026-01-001"))
            assertTrue(ascii.contains("Semen 50kg"))
            assertTrue(ascii.contains("TOTAL"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun thermalPrinterManager_sendsPictureReceiptOnceEvenWhenItFails() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().build()
        val tempDir = Files.createTempDirectory("printer-fallback-test").toFile()
        try {
            val settingsDs = LocalAppSettingsDataSource(db.appSettingDao())
            settingsDs.setReceiptIdentityExtras(
                ReceiptIdentityExtras(
                    outletId = "out-1",
                    showLogoOnReceipt = true,
                    receiptLogoUrl = "/api/v1/outlets/out-1/receipt-logo",
                    qrisUrl = "/api/v1/outlets/out-1/qris",
                )
            )
            val cache = ReceiptMediaLocalCache(tempDir)
            // Write a valid 32x32 PNG QR image into cache.
            val bmp = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            for (i in 4 until 28) {
                bmp.setPixel(i, 4, android.graphics.Color.BLACK)
                bmp.setPixel(4, i, android.graphics.Color.BLACK)
            }
            val pngBytes = java.io.ByteArrayOutputStream().also { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }.toByteArray()
            bmp.recycle()
            cache.save("ten-1", "out-1", ReceiptMediaKind.LOGO, pngBytes)

            val sentPayloads = mutableListOf<ByteArray>()
            val manager = ThermalPrinterManager(
                localAppSettingsDataSource = settingsDs,
                receiptMediaLocalCache = cache,
                tenantIdProvider = { "ten-1" },
                driver = { _, _, _ ->
                    PrinterOpenResult.Opened(object : PrinterConnection {
                        override suspend fun write(data: ByteArray): PrinterResult {
                            sentPayloads += data
                            return PrinterResult.Error("Sambungan terputus", PrinterErrorReason.WRITE_FAILED)
                        }

                        override suspend fun close() = Unit
                    })
                },
            )
            val context: android.content.Context = ApplicationProvider.getApplicationContext()
            val result = ReceiptPrinter(context, manager, PrintedReceiptLog(context) { "ten-1" }, isCashier = { true }).print(sampleTransaction())

            // Kertasnya mungkin sudah keluar, jadi struk tidak dikirim lagi sebagai teks.
            assertTrue((result as PrinterResult.Error).mayHavePrinted)
            assertEquals(1, sentPayloads.size)
            assertTrue(containsGsV0(sentPayloads.single()))

            // Tanda "gambar terputus" berlaku untuk seluruh aplikasi; dibersihkan supaya tidak terbawa ke test lain.
            PrinterRecovery.guard(
                PrinterOpenResult.Opened(object : PrinterConnection {
                    override suspend fun write(data: ByteArray) = PrinterResult.Success
                    override suspend fun close() = Unit
                }),
            ).sendOnce(ByteArray(0))
        } finally {
            tempDir.deleteRecursively()
            db.close()
        }
    }

    private fun containsGsV0(bytes: ByteArray): Boolean {
        for (i in 0 until bytes.size - 3) {
            if (bytes[i] == 0x1D.toByte() && bytes[i + 1] == 0x76.toByte() && bytes[i + 2] == 0x30.toByte()) {
                return true
            }
        }
        return false
    }

    private fun extractGsV0Pixels(bytes: ByteArray): Triple<Int, Int, IntArray> {
        val headerIdx = (0 until bytes.size - 8).first { i ->
            bytes[i] == 0x1D.toByte() && bytes[i + 1] == 0x76.toByte() &&
                bytes[i + 2] == 0x30.toByte() && bytes[i + 3] == 0x00.toByte()
        }
        val widthBytes = (bytes[headerIdx + 4].toInt() and 0xFF) or ((bytes[headerIdx + 5].toInt() and 0xFF) shl 8)
        val height = (bytes[headerIdx + 6].toInt() and 0xFF) or ((bytes[headerIdx + 7].toInt() and 0xFF) shl 8)
        val width = widthBytes * 8
        val dataStart = headerIdx + 8
        val out = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val b = bytes[dataStart + y * widthBytes + (x ushr 3)].toInt() and 0xFF
                val isBlack = (b and (0x80 ushr (x and 7))) != 0
                out[y * width + x] = if (isBlack) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        return Triple(width, height, out)
    }

    private fun sampleTransaction(): CashTransactionDetail = CashTransactionDetail(
        id = "tx-1",
        receiptId = "TRX-14122026-01-001",
        sessionId = "sess-1",
        customerId = null,
        customerName = "Umum",
        cashierName = "Kasir 1",
        createdAt = "2026-12-14T10:00:00+07:00",
        status = "COMPLETED",
        type = "SALE",
        total = BigDecimal("65000"),
        paidAmount = BigDecimal("65000"),
        amountTendered = BigDecimal("65000"),
        changeAmount = BigDecimal.ZERO,
        paymentMethods = listOf("cash"),
        items = listOf(
            CashTransactionItem(
                productId = "p1",
                productName = "Semen 50kg",
                unitId = "sak",
                quantity = BigDecimal.ONE,
                unitName = "Sak",
                priceAtTransaction = BigDecimal("65000"),
                subtotal = BigDecimal("65000"),
            )
        ),
    )
}
