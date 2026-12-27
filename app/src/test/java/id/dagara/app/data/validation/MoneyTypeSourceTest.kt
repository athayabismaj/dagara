package id.dagara.app.data.validation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Penjaga rupiah bulat: uang memakai `Long` (rupiah) atau `BigDecimal`, tidak pernah `Double`/`Float`.
 *
 * `Double` ditolak di mana pun, karena di aplikasi ini hampir tidak ada gunanya selain untuk uang. `Float` wajar untuk
 * menggambar layar, jadi hanya ditolak bila barisnya menyebut uang. Pemakaian yang memang bukan rupiah, atau yang
 * hanya ditampilkan, ditulis di [allowed] beserta jumlah baris dan alasannya; baris baru di berkas yang sama tetap gagal.
 */
class MoneyTypeSourceTest {

    private class Allowed(val lines: Int, val reason: String)

    private val allowed = mapOf(
        // Persen: kontrak API pengaturan toko mengirim angka JSON, lalu langsung dijadikan BigDecimal dua angka.
        "data/remote/dto/SettingsDtos.kt" to Allowed(4, "Persen pajak dan batas diskon menurut kontrak API, bukan rupiah"),
        "data/repository/v1/V1StoreSettingsRepository.kt" to Allowed(2, "Persen pajak dan batas diskon yang dikirim ke API"),
        "data/sync/catalog/CatalogSyncRepository.kt" to Allowed(1, "Persen dari API dijadikan BigDecimal dua angka"),
        "data/local/model/ScaledDecimal2.kt" to Allowed(1, "Membaca kolom REAL dari database lama saat migrasi"),
        "ui/laporan/LaporanModels.kt" to Allowed(4, "Persen margin dan persen perubahan yang hanya ditampilkan"),
        // Bukan uang dan bukan persen uang.
        "data/repository/v1/V1ProductCatalogRepository.kt" to Allowed(2, "Perbandingan stok dengan stok minimum untuk urutan daftar"),
        "data/repository/CashierSyncRepository.kt" to Allowed(2, "Selisih jam HP dalam menit"),
        "data/telemetry/SentryCrashReporter.kt" to Allowed(1, "Porsi pengiriman laporan kinerja"),
        "ui/dashboard/owner/OwnerFullDataExportSection.kt" to Allowed(3, "Ukuran berkas dalam KB dan MB"),
        "ui/statussinkron/SyncIndicatorState.kt" to Allowed(1, "Kemajuan sinkron, jumlah data"),
        "ui/auth/PinLockedView.kt" to Allowed(1, "Sisa detik kunci PIN"),
        "ui/produk/label/LabelPrintPanel.kt" to Allowed(1, "Kemajuan cetak, jumlah label"),
        // Ukuran gambar cetak.
        "ui/transaksi/faktur/InvoiceA5Renderer.kt" to Allowed(6, "Tinggi dan lebar kolom faktur dalam titik cetak"),
        "ui/transaksi/suratjalan/SuratJalanRenderer.kt" to Allowed(1, "Tinggi baris surat jalan dalam titik cetak"),
        // Hanya ditampilkan ringkas ("1,2 jt"), grafik, atau persen; tidak dihitung menjadi tagihan, disimpan, atau dikirim.
        "ui/keuangan/KeuanganModels.kt" to Allowed(1, "Angka ringkas juta di layar"),
        "ui/keuangan/shared/KeuanganSharedList.kt" to Allowed(1, "Lebar potongan batang perbandingan"),
        "ui/dashboard/admin/AdminDashboardViewModel.kt" to Allowed(1, "Pembanding persen di beranda pemilik"),
        "ui/dashboard/admin/DashboardPeriodLoader.kt" to Allowed(4, "Pembanding persen di beranda pemilik"),
        "ui/dashboard/owner/OwnerBerandaCards.kt" to Allowed(18, "Angka ringkas dan grafik beranda pemilik"),
        "ui/dashboard/owner/OwnerDashboardComponents.kt" to Allowed(11, "Angka ringkas dan grafik beranda pemilik"),
        "ui/dashboard/owner/OwnerDashboardModels.kt" to Allowed(33, "Angka ringkas dan grafik beranda pemilik"),
        "ui/dashboard/owner/OwnerDashboardScreen.kt" to Allowed(10, "Angka ringkas dan grafik beranda pemilik"),
        "ui/dashboard/owner/OwnerNotifications.kt" to Allowed(6, "Angka ringkas di pemberitahuan pemilik"),
        "ui/dashboard/owner/OwnerKeuanganModels.kt" to Allowed(17, "Angka ringkas di ringkasan keuangan pemilik"),
        "ui/dashboard/owner/OwnerKeuanganScreen.kt" to Allowed(13, "Angka ringkas di ringkasan keuangan pemilik"),
        "ui/dashboard/owner/OwnerDetailPelangganScreen.kt" to Allowed(1, "Batas kredit yang ditampilkan"),
        "ui/dashboard/owner/OwnerPelangganComponents.kt" to Allowed(1, "Batas kredit yang ditampilkan"),
        "ui/dashboard/owner/OwnerLegacyHistoryPrimitives.kt" to Allowed(1, "Angka ringkas di riwayat pemilik"),
    )

    @Test
    fun `uang tidak memakai Double atau Float`() {
        val root = listOf(File("src/main/java/id/dagara/app"), File("app/src/main/java/id/dagara/app")).first { it.isDirectory }
        val found = root.walkTopDown().filter { it.extension == "kt" }
            .associate { it.relativeTo(root).invariantSeparatorsPath to fractionalLines(it.readText()) }
            .filterValues { it.isNotEmpty() }
        assertTrue("Sumber aplikasi harus terbaca", root.walkTopDown().count { it.extension == "kt" } > 500)

        val problems = (found.keys + allowed.keys).sorted().mapNotNull { path ->
            val lines = found[path].orEmpty()
            val limit = allowed[path]?.lines ?: 0
            when {
                lines.size > limit -> "$path: ${lines.size} baris memakai Double/Float, yang diizinkan $limit\n" +
                    lines.joinToString("\n") { (number, text) -> "    $number: $text" }
                lines.size < limit -> "$path: tinggal ${lines.size} baris, turunkan angkanya dari $limit di daftar pengecualian"
                else -> null
            }
        }
        assertEquals(
            "Uang memakai Long atau BigDecimal (CLAUDE.md, Rupiah bulat). Bila barisnya memang bukan uang, tulis di daftar " +
                "pengecualian beserta alasannya.\n" + problems.joinToString("\n"),
            0,
            problems.size,
        )
    }

    @Test
    fun `setiap pengecualian punya alasan`() {
        assertEquals(emptyList<String>(), allowed.filterValues { it.reason.length < 15 || it.lines < 1 }.keys.toList())
    }

    @Test
    fun `penjaga mengenali uang berpecahan`() {
        listOf(
            "val total: Double = 0.0",
            "val price = text.toDouble()",
            "val rows: List<Double>",
            "val total = harga * 1.11",
            "val biaya = 2_500.0",
            "text = \"Sisa \${formatRupiah(amount.toDouble())}\"",
            "val unitPrice: Float,",
            "val part = subtotal.toFloat()",
            "val dp = total * 0.3f",
            "amount = value.floatValue()",
        ).forEach { assertEquals(it, 1, fractionalLines(it).size) }
    }

    @Test
    fun `penjaga membiarkan ukuran layar dan tulisan`() {
        listOf(
            "Text(total, Modifier.weight(1f))",
            "letterSpacing = (-0.02).em, fontSize = 10.5.sp, height = 0.5.dp",
            "val priceRight: Float,",
            "val totalHeight = rowHeight * 2f",
            "// harga tidak boleh Double",
            " * Harga dulu memakai Double.",
            "val contoh = \"2.5\"",
            "return \"Rp 62.000/\$shown\"",
            "val total: Long = price * quantity",
            "import kotlin.Double",
        ).forEach { assertEquals(it, 0, fractionalLines(it).size) }
    }

    /** Baris (nomor, isi) yang memakai bilangan pecahan biner untuk hal yang mungkin uang. */
    private fun fractionalLines(source: String): List<Pair<Int, String>> =
        BLOCK_COMMENT.replace(source) { "\n".repeat(it.value.count { char -> char == '\n' }) }
            .lineSequence()
            .mapIndexed { index, line -> index + 1 to LINE_COMMENT.replace(line, "").trim() }
            .filter { (_, line) -> !line.startsWith("import ") && !line.startsWith("* ") }
            .filter { (_, line) -> usesDouble(line) || usesFloatForMoney(line) }
            .toList()

    private fun usesDouble(line: String) =
        DOUBLE.containsMatchIn(line) || DOUBLE_LITERAL.containsMatchIn(PLAIN_TEXT.replace(line, "\"\""))

    private fun usesFloatForMoney(line: String): Boolean {
        val names = (FLOAT_DECLARATION.findAll(line) + FLOAT_ARITHMETIC.findAll(line)).map { it.groupValues[1] }
        if (names.any { isMoney(it) }) return true
        return FLOAT_CONVERSION.containsMatchIn(line) && WORD.findAll(line).any { isMoney(it.value) }
    }

    private fun isMoney(name: String) = MONEY.containsMatchIn(name) && !SCREEN_SIZE.containsMatchIn(name)

    private companion object {
        val BLOCK_COMMENT = Regex("""(?ms)^\s*/\*.*?\*/""")
        val LINE_COMMENT = Regex("""(?<!:)//.*""")
        val PLAIN_TEXT = Regex(""""(\\.|[^"\\$])*"""")
        val WORD = Regex("""\w+""")

        val DOUBLE = Regex("""\bDouble\b|\btoDouble(OrNull)?\(|\bdoubleValue\(""")
        val DOUBLE_LITERAL = Regex("""(?<![\w.]|Rp )\d[\d_]*\.\d+(?![\dfF]|\)?\.(dp|sp|em)\b)""")

        val FLOAT_DECLARATION = Regex("""\b(\w+)\s*:\s*Float\b""")
        val FLOAT_ARITHMETIC = Regex("""\b(\w+)(?:\(\))?\s*[*/]\s*\d[\d_]*(?:\.\d+)?f\b""")
        val FLOAT_CONVERSION = Regex("""\btoFloat(OrNull)?\(|\bfloatValue\(""")

        val MONEY = Regex(
            "amount|price|total|cost|cash|revenue|sales|profit|balance|debt|receivable|payable|rupiah|money|harga|uang|hpp|cogs|" +
                "discount|diskon|tax|pajak|credit|kredit|paid|payment|nominal|saldo|omzet|laba|fee|ongkir|biaya|piutang|hutang|" +
                "bill|sisa|remaining|expense|inflow|outflow|kembalian",
            RegexOption.IGNORE_CASE,
        )
        val SCREEN_SIZE = Regex("(Right|Height|Width|Px|W|H)$")
    }
}
