package id.dagara.app.ui.kategorisatuan

import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.settings.ProfileToastTone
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

@OptIn(ExperimentalCoroutinesApi::class)
class KategoriSatuanViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        repo: FakeKategoriSatuanRepository = FakeKategoriSatuanRepository(),
        pref: MemoryTabPreference = MemoryTabPreference(),
        initialTab: KategoriSatuanTab? = null,
    ): KategoriSatuanViewModel {
        val vm = KategoriSatuanViewModel(repo, pref, initialTab)
        advanceUntilIdle()
        return vm
    }

    private val KategoriSatuanViewModel.state get() = uiState.value

    @Test
    fun memuat_kedua_tab_lengkap_dan_urut() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(KategoriSatuanLoadStatus.LOADED, vm.state.categories.status)
        assertEquals(6L, vm.state.categories.total)
        assertEquals("Alat Tukang", vm.state.categories.items.first().name)
        assertEquals(5L, vm.state.units.total)
    }

    @Test
    fun memuat_semua_halaman_sampai_total_pages() = runTest(dispatcher) {
        val many = (1..230).map { ProductCategory(id = "c$it", name = "Kategori %03d".format(it), createdAt = "") }
        val repo = FakeKategoriSatuanRepository(categories = many)
        val vm = viewModel(repo)
        assertEquals(listOf(1, 2, 3), repo.categoryPagesRequested)
        assertEquals(230, vm.state.categories.items.size)
        assertEquals(230L, vm.state.categories.total)
    }

    @Test
    fun keadaan_memuat_lalu_berisi() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeKategoriSatuanRepository().apply { categoryGate = gate }
        val vm = KategoriSatuanViewModel(repo, MemoryTabPreference(), null)
        advanceUntilIdle()
        assertEquals(KategoriSatuanLoadStatus.LOADING, vm.state.categories.status)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(KategoriSatuanLoadStatus.LOADED, vm.state.categories.status)
    }

    @Test
    fun gagal_di_halaman_kedua_menjadi_gagal_muat_lalu_coba_lagi() = runTest(dispatcher) {
        val many = (1..150).map { ProductCategory(id = "c$it", name = "K$it", createdAt = "") }
        val repo = FakeKategoriSatuanRepository(categories = many)
        repo.categoryPageFailure = { page ->
            if (page == 2) RepositoryResult.Error("NETWORK_UNAVAILABLE", "x") else null
        }
        val vm = viewModel(repo)
        assertEquals(KategoriSatuanLoadStatus.FAILED, vm.state.categories.status)
        assertEquals(KategoriSatuanErrorMapper.LOAD_CONNECTION, vm.state.categories.loadErrorMessage)
        assertEquals(KategoriSatuanLoadStatus.LOADED, vm.state.units.status)

        repo.categoryPageFailure = null
        vm.retry()
        advanceUntilIdle()
        assertEquals(KategoriSatuanLoadStatus.LOADED, vm.state.categories.status)
        assertEquals(150, vm.state.categories.items.size)
    }

    @Test
    fun tab_terakhir_diingat_dan_pertama_kali_kategori() = runTest(dispatcher) {
        val pref = MemoryTabPreference()
        val first = viewModel(pref = pref)
        assertEquals(KategoriSatuanTab.KATEGORI, first.state.activeTab)
        first.selectTab(KategoriSatuanTab.SATUAN)
        advanceUntilIdle()
        assertEquals("satuan", pref.value)

        val second = viewModel(pref = pref)
        assertEquals(KategoriSatuanTab.SATUAN, second.state.activeTab)
    }

    @Test
    fun tab_dari_tautan_mengalahkan_tab_tersimpan() = runTest(dispatcher) {
        val pref = MemoryTabPreference("satuan")
        val vm = viewModel(pref = pref, initialTab = KategoriSatuanTab.KATEGORI)
        assertEquals(KategoriSatuanTab.KATEGORI, vm.state.activeTab)
        assertEquals("kategori", pref.value)
    }

    @Test
    fun cari_satu_kata_berlaku_di_dua_tab() = runTest(dispatcher) {
        val vm = viewModel()
        vm.openSearch()
        vm.onQueryChange("BAJA")
        assertEquals(listOf("Besi & Baja"), vm.state.visibleItems.map { it.name })
        vm.onQueryChange("kg")
        assertTrue(vm.state.visibleItems.isEmpty())
        vm.selectTab(KategoriSatuanTab.SATUAN)
        assertEquals(listOf("Kilogram"), vm.state.visibleItems.map { it.name })
        assertEquals("kg", vm.state.query)
    }

    @Test
    fun esc_mengosongkan_lalu_menutup_pencarian() = runTest(dispatcher) {
        val vm = viewModel()
        vm.openSearch()
        vm.onQueryChange("besi")
        vm.onSearchEscape()
        assertTrue(vm.state.searchOpen)
        assertEquals("", vm.state.query)
        vm.onSearchEscape()
        assertFalse(vm.state.searchOpen)
    }

    @Test
    fun tidak_ketemu_lalu_tambah_mengisi_nama_dengan_kata_cari() = runTest(dispatcher) {
        val vm = viewModel()
        vm.openSearch()
        vm.onQueryChange(" pipa pvc ")
        assertTrue(vm.state.visibleItems.isEmpty())
        vm.openAdd()
        assertEquals("pipa pvc", vm.state.form?.name)
    }

    @Test
    fun tambah_kategori_berhasil_menyala_toast_dan_urut() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository()
        val vm = viewModel(repo)
        vm.openAdd()
        vm.onNameChange("  Atap   &  Seng ")
        vm.submit()
        assertTrue(vm.state.form?.saving == true)
        advanceUntilIdle()
        assertEquals(listOf("Atap & Seng" to null), repo.created)
        assertNull(vm.state.form)
        assertEquals("Kategori ditambahkan.", vm.state.toast?.message)
        assertEquals(ProfileToastTone.SUCCESS, vm.state.toast?.tone)
        assertEquals(7L, vm.state.categories.total)
        assertEquals("Atap & Seng", vm.state.categories.items[1].name)
        assertEquals(vm.state.categories.items[1].id, vm.state.highlight?.id)
    }

    @Test
    fun tambah_saat_mencari_mengosongkan_kata_bila_tidak_cocok() = runTest(dispatcher) {
        val vm = viewModel()
        vm.openSearch()
        vm.onQueryChange("besi")
        vm.openAdd()
        vm.onNameChange("Kayu")
        vm.submit()
        advanceUntilIdle()
        assertEquals("", vm.state.query)
        assertTrue(vm.state.searchOpen)
    }

    @Test
    fun validasi_klien_tidak_memanggil_server() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository()
        val vm = viewModel(repo)
        vm.selectTab(KategoriSatuanTab.SATUAN)
        vm.openAdd()
        vm.onNameChange("Kilo")
        vm.onSymbolChange("KG")
        vm.submit()
        advanceUntilIdle()
        assertTrue(repo.created.isEmpty())
        assertEquals("Singkatan ini sudah dipakai Kilogram.", vm.state.form?.symbolError)
        vm.onSymbolChange("klo")
        assertNull(vm.state.form?.symbolError)
    }

    @Test
    fun input_dibatasi_batas_server() = runTest(dispatcher) {
        val vm = viewModel()
        vm.selectTab(KategoriSatuanTab.SATUAN)
        vm.openAdd()
        vm.onSymbolChange("x".repeat(30))
        vm.onNameChange("y".repeat(60))
        assertEquals(20, vm.state.form?.symbol?.length)
        assertEquals(50, vm.state.form?.name?.length)
    }

    @Test
    fun ubah_satuan_berhasil() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository()
        val vm = viewModel(repo)
        vm.selectTab(KategoriSatuanTab.SATUAN)
        val sak = vm.state.units.items.first { it.name == "Sak" }
        vm.openEdit(sak)
        assertFalse(vm.state.form!!.canSubmit)
        vm.onSymbolChange("sk")
        vm.submit()
        advanceUntilIdle()
        assertEquals(Triple(sak.id, "Sak", "sk"), repo.updated.single())
        assertEquals("Perubahan tersimpan.", vm.state.toast?.message)
        assertEquals("sk", vm.state.units.items.first { it.id == sak.id }.symbol)
        assertEquals(5L, vm.state.units.total)
    }

    @Test
    fun error_server_duplikat_dan_koneksi_tampil_di_lembar() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository()
        val vm = viewModel(repo)
        vm.openAdd()
        vm.onNameChange("Kayu")
        repo.saveResult = RepositoryResult.Error("DUPLICATE_NAME", "apa pun", httpStatus = 409)
        vm.submit()
        advanceUntilIdle()
        assertEquals("Kategori ini sudah ada.", vm.state.form?.nameError)
        assertFalse(vm.state.form!!.saving)

        repo.saveResult = RepositoryResult.Exception(IOException("putus"))
        vm.onNameChange("Kayu Jati")
        vm.submit()
        advanceUntilIdle()
        assertEquals(KategoriSatuanErrorMapper.SAVE_CONNECTION, vm.state.form?.alert)
    }

    @Test
    fun error_server_tidak_ditemukan_menutup_lembar_dan_membuang_baris() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository()
        val vm = viewModel(repo)
        val item = vm.state.categories.items.first()
        vm.openEdit(item)
        vm.onNameChange("Alat")
        repo.saveResult = RepositoryResult.Error("CATEGORY_NOT_FOUND", "x", httpStatus = 404)
        repo.categories.removeAll { it.id == item.id }
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.form)
        assertEquals("Kategori ini sudah dihapus.", vm.state.toast?.message)
        assertFalse(vm.state.categories.items.any { it.id == item.id })
    }

    @Test
    fun hapus_konfirmasi_berhasil() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository()
        val vm = viewModel(repo)
        val item = vm.state.categories.items.first()
        vm.openEdit(item)
        vm.requestDelete()
        assertTrue(vm.state.deleteDialog is KategoriSatuanDeleteDialog.Confirm)
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(listOf(item.id), repo.deleted)
        assertNull(vm.state.deleteDialog)
        assertNull(vm.state.form)
        assertEquals("Kategori dihapus.", vm.state.toast?.message)
        assertEquals(5L, vm.state.categories.total)
    }

    @Test
    fun hapus_kategori_masih_dipakai_dari_server() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository().apply {
            deleteResult = RepositoryResult.Error("RESOURCE_IN_USE", "x", httpStatus = 409)
        }
        val vm = viewModel(repo)
        vm.openEdit(vm.state.categories.items.first())
        vm.requestDelete()
        vm.confirmDelete()
        advanceUntilIdle()
        val dialog = vm.state.deleteDialog
        assertTrue(dialog is KategoriSatuanDeleteDialog.InUse)
        assertEquals(KategoriSatuanTab.KATEGORI, dialog?.tab)
        vm.dismissDeleteDialog()
        assertNull(vm.state.deleteDialog)
        assertNotNull("Mengerti kembali ke lembar ubah", vm.state.form)
        assertEquals(6L, vm.state.categories.total)
    }

    @Test
    fun hapus_satuan_masih_dipakai_dari_server() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository().apply {
            deleteResult = RepositoryResult.Error("RESOURCE_IN_USE", "x", httpStatus = 409)
        }
        val vm = viewModel(repo)
        vm.selectTab(KategoriSatuanTab.SATUAN)
        vm.openEdit(vm.state.units.items.first())
        vm.requestDelete()
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(KategoriSatuanTab.SATUAN, (vm.state.deleteDialog as KategoriSatuanDeleteDialog.InUse).tab)
    }

    @Test
    fun hapus_gagal_koneksi_tetap_di_dialog() = runTest(dispatcher) {
        val repo = FakeKategoriSatuanRepository().apply { deleteResult = RepositoryResult.Exception(IOException()) }
        val vm = viewModel(repo)
        vm.openEdit(vm.state.categories.items.first())
        vm.requestDelete()
        vm.confirmDelete()
        advanceUntilIdle()
        val dialog = vm.state.deleteDialog as KategoriSatuanDeleteDialog.Confirm
        assertFalse(dialog.busy)
        assertEquals(KategoriSatuanErrorMapper.DELETE_CONNECTION, dialog.error)
    }

    @Test
    fun keadaan_kosong() = runTest(dispatcher) {
        val vm = viewModel(FakeKategoriSatuanRepository(categories = emptyList(), units = emptyList()))
        assertEquals(KategoriSatuanLoadStatus.LOADED, vm.state.categories.status)
        assertTrue(vm.state.categories.items.isEmpty())
        assertEquals(0L, vm.state.categories.total)
    }

    // ---------- productCount ----------

    private fun countedRepo() = FakeKategoriSatuanRepository(
        categories = FakeKategoriSatuanRepository.countedCategories(),
        units = FakeKategoriSatuanRepository.countedUnits(),
    )

    private fun KategoriSatuanViewModel.category(name: String) = state.categories.items.first { it.name == name }

    private fun KategoriSatuanViewModel.unit(name: String) = state.units.items.first { it.name == name }

    @Test
    fun memuat_product_count_dari_server() = runTest(dispatcher) {
        val vm = viewModel(countedRepo())
        assertEquals(24L, vm.category("Besi & Baja").productCount)
        assertEquals(0L, vm.category("Semen & Mortar").productCount)
        assertEquals(18L, vm.unit("Sak").productCount)
    }

    @Test
    fun hapus_kategori_dipakai_langsung_dialog_masih_dipakai_tanpa_delete() = runTest(dispatcher) {
        val repo = countedRepo()
        val vm = viewModel(repo)
        vm.openEdit(vm.category("Besi & Baja"))
        vm.requestDelete()
        val dialog = vm.state.deleteDialog as KategoriSatuanDeleteDialog.InUse
        assertEquals(24L, dialog.productCount)
        assertEquals(KategoriSatuanTab.KATEGORI, dialog.tab)
        vm.confirmDelete()
        advanceUntilIdle()
        assertTrue("DELETE tidak dipanggil", repo.deleted.isEmpty())
        vm.dismissDeleteDialog()
        assertNull(vm.state.deleteDialog)
        assertNotNull("Mengerti kembali ke lembar ubah", vm.state.form)
    }

    @Test
    fun hapus_satuan_dipakai_langsung_dialog_masih_dipakai_tanpa_delete() = runTest(dispatcher) {
        val repo = countedRepo()
        val vm = viewModel(repo)
        vm.selectTab(KategoriSatuanTab.SATUAN)
        vm.openEdit(vm.unit("Sak"))
        vm.requestDelete()
        val dialog = vm.state.deleteDialog as KategoriSatuanDeleteDialog.InUse
        assertEquals(18L, dialog.productCount)
        assertEquals(KategoriSatuanTab.SATUAN, dialog.tab)
        assertTrue(repo.deleted.isEmpty())
    }

    @Test
    fun hapus_belum_dipakai_konfirmasi_lalu_delete() = runTest(dispatcher) {
        val repo = countedRepo()
        val vm = viewModel(repo)
        val item = vm.category("Semen & Mortar")
        vm.openEdit(item)
        vm.requestDelete()
        assertTrue(vm.state.deleteDialog is KategoriSatuanDeleteDialog.Confirm)
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(listOf(item.id), repo.deleted)
        assertFalse(vm.state.categories.items.any { it.id == item.id })
        assertEquals("Kategori dihapus.", vm.state.toast?.message)
    }

    @Test
    fun hapus_satuan_belum_dipakai_ditolak_riwayat_transaksi_lalu_angka_dimuat_ulang() = runTest(dispatcher) {
        val repo = countedRepo().apply {
            deleteResult = RepositoryResult.Error("RESOURCE_IN_USE", "x", httpStatus = 409)
        }
        val vm = viewModel(repo)
        vm.selectTab(KategoriSatuanTab.SATUAN)
        vm.openEdit(vm.unit("Lusin"))
        vm.requestDelete()
        assertTrue(vm.state.deleteDialog is KategoriSatuanDeleteDialog.Confirm)
        // Sementara itu produk baru memakai Lusin: muat ulang menimpa angka lama.
        repo.units.replaceAll { if (it.name == "Lusin") it.copy(productCount = 2) else it }
        vm.confirmDelete()
        advanceUntilIdle()
        val dialog = vm.state.deleteDialog as KategoriSatuanDeleteDialog.InUse
        assertNull("Jumlah tidak diketahui dari 409", dialog.productCount)
        assertEquals(2L, vm.unit("Lusin").productCount)
    }

    @Test
    fun hapus_kedua_memakai_jumlah_terbaru_dari_daftar_tanpa_delete_lagi() = runTest(dispatcher) {
        val repo = countedRepo().apply {
            deleteResult = RepositoryResult.Error("RESOURCE_IN_USE", "x", httpStatus = 409)
        }
        val vm = viewModel(repo)
        vm.selectTab(KategoriSatuanTab.SATUAN)
        val lusin = vm.unit("Lusin")
        repo.units.replaceAll { if (it.id == lusin.id) it.copy(productCount = 3) else it }
        vm.openEdit(lusin)
        vm.requestDelete()
        vm.confirmDelete()
        advanceUntilIdle()
        vm.dismissDeleteDialog()
        // Lembar masih memegang item lama (0); dialog memakai angka dari daftar yang dimuat ulang.
        vm.requestDelete()
        assertEquals(3L, (vm.state.deleteDialog as KategoriSatuanDeleteDialog.InUse).productCount)
        assertEquals(listOf(lusin.id), repo.deleted)
    }

    @Test
    fun server_lama_tanpa_jumlah_tetap_konfirmasi_biasa() = runTest(dispatcher) {
        val vm = viewModel()
        vm.openEdit(vm.state.categories.items.first())
        vm.requestDelete()
        val dialog = vm.state.deleteDialog as KategoriSatuanDeleteDialog.Confirm
        assertNull(dialog.item.productCount)
    }

    @Test
    fun simpan_memakai_jumlah_dari_respons() = runTest(dispatcher) {
        val repo = countedRepo().apply { newProductCount = 0 }
        val vm = viewModel(repo)
        vm.openEdit(vm.category("Besi & Baja"))
        vm.onNameChange("Besi Beton")
        vm.submit()
        advanceUntilIdle()
        assertEquals(24L, vm.category("Besi Beton").productCount)

        vm.openAdd()
        vm.onNameChange("Kaca")
        vm.submit()
        advanceUntilIdle()
        assertEquals(0L, vm.category("Kaca").productCount)
    }

    @Test
    fun lembar_tambah_terisi_kata_cari_hanya_saat_tidak_ketemu() = runTest(dispatcher) {
        val vm = viewModel(countedRepo())
        vm.openSearch()
        vm.onQueryChange("besi")
        vm.openAdd()
        assertEquals("Ada hasil: lembar kosong", "", vm.state.form?.name)
        vm.dismissForm()
        vm.onQueryChange(" pipa pvc ")
        vm.openAdd()
        assertEquals("pipa pvc", vm.state.form?.name)
    }
}
