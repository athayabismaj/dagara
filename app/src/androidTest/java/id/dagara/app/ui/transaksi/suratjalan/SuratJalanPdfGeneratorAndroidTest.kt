package id.dagara.app.ui.transaksi.suratjalan

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumentation test untuk [SuratJalanPdfGenerator] memakai `android.graphics.pdf.PdfDocument`
 * asli dan memvalidasi berkas PDF dengan `PdfRenderer`.
 */
@RunWith(AndroidJUnit4::class)
class SuratJalanPdfGeneratorAndroidTest {

    @Test
    fun suratJalanPdf_1Item_matchesPlan_size420x595_andNotBlank() {
        val tx = buildSampleTx(itemCount = 1, receiptId = "TRX-SJ-AT-001")
        verifyGeneratedPdfWithRenderer(tx, "surat-jalan-at-1.pdf")
    }

    @Test
    fun suratJalanPdf_40Items_matchesPlan_size420x595_andNotBlank() {
        val tx = buildSampleTx(itemCount = 40, receiptId = "TRX-SJ-AT-040")
        verifyGeneratedPdfWithRenderer(tx, "surat-jalan-at-40.pdf")
    }

    private fun verifyGeneratedPdfWithRenderer(tx: CashTransactionDetail, fileName: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fonts = A5DocumentFonts.loadFrom(context)
        val profile = sampleProfile()
        val draft = SuratJalanDraft(
            recipientName = "Mandor Proyek",
            recipientPhone = "0812-3456-7890",
            address = "Jl. Raya Kebayoran No. 88, Jakarta Selatan",
            selectedFleet = "Truk engkel",
            driverName = "Pak Joko",
            vehiclePlate = "B 1234 XY",
            deliveryFeeInput = "75000",
            instructions = "Hubungi sebelum tiba",
            checkedItemIndices = setOf(0),
        )
        val data = buildSuratJalanData(tx, profile, draft)
        val plan = SuratJalanRenderer.planDocument(data, fonts)
        val outFile = File(context.cacheDir, fileName)
        if (outFile.exists()) outFile.delete()

        try {
            FileOutputStream(outFile).use { fos ->
                writeSuratJalanPdf(plan, fonts, fos)
            }
            assertTrue("PDF tidak boleh kosong ($fileName)", outFile.exists() && outFile.length() > 500L)

            ParcelFileDescriptor.open(outFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    assertEquals(
                        "Jumlah halaman PdfRenderer harus sama dengan rencana ($fileName)",
                        plan.pageCount,
                        renderer.pageCount,
                    )
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            assertEquals(
                                "Lebar halaman A5 harus 420 pt ($fileName hal ${i + 1})",
                                420,
                                page.width,
                            )
                            assertEquals(
                                "Tinggi halaman A5 harus 595 pt ($fileName hal ${i + 1})",
                                595,
                                page.height,
                            )
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                assertTrue(
                                    "Halaman ${i + 1} pada $fileName tidak boleh kosong",
                                    hasNonWhitePixel(bitmap),
                                )
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
        } finally {
            outFile.delete()
        }
    }

    private fun hasNonWhitePixel(bitmap: Bitmap): Boolean {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (px in pixels) {
            if (Color.red(px) < 245 || Color.green(px) < 245 || Color.blue(px) < 245) {
                return true
            }
        }
        return false
    }

    private fun sampleProfile() = DocumentBusinessProfile(
        storeName = "TB Maju Jaya",
        branchLabel = "Cabang Barat",
        address = "Jl. Raya Kebayoran No. 88, Jakarta Selatan",
        phone = "0812-3456-7890",
        fleetOptions = listOf("Pick-up toko", "Truk engkel"),
        driverInstructions = listOf("Hubungi sebelum tiba"),
    )

    private fun buildSampleTx(itemCount: Int, receiptId: String): CashTransactionDetail {
        val items = (1..itemCount).map { idx ->
            CashTransactionItem(
                productId = "p-$idx",
                productName = "Material Bangunan Seri #${idx.toString().padStart(2, '0')}",
                unitId = "u-1",
                unitName = if (idx % 3 == 0) "m³" else "zak",
                quantity = if (idx % 3 == 0) BigDecimal("1.5") else BigDecimal("2"),
                priceAtTransaction = BigDecimal("50000"),
                subtotal = BigDecimal("100000"),
            )
        }
        val total = BigDecimal(itemCount * 100_000L)
        return CashTransactionDetail(
            id = "tx-sj-at-$itemCount",
            receiptId = receiptId,
            sessionId = "ses-1",
            customerId = "cust-1",
            customerName = "Budi Santoso",
            cashierName = "Rina",
            paymentMethods = listOf("CASH"),
            type = "SALE",
            status = "COMPLETED",
            grossSubtotal = total,
            totalDiscountAmount = BigDecimal.ZERO,
            total = total,
            paidAmount = total,
            amountTendered = total,
            changeAmount = BigDecimal.ZERO,
            createdAt = "2026-12-22T02:15:00Z",
            items = items,
        )
    }
}
