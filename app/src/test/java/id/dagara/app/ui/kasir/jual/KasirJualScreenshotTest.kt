package id.dagara.app.ui.kasir.jual

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.ui.checkout.ActiveCashSessionUi
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.HeldCart
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.PosCategory
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.ScanOutcome
import id.dagara.app.ui.kasir.shell.KasirLaporanScreen
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncNotice
import id.dagara.app.ui.kasir.shell.rememberKasirDrawerState
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LightDagaraColors
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val HP = "w390dp-h844dp-xhdpi"
private const val HP_GELAP = "w390dp-h844dp-night-xhdpi"
private const val TEGAK = "w800dp-h1280dp-mdpi"
private const val MENDATAR = "w1280dp-h800dp-mdpi"

/** Tangkapan layar Kasir untuk dibandingkan dengan desain; hasilnya di `app/build/roborazzi`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = HP)
class KasirJualScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private fun produk(id: String, nama: String, harga: String, satuan: String, stok: String, min: String = "5") =
        Product(id, nama, BigDecimal(harga), unitName = satuan, stockQty = BigDecimal(stok), minStock = BigDecimal(min))

    private val semen = produk("1", "Semen Tiga Roda 50kg", "64000", "Sak", "40")
    private val produk = listOf(
        semen,
        produk("2", "Besi Beton 10mm Polos", "78500", "Batang", "4"),
        produk("3", "Cat Tembok Avitex 5kg Putih", "145000", "Galon", "12"),
        produk("4", "Batu Belah", "295000", "m³", "0"),
        produk("5", "Pasir Lumajang", "310000", "m³", "7.5"),
        produk("6", "Paku Kayu 5cm", "22000", "Kg", "31"),
        produk("7", "Pipa PVC Rucika 1/2 inci D panjang 4 meter", "28500", "Batang", "55"),
        produk("8", "Triplek 9mm", "125000", "Lembar", "18"),
        produk("9", "Keramik 40x40 Putih", "58000", "Dus", "90"),
        produk("10", "Engsel Pintu 4 inci", "18000", "Pasang", "24"),
    )
    private val keranjang = listOf(
        CartItem("1", "Semen Tiga Roda 50kg", BigDecimal("64000"), 3, unitName = "Sak"),
        CartItem(
            "1", "Semen Tiga Roda 50kg", BigDecimal("2500000"), 2, unitName = "Palet", cartItemId = "1__sec", baseUnitName = "Sak",
            secondaryUnitName = "Palet", secondaryUnitFactor = BigDecimal("40"), isSecondaryUnit = true,
        ),
        CartItem("6", "Paku Kayu 5cm", BigDecimal("22000"), BigDecimal("2.5"), unitName = "Kg"),
    )
    private val dasar = CheckoutUiState(
        products = produk,
        catalog = PosCatalogUiState(
            isLocal = true,
            categories = listOf("Semen & Pasir", "Besi", "Cat", "Pipa", "Kayu").mapIndexed { i, nama -> PosCategory("c$i", nama) },
            matchCount = 58,
            inStockCount = 57,
            syncedAt = Instant.parse("2026-12-25T02:32:00Z"),
        ),
        hasActiveCashSession = true,
    )
    private val berisi = dasar.copy(
        cartItems = keranjang,
        subtotal = BigDecimal("5247000"),
        taxEnabled = true,
        taxableBase = BigDecimal("5247000"),
        taxAmount = BigDecimal("577170"),
        roundingAmount = BigDecimal("30"),
        finalTotal = BigDecimal("5824200"),
    )

    private fun tangkap(
        nama: String,
        state: CheckoutUiState = berisi,
        signals: KasirJualSignals = KasirJualSignals(),
        sidebar: Boolean = false,
        cari: Boolean = false,
        ketuk: String? = null,
    ) = tangkapIsi(nama, ketuk) {
        KasirShell(
            userName = "Andi Saputra",
            role = "KASIR",
            activeMenu = KasirMenu.KASIR,
            onLogout = {},
            drawer = rememberKasirDrawerState(sidebar),
            signals = KasirSidebarSignals("Pusat", isPrinterConfigured = false, isShiftOpen = true, unsentCount = 3, sync = KasirSyncNotice("")),
        ) {
            KasirJualScreen(
                state = state,
                signals = signals,
                isSearchOpen = cari,
                actions = KasirJualActions(),
                now = Instant.parse("2026-12-25T03:30:00Z"),
                zone = ZoneId.of("Asia/Jakarta"),
            )
        }
    }

    private fun tangkapIsi(nama: String, ketuk: String? = null, isi: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalStoreIdentity provides CachedStoreConfig(storeName = "Toko Bangunan Demo")) { DagaraTheme { isi() } }
        }
        rule.waitForIdle()
        if (ketuk != null) {
            rule.onNodeWithTag(ketuk).performClick()
            rule.waitForIdle()
        }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(
            "build/roborazzi/kasir_jual_$nama.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test fun hp() = tangkap("hp", signals = KasirJualSignals(hasMenuMark = true, isPrinterMissing = true))

    @Test @Config(qualifiers = HP_GELAP) fun hpGelap() = tangkap("hp_gelap", signals = KasirJualSignals(hasMenuMark = true))

    @Test @Config(qualifiers = TEGAK) fun tabletTegak() = tangkap("tegak")

    @Test @Config(qualifiers = MENDATAR) fun tabletMendatar() = tangkap("mendatar")

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi") fun tabletMendatarGelap() = tangkap("mendatar_gelap", signals = KasirJualSignals(isPrinterFailing = true))

    private val lewatTutup = KasirJualSignals(isPastClosing = true)

    @Test fun hpLewatTutup() = tangkap("hp_lewat_tutup", signals = lewatTutup)

    @Test @Config(qualifiers = HP_GELAP) fun hpLewatTutupGelap() = tangkap("hp_lewat_tutup_gelap", signals = lewatTutup)

    @Test @Config(qualifiers = MENDATAR) fun tabletLewatTutup() = tangkap("mendatar_lewat_tutup", signals = lewatTutup)

    @Test fun hpSidebar() = tangkap("hp_sidebar", sidebar = true)

    @Test @Config(qualifiers = HP_GELAP) fun hpSidebarGelap() = tangkap("hp_sidebar_gelap", sidebar = true)

    @Test fun hpCari() = tangkap("hp_cari", berisi.copy(searchQuery = "semen", products = listOf(semen)), cari = true)

    @Test fun hpAlat() = tangkap("hp_alat", berisi.copy(heldCarts = listOf(HeldCart(note = "A", items = keranjang, subtotal = BigDecimal.TEN, finalTotal = BigDecimal.TEN))), ketuk = "kasir-tools")

    @Test fun hpFilter() = tangkap("hp_filter", ketuk = "kasir-filter-open")

    @Test @Config(qualifiers = HP_GELAP) fun hpFilterGelap() = tangkap("hp_filter_gelap", ketuk = "kasir-filter-open")

    @Test fun hpOffline() = tangkap("hp_offline", berisi.copy(isOfflineMode = true))

    @Test fun hpTanpaShift() = tangkap("hp_tanpa_shift", dasar.copy(hasActiveCashSession = false))

    @Test @Config(qualifiers = MENDATAR) fun tabletTanpaShift() = tangkap("mendatar_tanpa_shift", dasar.copy(hasActiveCashSession = false))

    @Test fun hpShiftKemarin() = tangkap(
        "hp_shift_kemarin",
        berisi.copy(activeCashSession = ActiveCashSessionUi(null, "s", "u", "2026-12-24T08:00:00+07:00", BigDecimal.ZERO, "OPEN")),
        KasirJualSignals(otherUsersUnsentCount = 3),
    )

    @Test fun hpTidakCocok() = tangkap("hp_tidak_cocok", dasar.copy(products = emptyList(), searchQuery = "semn"), cari = true)

    @Test fun hpMemuat() = tangkap("hp_memuat", dasar.copy(products = emptyList(), isProductLoading = true))

    private fun pindai(nama: String, hasil: ScanOutcome?, akses: CameraAccess = CameraAccess.GRANTED) = tangkapIsi(nama) {
        KasirScanSheetContent(akses, hasil, cartBadges(keranjang), {}, {}, {}, LightDagaraColors) {}
    }

    @Test fun pindaiKetemu() = pindai("pindai", ScanOutcome("SMN", semen))

    @Test fun pindaiMasalah() = pindai("pindai_masalah", ScanOutcome("899", problem = "Barcode \"899\" tidak ditemukan."))

    @Test fun pindaiTanpaIzin() = pindai("pindai_izin", null, CameraAccess.ASKABLE)

    @Test fun laporan() = tangkapIsi("laporan") { KasirLaporanScreen(true, true, {}, {}, {}) }

    @Test @Config(qualifiers = MENDATAR) fun laporanTablet() = tangkapIsi("laporan_mendatar") {
        KasirShell("Andi Saputra", "KASIR", KasirMenu.LAPORAN, {}) { KasirLaporanScreen(true, true, {}, {}, {}) }
    }
}
