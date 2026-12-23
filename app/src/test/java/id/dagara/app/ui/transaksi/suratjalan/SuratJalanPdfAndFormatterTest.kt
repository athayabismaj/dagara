package id.dagara.app.ui.transaksi.suratjalan

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.document.DocumentSessionStore
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import id.dagara.app.ui.transaksi.dokumen.A5PageSpec
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SuratJalanPdfAndFormatterTest {

    private lateinit var context: Context
    private lateinit var fonts: A5DocumentFonts

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fonts = A5DocumentFonts.loadFrom(context)
        DocumentSessionStore.clearAllDrafts()
    }

    @After
    fun tearDown() {
        DocumentSessionStore.clearAllDrafts()
    }

    @Test
    fun generatedPdf_1_40_and_100_items_allPresentOnce_noOverflow_totalAndSignaturesTogether_noRupiah() {
        for (count in listOf(1, 40, 100)) {
            val items = (1..count).map { idx ->
                CashTransactionItem(
                    productId = "p-$idx",
                    productName = "Material Bangunan Seri #${idx.toString().padStart(3, '0')}",
                    unitId = "u-1",
                    unitName = "zak",
                    quantity = BigDecimal("2"),
                    priceAtTransaction = BigDecimal("77500"),
                    subtotal = BigDecimal("155000"),
                )
            }
            val total = BigDecimal(count * 155_000L)
            val tx = makeTx(receiptId = "TRX-SJ-$count", items = items, total = total)
            val draft = SuratJalanDraft(
                recipientName = "Mandor Proyek",
                recipientPhone = "081234567890",
                address = "Jl. Industri No. 12, Jakarta Timur",
                selectedFleet = "Kurir toko",
                driverName = "Pak Joko",
                vehiclePlate = "B 1234 XY",
                deliveryFeeInput = "75000",
                instructions = "Hubungi sebelum tiba",
            )
            val result = renderAndRecord(tx, fullProfile(), draft)
            assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, "count=$count")
            assertNoTextOutOfBounds(result.records, "count=$count")
            assertNoRupiahLeak(result.allTextJoined, "pdf-count=$count", listOf("77500", "77.500", "155000", "155.000"), allowedDeliveryFee = "Rp 75.000")

            // Setiap nomor urut item muncul tepat satu kali.
            val itemNos = result.records
                .filter { it.section == SuratJalanSection.ITEM_ROW && it.itemNumber != null }
                .mapNotNull { it.itemNumber }
                .distinct()
                .sorted()
            assertEquals("Semua $count barang harus tercetak", (1..count).toList(), itemNos)

            // Ongkos kirim tampil tepat satu kali di bagian Armada.
            val feeRecords = result.records.filter { it.section == SuratJalanSection.FLEET && it.text == "Rp 75.000" }
            assertEquals("Ongkos kirim Rp 75.000 harus tampil di bagian Armada (count=$count)", 1, feeRecords.size)

            // Total muatan dan seluruh tanda tangan berada pada halaman yang sama (halaman terakhir).
            val totalPages = result.records.filter { it.section == SuratJalanSection.TOTAL_MUATAN }.map { it.pageIndex }.distinct()
            val sigPages = result.records.filter { it.section == SuratJalanSection.SIGNATURE }.map { it.pageIndex }.distinct()
            assertEquals("Total muatan harus tepat di 1 halaman (count=$count)", 1, totalPages.size)
            assertEquals("Tanda tangan harus tepat di 1 halaman (count=$count)", 1, sigPages.size)
            assertEquals("Total muatan dan tanda tangan harus se-halaman (count=$count)", totalPages.first(), sigPages.first())
            assertEquals("Total muatan + tanda tangan di halaman terakhir", result.plan.pageCount - 1, totalPages.first())

            // Cek keluaran WhatsApp dan thermal 58/80mm hanya memuat baris Ongkos kirim Rp 75.000.
            val wa = buildSuratJalanWhatsAppText(result.plan.data)
            assertTrue("WA harus memuat baris Ongkos kirim Rp 75.000 (count=$count)", wa.contains("Ongkos kirim Rp 75.000"))
            assertNoRupiahLeak(wa, "wa-count=$count", listOf("77500", "77.500", "155000", "155.000"), allowedDeliveryFee = "Rp 75.000")
            val th58 = extractThermalText(buildSuratJalanThermalBytes(result.plan.data, "58mm"))
            val th80 = extractThermalText(buildSuratJalanThermalBytes(result.plan.data, "80mm"))
            assertNoRupiahLeak(th58, "th58-count=$count", listOf("77500", "77.500", "155000", "155.000"), allowedDeliveryFee = "Rp 75.000")
            assertNoRupiahLeak(th80, "th80-count=$count", listOf("77500", "77.500", "155000", "155.000"), allowedDeliveryFee = "Rp 75.000")
            assertThermalLineWidths(th58, 32, "count=$count-58mm")
            assertThermalLineWidths(th80, 48, "count=$count-80mm")
        }
    }

    @Test
    fun longStoreNameBranchItemAndAddress_wrapCleanlyWithoutOutOfBounds() {
        val longName = "TB Sumber Rejeki Agung Sentosa Abadi Jaya Makmur Nusantara Sejahtera Indonesia Raya"
        val longBranch = "Cabang Kawasan Industri Jababeka Tahap Tiga Blok Timur Selatan"
        val longAddress = "Jl. Jenderal Sudirman Kav. 99-101 Komplek Pergudangan Mega Logistik Blok D-14 RT 005 RW 009 Kelurahan Harapan Jaya Kecamatan Bekasi Utara Jawa Barat 17124"
        val longItem = "Pipa PVC AW 4 Inch Panjang 4 Meter Kualitas Proyek Berat Anti Pecah Merk Standar SNI"

        val tx = makeTx(
            receiptId = "TRX-LONG-001",
            items = listOf(
                CashTransactionItem("p1", longItem, "u1", "btg", BigDecimal("12"), BigDecimal("120000"), BigDecimal("1440000")),
            ),
            total = BigDecimal("1440000"),
        )
        val profile = DocumentBusinessProfile(storeName = longName, branchLabel = longBranch)
        val draft = SuratJalanDraft(
            recipientName = "CV Pembangunan Infrastruktur Nusantara Jaya",
            recipientPhone = "081234567890",
            address = longAddress,
            selectedFleet = "Truk engkel",
            driverName = "Supriyanto Widodo",
            vehiclePlate = "B 9876 ZYX",
        )
        val result = renderAndRecord(tx, profile, draft)
        assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, "long-values")
        assertNoTextOutOfBounds(result.records, "long-values")
        assertTrue("Nama usaha panjang harus terbungkus >1 baris", result.plan.storeNameLines.size > 1)
        assertTrue("Alamat panjang harus terbungkus >1 baris", result.plan.recipientRows.last().valueLines.size > 1)
        assertNoRupiahLeak(result.allTextJoined, "long-pdf", listOf("120000", "120.000", "1440000", "1.440.000"))
    }

    @Test
    fun emptyFields_renderBelumDiisi_andWhatsAppAllowedWhilePrintBlocked() {
        val tx = makeTx(receiptId = "TRX-EMPTY-001", customerName = null)
        val draft = SuratJalanDraft(
            recipientName = "",
            recipientPhone = "",
            address = "",
            selectedFleet = "Kurir toko",
            driverName = "",
            vehiclePlate = "",
        )
        val data = buildSuratJalanData(tx, fullProfile(), draft)
        assertFalse("Cetak tanpa alamat (bukan Ambil sendiri) harus ditahan", data.hasAddressForPrint)
        assertEquals(SURAT_JALAN_EMPTY_LABEL, data.displayRecipientName)
        assertEquals(SURAT_JALAN_EMPTY_LABEL, data.displayRecipientPhone)
        assertEquals(SURAT_JALAN_EMPTY_LABEL, data.displayAddress)
        assertEquals(SURAT_JALAN_EMPTY_LABEL, data.displayDriverName)
        assertEquals(SURAT_JALAN_EMPTY_LABEL, data.displayVehiclePlate)

        // PDF & Thermal wajib menolak cetak tanpa alamat (kecuali Ambil sendiri).
        val plan = SuratJalanRenderer.planDocument(data, fonts)
        val blockedPdf = runCatching { writeSuratJalanVectorPdf14(plan, fonts, ByteArrayOutputStream()) }
        assertTrue("PDF harus menolak cetak tanpa alamat", blockedPdf.isFailure)
        val blockedThermal = runCatching { buildSuratJalanThermalBytes(data, "58mm") }
        assertTrue("Thermal harus menolak cetak tanpa alamat", blockedThermal.isFailure)

        // WhatsApp tetap boleh dibuka dengan 'Belum diisi'.
        val waText = buildSuratJalanWhatsAppText(data)
        assertTrue(waText.contains("Penerima: $SURAT_JALAN_EMPTY_LABEL"))
        assertTrue(waText.contains("Alamat: $SURAT_JALAN_EMPTY_LABEL"))
        assertNoRupiahLeak(waText, "empty-wa", emptyList())

        // Render pratinjau/plan tetap menampilkan Belum diisi.
        val records = mutableListOf<SuratJalanTextRecord>()
        SuratJalanRenderer.drawPage(
            android.graphics.Canvas(android.graphics.Bitmap.createBitmap(420, 595, android.graphics.Bitmap.Config.ARGB_8888)),
            plan,
            0,
            fonts,
        ) { records += it }
        val belumCount = records.count { it.text == SURAT_JALAN_EMPTY_LABEL }
        assertTrue("Minimal 5 kolom kosong harus bertuliskan Belum diisi (actual=$belumCount)", belumCount >= 5)
    }

    @Test
    fun ambilSendiri_stripsAddressDriverPlateAndFeeEvenWhenPreviouslyFilled() {
        val tx = makeTx(receiptId = "TRX-SELF-001")
        val draft = SuratJalanDraft(
            recipientName = "Budi Santoso",
            recipientPhone = "081234567890",
            address = "Jl. Rahasia Lama No. 77",
            selectedFleet = DocumentBusinessProfile.SELF_PICKUP_LABEL,
            driverName = "Sopir Lama",
            vehiclePlate = "D 9999 XX",
            deliveryFeeInput = "125000",
            instructions = "Diambil sore hari",
        )
        val result = renderAndRecord(tx, fullProfile(), draft)
        assertTrue("Ambil sendiri tetap boleh dicetak tanpa alamat", result.plan.data.hasAddressForPrint)

        val waText = buildSuratJalanWhatsAppText(result.plan.data)
        val th58 = extractThermalText(buildSuratJalanThermalBytes(result.plan.data, "58mm"))
        val th80 = extractThermalText(buildSuratJalanThermalBytes(result.plan.data, "80mm"))

        val forbidden = listOf(
            "Jl. Rahasia Lama No. 77",
            "Sopir Lama",
            "D 9999 XX",
            "125000",
            "125.000",
            "Ongkos kirim",
        )
        listOf(
            "pdf" to result.allTextJoined,
            "wa" to waText,
            "thermal58" to th58,
            "thermal80" to th80,
        ).forEach { (label, text) ->
            forbidden.forEach { secret ->
                assertFalse("Ambil sendiri $label tidak boleh memuat '$secret'", text.contains(secret, ignoreCase = true))
            }
            assertNoRupiahLeak(text, "ambil-sendiri-$label", listOf("125000", "125.000"))
        }
        assertTrue("WA Ambil sendiri menyebut diambil sendiri", waText.contains("Diambil sendiri oleh pelanggan"))
    }

    @Test
    fun fractionalQuantities_andTotalMuatanNeverSumsDifferentUnits() {
        val items = listOf(
            CashTransactionItem("p1", "Pasir Beton", "u1", "m³", BigDecimal("2.5"), BigDecimal("250000"), BigDecimal("625000")),
            CashTransactionItem("p2", "Batu Split", "u1", "m³", BigDecimal("1.25"), BigDecimal("280000"), BigDecimal("350000")),
            CashTransactionItem("p3", "Semen Gresik", "u2", "zak", BigDecimal("10"), BigDecimal("65000"), BigDecimal("650000")),
            CashTransactionItem("p4", "Kawat Bendrat", "u3", "kg", BigDecimal("0.75"), BigDecimal("20000"), BigDecimal("15000")),
        )
        val tx = makeTx(receiptId = "TRX-FRAC-001", items = items, total = BigDecimal("1640000"))
        val draft = SuratJalanDraft(
            recipientName = "Mandor Ali",
            address = "Jl. Proyek Barat No. 5",
            selectedFleet = "Truk engkel",
        )
        val data = buildSuratJalanData(tx, fullProfile(), draft)

        assertEquals("2,5", data.items[0].qtyText)
        assertEquals("1,25", data.items[1].qtyText)
        assertEquals("10", data.items[2].qtyText)
        assertEquals("0,75", data.items[3].qtyText)
        assertEquals("4 macam · 3,75 m³, 10 zak, 0,75 kg", data.totalMuatanText)

        // Tidak boleh menjumlahkan 3.75 + 10 + 0.75 = 14,5!
        assertFalse(data.totalMuatanText.contains("14,5"))
        assertFalse(data.totalMuatanText.contains("14.5"))

        val wa = buildSuratJalanWhatsAppText(data)
        assertTrue(wa.contains("2,5 m³"))
        assertTrue(wa.contains("Total muatan 4 macam · 3,75 m³, 10 zak, 0,75 kg"))
        assertNoRupiahLeak(wa, "frac-wa", listOf("250.000", "625.000", "1.640.000"))

        val th58 = extractThermalText(buildSuratJalanThermalBytes(data, "58mm"))
        assertTrue("Thermal CP437 harus mengganti m³ jadi m3 agar tidak rusak", th58.contains("2,5 m3"))
        assertFalse("Thermal tidak boleh mengandung tanda '?' pengganti m³", th58.contains("m?"))
    }

    @Test
    fun voidedAndRefunded_blockAllOutputsWithReason() {
        for ((status, expectedReason) in listOf(
            "VOIDED" to SURAT_JALAN_VOIDED_REASON,
            "REFUNDED" to SURAT_JALAN_REFUNDED_REASON,
        )) {
            val tx = makeTx(receiptId = "TRX-$status", status = status)
            val draft = SuratJalanDraft(
                recipientName = "Budi",
                address = "Jl. Merdeka 1",
                selectedFleet = "Kurir toko",
            )
            val data = buildSuratJalanData(tx, fullProfile(), draft)
            assertTrue("$status harus terblokir", data.isBlocked)
            assertEquals(expectedReason, data.blockedReason)

            val plan = SuratJalanRenderer.planDocument(data, fonts)
            assertTrue(runCatching { writeSuratJalanVectorPdf14(plan, fonts, ByteArrayOutputStream()) }.isFailure)
            assertTrue(runCatching { buildSuratJalanThermalBytes(data, "58mm") }.isFailure)
            assertTrue(runCatching { buildSuratJalanThermalBytes(data, "80mm") }.isFailure)
            assertTrue(runCatching { buildSuratJalanWhatsAppText(data) }.isFailure)
        }
    }

    @Test
    fun draftStore_persistsPerReceipt_isolatedByTenant_andClearsOnLogout() {
        val tx1 = makeTx(receiptId = "TRX-D-1").copy(id = "tx-1")
        val tx2 = makeTx(receiptId = "TRX-D-2").copy(id = "tx-2")
        val draft1 = SuratJalanDraft(recipientName = "Penerima 1", address = "Alamat 1", selectedFleet = "Kurir toko")
        val draft2 = SuratJalanDraft(recipientName = "Penerima 2", address = "Alamat 2", selectedFleet = "Ambil sendiri")

        SuratJalanDraft.save("tenant-a", tx1.id, draft1)
        SuratJalanDraft.save("tenant-a", tx2.id, draft2)

        assertEquals("Penerima 1", SuratJalanDraft.loadOrCreate("tenant-a", tx1, fullProfile()).recipientName)
        assertEquals("Penerima 2", SuratJalanDraft.loadOrCreate("tenant-a", tx2, fullProfile()).recipientName)
        assertNull(DocumentSessionStore.getDraft<SuratJalanDraft>("tenant-b", SuratJalanDraft.draftKey(tx1.id)))

        DocumentSessionStore.clearAllDrafts()
        assertNull(DocumentSessionStore.getDraft<SuratJalanDraft>("tenant-a", SuratJalanDraft.draftKey(tx1.id)))
        assertNotNull(SuratJalanDraft.loadOrCreate("tenant-a", tx1, fullProfile()))
    }

    @Test
    fun saveSampleSuratJalanPdfsToAppBuild() {
        val outDir = File("build/surat-jalan-samples").apply { mkdirs() }

        // 1. 1 barang (dengan pecahan m³)
        val tx1 = makeTx(
            receiptId = "TRX-22122026-01-001",
            items = listOf(
                CashTransactionItem("p1", "Pasir Beton Muntilan", "u1", "m³", BigDecimal("2.5"), BigDecimal("250000"), BigDecimal("625000"), note = "Tumpah di dekat pagar"),
            ),
            total = BigDecimal("625000"),
        )
        val draft1 = SuratJalanDraft(
            recipientName = "Budi Santoso",
            recipientPhone = "0812-3456-7890",
            address = "Jl. Raya Kebayoran No. 88, Jakarta Selatan",
            selectedFleet = "Truk engkel",
            driverName = "Pak Joko",
            vehiclePlate = "B 1234 XY",
            deliveryFeeInput = "75000",
            instructions = "Hubungi sebelum tiba\nTurunkan di samping proyek",
            checkedItemIndices = setOf(0),
        )
        writeSample(File(outDir, "surat-jalan-1-barang.pdf"), tx1, fullProfile(), draft1)

        // 2. 40 barang
        val items40 = (1..40).map { i ->
            CashTransactionItem(
                productId = "p-$i",
                productName = "Material Bangunan Contoh #${i.toString().padStart(2, '0')}",
                unitId = if (i % 3 == 0) "u-m3" else "u-zak",
                unitName = if (i % 3 == 0) "m³" else "zak",
                quantity = if (i % 3 == 0) BigDecimal("1.5") else BigDecimal(((i % 4) + 1).toString()),
                priceAtTransaction = BigDecimal("50000"),
                subtotal = BigDecimal("100000"),
            )
        }
        writeSample(
            File(outDir, "surat-jalan-40-barang.pdf"),
            makeTx(receiptId = "TRX-22122026-01-040", items = items40, total = BigDecimal("4000000")),
            fullProfile(),
            draft1.copy(checkedItemIndices = setOf(0, 1, 2)),
        )

        // 3. 100 barang
        val items100 = (1..100).map { i ->
            CashTransactionItem(
                productId = "p-$i",
                productName = "Item Logistik #${i.toString().padStart(3, '0')} Standar Proyek",
                unitId = if (i % 2 == 0) "u-pcs" else "u-zak",
                unitName = if (i % 2 == 0) "pcs" else "zak",
                quantity = BigDecimal(((i % 5) + 1).toString()),
                priceAtTransaction = BigDecimal("25000"),
                subtotal = BigDecimal("50000"),
            )
        }
        writeSample(
            File(outDir, "surat-jalan-100-barang.pdf"),
            makeTx(receiptId = "TRX-22122026-01-100", items = items100, total = BigDecimal("5000000")),
            fullProfile(),
            draft1.copy(checkedItemIndices = emptySet()),
        )

        // 4. Ambil sendiri
        writeSample(
            File(outDir, "surat-jalan-ambil-sendiri.pdf"),
            tx1,
            fullProfile(),
            draft1.copy(selectedFleet = DocumentBusinessProfile.SELF_PICKUP_LABEL, instructions = "Diambil langsung oleh pelanggan."),
        )

        // 5. Nama & alamat panjang
        val longProfile = DocumentBusinessProfile(
            storeName = "TB Sumber Rejeki Agung Sentosa Abadi Jaya Makmur Nusantara",
            branchLabel = "Cabang Kawasan Industri Jababeka Tahap Tiga",
        )
        writeSample(
            File(outDir, "surat-jalan-nama-alamat-panjang.pdf"),
            tx1,
            longProfile,
            draft1.copy(
                address = "Jl. Jenderal Sudirman Kav. 99-101 Komplek Pergudangan Mega Logistik Blok D-14 RT 005 RW 009 Bekasi Utara Jawa Barat 17124",
            ),
        )

        listOf(
            "surat-jalan-1-barang.pdf",
            "surat-jalan-40-barang.pdf",
            "surat-jalan-100-barang.pdf",
            "surat-jalan-ambil-sendiri.pdf",
            "surat-jalan-nama-alamat-panjang.pdf",
        ).forEach { name ->
            val file = File(outDir, name)
            assertTrue("$name harus ada", file.exists() && file.length() > 400L)
            val header = file.inputStream().use { ins ->
                val buf = ByteArray(5)
                ins.read(buf)
                String(buf, StandardCharsets.US_ASCII)
            }
            assertEquals("$name harus berformat PDF valid", "%PDF-", header)
        }
    }

    private fun writeSample(file: File, tx: CashTransactionDetail, profile: DocumentBusinessProfile, draft: SuratJalanDraft) {
        val data = buildSuratJalanData(tx, profile, draft)
        val plan = SuratJalanRenderer.planDocument(data, fonts)
        file.outputStream().use { fos ->
            writeSuratJalanVectorPdf14(plan, fonts, fos)
        }
    }

    private data class RenderResult(
        val plan: SuratJalanDocumentPlan,
        val records: List<SuratJalanTextRecord>,
        val pdfBytes: ByteArray,
    ) {
        val allTextJoined: String get() = records.joinToString("\n") { it.text }
    }

    private fun renderAndRecord(
        tx: CashTransactionDetail,
        profile: DocumentBusinessProfile,
        draft: SuratJalanDraft,
    ): RenderResult {
        val data = buildSuratJalanData(tx, profile, draft)
        val plan = SuratJalanRenderer.planDocument(data, fonts)
        val records = mutableListOf<SuratJalanTextRecord>()
        val baos = ByteArrayOutputStream()
        writeSuratJalanVectorPdf14(plan, fonts, baos) { records += it }
        return RenderResult(plan, records, baos.toByteArray())
    }

    private fun assertValidPdfBytes(bytes: ByteArray, expectedPages: Int, tag: String) {
        assertTrue("PDF kosong ($tag)", bytes.size > 200)
        val ascii = String(bytes, StandardCharsets.ISO_8859_1)
        assertTrue("Header %PDF- tidak ditemukan ($tag)", ascii.startsWith("%PDF-"))
        val pageObjects = Regex("/Type\\s*/Page\\b(?!s)").findAll(ascii).count()
        assertEquals("Jumlah halaman PDF harus sesuai rencana ($tag)", expectedPages, pageObjects)
        assertTrue("MediaBox A5 harus ada ($tag)", ascii.contains("/MediaBox [0 0 420.00 595.00]"))
        assertTrue("Trailer %%EOF harus ada ($tag)", ascii.contains("%%EOF"))
    }

    private fun assertNoTextOutOfBounds(records: List<SuratJalanTextRecord>, tag: String) {
        val minX = A5PageSpec.MARGIN_X - 1f
        val maxX = A5PageSpec.PAGE_WIDTH_PT - A5PageSpec.MARGIN_X + 1f
        val minY = A5PageSpec.MARGIN_TOP - 1f
        val maxY = A5PageSpec.PAGE_HEIGHT_PT - A5PageSpec.MARGIN_BOTTOM + 1f
        records.forEach { rec ->
            assertTrue("Teks keluar kiri ($tag, hal=${rec.pageIndex + 1}): '${rec.text}'", rec.left >= minX)
            assertTrue("Teks keluar kanan ($tag, hal=${rec.pageIndex + 1}): '${rec.text}'", rec.right <= maxX)
            assertTrue("Teks keluar atas ($tag, hal=${rec.pageIndex + 1}): '${rec.text}'", rec.top >= minY)
            assertTrue("Teks keluar bawah ($tag, hal=${rec.pageIndex + 1}): '${rec.text}'", rec.bottom <= maxY)
        }
    }

    @Test
    fun deliveryFee_emptyOrZero_notShownAnywhere_andPositiveShownOnlyInArmada() {
        val tx = makeTx(receiptId = "TRX-FEE-001")
        for (feeRaw in listOf("", "0", "000")) {
            val draft = SuratJalanDraft(
                recipientName = "Budi",
                address = "Jl. Merdeka 10",
                selectedFleet = "Truk engkel",
                deliveryFeeInput = feeRaw,
            )
            val result = renderAndRecord(tx, fullProfile(), draft)
            assertNull("Fee '$feeRaw' tidak boleh tampil", result.plan.data.deliveryFeeText)
            val wa = buildSuratJalanWhatsAppText(result.plan.data)
            val th58 = extractThermalText(buildSuratJalanThermalBytes(result.plan.data, "58mm"))
            val th80 = extractThermalText(buildSuratJalanThermalBytes(result.plan.data, "80mm"))
            listOf("pdf" to result.allTextJoined, "wa" to wa, "th58" to th58, "th80" to th80).forEach { (tag, text) ->
                assertNoRupiahLeak(text, "fee=$feeRaw-$tag", listOf("65.000", "325.000"), allowedDeliveryFee = null)
            }
        }

        val draftWithFee = SuratJalanDraft(
            recipientName = "Budi",
            address = "Jl. Merdeka 10",
            selectedFleet = "Truk engkel",
            deliveryFeeInput = "50000",
        )
        val resultWithFee = renderAndRecord(tx, fullProfile(), draftWithFee)
        assertEquals("Rp 50.000", resultWithFee.plan.data.deliveryFeeText)
        val fleetLabels = resultWithFee.records.filter { it.section == SuratJalanSection.FLEET }.map { it.text }
        assertTrue("PDF bagian Armada harus memuat Ongkos kirim", fleetLabels.contains("Ongkos kirim"))
        assertTrue("PDF bagian Armada harus memuat Rp 50.000", fleetLabels.contains("Rp 50.000"))
        val waWithFee = buildSuratJalanWhatsAppText(resultWithFee.plan.data)
        assertTrue(waWithFee.contains("Ongkos kirim Rp 50.000"))
        val th58WithFee = extractThermalText(buildSuratJalanThermalBytes(resultWithFee.plan.data, "58mm"))
        val th80WithFee = extractThermalText(buildSuratJalanThermalBytes(resultWithFee.plan.data, "80mm"))
        listOf("pdf" to resultWithFee.allTextJoined, "wa" to waWithFee, "th58" to th58WithFee, "th80" to th80WithFee).forEach { (tag, text) ->
            assertNoRupiahLeak(text, "fee=50000-$tag", listOf("65.000", "325.000"), allowedDeliveryFee = "Rp 50.000")
        }
    }

    private fun assertNoRupiahLeak(
        text: String,
        tag: String,
        forbiddenNumbers: List<String>,
        allowedDeliveryFee: String? = null,
    ) {
        val scrubbed = if (allowedDeliveryFee != null) {
            val escapedFee = Regex.escape(allowedDeliveryFee)
            // Hanya izinkan tepat 1 kemunculan "Ongkos kirim <spasi/newline> Rp ..."
            val matches = Regex("Ongkos kirim\\s+$escapedFee", RegexOption.IGNORE_CASE).findAll(text).toList()
            assertEquals("$tag harus memuat tepat 1 baris Ongkos kirim $allowedDeliveryFee", 1, matches.size)
            text.replaceFirst(matches.first().value, "")
        } else {
            assertFalse("$tag tidak boleh mengandung kata 'ongkos'", text.contains("ongkos", ignoreCase = true))
            text
        }
        assertFalse("$tag tidak boleh mengandung 'Rp' selain baris ongkos kirim", Regex("\\bRp\\.?\\s*\\d", RegexOption.IGNORE_CASE).containsMatchIn(scrubbed))
        assertFalse("$tag tidak boleh mengandung kata 'harga'", scrubbed.contains("harga", ignoreCase = true))
        assertFalse("$tag tidak boleh mengandung kata 'modal'", scrubbed.contains("modal", ignoreCase = true))
        assertFalse("$tag tidak boleh mengandung kata 'laba'", scrubbed.contains("laba", ignoreCase = true))
        assertFalse("$tag tidak boleh mengandung kata 'ongkir'", scrubbed.contains("ongkir", ignoreCase = true))
        forbiddenNumbers.forEach { num ->
            assertFalse("$tag tidak boleh mengandung angka rupiah '$num'", scrubbed.contains(num))
        }
    }

    private fun extractThermalText(bytes: ByteArray): String {
        val cleaned = ByteArrayOutputStream()
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0x1B || b == 0x1D) {
                // Skip ESC/POS control sequences (ESC/GS + opcode + 1 byte arg).
                i += 3
            } else {
                cleaned.write(b)
                i++
            }
        }
        return String(cleaned.toByteArray(), Charset.forName("CP437"))
    }

    private fun assertThermalLineWidths(text: String, maxChars: Int, tag: String) {
        text.lines().forEach { line ->
            assertTrue(
                "Baris thermal melebihi $maxChars karakter ($tag): len=${line.length} '$line'",
                line.length <= maxChars,
            )
        }
    }

    private fun fullProfile() = DocumentBusinessProfile(
        storeName = "TB Maju Jaya",
        branchLabel = "Cabang Barat",
        address = "Jl. Raya Kebayoran No. 88",
        phone = "0812-3456-7890",
        fleetOptions = listOf("Pick-up toko", "Truk engkel", "Motor viar"),
        driverInstructions = listOf("Hubungi sebelum tiba", "Barang mudah pecah", "Titip ke satpam bila tidak ada orang"),
    )

    private fun makeTx(
        receiptId: String,
        status: String = "COMPLETED",
        customerName: String? = "Budi Santoso",
        items: List<CashTransactionItem> = listOf(
            CashTransactionItem("p1", "Semen Gresik 40kg", "u1", "zak", BigDecimal("5"), BigDecimal("65000"), BigDecimal("325000")),
        ),
        total: BigDecimal = BigDecimal("325000"),
    ) = CashTransactionDetail(
        id = "tx-$receiptId",
        receiptId = receiptId,
        sessionId = "ses-1",
        customerId = if (customerName != null) "cust-1" else null,
        customerName = customerName,
        cashierName = "Rina",
        paymentMethods = listOf("CASH"),
        type = "SALE",
        status = status,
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
