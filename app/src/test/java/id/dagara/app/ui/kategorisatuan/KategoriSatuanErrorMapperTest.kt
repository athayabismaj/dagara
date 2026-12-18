package id.dagara.app.ui.kategorisatuan

import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KategoriSatuanErrorMapperTest {

    private val units = listOf(KategoriSatuanItem("u1", "Kilogram", "kg"))
    private fun error(code: String, status: Int, retryAfter: Long? = null, message: String = "teks server apa pun") =
        RepositoryResult.Error(code = code, message = message, httpStatus = status, retryAfterSeconds = retryAfter)

    private fun save(result: RepositoryResult<*>, tab: KategoriSatuanTab = KategoriSatuanTab.SATUAN, name: String = "Baru", symbol: String = "br") =
        KategoriSatuanErrorMapper.saveFailure(result, tab, name, symbol, units)

    @Test
    fun duplikat_kategori_ke_kolom_nama() {
        val failure = save(error("DUPLICATE_NAME", 409), KategoriSatuanTab.KATEGORI, name = "Listrik")
        assertEquals("Kategori ini sudah ada.", failure.nameError)
        assertTrue("nama tidak ada di daftar lokal: muat ulang", failure.reloadList)
    }

    @Test
    fun duplikat_satuan_dibedakan_dari_daftar_lokal() {
        assertEquals("Satuan ini sudah ada.", save(error("DUPLICATE_NAME", 409), name = "kilogram").nameError)
        assertEquals("Singkatan ini sudah dipakai Kilogram.", save(error("DUPLICATE_NAME", 409), symbol = "KG").symbolError)
        val unknown = save(error("DUPLICATE_NAME", 409))
        assertEquals(KategoriSatuanErrorMapper.UNIT_DUPLICATE_UNKNOWN, unknown.alert)
        assertTrue(unknown.reloadList)
    }

    @Test
    fun keputusan_dari_kode_bukan_teks_pesan() {
        // Pesan server menyebut "simbol", tapi kodenya validasi: tetap pesan validasi umum.
        val failure = save(error("VALIDATION_ERROR", 400, message = "Simbol satuan harus 1–20 karakter"))
        assertEquals(KategoriSatuanErrorMapper.SAVE_INVALID, failure.alert)
        assertNull(failure.symbolError)
    }

    @Test
    fun koneksi_dan_server_tidak_tersedia() {
        assertEquals(KategoriSatuanErrorMapper.SAVE_CONNECTION, save(RepositoryResult.Exception(IOException("x"))).alert)
        assertEquals(KategoriSatuanErrorMapper.SAVE_CONNECTION, save(error("NETWORK_UNAVAILABLE", 0)).alert)
        assertEquals(KategoriSatuanErrorMapper.SAVE_CONNECTION, save(error("SERVICE_UNAVAILABLE", 503)).alert)
        assertEquals(KategoriSatuanErrorMapper.SAVE_GENERIC, save(error("INTERNAL_SERVER_ERROR", 500)).alert)
    }

    @Test
    fun tidak_ditemukan_akses_dan_batas_percobaan() {
        assertEquals("Satuan ini sudah dihapus.", save(error("UNIT_NOT_FOUND", 404)).notFoundToast)
        assertEquals("Kamu tidak punya akses untuk mengubah satuan.", save(error("FORBIDDEN", 403)).alert)
        assertEquals("Terlalu banyak percobaan. Tunggu 30 detik lalu coba lagi.", save(error("RATE_LIMITED", 429, retryAfter = 30)).alert)
        assertEquals("Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi.", save(error("RATE_LIMITED", 429)).alert)
    }

    @Test
    fun hapus_masih_dipakai_tidak_ditemukan_dan_gagal() {
        val k = KategoriSatuanTab.KATEGORI
        assertEquals(KategoriSatuanDeleteFailure.InUse, KategoriSatuanErrorMapper.deleteFailure(error("RESOURCE_IN_USE", 409), k))
        assertEquals(
            KategoriSatuanDeleteFailure.NotFound("Kategori ini sudah dihapus."),
            KategoriSatuanErrorMapper.deleteFailure(error("CATEGORY_NOT_FOUND", 404), k),
        )
        assertEquals(
            KategoriSatuanDeleteFailure.Message(KategoriSatuanErrorMapper.DELETE_CONNECTION),
            KategoriSatuanErrorMapper.deleteFailure(RepositoryResult.Exception(IOException()), k),
        )
        assertEquals(
            KategoriSatuanDeleteFailure.Message(KategoriSatuanErrorMapper.DELETE_GENERIC),
            KategoriSatuanErrorMapper.deleteFailure(error("CONFLICT", 409), k),
        )
    }

    @Test
    fun pesan_gagal_memuat() {
        val k = KategoriSatuanTab.KATEGORI
        assertEquals(KategoriSatuanErrorMapper.LOAD_CONNECTION, KategoriSatuanErrorMapper.loadFailureMessage(error("CONNECTION_FAILED", 0), k))
        assertEquals(KategoriSatuanErrorMapper.LOAD_GENERIC, KategoriSatuanErrorMapper.loadFailureMessage(error("INTERNAL_SERVER_ERROR", 500), k))
        assertEquals("Kamu tidak punya akses untuk melihat kategori.", KategoriSatuanErrorMapper.loadFailureMessage(error("FORBIDDEN", 403), k))
    }
}
