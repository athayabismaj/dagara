package id.dagara.app.ui.kasir.jual

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartProduct
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.HeldCart
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.PosCategory
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.ScanOutcome
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.kasir.bayar.BayarActions
import id.dagara.app.ui.kasir.bayar.BayarScreen
import id.dagara.app.ui.kasir.keranjang.KeranjangActions
import id.dagara.app.ui.kasir.keranjang.KeranjangScreen
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w390dp-h844dp-mdpi"
private const val TABLET = "w1100dp-h800dp-mdpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class KasirJualScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val semen = Product("semen", "Semen Tiga Roda", BigDecimal("64000"), sku = "SMN", unitName = "Sak", stockQty = BigDecimal("40"))
    private val batu = Product("batu", "Batu Belah", BigDecimal("295000"), sku = "BTU", unitName = "m³", stockQty = BigDecimal.ZERO)
    private val cart = listOf(CartItem("semen", "Semen Tiga Roda", BigDecimal("64000"), 2, sku = "SMN", unitName = "Sak"))

    private var state by mutableStateOf(
        CheckoutUiState(
            products = listOf(semen, batu),
            catalog = PosCatalogUiState(
                isLocal = true,
                categories = listOf(PosCategory("c1", "Semen & Pasir")),
                matchCount = 58,
                inStockCount = 57,
                syncedAt = Instant.parse("2026-12-18T10:05:00Z"),
            ),
            hasActiveCashSession = true,
        ),
    )
    private var isSearchOpen by mutableStateOf(false)
    private val events = mutableListOf<String>()

    private fun show(signals: KasirJualSignals = KasirJualSignals()) = rule.setContent {
        DagaraTheme {
            KasirJualScreen(
                state = state,
                signals = signals,
                isSearchOpen = isSearchOpen,
                actions = KasirJualActions(
                    onMenuClick = { events += "menu" },
                    onPrinterClick = { events += "printer" },
                    onSearchOpenChange = { isSearchOpen = it },
                    onSearchChanged = { state = state.copy(searchQuery = it) },
                    onCategorySelected = { events += "kategori:$it" },
                    onFilterApplied = { inStock, sort -> events += "filter:$inStock:$sort" },
                    onProductClick = { events += "tambah:${it.productId}" },
                    onShiftRequired = { events += "perlu-shift" },
                    onOpenScanner = { events += "pindai" },
                    onOpenHeldCarts = { events += "diparkir" },
                    onHoldCart = { events += "tahan" },
                    onOpenCalculator = { events += "kalkulator" },
                    cart = KeranjangActions(
                        onStepQuantity = { id, step -> events += "langkah:$id:$step" },
                        onHold = { events += "tahan" },
                        onOpenShift = { events += "buka-shift" },
                    ),
                    onCartClick = { events += "keranjang" },
                    onPayClick = { events += "bayar" },
                    onRecheckClick = { events += "periksa" },
                    onOpenShift = { events += "buka-shift" },
                    onCloseShift = { events += "tutup-shift" },
                    onOtherUsersUnsentClick = { events += "kasir-lain" },
                ),
            )
        }
    }

    private fun tap(tag: String) {
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    // ---------- Bilah bawah ----------

    @Test
    fun phone_barOpensCartAndPaysOnlyOnceOnDoubleTap() {
        state = state.copy(cartItems = cart, finalTotal = BigDecimal("142100"))
        show()
        rule.onNodeWithText("1 barang · Rp 142.100").assertIsDisplayed()
        tap("kasir-pay-button")
        tap("kasir-pay-button")
        assertEquals(listOf("bayar"), events)
    }

    @Test
    fun phone_emptyCartHasNoBar() {
        show()
        rule.onNodeWithTag("kasir-pay-button").assertDoesNotExist()
        rule.onNodeWithTag("kasir-shift-needed").assertDoesNotExist()
    }

    @Test
    fun noShift_catalogStaysVisibleButNothingCanBeAddedOrPaid() {
        state = state.copy(cartItems = cart, hasActiveCashSession = false)
        show()
        rule.onNodeWithText("Shift belum dibuka").assertIsDisplayed()
        rule.onNodeWithTag("kasir-pay-button").assertDoesNotExist()
        tap("kasir-product-semen")
        tap("kasir-open-shift")
        assertEquals(listOf("perlu-shift", "buka-shift"), events)
    }

    @Test
    fun shiftStillChecked_payIsDisabledAndNoNoticeYet() {
        state = state.copy(cartItems = cart, hasActiveCashSession = false, isCashSessionLoading = true)
        show()
        rule.onNodeWithTag("kasir-pay-button").assertIsNotEnabled()
        rule.onNodeWithTag("kasir-shift-needed").assertDoesNotExist()
    }

    @Test
    fun problemItem_disablesPayAndSaysWhy_cartStillOpens() {
        state = state.copy(cartItems = cart, cartProducts = mapOf("semen" to CartProduct(semen.copy(stockQty = BigDecimal.ONE), true)))
        show()
        rule.onNodeWithTag("kasir-pay-problem").assertTextContains("Stok Semen Tiga Roda tinggal 1 sak. Kurangi jumlahnya.")
        rule.onNodeWithTag("kasir-pay-button").assertIsNotEnabled()
        tap("kasir-cart-button")
        assertEquals(listOf("keranjang"), events)
    }

    @Test
    fun uncertainOrder_offersRecheckInsteadOfPaying() {
        state = state.copy(cartItems = cart, activeOrderId = "o1", uncertainOrderIds = setOf("o1"))
        show()
        rule.onNodeWithText("Periksa lagi").assertIsDisplayed()
        tap("kasir-pay-button")
        assertEquals(listOf("periksa"), events)
    }

    // ---------- Daftar produk ----------

    @Test
    fun soldOut_offlineTapStillReachesTheExplanation() {
        show()
        rule.onNodeWithText("Habis", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("kasir-product-batu").assertIsNotEnabled()
        state = state.copy(isOfflineMode = true)
        rule.waitForIdle()
        rule.onNodeWithText("Habis", substring = true).assertIsDisplayed()
        // Ketukannya ditolak dengan pop up yang memberi tahu cara memperbarui stok.
        rule.onNodeWithTag("kasir-product-batu").assertIsEnabled()
        tap("kasir-product-batu")
        tap("kasir-product-semen")
        assertEquals(listOf("tambah:batu", "tambah:semen"), events)
    }

    @Test
    fun quantityCircle_readsBothUnits() {
        val pallet = cart.single().copy(cartItemId = "semen__sec", isSecondaryUnit = true, unitName = "Palet", secondaryUnitFactor = BigDecimal("40"))
        state = state.copy(cartItems = cart + pallet)
        show()
        rule.onNodeWithContentDescription("Di keranjang: 2 sak dan 2 palet", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun offline_showsAgeOfPricesAndStock() {
        state = state.copy(isOfflineMode = true)
        show()
        rule.onNodeWithTag("kasir-freshness").assertIsDisplayed()
        rule.onNodeWithText("Harga dan stok per 18 Des", substring = true).assertIsDisplayed()
    }

    @Test
    fun emptyStates_offerTheRightWayOut() {
        state = state.copy(products = emptyList(), searchQuery = "xyz")
        show()
        rule.onNodeWithText("Tidak ada yang cocok").assertIsDisplayed()
        rule.onNodeWithText("Hapus kata cari").assertIsDisplayed()
        state = state.copy(searchQuery = "", productError = UiText.DynamicString("Koneksi bermasalah."))
        rule.waitForIdle()
        rule.onNodeWithText("Coba lagi").assertIsDisplayed()
        state = state.copy(productError = null, isProductLoading = true)
        rule.waitForIdle()
        rule.onNodeWithTag("kasir-products-loading").assertIsDisplayed()
        state = state.copy(isProductLoading = false)
        rule.waitForIdle()
        rule.onNodeWithText("Belum ada produk").assertIsDisplayed()
    }

    @Test
    fun notices_coverOldShiftParkedUncertainOrdersAndOtherCashiers() {
        state = state.copy(
            activeCashSession = id.dagara.app.ui.checkout.ActiveCashSessionUi(null, "s", "u", "2026-12-18T08:00:00+07:00", BigDecimal.ZERO, "OPEN"),
            heldCarts = listOf(HeldCart(id = "h1", note = "Pak Budi", items = cart, subtotal = BigDecimal.TEN, finalTotal = BigDecimal.TEN)),
            uncertainOrderIds = setOf("h1"),
        )
        show(KasirJualSignals(otherUsersUnsentCount = 3))
        tap("uncertain-orders-check")
        tap("kasir-shift-reminder-action")
        tap("kasir-other-users-action")
        assertEquals(listOf("diparkir", "tutup-shift", "kasir-lain"), events)
        rule.onNodeWithText("Shift 18 Des belum ditutup").assertIsDisplayed()
    }

    // ---------- Header ----------

    @Test
    fun printerThatFailedLastTimeIsMarkedAndOpensItsSettings() {
        show(KasirJualSignals(isPrinterFailing = true))
        rule.onNodeWithTag("kasir-printer-missing").assertDoesNotExist()
        rule.onNodeWithTag("kasir-printer-failing").assertContentDescriptionEquals("Printer bermasalah saat terakhir dipakai. Periksa sekarang")
        tap("kasir-printer-failing")
        assertEquals(listOf("printer"), events)
    }

    @Test
    fun phoneHeader_menuPrinterSearchAndTools() {
        state = state.copy(heldCarts = listOf(HeldCart(note = "A", items = cart, subtotal = BigDecimal.TEN, finalTotal = BigDecimal.TEN)))
        show(KasirJualSignals(hasMenuMark = true, isPrinterMissing = true))
        rule.onNodeWithTag("kasir-menu-button-dot", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("kasir-tools-dot", useUnmergedTree = true).assertExists()
        tap("kasir-menu-button")
        tap("kasir-printer-missing")
        tap("kasir-tools")
        // Keranjang kosong: tidak ada yang bisa ditahan.
        rule.onNodeWithTag("kasir-tools-hold").assertIsNotEnabled()
        tap("kasir-tools-parked")
        tap("kasir-tools")
        tap("kasir-tools-calculator")
        assertEquals(listOf("menu", "printer", "diparkir", "kalkulator"), events)
    }

    @Test
    fun phoneSearch_opensTypesAndCloses() {
        show()
        rule.onNodeWithTag("kasir-search-field").assertDoesNotExist()
        tap("kasir-search-open")
        tap("kasir-scan-open")
        rule.onNodeWithTag("kasir-search-field").performTextInput("semen")
        assertEquals("semen", state.searchQuery)
        // Ikon pindai disembunyikan setelah ada kata cari.
        rule.onNodeWithTag("kasir-scan-open").assertDoesNotExist()
        tap("kasir-search-close")
        assertEquals(listOf("pindai"), events)
        assertEquals(false, isSearchOpen)
    }

    @Test
    fun filterSheet_countsAppliesAndResets() {
        show()
        tap("kasir-category-c1")
        tap("kasir-filter-open")
        rule.onNodeWithText("57 dari 58 produk").assertIsDisplayed()
        rule.onNodeWithTag("kasir-filter-reset").assertDoesNotExist()
        rule.onNodeWithText("Tampilkan 58 produk").assertIsDisplayed()
        tap("kasir-filter-in-stock")
        tap("kasir-filter-sort-PRICE_LOW")
        rule.onNodeWithTag("kasir-filter-reset").assertIsDisplayed()
        rule.onNodeWithText("Tampilkan 57 produk").assertIsDisplayed()
        tap("kasir-filter-apply")
        assertEquals(listOf("kategori:c1", "filter:true:${PosCatalogSort.PRICE_LOW}"), events)
        rule.onNodeWithTag("kasir-filter").assertDoesNotExist()
    }

    @Test
    fun categoriesAndFilter_areHiddenUntilEveryProductIsOnThePhone() {
        state = state.copy(catalog = PosCatalogUiState(isLocal = false))
        show()
        rule.onNodeWithTag("kasir-filter-open").assertDoesNotExist()
        rule.onNodeWithTag("kasir-category-all").assertDoesNotExist()
    }

    // ---------- Tablet ----------

    @Test
    @Config(qualifiers = TABLET)
    fun tablet_cartPaneReplacesTheBarAndHasNoMenuButton() {
        state = state.copy(cartItems = cart, finalTotal = BigDecimal("142100"))
        show()
        rule.onNodeWithTag("keranjang-panel").assertIsDisplayed()
        rule.onNodeWithTag("kasir-menu-button").assertDoesNotExist()
        rule.onNodeWithTag("kasir-cart-button").assertDoesNotExist()
        rule.onNodeWithTag("kasir-search-field").assertIsDisplayed()
        rule.onNodeWithText("Rp 142.100").assertIsDisplayed()
        tap("keranjang-tambah-semen")
        tap("keranjang-tahan")
        tap("keranjang-lanjut-bayar")
        tap("keranjang-lanjut-bayar")
        assertEquals(listOf("langkah:semen:1", "tahan", "bayar"), events)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet_withoutShift_cartCannotChangeAndShiftCanBeOpened() {
        state = state.copy(cartItems = cart, hasActiveCashSession = false)
        show()
        tap("keranjang-tambah-semen")
        rule.onNodeWithTag("keranjang-lanjut-bayar").assertDoesNotExist()
        tap("kasir-open-shift")
        assertEquals(listOf("buka-shift"), events)
    }

    // ---------- Lembar pindai ----------

    @Test
    fun scanSheet_staysOpenAcrossScansAndShowsEachResult() {
        val scans = mutableListOf<String>()
        var last by mutableStateOf<ScanOutcome?>(null)
        var dismissed = 0
        lateinit var camera: (String) -> Unit
        rule.setContent {
            DagaraTheme {
                KasirScanSheetContent(
                    access = CameraAccess.GRANTED,
                    lastScan = last,
                    badges = mapOf("semen" to CartBadge("2", "2 sak")),
                    onScan = { scans += it },
                    onRequestPermission = {},
                    onDismiss = { dismissed++ },
                    colors = id.dagara.app.ui.theme.LightDagaraColors,
                ) { camera = { code -> scans += code } }
            }
        }
        rule.runOnIdle { camera("SMN") }
        last = ScanOutcome("SMN", semen)
        rule.waitForIdle()
        rule.onNodeWithTag("kasir-scan-added").assertIsDisplayed()
        rule.onNodeWithText("2 sak").assertIsDisplayed()
        last = ScanOutcome("899", problem = "Barcode \"899\" tidak ditemukan.")
        rule.waitForIdle()
        rule.onNodeWithText("Barcode \"899\" tidak ditemukan.").assertIsDisplayed()
        rule.onNodeWithTag("kasir-scan-added").assertDoesNotExist()

        tap("kasir-scan-type")
        rule.onNodeWithTag("kasir-scan-code").performTextInput(" BTU ")
        tap("kasir-scan-code-add")
        assertEquals(listOf("SMN", "BTU"), scans)
        assertEquals(0, dismissed)
        tap("kasir-scan-done")
        assertEquals(1, dismissed)
    }

    @Test
    fun scanSheet_withoutCameraPermission_stillAcceptsTypedCodes() {
        val scans = mutableListOf<String>()
        var requests = 0
        var access by mutableStateOf(CameraAccess.ASKABLE)
        rule.setContent {
            DagaraTheme {
                KasirScanSheetContent(access, null, emptyMap(), { scans += it }, { requests++ }, {}, id.dagara.app.ui.theme.LightDagaraColors) {
                    error("Kamera tidak boleh dibuka tanpa izin")
                }
            }
        }
        rule.onNodeWithText("Izinkan kamera").assertIsDisplayed()
        tap("kasir-scan-permission-button")
        rule.onNodeWithTag("kasir-scan-code").performTextInput("SMN")
        tap("kasir-scan-code-add")
        assertEquals(1, requests)
        assertEquals(listOf("SMN"), scans)
        access = CameraAccess.BLOCKED
        rule.waitForIdle()
        rule.onNodeWithText("Buka pengaturan HP").assertIsDisplayed()
    }

    // ---------- Aturan 3: satu total di tiga layar ----------

    private val taxed get() = state.copy(
        cartItems = cart,
        subtotal = BigDecimal("128000"),
        taxEnabled = true,
        taxAmount = BigDecimal("14080"),
        taxableBase = BigDecimal("128000"),
        cashRoundingUnit = 100,
        roundingAmount = BigDecimal("20"),
        finalTotal = BigDecimal("142100"),
    )

    @Test
    fun totalInBar_isFinalTotalWithTaxAndRounding() {
        state = taxed
        show()
        rule.onNodeWithText("Rp 142.100", substring = true).assertIsDisplayed()
    }

    @Test
    fun totalInCart_isTheSame() {
        rule.setContent {
            DagaraTheme {
                KeranjangScreen(state = taxed, actions = KeranjangActions(), onBack = {}, onScan = {})
            }
        }
        assertTrue(rule.onAllNodesWithText("Rp 142.100", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun totalInPayment_isTheSameForTheDefaultMethod() {
        rule.setContent {
            DagaraTheme {
                BayarScreen(taxed, BayarActions(), storeName = "Toko Maju", fleetOptions = emptyList(), qrisImage = null)
            }
        }
        // "Rp" dan angkanya disambung spasi tak terputus supaya tidak pindah baris.
        assertTrue(rule.onAllNodesWithText("Rp\u00A0142.100", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
