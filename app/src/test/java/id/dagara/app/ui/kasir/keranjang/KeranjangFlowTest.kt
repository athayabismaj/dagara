package id.dagara.app.ui.kasir.keranjang

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.FakeCheckoutServer
import id.dagara.app.ui.checkout.FakeOpenShift
import id.dagara.app.ui.checkout.FakeScanCustomers
import id.dagara.app.ui.checkout.FakeStockServer
import id.dagara.app.ui.checkout.discountOf
import id.dagara.app.ui.checkout.posProduct
import id.dagara.app.ui.checkout.stockOf
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Keranjang dan pop up-nya memakai ViewModel sungguhan. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KeranjangFlowTest {
    @get:Rule val rule = createComposeRule()

    private val server = FakeCheckoutServer()
    private val palletized = posProduct("A", stock = "500").copy(secondaryUnitId = "u2", secondaryUnitName = "dus", secondaryUnitFactor = BigDecimal("12"))
    private lateinit var vm: CheckoutViewModel
    private val scans = mutableListOf<String>()
    private var isOffline = false

    private object NoOwners : ManagerApprovalRepository {
        override suspend fun approvers(): NetworkResult<List<ApproverOption>> = NetworkResult.Success(listOf(ApproverOption("m-1", "Hendra")))
        override suspend fun createApproval(command: CreateManagerApprovalCommand) = error("tidak dipakai")
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun open(vararg quantities: Int = intArrayOf(2), offline: Boolean = false) {
        isOffline = offline
        vm = CheckoutViewModel(server, FakeStockServer(stockOf("A"), stockOf("B")), FakeScanCustomers(), FakeOpenShift())
        quantities.forEachIndexed { index, count ->
            val product = if (index == 0) palletized else posProduct("B")
            repeat(count) { vm.addProduct(product) }
        }
        rule.setContent { DagaraTheme { CompositionLocalProvider(LocalKasirTerkunci provides isLocked) { Page() } } }
        rule.waitForIdle()
    }

    private var isLocked by mutableStateOf(false)

    @Composable
    private fun Page() {
        val current by vm.uiState.collectAsState()
        val state = current.copy(isOfflineMode = isOffline)
        KeranjangScreen(state, keranjangActions(vm, onOpenShift = {}), onBack = {}, onScan = { scans += it })
        KeranjangSheets(state, vm, NoOwners, onOpenCart = {})
    }

    private val item get() = vm.uiState.value.cartItems.first()
    private fun quantity() = item.quantity.toPlainString()
    private fun field() = rule.onNodeWithTag("keranjang-jumlah-id-A")
    private fun tap(tag: String) {
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun press(text: String) {
        rule.onNodeWithTag("keranjang-layar").performKeyInput { text.forEach { pressKey(KEYS.getValue(it), pressDurationMillis = 10) } }
        rule.waitForIdle()
    }

    @Test fun `koma dan titik menjadi pecahan, bukan 25`() {
        open()
        listOf("2,5", "2.5").forEach { typed ->
            field().performTextReplacement("1")
            field().performTextReplacement("")
            typed.forEach { field().performTextInput(it.toString()) }
            assertEquals(typed, "2.5", quantity())
            field().assertTextContains(typed)
        }
    }

    @Test fun `ketikan pertama mengganti angka lama dan angka berikutnya menyambung`() {
        open()
        field().performClick()
        rule.waitForIdle()
        field().performTextInput("1")
        field().performTextInput("5")
        assertEquals("15", quantity())
    }

    @Test fun `kosong atau nol saat mengetik tidak menghapus barang`() {
        open()
        field().performTextReplacement("")
        assertEquals("2", quantity())
        field().performTextReplacement("0")
        assertEquals("2", quantity())
        field().performImeAction()
        rule.waitForIdle()
        field().assertTextContains("2")
        assertEquals(1, vm.uiState.value.cartItems.size)
    }

    @Test fun `angka ketiga di belakang koma ditolak dengan sebabnya`() {
        open()
        field().performTextReplacement("2,55")
        field().performTextReplacement("2,555")
        assertEquals("2.55", quantity())
        rule.onNodeWithText("Paling banyak 2 angka di belakang koma.").assertIsDisplayed()
    }

    @Test fun `tombol tambah dan kurang, lalu menghapus di jumlah satu`() {
        open()
        tap("keranjang-tambah-id-A")
        assertEquals("3", quantity())
        repeat(3) { tap("keranjang-kurang-id-A") }
        assertTrue(vm.uiState.value.cartItems.isEmpty())
        rule.onNodeWithTag("keranjang-kosong").assertIsDisplayed()
    }

    @Test fun `memindai saat jumlah sedang diisi tidak mengubah jumlahnya`() {
        open()
        field().performClick()
        rule.waitForIdle()
        press("12345\n")
        assertEquals(listOf("12345"), scans)
        assertEquals("2", quantity())
        field().assertTextContains("2")
    }

    private fun assertScanKeepsQuantity(code: String, isEmptied: Boolean) {
        open()
        field().performClick()
        if (isEmptied) field().performTextReplacement("")
        rule.waitForIdle()
        press("$code\n")
        assertEquals("2", quantity())
        assertEquals(listOf(code), scans)
    }

    @Test fun `barcode 1500 tidak menjadi jumlah`() = assertScanKeepsQuantity("1500", isEmptied = false)
    @Test fun `barcode 0012 tidak menjadi jumlah`() = assertScanKeepsQuantity("0012", isEmptied = false)
    @Test fun `barcode 1500 di kolom yang dikosongkan tidak menjadi jumlah`() = assertScanKeepsQuantity("1500", isEmptied = true)
    @Test fun `barcode 0012 di kolom yang dikosongkan tidak menjadi jumlah`() = assertScanKeepsQuantity("0012", isEmptied = true)

    @Test fun `arti angka bertitik tampil di bawah kolom jumlah`() {
        open()
        field().performTextReplacement("1.500")
        assertEquals("1500", quantity())
        rule.onNodeWithText("Dibaca 1.500 (seribu lima ratus). Kalau maksudnya 1,5, tulis dengan koma.").assertIsDisplayed()
        field().performImeAction()
        rule.waitForIdle()
        rule.onNodeWithTag("keranjang-pesan-jumlah-id-A").assertDoesNotExist()
    }

    @Test fun `mengganti satuan menghitung ulang harga dan isinya`() {
        open()
        tap("keranjang-satuan-kedua-id-A")
        val changed = item
        assertTrue(changed.isSecondaryUnit)
        assertEquals("24", changed.equivalentBaseQuantityBigDecimal.stripTrailingZeros().toPlainString())
        assertEquals(240_000L, vm.uiState.value.finalTotal.toLong())
        rule.onNodeWithText("2 dus = 24 pcs").assertIsDisplayed()
    }

    @Test fun `diskon dan catatan barang tersimpan dari satu lembar`() {
        open()
        tap("keranjang-diskon-catatan-id-A")
        rule.onNodeWithTag("diskon-besar").performTextInput("2,5")
        rule.onNodeWithTag("diskon-catatan").performScrollTo().performTextInput("potong 3 meter")
        tap2("diskon-simpan")
        assertNull(vm.uiState.value.discountSheet)
        val saved = vm.uiState.value.discountOf(DiscountTarget.Item("id-A"))!!
        assertEquals("2.5" to DiscountType.PERCENTAGE, saved.value.toPlainString() to saved.type)
        assertEquals("potong 3 meter", item.note)
        rule.onNodeWithTag("keranjang-catatan-id-A").assertExists()
    }

    @Test fun `catatan dari lembar diskon ikut terkirim saat online`() {
        open()
        vm.openDiscountSheet(DiscountTarget.Item("id-A"))
        vm.saveDiscountSheet(null, "  potong 3 meter ")
        vm.prepareCheckout()
        rule.waitForIdle()
        assertEquals("potong 3 meter", server.sales.single().command.items.single().note)
    }

    @Test fun `diskon nota di atas batas meminta persetujuan pemilik dan belum terpasang`() {
        server.requiresApproval = true
        open()
        tap("keranjang-diskon-nota")
        tap2("diskon-rupiah")
        rule.onNodeWithTag("diskon-besar").performTextInput("5000")
        rule.onNodeWithText("Minta persetujuan pemilik").assertIsDisplayed()
        tap2("diskon-simpan")
        assertEquals("Potongan harga", vm.uiState.value.approvalRequest!!.title)
        assertNull(vm.uiState.value.transactionDiscount)
        assertTrue(server.attempts.isEmpty())
    }

    @Test fun `saat offline diskon ditolak dengan sebabnya tetapi catatan tetap bisa`() {
        open(offline = true)
        tap("keranjang-diskon-catatan-id-A")
        rule.onNodeWithTag("diskon-besar").assertIsNotEnabled()
        rule.onNodeWithTag("diskon-offline", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("diskon-catatan").performScrollTo().performTextInput("antar sore")
        tap2("diskon-simpan")
        assertEquals("antar sore", item.note)
    }

    @Test fun `layar terkunci menutupi pop up yang masih terbuka`() {
        open()
        tap("keranjang-diskon-catatan-id-A")
        rule.onNodeWithTag("diskon-simpan").assertIsDisplayed()
        isLocked = true
        rule.waitForIdle()
        rule.onNodeWithTag("diskon-simpan").assertDoesNotExist()
    }

    @Test fun `mengosongkan keranjang bertanya dulu`() {
        open(2, 1)
        tap2("keranjang-menu")
        tap2("keranjang-menu-kosongkan")
        tap2("owner-confirm-cancel")
        assertEquals(2, vm.uiState.value.cartItems.size)
        tap2("keranjang-menu")
        tap2("keranjang-menu-kosongkan")
        tap2("owner-confirm-accept")
        assertTrue(vm.uiState.value.cartItems.isEmpty())
    }

    @Test fun `tahan lalu muat mengembalikan pesanan`() {
        open(2, 1)
        tap2("keranjang-tahan")
        rule.onNodeWithTag("tahan-simpan").assertIsNotEnabled()
        rule.onNodeWithTag("tahan-nama").performTextInput("Pak Budi")
        rule.onNodeWithTag("tahan-simpan").assertIsEnabled()
        tap2("tahan-simpan")
        assertTrue(vm.uiState.value.cartItems.isEmpty())
        val held = vm.uiState.value.heldCarts.single()
        assertEquals("Pak Budi", held.note)
        tap("keranjang-lihat-diparkir")
        tap2("diparkir-muat-${held.id}")
        assertEquals(held.items, vm.uiState.value.cartItems)
        assertTrue(vm.uiState.value.heldCarts.isEmpty())
    }

    @Test fun `menghapus transaksi diparkir bertanya dulu`() {
        open()
        vm.holdCurrentCart("Bu Ratna")
        val id = vm.uiState.value.heldCarts.single().id
        rule.waitForIdle()
        tap("keranjang-lihat-diparkir")
        tap2("diparkir-hapus-$id")
        assertEquals(1, vm.uiState.value.heldCarts.size)
        tap2("owner-confirm-accept")
        assertTrue(vm.uiState.value.heldCarts.isEmpty())
    }

    private fun tap2(tag: String) {
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private companion object {
        val KEYS = mapOf('0' to Key.Zero, '1' to Key.One, '2' to Key.Two, '3' to Key.Three, '4' to Key.Four, '5' to Key.Five, '\n' to Key.Enter)
    }
}
