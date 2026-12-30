package id.dagara.app.ui.kategorisatuan

import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Jawaban simpan atau hapus hilang di jalan: nasibnya diperiksa dari daftar sebelum boleh mengirim lagi. */
@OptIn(ExperimentalCoroutinesApi::class)
class KategoriSatuanLostAnswerTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeKategoriSatuanRepository()
    private val timeout = RepositoryResult.Error("NETWORK_TIMEOUT", "x")
    private val offline = RepositoryResult.Error("NETWORK_UNAVAILABLE", "x")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(tab: KategoriSatuanTab = KategoriSatuanTab.KATEGORI): KategoriSatuanViewModel {
        val vm = KategoriSatuanViewModel(repo, MemoryTabPreference(), tab)
        advanceUntilIdle()
        return vm
    }

    private val KategoriSatuanViewModel.state get() = uiState.value

    private fun KategoriSatuanViewModel.add(name: String, symbol: String = "") {
        openAdd()
        onNameChange(name)
        if (symbol.isNotEmpty()) onSymbolChange(symbol)
        submit()
    }

    @Test
    fun ternyata_tersimpan_dianggap_sukses_dan_tidak_dihitung_dua_kali() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = RepositoryResult.Exception(IOException("putus"))
        repo.categories += ProductCategory(id = "c-9", name = "Kaca", createdAt = "", productCount = 0)
        vm.add("  Kaca ")
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertNull("berhasil: daftarnya sudah berubah", vm.state.notice)
        assertEquals("c-9", vm.state.highlight?.id)
        assertEquals(7L, vm.state.categories.total)
        assertEquals(7, vm.state.categories.items.size)
        assertEquals(1, repo.created.size)
    }

    @Test
    fun belum_ada_di_daftar_boleh_simpan_lagi() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = timeout
        vm.add("Kaca")
        advanceUntilIdle()
        val form = vm.state.form!!
        assertEquals(KategoriSatuanErrorMapper.SAVE_NOT_FOUND_IN_LIST, form.alert)
        assertFalse(form.locked)
        assertEquals("Kaca", form.name)

        repo.saveResult = null
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertEquals(2, repo.created.size)
        assertEquals(7L, vm.state.categories.total)
    }

    @Test
    fun daftar_gagal_dimuat_mengunci_isian_sampai_diperiksa_lagi() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = timeout
        repo.categoryPageFailure = { offline }
        vm.add("Kaca")
        advanceUntilIdle()
        val form = vm.state.form!!
        assertEquals(KategoriSatuanErrorMapper.SAVE_UNKNOWN, form.alert)
        assertTrue(form.unverified)
        assertTrue(form.canSubmit)
        vm.onNameChange("Lain")
        assertEquals("Isian terkunci", "Kaca", vm.state.form?.name)
        assertEquals("Daftar lama tetap tampil", 6, vm.state.categories.items.size)

        repo.categoryPageFailure = null
        repo.categories += ProductCategory(id = "c-9", name = "Kaca", createdAt = "")
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertEquals("Periksa lagi tidak mengirim ulang", 1, repo.created.size)
        assertNull("berhasil: daftarnya sudah berubah", vm.state.notice)
    }

    @Test
    fun menutup_lembar_yang_belum_pasti_menyegarkan_daftar() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = timeout
        repo.categoryPageFailure = { offline }
        vm.add("Kaca")
        advanceUntilIdle()
        repo.categoryPageFailure = null
        repo.categories += ProductCategory(id = "c-9", name = "Kaca", createdAt = "")
        vm.dismissForm()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertTrue(vm.state.categories.items.any { it.name == "Kaca" })
    }

    @Test
    fun kiriman_pertama_terlambat_tersimpan_lalu_ulang_ditolak_duplikat_tetap_sukses() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = timeout
        vm.add("Kaca")
        advanceUntilIdle()
        repo.saveResult = RepositoryResult.Error("DUPLICATE_NAME", "x", httpStatus = 409)
        repo.categories += ProductCategory(id = "c-9", name = "Kaca", createdAt = "")
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertEquals("c-9", vm.state.highlight?.id)
    }

    @Test
    fun tidak_pernah_terkirim_tidak_memuat_daftar() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = offline
        val before = repo.categoryPagesRequested.size
        vm.add("Kaca")
        advanceUntilIdle()
        assertEquals(KategoriSatuanErrorMapper.SAVE_CONNECTION, vm.state.form?.alert)
        assertEquals(before, repo.categoryPagesRequested.size)
    }

    @Test
    fun satuan_dengan_nama_sama_tetapi_singkatan_lain_bukan_hasil_simpanan_ini() = runTest(dispatcher) {
        val vm = viewModel(KategoriSatuanTab.SATUAN)
        repo.saveResult = timeout
        repo.units += ProductUnit(id = "u-9", name = "Palet", symbol = "pal", createdAt = "")
        vm.add("Palet", "plt")
        advanceUntilIdle()
        assertEquals(KategoriSatuanErrorMapper.SAVE_NOT_FOUND_IN_LIST, vm.state.form?.alert)
        vm.submit()
        assertEquals("Satuan ini sudah ada.", vm.state.form?.nameError)
        assertEquals(1, repo.created.size)
    }

    @Test
    fun ubah_diperiksa_lewat_id() = runTest(dispatcher) {
        val vm = viewModel(KategoriSatuanTab.SATUAN)
        repo.saveResult = timeout
        vm.openEdit(vm.state.units.items.first { it.id == "u-1" })
        vm.onNameChange("Kilo")
        vm.submit()
        advanceUntilIdle()
        assertEquals("Masih nama lama", KategoriSatuanErrorMapper.SAVE_NOT_FOUND_IN_LIST, vm.state.form?.alert)

        repo.units.replaceAll { if (it.id == "u-1") it.copy(name = "Kilo") else it }
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertNull("berhasil: daftarnya sudah berubah", vm.state.notice)
        assertEquals(5L, vm.state.units.total)
    }

    @Test
    fun ubah_data_yang_ternyata_sudah_dihapus() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = timeout
        vm.openEdit(vm.state.categories.items.first { it.id == "c-0" })
        vm.onNameChange("Semen")
        repo.categories.removeAll { it.id == "c-0" }
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertEquals("Kategori ini sudah dihapus", vm.state.notice?.title)
        assertEquals(5L, vm.state.categories.total)
    }

    @Test
    fun hapus_yang_ternyata_berhasil() = runTest(dispatcher) {
        val vm = viewModel()
        repo.deleteResult = timeout
        vm.openEdit(vm.state.categories.items.first { it.id == "c-0" })
        vm.requestDelete()
        repo.categories.removeAll { it.id == "c-0" }
        vm.confirmDelete()
        advanceUntilIdle()
        assertNull(vm.state.deleteDialog)
        assertNull(vm.state.form)
        assertNull("berhasil: daftarnya sudah berubah", vm.state.notice)
        assertEquals(5L, vm.state.categories.total)
    }

    @Test
    fun hapus_belum_pasti_lalu_periksa_lagi_tanpa_kirim_ulang() = runTest(dispatcher) {
        val vm = viewModel()
        repo.deleteResult = timeout
        repo.categoryPageFailure = { offline }
        vm.openEdit(vm.state.categories.items.first { it.id == "c-0" })
        vm.requestDelete()
        vm.confirmDelete()
        advanceUntilIdle()
        val dialog = vm.state.deleteDialog as KategoriSatuanDeleteDialog.Confirm
        assertEquals(KategoriSatuanErrorMapper.DELETE_UNKNOWN, dialog.error)
        assertTrue(dialog.unverified)

        repo.categoryPageFailure = null
        vm.confirmDelete()
        advanceUntilIdle()
        val checked = vm.state.deleteDialog as KategoriSatuanDeleteDialog.Confirm
        assertEquals("Masih ada di daftar", KategoriSatuanErrorMapper.DELETE_STILL_IN_LIST, checked.error)
        assertFalse(checked.unverified)
        assertEquals(1, repo.deleted.size)

        repo.deleteResult = null
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(2, repo.deleted.size)
        assertNull(vm.state.deleteDialog)
    }

    @Test
    fun batal_saat_hapus_belum_pasti_menutup_lembar_dan_menyegarkan_daftar() = runTest(dispatcher) {
        val vm = viewModel()
        repo.deleteResult = timeout
        repo.categoryPageFailure = { offline }
        vm.openEdit(vm.state.categories.items.first { it.id == "c-0" })
        vm.requestDelete()
        vm.confirmDelete()
        advanceUntilIdle()
        repo.categoryPageFailure = null
        repo.categories.removeAll { it.id == "c-0" }
        vm.dismissDeleteDialog()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertFalse(vm.state.categories.items.any { it.id == "c-0" })
    }

    @Test
    fun ketuk_dua_kali_saat_menyimpan_dan_memeriksa_hanya_satu_kiriman() = runTest(dispatcher) {
        val vm = viewModel()
        repo.saveResult = timeout
        val gate = CompletableDeferred<Unit>()
        repo.categoryGate = gate
        vm.add("Kaca")
        vm.submit()
        advanceUntilIdle()
        val checking = vm.state.form!!
        assertTrue(checking.saving && checking.unverified)
        vm.submit()
        vm.dismissForm()
        assertNotNull("Tidak bisa ditutup saat memeriksa", vm.state.form)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, repo.created.size)
    }
}
