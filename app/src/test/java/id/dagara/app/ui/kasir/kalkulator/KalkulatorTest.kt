package id.dagara.app.ui.kasir.kalkulator

import java.math.BigDecimal
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KalkulatorTest {
    private fun keramik(panjang: String, lebar: String, ukuran: UkuranKeramik = UkuranKeramik.UK_40, cadangan: Cadangan = Cadangan.SUDUT) =
        hitungBahan(KalkulatorInput(panjangRuangan = panjang, lebarRuangan = lebar, ukuranKeramik = ukuran, cadangan = cadangan))

    private fun dinding(panjang: String, tinggi: String, pekerjaan: PekerjaanDinding) =
        hitungBahan(KalkulatorInput(KalkulatorTab.SEMEN, panjangDinding = panjang, tinggiDinding = tinggi, pekerjaan = pekerjaan))

    private fun cat(luas: String, lapisan: LapisanCat) = hitungBahan(KalkulatorInput(KalkulatorTab.CAT, luasCat = luas, lapisan = lapisan))

    private fun HasilKalkulator?.angkaUtama() = this!!.jumlah.substringBefore(' ').replace(".", "").toLong()
    private fun HasilKalkulator?.rincian(label: String) = this!!.rincian.first { it.first == label }.second

    /** Pembulatan ke atas dengan bilangan bulat saja, terpisah dari rumus aplikasi. */
    private fun atas(pembilang: Long, penyebut: Long) = (pembilang + penyebut - 1) / penyebut

    @Test
    fun `lima kali sepuluh meter dengan cadangan sepuluh persen butuh 55 dus, bukan 56`() {
        assertEquals("55 dus", keramik("5", "10")!!.jumlah)
        assertEquals("55 dus", keramik("1", "50")!!.jumlah)
        assertEquals("99 dus", keramik("2", "45")!!.jumlah)
    }

    @Test
    fun `isian awal sama dengan kalkulator lama`() {
        assertEquals("22 dus", hitungBahan(KalkulatorInput())!!.jumlah)
        assertEquals("6 sak", dinding("10", "3", PekerjaanDinding.PLESTERAN)!!.jumlah)
        assertEquals("0,72 m³", dinding("10", "3", PekerjaanDinding.PLESTERAN).rincian("Pasir pasang"))
        val bata = dinding("10", "3", PekerjaanDinding.PASANG_BATA)
        assertEquals("7 sak", bata!!.jumlah)
        assertEquals("1,29 m³", bata.rincian("Pasir pasang"))
        assertEquals("2.100 buah", bata.rincian("Bata merah"))
        val cat = cat("50", LapisanCat.DUA)
        assertEquals("4 galon", cat!!.jumlah)
        assertEquals("1 pail", cat.rincian("Atau pail 20 liter"))
        assertEquals("10 liter", cat.rincian("Total cairan"))
    }

    @Test
    fun `semua ukuran ruangan 1 sampai 60 meter tepat untuk setiap keramik dan cadangan`() {
        for (ukuran in UkuranKeramik.entries) for (cadangan in Cadangan.entries) for (p in 1L..60L) for (l in 1L..60L) {
            val isi = ukuran.isiPerDus.movePointRight(2).longValueExact()
            assertEquals("$p x $l $ukuran $cadangan", atas(p * l * (100 + cadangan.persen), isi), keramik("$p", "$l", ukuran, cadangan).angkaUtama())
        }
    }

    @Test
    fun `ukuran desimal tepat untuk keramik, plesteran, bata, dan cat`() {
        for (p in 1L..130L step 3) for (l in 1L..130L) {
            val panjang = BigDecimal.valueOf(p, 1).toPlainString()
            val lebar = BigDecimal.valueOf(l, 1).toPlainString()
            val pesan = "$panjang x $lebar"
            assertEquals(pesan, atas(p * l * 110, 100 * 144), keramik(panjang, lebar, UkuranKeramik.UK_60).angkaUtama())
            assertEquals(pesan, atas(p * l * 20, 10_000), dinding(panjang, lebar, PekerjaanDinding.PLESTERAN).angkaUtama())
            val bata = dinding(panjang, lebar, PekerjaanDinding.PASANG_BATA)
            assertEquals(pesan, atas(p * l * 23, 10_000), bata.angkaUtama())
            assertEquals(pesan, atas(p * l * 70, 100), bata.rincian("Bata merah").substringBefore(' ').replace(".", "").toLong())
        }
        for (luas in 1L..3_000L) for (lapisan in LapisanCat.entries) {
            val hasil = cat(BigDecimal.valueOf(luas, 1).toPlainString(), lapisan)
            assertEquals("$luas $lapisan", atas(luas * lapisan.jumlah, 250), hasil.angkaUtama())
            assertEquals("$luas $lapisan", atas(luas * lapisan.jumlah, 2_000), hasil.rincian("Atau pail 20 liter").substringBefore(' ').toLong())
        }
    }

    @Test
    fun `plesteran 4,4 kali 12,5 meter tepat 11 sak dan sedikit lebih menjadi 12`() {
        assertEquals("11 sak", dinding("4,4", "12,5", PekerjaanDinding.PLESTERAN)!!.jumlah)
        assertEquals("12 sak", dinding("4,41", "12,5", PekerjaanDinding.PLESTERAN)!!.jumlah)
    }

    @Test
    fun `koma dan titik dibaca sama`() {
        assertEquals(keramik("4.5", "3.25"), keramik("4,5", "3,25"))
        assertEquals("14,63 m²", keramik("4,5", "3,25").rincian("Luas bersih"))
        assertEquals("4.5", ketikUkuran("4.", "4.5"))
        assertEquals("4", ketikUkuran("4", "4,5,5 m"))
        assertEquals("12345678", ketikUkuran("12345678", "123456789"))
        assertEquals("1.500 m²", cat("1.500", LapisanCat.SATU)!!.rincian("Total sapuan"))
    }

    @Test
    fun `nol, kosong, dan koma saja tidak menampilkan hasil`() {
        listOf("0", "", ",", "0,00").forEach { assertNull(it, keramik(it, "5")) }
        assertNull(dinding("10", "", PekerjaanDinding.PASANG_BATA))
        assertNull(cat("", LapisanCat.SATU))
        assertEquals("1 dus", keramik("5,", ",1")!!.jumlah)
    }

    @Test
    fun `angka terbesar yang bisa diketik tidak meluap`() {
        val besar = keramik("99999999", "99999999", cadangan = Cadangan.PAS)!!
        assertEquals(BigInteger("9999999800000001"), besar.jumlah.substringBefore(' ').replace(".", "").toBigInteger())
    }

    @Test
    fun `hasil yang disalin menyebut perkiraan`() {
        val teks = keramik("5", "10")!!.teksSalin(KalkulatorTab.KERAMIK)
        assertTrue(teks.contains("Perkiraan kebutuhan: 55 dus"))
        assertTrue(teks.endsWith(CATATAN_PERKIRAAN))
    }
}
