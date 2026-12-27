package id.dagara.app.ui.transaksi.barangmasuk

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.theme.LightDagaraColors
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun formState(form: BarangMasukForm = filledForm()) =
    BarangMasukUiState(today = TODAY, form = form, initial = BarangMasukForm(TODAY.toString()), isLoading = false)

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class BarangMasukScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(formState())
    private var picker by mutableStateOf(PurchasePickerState())

    private fun setScreen(initial: BarangMasukUiState, canAdd: Boolean = true) {
        state = initial
        composeRule.setContent {
            BarangMasukScreen(
                state = state,
                picker = picker,
                actions = BarangMasukActions(
                    onBack = { events += "kembali" },
                    onEdit = { change -> state = state.copy(form = change(state.form!!)) },
                    onEditItem = { id, change ->
                        state = state.copy(form = state.form!!.let { f -> f.copy(items = f.items.map { if (it.id == id) change(it) else it }) })
                    },
                    onRemoveItem = { events += "hapus:$it" },
                    onSave = { events += "simpan" },
                    onAnswerUnchanged = { events += "sama:$it" },
                    onCheckAgain = { events += "periksa" },
                    onOpenHistory = { events += "riwayat" },
                    picker = PurchasePickerActions(
                        onOpen = { picker = PurchasePickerState(open = it) },
                        onClose = { picker = PurchasePickerState() },
                        onSubmit = { events += "kode:$it" },
                        onLoadMore = { events += "muat-lagi" },
                        onPickProduct = { events += "pilih:${it.id}" },
                        onAddProduct = { events += "produk-baru"; Unit }.takeIf { canAdd },
                        onAddSupplier = { events += "supplier-baru"; Unit }.takeIf { canAdd },
                    ),
                ),
                colors = LightDagaraColors,
            )
        }
    }

    private fun node(tag: String) = composeRule.onNodeWithTag("barang-masuk-$tag")

    @Test
    fun `form kosong menyebut yang kurang, form lengkap bisa disimpan`() {
        setScreen(formState(BarangMasukForm(TODAY.toString())))
        node("petunjuk").assertTextEquals("Tambahkan barang dulu.")
        node("simpan").assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        composeRule.runOnIdle { state = formState() }
        node("total").assertTextEquals("Rp 465.000")
        node("1-perkiraan").performScrollTo()
            .assertTextEquals("Setelah disimpan: stok 9 → 19 lembar, HPP Rp 46.000 → Rp 46.263")
        node("simpan").assertIsEnabled().performClick()
        assertEquals(listOf("simpan"), events)
    }

    @Test
    fun `satuan kedua menyebut harga per dus dan hasil konversinya`() {
        setScreen(formState(filledForm("10", "50000", formProduct(factor = "40", cost = 1_250, selling = 2_000), BuyUnit.SECOND)))
        composeRule.onNodeWithText("Harga per dus").assertExists()
        composeRule.onNodeWithText("1 dus = 40 pcs").assertExists()
        node("1-konversi").assertTextEquals("10 dus = 400 pcs · Rp 1.250 per pcs")
        node("1-satuan-0").performScrollTo().performClick()
        composeRule.onNodeWithText("Harga per pcs").assertExists()
    }

    @Test
    fun `peringatan salah ketik tidak menghalangi simpan`() {
        setScreen(formState(filledForm(price = "460000")))
        node("1-peringatan").performScrollTo()
        composeRule.onNodeWithText("Mungkin salah satuan atau kelebihan nol", substring = true).assertExists()
        node("simpan").assertIsEnabled()
    }

    @Test
    fun `harga nol ditolak dengan petunjuk barang bonus`() {
        setScreen(formState(filledForm(price = "0")))
        node("1-harga-salah").assertTextEquals("Harga tidak boleh Rp 0. Untuk barang bonus, bagi total nota ke semua barang.")
        node("petunjuk").assertTextContains("Harga tidak boleh Rp 0", substring = true)
        node("simpan").assertIsNotEnabled()
    }

    @Test
    fun `tunai menjelaskan kas laci dan tempo menghitung sisa serta jatuh tempo`() {
        setScreen(formState())
        node("kas-laci").performScrollTo()
        node("metode-3").performScrollTo().performClick()
        node("kas-laci").assertDoesNotExist()
        node("sisa").assertTextEquals("Sisa Rp 465.000 jadi hutang ke PT Sumber Makmur.")
        node("jatuh-tempo").assertTextContains("7 Jan 2027")
        node("dp").performScrollTo().performTextInput("65000")
        node("sisa").assertTextEquals("Sisa Rp 400.000 jadi hutang ke PT Sumber Makmur.")
        node("petunjuk").assertTextEquals("Pilih DP dibayar lewat apa.")
        node("dp-lewat-0").performScrollTo().performClick()
        node("kas-laci").assertExists()
        node("simpan").assertIsEnabled()
    }

    @Test
    fun `jatuh tempo yang sudah lewat diberitahukan tanpa menghalangi`() {
        setScreen(formState(filledForm().copy(date = "2026-12-01", method = PayMethod.TEMPO)))
        node("tempo-lewat").performScrollTo()
        node("simpan").assertIsEnabled()
    }

    @Test
    fun `dibayar sebagian bisa dikembalikan ke penuh`() {
        setScreen(formState())
        node("dibayar").performScrollTo().performTextReplacement("400000")
        node("sisa").assertTextContains("Rp 65.000", substring = true)
        node("dibayar-tautan").performScrollTo().performClick()
        node("sisa").assertDoesNotExist()
        assertNull(state.form!!.paid)
    }

    @Test
    fun `pindai barcode di luar kolom memilih produk dan tidak menyimpan`() {
        setScreen(formState())
        composeRule.onRoot().performKeyInput {
            listOf(Key.Eight, Key.Nine, Key.Nine).forEach { pressKey(it) }
            pressKey(Key.Enter)
        }
        assertEquals(listOf("kode:899"), events)
    }

    @Test
    fun `enter di kolom isian melepas kolom, pindaian berikutnya terbaca sebagai produk`() {
        setScreen(formState())
        node("1-jumlah").performScrollTo().performClick()
        node("1-jumlah").performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Enter)
            pressKey(Key.NumPadEnter)
        }
        assertTrue(events.isEmpty())
        node("screen").performKeyInput {
            pressKey(Key.Seven)
            pressKey(Key.Enter)
        }
        assertEquals(listOf("kode:7"), events)
        assertEquals("10", state.form!!.items.single().quantity)
    }

    /** Setelah ditarik, kolomnya dilepas, jadi pindaian berikutnya memilih produk. */
    private fun assertScanIsDiscarded(field: String, code: String) {
        val digits = mapOf('0' to Key.Zero, '1' to Key.One, '2' to Key.Two, '5' to Key.Five)
        setScreen(formState())
        val before = state.form!!.items.single()
        node(field).performScrollTo().performClick()
        node(field).performKeyInput { (code.map(digits::getValue) + Key.Enter).forEach { pressKey(it, pressDurationMillis = 5) } }
        composeRule.waitForIdle()
        assertEquals(before, state.form!!.items.single())
        node("$field-ditolak").assertTextContains("Barcode $code tidak dibaca", substring = true)
        node("screen").performKeyInput { listOf(Key.Eight, Key.Nine, Key.Nine, Key.Enter).forEach { pressKey(it) } }
        assertEquals(listOf("kode:899"), events)
    }

    @Test
    fun `barcode 1500 di kolom jumlah tidak menjadi jumlah`() =
        assertScanIsDiscarded("1-jumlah", "1500")

    @Test
    fun `barcode 0012 di kolom jumlah tidak menjadi jumlah`() =
        assertScanIsDiscarded("1-jumlah", "0012")

    @Test
    fun `barcode 1500 di kolom harga tidak menjadi harga`() =
        assertScanIsDiscarded("1-harga", "1500")

    @Test
    fun `angka yang diketik tangan lalu Enter tetap menjadi jumlah`() {
        setScreen(formState())
        node("1-jumlah").performScrollTo().performTextReplacement("")
        node("1-jumlah").performClick().performKeyInput {
            listOf(Key.One, Key.Five, Key.Zero, Key.Zero, Key.Enter).forEach {
                pressKey(it)
                advanceEventTime(180)
            }
        }
        assertEquals("1500", state.form!!.items.single().quantity)
    }

    @Test
    fun `arti angka bertitik tampil dan sama dengan yang dihitung`() {
        setScreen(formState())
        node("1-jumlah").performScrollTo().performTextReplacement("*1.500* lembar")
        node("1-jumlah").assertTextContains("1.500")
        node("1-jumlah-arti").assertTextContains("Dibaca 1.500 (seribu lima ratus)", substring = true)
        assertEquals(0, BigDecimal(1500).compareTo(state.form!!.items.single().amounts()!!.baseQuantity))
        node("1-jumlah").performTextReplacement("1.5")
        node("1-jumlah-arti").assertTextContains("Dibaca 1,5.")
        node("1-jumlah").performTextReplacement("2 5")
        node("1-jumlah").assertTextContains("1.5")
        node("1-jumlah-ditolak").assertTextContains("satu angka", substring = true)
        node("1-harga").performScrollTo().performTextReplacement("Rp 15.000,00")
        assertEquals("15000", state.form!!.items.single().price)
    }

    @Test
    fun `enter di catatan membuat baris baru dan tidak menyimpan`() {
        setScreen(formState())
        node("catatan").performScrollTo().performClick()
        node("catatan").performTextInput("Baris satu")
        node("catatan").performKeyInput { pressKey(Key.Enter) }
        assertEquals("Baris satu\n", state.form!!.notes)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `keluar dengan isian menanyakan dulu`() {
        setScreen(formState())
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("Buang isian barang masuk?").assertExists()
        assertTrue(events.isEmpty())
        composeRule.onNodeWithText("Buang").performClick()
        assertEquals(listOf("kembali"), events)
    }

    @Test
    fun `belum dipastikan mengunci isian dan menawarkan periksa lagi`() {
        setScreen(formState().copy(phase = SavePhase.UNCONFIRMED, notice = SaveNotice("Belum dipastikan tersimpan", "x", isWarning = true)))
        node("1-jumlah").assertIsNotEnabled()
        node("simpan").assertTextContains("Periksa lagi").performClick()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals("Kiriman tetap tercatat, jadi boleh keluar", listOf("periksa", "kembali"), events)
    }

    @Test
    fun `offline mempertahankan isian dan mematikan simpan`() {
        setScreen(formState().copy(isOnline = false))
        node("petunjuk").assertTextEquals("Menyimpan butuh internet. Isian tetap ada.")
        node("simpan").assertIsNotEnabled()
        node("1-jumlah").assertIsEnabled()
    }

    @Test
    fun `nota lama tampil sebagai pembanding dan isi yang sama ditanyakan`() {
        val old = filledForm().let { form -> form.copy(items = form.items.map { it.copy(old = OldLine("100", "lembar", 46_000)) }) }
        val source = FormSource("nota-lama", "PO-1", "PT", RecordMode.CORRECT, old, "2026-12-24T01:00:00Z")
        setScreen(formState(old).copy(source = source, asksUnchanged = true))
        node("1-nota-lama").assertTextEquals("Nota lama: 100 lembar × Rp 46.000")
        composeRule.onNodeWithText("kembali ke nota itu untuk membatalkannya", substring = true).assertExists()
        composeRule.onNodeWithText("Tetap simpan").performClick()
        assertEquals(listOf("sama:true"), events)
    }

    @Test
    fun `outlet hanya tampil bila lebih dari satu`() {
        setScreen(formState())
        node("outlet").assertDoesNotExist()
        composeRule.runOnIdle {
            state = formState(filledForm().copy(outletId = null))
                .copy(outlets = listOf(OutletSummary("a", "A", "Utama"), OutletSummary("b", "B", "Gudang")))
        }
        node("outlet").performScrollTo().performClick()
        node("pilihan-b").performClick()
        assertEquals("b", state.form!!.outletId)
    }

    @Test
    fun `lembar produk menawarkan muat lagi, produk baru, dan pesan kode asing`() {
        setScreen(formState())
        node("tambah-barang").performScrollTo().performClick()
        composeRule.runOnIdle {
            picker = picker.copy(products = listOf(formProduct("p-1"), formProduct("p-2")), total = 70, hasMore = true)
        }
        node("pilihan-muat-lagi").performScrollTo().assertTextContains("Muat lagi (2 dari 70)").performClick()
        node("pilihan-p-2").performScrollTo().performClick()
        node("pilihan-cari").performScrollTo().performTextInput("abc")
        composeRule.runOnIdle { picker = PurchasePickerState(open = PurchasePicker.PRODUCT, query = "899", unknownCode = "899") }
        node("pilihan-pesan").assertTextContains("Kode 899 tidak ditemukan", substring = true)
        node("pilihan-baru").performClick()
        assertEquals(listOf("muat-lagi", "pilih:p-2", "produk-baru"), events)
    }

    @Test
    fun `tanpa izin tidak ada tombol produk atau supplier baru`() {
        setScreen(formState(), canAdd = false)
        node("supplier-tautan").assertDoesNotExist()
        composeRule.runOnIdle { picker = PurchasePickerState(open = PurchasePicker.PRODUCT) }
        node("pilihan-baru").assertDoesNotExist()
    }

    @Test
    fun `riwayat jumlah beli memberi peringatan jumlah`() {
        setScreen(formState(filledForm("100")).copy(history = mapOf("p-1" to List(3) { BigDecimal(20) })))
        composeRule.onNodeWithText("biasanya sekitar 20 lembar sekali beli", substring = true).assertExists()
    }
}
