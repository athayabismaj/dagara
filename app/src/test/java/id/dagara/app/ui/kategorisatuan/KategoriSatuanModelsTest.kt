package id.dagara.app.ui.kategorisatuan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KategoriSatuanModelsTest {

    private val units = listOf(
        KategoriSatuanItem("u1", "Kilogram", "kg"),
        KategoriSatuanItem("u2", "Sak", "sak"),
        KategoriSatuanItem("u3", "Meter kubik", "m³"),
    )

    @Test
    fun normalisasi_membuang_spasi_ujung_dan_merapatkan_spasi_ganda() {
        assertEquals("Cat & Pelapis", normalizeKategoriSatuanText("  Cat   &  Pelapis "))
        assertEquals("cat & pelapis", kategoriSatuanCompareKey("CAT  & pelapis"))
    }

    @Test
    fun urut_a_z_abaikan_huruf_besar_kecil() {
        val sorted = sortKategoriSatuan(
            listOf(KategoriSatuanItem("1", "semen"), KategoriSatuanItem("2", "Alat"), KategoriSatuanItem("3", "besi")),
        )
        assertEquals(listOf("Alat", "besi", "semen"), sorted.map { it.name })
    }

    @Test
    fun cari_cocok_lewat_nama_atau_singkatan() {
        assertEquals(listOf("u1"), filterKategoriSatuan(units, "KILO").map { it.id })
        assertEquals(listOf("u1"), filterKategoriSatuan(units, "kg").map { it.id })
        assertEquals(listOf("u3"), filterKategoriSatuan(units, "m³").map { it.id })
        assertEquals(units, filterKategoriSatuan(units, "   "))
        assertTrue(filterKategoriSatuan(units, "pipa").isEmpty())
    }

    @Test
    fun rentang_sorot_bagian_yang_cocok() {
        assertEquals(6..8, kategoriSatuanMatchRange("Cat & Pelapis", "PEL"))
        assertEquals(7..9, kategoriSatuanMatchRange("Besi & Baja", "baj"))
        assertNull(kategoriSatuanMatchRange("Besi & Baja", "pipa"))
        assertNull(kategoriSatuanMatchRange("Besi", ""))
    }

    @Test
    fun validasi_wajib_diisi_dan_batas_server() {
        val empty = validateKategoriSatuanForm(KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, name = "  "), units)
        assertEquals("Wajib diisi.", empty.nameError)
        assertEquals("Wajib diisi.", empty.symbolError)

        val longCategory = KategoriSatuanFormState(tab = KategoriSatuanTab.KATEGORI, name = "a".repeat(101))
        assertEquals("Paling banyak 100 karakter.", validateKategoriSatuanForm(longCategory, emptyList()).nameError)
        val okCategory = KategoriSatuanFormState(tab = KategoriSatuanTab.KATEGORI, name = "a".repeat(100))
        assertTrue(validateKategoriSatuanForm(okCategory, emptyList()).isValid)

        val longUnit = KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, name = "b".repeat(51), symbol = "c".repeat(21))
        val longUnitResult = validateKategoriSatuanForm(longUnit, emptyList())
        assertEquals("Paling banyak 50 karakter.", longUnitResult.nameError)
        assertEquals("Paling banyak 20 karakter.", longUnitResult.symbolError)
    }

    @Test
    fun validasi_nama_dan_singkatan_ganda_abaikan_huruf_besar_kecil() {
        val dupName = KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, name = " kilogram ", symbol = "kgm")
        assertEquals("Satuan ini sudah ada.", validateKategoriSatuanForm(dupName, units).nameError)

        val dupSymbol = KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, name = "Kilo", symbol = "KG")
        assertEquals("Singkatan ini sudah dipakai Kilogram.", validateKategoriSatuanForm(dupSymbol, units).symbolError)

        val dupCategory = KategoriSatuanFormState(tab = KategoriSatuanTab.KATEGORI, name = "besi  &  baja")
        assertEquals(
            "Kategori ini sudah ada.",
            validateKategoriSatuanForm(dupCategory, listOf(KategoriSatuanItem("c", "Besi & Baja"))).nameError,
        )
    }

    @Test
    fun validasi_ubah_tidak_bentrok_dengan_dirinya_sendiri() {
        val form = KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, editing = units[0], name = "Kilogram", symbol = "KG")
        assertTrue(validateKategoriSatuanForm(form, units).isValid)
    }

    @Test
    fun simpan_perubahan_nonaktif_sampai_ada_perubahan() {
        val editing = KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, editing = units[1], name = "Sak ", symbol = "sak")
        assertFalse(editing.hasChanges)
        assertFalse(editing.canSubmit)
        assertTrue(editing.copy(symbol = "sk").canSubmit)
        assertTrue(KategoriSatuanFormState(tab = KategoriSatuanTab.KATEGORI).canSubmit)
    }

    @Test
    fun contoh_harga_dan_label_baris() {
        assertEquals("Rp 62.000/kg", kategoriSatuanPricePreview(" "))
        assertEquals("Rp 62.000/btg", kategoriSatuanPricePreview("btg "))
        assertEquals("0/20", kategoriSatuanSymbolCounter(""))
        assertEquals("4/20", kategoriSatuanSymbolCounter("kodi"))
        assertEquals("Ubah Sak, singkatan sak", kategoriSatuanRowLabel(units[1]))
        assertEquals("Ubah Listrik", kategoriSatuanRowLabel(KategoriSatuanItem("c", "Listrik")))
    }

    @Test
    fun tab_dari_kunci() {
        assertEquals(KategoriSatuanTab.SATUAN, KategoriSatuanTab.fromKey(" Satuan "))
        assertNull(KategoriSatuanTab.fromKey("lain"))
        assertNull(KategoriSatuanTab.fromKey(null))
    }

    @Test
    fun teks_pemakaian_dan_label_pembaca_layar() {
        assertEquals("24 produk", kategoriSatuanUsageText(24))
        assertEquals("Belum dipakai", kategoriSatuanUsageText(0))
        assertNull(kategoriSatuanUsageText(null))
        assertEquals(
            "Ubah Sak, singkatan sak, 18 produk",
            kategoriSatuanRowLabel(KategoriSatuanItem("u", "Sak", "sak", productCount = 18)),
        )
        assertEquals(
            "Ubah Semen & Mortar, belum dipakai",
            kategoriSatuanRowLabel(KategoriSatuanItem("c", "Semen & Mortar", productCount = 0)),
        )
    }

    @Test
    fun kolom_dipakai_di_hanya_bila_server_mengirim_jumlah() {
        assertFalse(kategoriSatuanHasUsage(units))
        assertTrue(kategoriSatuanHasUsage(units + KategoriSatuanItem("u9", "Dus", "dus", productCount = 0)))
        assertFalse(kategoriSatuanHasUsage(emptyList()))
    }
}
