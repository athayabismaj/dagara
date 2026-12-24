package id.dagara.app.ui.kategorisatuan

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot "Kategori & satuan": HP 390x844, tablet tegak 820x1180, tablet mendatar 1180x820,
 * terang dan gelap x (daftar, kosong, cari, lembar, dialog), plus memuat/tidak ditemukan/gagal muat,
 * galat di lembar, lembar data yang masih dipakai, dan huruf besar. Hasil: app/build/roborazzi/ks_*.png.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KategoriSatuanScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)
    private val sidebar = ProdukSidebarModel(
        userName = "Budi Santoso",
        role = "OWNER",
        storeName = "Toko Bangunan Jaya",
    )

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    /** Lembar dan dialog tampil di jendela sendiri, jadi seluruh layar yang diambil. */
    private fun captureScreen(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        captureScreenRoboImage(file = output(name), roborazziOptions = options)
    }

    private fun listState() = sampleKategoriSatuanUiState()

    private fun emptyState() = sampleKategoriSatuanUiState(empty = true)

    private fun searchState() = sampleKategoriSatuanUiState(query = "ba")

    private fun sheetState() = sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN).copy(
        form = KategoriSatuanFormState(tab = KategoriSatuanTab.SATUAN, name = "Kilogram", symbol = "kg"),
    )

    private fun sheetErrorState(): KategoriSatuanUiState {
        val item = KategoriSatuanItem("s4", "Kilogram", "kg")
        return sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN).copy(
            form = KategoriSatuanFormState(
                tab = KategoriSatuanTab.SATUAN,
                editing = item,
                name = "Meter",
                symbol = "kg",
                nameError = "Satuan ini sudah ada.",
                alert = KategoriSatuanErrorMapper.SAVE_CONNECTION,
            ),
        )
    }

    /** Kategori yang belum dipakai: "Semen & Mortar belum dipakai produk apa pun." */
    private fun dialogState(): KategoriSatuanUiState {
        val item = sampleKategoriSatuanCategories().first { it.productCount == 0L }
        return sampleKategoriSatuanUiState().copy(
            form = KategoriSatuanFormState(tab = KategoriSatuanTab.KATEGORI, editing = item, name = item.name),
            deleteDialog = KategoriSatuanDeleteDialog.Confirm(KategoriSatuanTab.KATEGORI, item),
        )
    }

    private fun inUseItem(tab: KategoriSatuanTab) = if (tab == KategoriSatuanTab.KATEGORI) {
        sampleKategoriSatuanCategories().first { it.name == "Besi & Baja" }
    } else {
        sampleKategoriSatuanUnits().first { it.name == "Sak" }
    }

    /** Lembar ubah data yang masih dipakai: tombol Hapus mati dan alasannya tertulis. */
    private fun usedSheetState(tab: KategoriSatuanTab): KategoriSatuanUiState {
        val item = inUseItem(tab)
        return sampleKategoriSatuanUiState(activeTab = tab).copy(
            form = KategoriSatuanFormState(tab = tab, editing = item, name = item.name, symbol = item.symbol.orEmpty()),
        )
    }

    /** Lembar ubah data yang belum dipakai: Hapus dan Simpan menyala. */
    private fun unusedSheetState(): KategoriSatuanUiState {
        val item = sampleKategoriSatuanUnits().first { it.name == "Lusin" }
        return sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN).copy(
            form = KategoriSatuanFormState(KategoriSatuanTab.SATUAN, item, name = "Lusinan", symbol = "lusin"),
        )
    }

    /** `409 RESOURCE_IN_USE`: mis. satuan tercatat di riwayat transaksi. */
    private fun inUseState(): KategoriSatuanUiState = unusedSheetState().let { state ->
        state.copy(
            deleteDialog = KategoriSatuanDeleteDialog.InUse(KategoriSatuanTab.SATUAN, state.form!!.editing!!),
        )
    }

    private fun unitListState() = sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN)

    /** Server lama tanpa `productCount`: baris tanpa jumlah dan tanpa kolom "Dipakai di". */
    private fun oldServerState(): KategoriSatuanUiState {
        val state = sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN)
        return state.copy(units = state.units.copy(items = state.units.items.map { it.copy(productCount = null) }))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun daftarHpTerang() = capture("ks_hp_terang_daftar") {
        KategoriSatuanScreen(listState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun kosongHpTerang() = capture("ks_hp_terang_kosong") {
        KategoriSatuanScreen(emptyState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cariHpTerang() = capture("ks_hp_terang_cari") {
        KategoriSatuanScreen(searchState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lembarHpTerang() = captureScreen("ks_hp_terang_lembar") {
        KategoriSatuanScreen(sheetState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun dialogHpTerang() = captureScreen("ks_hp_terang_dialog") {
        KategoriSatuanScreen(dialogState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun daftarHpGelap() = capture("ks_hp_gelap_daftar") {
        KategoriSatuanScreen(listState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun kosongHpGelap() = capture("ks_hp_gelap_kosong") {
        KategoriSatuanScreen(emptyState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun cariHpGelap() = capture("ks_hp_gelap_cari") {
        KategoriSatuanScreen(searchState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun lembarHpGelap() = captureScreen("ks_hp_gelap_lembar") {
        KategoriSatuanScreen(sheetState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun dialogHpGelap() = captureScreen("ks_hp_gelap_dialog") {
        KategoriSatuanScreen(dialogState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun daftarTabletTegakTerang() = capture("ks_tablet_tegak_terang_daftar") {
        KategoriSatuanScreen(listState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun kosongTabletTegakTerang() = capture("ks_tablet_tegak_terang_kosong") {
        KategoriSatuanScreen(emptyState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun cariTabletTegakTerang() = capture("ks_tablet_tegak_terang_cari") {
        KategoriSatuanScreen(searchState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun lembarTabletTegakTerang() = captureScreen("ks_tablet_tegak_terang_lembar") {
        KategoriSatuanScreen(sheetState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun dialogTabletTegakTerang() = captureScreen("ks_tablet_tegak_terang_dialog") {
        KategoriSatuanScreen(dialogState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun daftarTabletTegakGelap() = capture("ks_tablet_tegak_gelap_daftar") {
        KategoriSatuanScreen(listState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun kosongTabletTegakGelap() = capture("ks_tablet_tegak_gelap_kosong") {
        KategoriSatuanScreen(emptyState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun cariTabletTegakGelap() = capture("ks_tablet_tegak_gelap_cari") {
        KategoriSatuanScreen(searchState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun lembarTabletTegakGelap() = captureScreen("ks_tablet_tegak_gelap_lembar") {
        KategoriSatuanScreen(sheetState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun dialogTabletTegakGelap() = captureScreen("ks_tablet_tegak_gelap_dialog") {
        KategoriSatuanScreen(dialogState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun daftarTabletMendatarTerang() = capture("ks_tablet_mendatar_terang_daftar") {
        KategoriSatuanScreen(listState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun kosongTabletMendatarTerang() = capture("ks_tablet_mendatar_terang_kosong") {
        KategoriSatuanScreen(emptyState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun cariTabletMendatarTerang() = capture("ks_tablet_mendatar_terang_cari") {
        KategoriSatuanScreen(searchState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun lembarTabletMendatarTerang() = captureScreen("ks_tablet_mendatar_terang_lembar") {
        KategoriSatuanScreen(sheetState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun dialogTabletMendatarTerang() = captureScreen("ks_tablet_mendatar_terang_dialog") {
        KategoriSatuanScreen(dialogState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun daftarTabletMendatarGelap() = capture("ks_tablet_mendatar_gelap_daftar") {
        KategoriSatuanScreen(listState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun kosongTabletMendatarGelap() = capture("ks_tablet_mendatar_gelap_kosong") {
        KategoriSatuanScreen(emptyState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun cariTabletMendatarGelap() = capture("ks_tablet_mendatar_gelap_cari") {
        KategoriSatuanScreen(searchState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun lembarTabletMendatarGelap() = captureScreen("ks_tablet_mendatar_gelap_lembar") {
        KategoriSatuanScreen(sheetState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun dialogTabletMendatarGelap() = captureScreen("ks_tablet_mendatar_gelap_dialog") {
        KategoriSatuanScreen(dialogState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun memuatHpTerang() = capture("ks_hp_terang_memuat") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(categoryStatus = KategoriSatuanLoadStatus.LOADING), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun memuatTabletTegakGelap() = capture("ks_tablet_tegak_gelap_memuat") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(categoryStatus = KategoriSatuanLoadStatus.LOADING), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tidakDitemukanHpTerang() = capture("ks_hp_terang_tidak_ditemukan") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(query = "zzz"), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tidakDitemukanTabletMendatarGelap() = capture("ks_tablet_mendatar_gelap_tidak_ditemukan") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(activeTab = KategoriSatuanTab.SATUAN, query = "zzz"), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun gagalMuatHpTerang() = capture("ks_hp_terang_gagal_muat") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(categoryStatus = KategoriSatuanLoadStatus.FAILED), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun gagalMuatHpGelap() = capture("ks_hp_gelap_gagal_muat") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(categoryStatus = KategoriSatuanLoadStatus.FAILED), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lembarGalatHpTerang() = captureScreen("ks_hp_terang_lembar_galat") {
        KategoriSatuanScreen(sheetErrorState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun lembarGalatTabletMendatarGelap() = captureScreen("ks_tablet_mendatar_gelap_lembar_galat") {
        KategoriSatuanScreen(sheetErrorState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lembarDipakaiKategoriHpTerang() = captureScreen("ks_hp_terang_lembar_dipakai_kategori") {
        KategoriSatuanScreen(usedSheetState(KategoriSatuanTab.KATEGORI), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun lembarDipakaiSatuanHpGelap() = captureScreen("ks_hp_gelap_lembar_dipakai_satuan") {
        KategoriSatuanScreen(usedSheetState(KategoriSatuanTab.SATUAN), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun lembarDipakaiSatuanTabletTegakTerang() = captureScreen("ks_tablet_tegak_terang_lembar_dipakai_satuan") {
        KategoriSatuanScreen(usedSheetState(KategoriSatuanTab.SATUAN), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    // ---- Jumlah produk (productCount) ----

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun daftarSatuanHpTerang() = capture("ks_hp_terang_daftar_satuan") {
        KategoriSatuanScreen(unitListState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun daftarSatuanHpGelap() = capture("ks_hp_gelap_daftar_satuan") {
        KategoriSatuanScreen(unitListState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun daftarSatuanTabletTegakTerang() = capture("ks_tablet_tegak_terang_daftar_satuan") {
        KategoriSatuanScreen(unitListState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun daftarSatuanTabletTegakGelap() = capture("ks_tablet_tegak_gelap_daftar_satuan") {
        KategoriSatuanScreen(unitListState(), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun serverLamaTabletTegakTerang() = capture("ks_tablet_tegak_terang_server_lama") {
        KategoriSatuanScreen(oldServerState(), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tidakDitemukanTabletTegakTerang() = capture("ks_tablet_tegak_terang_tidak_ditemukan") {
        KategoriSatuanScreen(sampleKategoriSatuanUiState(query = "pipa pvc"), KategoriSatuanActions(), sidebar = sidebar, colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun lembarDipakaiKategoriTabletTegakGelap() = captureScreen("ks_tablet_tegak_gelap_lembar_dipakai_kategori") {
        KategoriSatuanScreen(usedSheetState(KategoriSatuanTab.KATEGORI), KategoriSatuanActions(), sidebar = sidebar, colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun dialogDipakaiRiwayatSatuanHpTerang() = captureScreen("ks_hp_terang_dialog_dipakai_riwayat") {
        KategoriSatuanScreen(inUseState(), KategoriSatuanActions(), colors = LightDagaraColors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun lembarBelumDipakaiHpGelap() = captureScreen("ks_hp_gelap_lembar_belum_dipakai") {
        KategoriSatuanScreen(unusedSheetState(), KategoriSatuanActions(), colors = DarkDagaraColors)
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-mdpi")
    fun hurufBesarHpTerang() {
        RuntimeEnvironment.setFontScale(1.5f)
        capture("ks_hp_terang_huruf_besar") {
            KategoriSatuanScreen(unitListState(), KategoriSatuanActions(), colors = LightDagaraColors)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-mdpi")
    fun hurufBesarLembarHpTerang() {
        RuntimeEnvironment.setFontScale(1.5f)
        captureScreen("ks_hp_terang_huruf_besar_lembar") {
            KategoriSatuanScreen(usedSheetState(KategoriSatuanTab.SATUAN), KategoriSatuanActions(), colors = LightDagaraColors)
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun lembarBelumPastiHpTerang() = captureScreen("ks_hp_terang_lembar_belum_pasti") {
        val state = sheetState()
        KategoriSatuanScreen(
            state.copy(form = state.form!!.copy(unverified = true, alert = KategoriSatuanErrorMapper.SAVE_UNKNOWN)),
            KategoriSatuanActions(),
            colors = LightDagaraColors,
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun dialogBelumPastiHpGelap() = captureScreen("ks_hp_gelap_dialog_belum_pasti") {
        val state = dialogState()
        val dialog = state.deleteDialog as KategoriSatuanDeleteDialog.Confirm
        KategoriSatuanScreen(
            state.copy(deleteDialog = dialog.copy(unverified = true, error = KategoriSatuanErrorMapper.DELETE_UNKNOWN)),
            KategoriSatuanActions(),
            colors = DarkDagaraColors,
        )
    }
}
