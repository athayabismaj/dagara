package id.dagara.app.ui.produk.sesuaikan

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.ui.theme.LightDagaraColors
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class SesuaikanStokScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(sampleSesuaikanState())
    private val sales = UnsentSales(saleCount = 1, quantity = BigDecimal(2))

    private fun setScreen(initial: SesuaikanStokUiState, fontScale: Float = 1f) {
        state = initial
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SesuaikanStokScreen(
                    state = state,
                    picker = StockPickerState(),
                    actions = SesuaikanStokActions(
                        onBack = { events += "kembali" },
                        onEdit = { change -> state = state.copy(form = change(state.form)) },
                        onScan = { code, before -> events += "kode:$code/${before?.quantity}" },
                        onAnswerSwitch = { events += "ganti:$it" },
                        onAnswerChange = { events += "termasuk:$it" },
                        onSyncFirst = { events += "sinkron" },
                        onSave = { events += "simpan:$it" },
                        onAnswerUnsent = { events += "tanpa-sinkron:$it" },
                        onCheckAgain = { events += "periksa" },
                        onResend = { events += "kirim-lagi" },
                        onEditAgain = { events += "ubah" },
                        onCountAnother = { events += "barang-lain" },
                        onCheckOther = { events += "periksa:$it" },
                        onOpenOther = { events += "buka:$it" },
                        onDismissOther = { events += "tutup:$it" },
                        picker = StockPickerActions(onOpen = { events += "pilih" }),
                    ),
                    colors = LightDagaraColors,
                )
            }
        }
        composeRule.waitForIdle()
        events.clear()
    }

    private fun node(tag: String) = composeRule.onNodeWithTag("sesuaikan-$tag")

    @Test
    fun `opname menampilkan stok sistem, hasil, dan dua tombol simpan`() {
        setScreen(sampleSesuaikanState())
        composeRule.onNodeWithText("Stok sistem 9 lembar, per 10.32").assertExists()
        composeRule.onNodeWithText("Mulai hitung setelah halaman ini terbuka.").assertExists()
        node("stok-baru").assertTextEquals("7 lembar")
        node("selisih").assertTextEquals("−2 lembar")
        composeRule.onNodeWithText("−Rp 92.000").assertExists()
        node("simpan").assertTextEquals("Simpan penyesuaian").performClick()
        node("simpan-kedua").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("simpan:false", "simpan:true"), events)
    }

    @Test
    fun `rusak menampilkan sisa stok dan meminta alasan`() {
        setScreen(sampleSesuaikanDamageState().let { it.copy(form = it.form.copy(notes = ""), stock = it.stock!!.copy(quantity = "20")) })
        node("jenis-damage").assertIsSelected()
        node("stok-baru").assertTextEquals("18 lembar")
        node("petunjuk").assertTextContains("Tulis alasannya", substring = true)
        node("simpan").assertIsNotEnabled()
        composeRule.onNodeWithText("hutang ke supplier tidak ikut berkurang", substring = true).assertExists()
        node("catatan").performScrollTo().performTextInput("Pecah")
        node("simpan").assertIsEnabled()
        node("simpan-kedua").assertDoesNotExist()
    }

    @Test
    fun `saldo awal mati untuk barang yang sudah punya mutasi`() {
        setScreen(sampleSesuaikanState())
        node("jenis-opening").assertIsNotEnabled()
        composeRule.runOnIdle { state = state.copy(stock = state.stock!!.copy(hasHistory = false)) }
        node("jenis-opening").performScrollTo().performClick()
        node("harga").performScrollTo()
        node("tanggal").assertExists()
    }

    @Test
    fun `stok berubah harus dijawab sebelum menyimpan`() {
        setScreen(sampleSesuaikanChangedState())
        composeRule.onNodeWithText("Stok berubah dari 9 menjadi 7 lembar").assertExists()
        composeRule.onNodeWithText("Penjualan −2 lembar pada 10.41").assertExists()
        node("simpan").assertIsNotEnabled()
        node("berubah-termasuk").performScrollTo().performClick()
        node("berubah-ulang").performScrollTo().performClick()
        assertEquals(listOf("termasuk:true", "termasuk:false"), events)
    }

    @Test
    fun `penjualan belum terkirim menjadikan sinkron tombol utama`() {
        setScreen(sampleSesuaikanState().copy(unsent = sales))
        node("belum-terkirim").assertExists()
        node("simpan").assertTextEquals("Sinkronkan dulu").performClick()
        node("simpan-kedua").assertTextEquals("Simpan tanpa sinkron").performClick()
        assertEquals(listOf("sinkron", "simpan:false"), events)
        composeRule.runOnIdle { state = state.copy(asksUnsent = true) }
        composeRule.onNodeWithText("stok menjadi 5 lembar", substring = true).assertExists()
        composeRule.onNodeWithText("Tetap simpan").performClick()
        assertEquals("tanpa-sinkron:true", events.last())
    }

    @Test
    fun `rusak hanya memperingatkan penjualan belum terkirim`() {
        setScreen(sampleSesuaikanDamageState().copy(unsent = sales))
        node("belum-terkirim").assertExists()
        node("simpan").assertTextEquals("Simpan penyesuaian").assertIsEnabled()
    }

    @Test
    fun `belum pasti mengunci isian dan menawarkan barang lain`() {
        setScreen(sampleSesuaikanState().copy(phase = AdjustPhase.UNCONFIRMED, notice = unconfirmedNotice(null)))
        node("pemberitahuan").assertExists()
        node("jumlah").assertIsNotEnabled()
        node("simpan").assertTextEquals("Periksa lagi").performClick()
        node("simpan-kedua").assertTextEquals("Hitung barang lain").performClick()
        composeRule.runOnIdle { state = state.copy(phase = AdjustPhase.NOT_RECORDED) }
        node("simpan").assertTextEquals("Kirim lagi").performClick()
        node("simpan-kedua").assertTextEquals("Ubah isian").performClick()
        assertEquals(listOf("periksa", "barang-lain", "kirim-lagi", "ubah"), events)
    }

    @Test
    fun `barang lain yang belum pasti disebut namanya`() {
        val target = AdjustTarget("x")
        setScreen(
            sampleSesuaikanState().copy(
                others = listOf(
                    OtherAdjustment("1", target, "Semen Gresik", OtherStatus.UNCONFIRMED),
                    OtherAdjustment("2", target, "Paku 5 cm", OtherStatus.NOT_SAVED),
                    OtherAdjustment("3", target, "Cat Tembok", OtherStatus.SAVED, "ADJ-9"),
                ),
            ),
        )
        composeRule.onNodeWithText("Semen Gresik").assertExists()
        composeRule.onNodeWithText("Belum pasti tersimpan").assertExists()
        composeRule.onNodeWithText("Penyesuaian tersimpan (ADJ-9)").assertExists()
        listOf("1", "2", "3").forEach { node("lain-$it-aksi").performClick() }
        assertEquals(listOf("periksa:1", "buka:2", "tutup:3"), events)
    }

    @Test
    fun `tanpa hak harga beli, nilainya tidak tampil`() {
        setScreen(sampleSesuaikanState(AdjustForm(quantity = "12")).copy(canSeeCost = false))
        node("selisih").assertTextEquals("+3 lembar")
        node("harga").assertDoesNotExist()
        composeRule.onNodeWithText("Nilai selisih").assertDoesNotExist()
    }

    @Test
    fun `belum memilih barang`() {
        setScreen(SesuaikanStokUiState(today = sampleSesuaikanState().today))
        node("produk").performClick()
        node("simpan").assertDoesNotExist()
        composeRule.onRoot().performKeyInput { listOf(Key.Eight, Key.Nine, Key.Nine, Key.Enter).forEach { pressKey(it) } }
        assertEquals(listOf("pilih", "kode:899/null"), events)
    }

    @Test
    fun `pindaian selagi mengisi jumlah tidak menyimpan dan membawa isian lama`() {
        setScreen(sampleSesuaikanState())
        node("jumlah").performScrollTo().performClick()
        node("jumlah").performKeyInput {
            listOf(Key.Eight, Key.Nine, Key.Nine, Key.Seven, Key.Enter).forEach { pressKey(it, pressDurationMillis = 5) }
        }
        assertEquals(1, events.size)
        assertTrue(events.single(), events.single().startsWith("kode:8997/7"))
    }

    @Test
    fun `enter dari ketikan tangan melepas kolom tanpa menyimpan`() {
        setScreen(sampleSesuaikanState())
        node("jumlah").performScrollTo().performClick()
        node("jumlah").performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Enter)
        }
        assertTrue(events.isEmpty())
        node("catatan").performScrollTo().performClick()
        node("catatan").performTextInput("Baris")
        node("catatan").performKeyInput { pressKey(Key.Enter) }
        assertEquals("Baris\n", state.form.notes)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `keluar dan ganti barang menanyakan isian`() {
        setScreen(sampleSesuaikanState())
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("Buang isian penyesuaian?").assertExists()
        composeRule.onNodeWithText("Buang").performClick()
        composeRule.runOnIdle { state = state.copy(pendingTarget = AdjustTarget("b")) }
        composeRule.onNodeWithText("Buang").performClick()
        assertEquals(listOf("kembali", "ganti:true"), events)
    }

    @Test
    fun `selagi menyimpan tidak bisa keluar`() {
        setScreen(sampleSesuaikanState().copy(phase = AdjustPhase.SAVING))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        node("simpan").assertTextEquals("Menyimpan…").assertIsNotEnabled()
        assertTrue(events.isEmpty())
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun `huruf besar di layar sempit tetap menampilkan semua jenis`() {
        setScreen(sampleSesuaikanState(), fontScale = 1.3f)
        AdjustType.entries.forEach { node("jenis-${it.name.lowercase()}").performScrollTo().assertHeightIsAtLeast(48.dp) }
        node("simpan").assertExists()
    }
}
