package id.dagara.app.ui.kasir.kalkulator

import java.io.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

internal enum class KalkulatorTab(val label: String) {
    KERAMIK("Keramik"),
    SEMEN("Semen & Pasir"),
    CAT("Cat Dinding"),
}

/** [isiPerDus] dalam m². */
internal enum class UkuranKeramik(val label: String, val isiPerDus: BigDecimal, val kataCari: String) {
    UK_40("40 × 40", BigDecimal("1"), "Keramik 40x40"),
    UK_50("50 × 50", BigDecimal("1"), "Keramik 50x50"),
    UK_60("60 × 60", BigDecimal("1.44"), "Granit 60x60"),
    UK_80("80 × 80", BigDecimal("1.92"), "Granit 80x80"),
}

internal enum class Cadangan(val persen: Int, val keterangan: String) {
    PAS(0, "Pas"),
    STANDAR(5, "Standar"),
    SUDUT(10, "Sudut"),
}

/** Kebutuhan per m² dinding: sak semen 50 kg, m³ pasir, dan buah bata. */
internal enum class PekerjaanDinding(
    val label: String,
    val keterangan: String,
    val ringkasan: String,
    val sakPerM2: BigDecimal,
    val pasirPerM2: BigDecimal,
    val bataPerM2: BigDecimal?,
) {
    PLESTERAN("Plesteran", "Tebal ±15 mm", "Semen 50 kg, plesteran 1 sisi", BigDecimal("0.20"), BigDecimal("0.024"), null),
    PASANG_BATA("Pasang bata", "Bata merah 1 : 5", "Semen 50 kg, pasang bata 1 : 5", BigDecimal("0.23"), BigDecimal("0.043"), BigDecimal("70")),
}

internal enum class LapisanCat(val jumlah: Int, val keterangan: String) {
    SATU(1, "Refresh"),
    DUA(2, "Standar"),
    TIGA(3, "Warna gelap"),
}

internal val LUAS_CAT_CEPAT = listOf("20", "50", "100", "150")

/** Isian kalkulator; ukuran disimpan persis seperti yang diketik. */
internal data class KalkulatorInput(
    val tab: KalkulatorTab = KalkulatorTab.KERAMIK,
    val panjangRuangan: String = "4",
    val lebarRuangan: String = "5",
    val ukuranKeramik: UkuranKeramik = UkuranKeramik.UK_40,
    val cadangan: Cadangan = Cadangan.SUDUT,
    val panjangDinding: String = "10",
    val tinggiDinding: String = "3",
    val pekerjaan: PekerjaanDinding = PekerjaanDinding.PLESTERAN,
    val luasCat: String = "50",
    val lapisan: LapisanCat = LapisanCat.DUA,
) : Serializable {
    /** Luas dalam m²; nol bila isiannya kosong atau belum menjadi angka. */
    val luas: BigDecimal
        get() = when (tab) {
            KalkulatorTab.KERAMIK -> angka(panjangRuangan) * angka(lebarRuangan)
            KalkulatorTab.SEMEN -> angka(panjangDinding) * angka(tinggiDinding)
            KalkulatorTab.CAT -> angka(luasCat)
        }

    val kataCari: String
        get() = when (tab) {
            KalkulatorTab.KERAMIK -> ukuranKeramik.kataCari
            KalkulatorTab.SEMEN -> "Semen"
            KalkulatorTab.CAT -> "Cat Tembok"
        }
}

internal data class HasilKalkulator(
    val ringkasan: String,
    /** Bahan utama yang dibeli, sudah dibulatkan ke atas, misalnya "22 dus". */
    val jumlah: String,
    val rincian: List<Pair<String, String>>,
) {
    fun teksSalin(tab: KalkulatorTab): String = buildList {
        add("Kalkulator bahan: ${tab.label}")
        add(ringkasan)
        add("Perkiraan kebutuhan: $jumlah")
        rincian.forEach { (label, nilai) -> add("$label: $nilai") }
        add(CATATAN_PERKIRAAN)
    }.joinToString("\n")
}

internal const val CATATAN_PERKIRAAN = "Perkiraan. Cek lagi isi dus dan kebutuhan di lapangan."

/** `null` selama ukurannya belum lengkap. Semua angka dihitung persis, lalu bahan dibulatkan ke atas satu kali. */
internal fun hitungBahan(input: KalkulatorInput): HasilKalkulator? {
    val luas = input.luas
    if (luas.signum() <= 0) return null
    return when (input.tab) {
        KalkulatorTab.KERAMIK -> {
            val keramik = input.ukuranKeramik
            val plusCadangan = luas * (BigDecimal(100 + input.cadangan.persen)).movePointLeft(2)
            HasilKalkulator(
                ringkasan = "${keramik.label} cm, cadangan ${input.cadangan.persen}%",
                jumlah = "${bulatKeAtas(plusCadangan, keramik.isiPerDus).tampil()} dus",
                rincian = listOf(
                    "Luas bersih" to "${luas.tampil()} m²",
                    "Plus cadangan" to "${plusCadangan.tampil()} m²",
                    "Isi per dus" to "${keramik.isiPerDus.tampil()} m²",
                ),
            )
        }
        KalkulatorTab.SEMEN -> {
            val pekerjaan = input.pekerjaan
            HasilKalkulator(
                ringkasan = pekerjaan.ringkasan,
                jumlah = "${bulatKeAtas(luas * pekerjaan.sakPerM2).tampil()} sak",
                rincian = listOf(
                    "Pasir pasang" to "${(luas * pekerjaan.pasirPerM2).setScale(2, RoundingMode.CEILING).tampil()} m³",
                    pekerjaan.bataPerM2?.let { "Bata merah" to "${bulatKeAtas(luas * it).tampil()} buah" } ?: ("Acian / plamir" to "Opsional"),
                    "Luas bidang" to "${luas.tampil()} m²",
                ),
            )
        }
        KalkulatorTab.CAT -> {
            val sapuan = luas * BigDecimal(input.lapisan.jumlah)
            val liter = sapuan.movePointLeft(1) // 1 liter untuk 10 m².
            HasilKalkulator(
                ringkasan = "Galon 2,5 liter, ${input.lapisan.jumlah} lapis",
                jumlah = "${bulatKeAtas(liter, BigDecimal("2.5")).tampil()} galon",
                rincian = listOf(
                    "Total cairan" to "${liter.tampil()} liter",
                    "Atau pail 20 liter" to "${bulatKeAtas(liter, BigDecimal(20)).tampil()} pail",
                    "Total sapuan" to "${sapuan.tampil()} m²",
                ),
            )
        }
    }
}

private fun bulatKeAtas(kebutuhan: BigDecimal, isi: BigDecimal = BigDecimal.ONE): BigDecimal = kebutuhan.divide(isi, 0, RoundingMode.CEILING)

/** "4,5" dan "4.5" sama-sama empat setengah. */
private fun angka(teks: String): BigDecimal = teks.trim().replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ZERO

/** Hanya angka dan satu koma, paling panjang delapan karakter. Titik dari keyboard menjadi koma. */
internal fun rapikanUkuran(teks: String): String {
    val bersih = teks.replace('.', ',').filter { it in '0'..'9' || it == ',' }
    val koma = bersih.indexOf(',')
    val satuKoma = if (koma < 0) bersih else bersih.substring(0, koma + 1) + bersih.substring(koma + 1).replace(",", "")
    return satuKoma.take(8)
}

/** Paling banyak dua angka di belakang koma, ribuan dengan titik: 2.100 atau 1,44. */
internal fun BigDecimal.tampil(): String = DecimalFormat("#,##0.##", INDONESIAN_SYMBOLS).apply { roundingMode = RoundingMode.HALF_UP }.format(this)

private val INDONESIAN_SYMBOLS = DecimalFormatSymbols().apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}
