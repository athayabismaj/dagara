package id.dagara.app.ui.produk.detail

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogEffectiveTier
import id.dagara.app.data.model.CatalogPriceChange
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.settings.ProfileToastTone
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tangkapan layar Detail produk: `app/build/roborazzi/detail_produk_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DetailProdukScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sample = sampleDetailProdukState()

    private val discounted = sample.copy(
        detail = sample.detail?.let { detail ->
            detail.copy(
                product = detail.product.copy(
                    sku = "CAT-002",
                    productName = "Cat Tembok Avitex Putih 5kg",
                    categoryName = "Cat & Pelapis",
                    unitName = "kaleng",
                    priceRetail = BigDecimal("112000"),
                    priceContractor = BigDecimal("106500"),
                    discount = BigDecimal("5600"),
                    catalogDiscountType = "PERCENTAGE",
                    catalogDiscountValue = BigDecimal("5"),
                    priceTiers = listOf(ProductPriceTier(minQty = BigDecimal("10"), unitPrice = BigDecimal("108000"))),
                    secondaryUnitName = "dus",
                    secondaryUnitFactor = BigDecimal("4"),
                ),
                stock = detail.stock?.copy(
                    quantity = BigDecimal("41"),
                    status = CatalogStockStatus.SAFE,
                    avgCost = 92_000,
                    stockValue = 3_772_000,
                    lastCountedAt = "2026-12-12T05:00:00Z",
                ),
                retail = CatalogEffectivePrice(106_400, 106_400, BigDecimal("13.53"), false),
                contractor = CatalogEffectivePrice(101_175, 101_175, BigDecimal("9.07"), true),
                tiers = listOf(
                    CatalogEffectiveTier(BigDecimal("10"), CatalogEffectivePrice(102_600, 102_600, BigDecimal("10.33"), false)),
                ),
            )
        },
    )

    private fun capture(
        name: String,
        colors: DagaraColorTokens,
        state: DetailProdukUiState = sample,
        fontScale: Float = 1f,
        scrollToEnd: Boolean = false,
        history: RiwayatHargaUiState = RiwayatHargaUiState(),
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                DetailProdukScreen(
                    state = state,
                    actions = DetailProdukActions(),
                    history = history,
                    sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi"),
                    scrollState = ScrollState(0),
                    colors = colors,
                )
            }
        }
        if (scrollToEnd) composeRule.onNodeWithTag("detail-produk-sakelar").performScrollTo()
        composeRule.waitForIdle()
        val file = File("build/roborazzi/detail_produk_$name.png").apply { parentFile?.mkdirs() }
        val root = if (history.isOpen) composeRule.onNode(isDialog()) else composeRule.onRoot()
        root.captureRoboImage(file = file, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerang() = capture("hp_terang", LightDagaraColors)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpBawah() = capture("hp_bawah", LightDagaraColors, scrollToEnd = true)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpDiskon() = capture("hp_diskon", LightDagaraColors, discounted)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelap() = capture("hp_gelap", DarkDagaraColors, discounted, scrollToEnd = true)

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun hp360HurufBesar() = capture("hp360_huruf_besar", LightDagaraColors, discounted, fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpOfflineNonaktif() = capture(
        "hp_offline_nonaktif",
        DarkDagaraColors,
        sample.copy(
            isOffline = true,
            isFromCache = true,
            note = "Tidak tersambung. Data per 22 Des 2026, 10.32. Status dan riwayat harga butuh internet.",
            detail = sample.detail?.let { it.copy(product = it.product.copy(isActive = false), stock = null, retail = null) },
        ),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpPesan() = capture(
        "hp_pesan",
        LightDagaraColors,
        sample.copy(pendingActive = false, toast = ProfileToastState(1, DEACTIVATED_MESSAGE, ProfileToastTone.SUCCESS)),
        scrollToEnd = true,
    )

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegak() = capture("tablet_tegak", LightDagaraColors)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("tablet_mendatar_gelap", DarkDagaraColors, discounted)

    private val history = RiwayatHargaUiState(
        isOpen = true,
        items = listOf(
            CatalogPriceChange(
                "1", CatalogPriceField.RETAIL, oldValue = 56_000, newValue = 58_000,
                changedByName = "Hendra Wijaya", changedAt = "2026-12-12T10:20:00",
            ),
            CatalogPriceChange(
                "2", CatalogPriceField.COST, oldValue = 44_500, newValue = 46_000, source = "PURCHASE",
                documentNumber = "PB-20261128-001", changedByName = "Hendra Wijaya", changedAt = "2026-11-28T16:05:00",
            ),
            CatalogPriceChange(
                "3", CatalogPriceField.CONTRACTOR, newValue = 55_000,
                changedByName = "Rina Kartika", changedAt = "2026-10-03T09:12:00",
            ),
        ),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpRiwayat() = capture("hp_riwayat", LightDagaraColors, history = history)

    @Test @Config(qualifiers = "w360dp-h800dp-night-mdpi")
    fun hp360RiwayatHurufBesar() = capture("hp360_riwayat_huruf_besar", DarkDagaraColors, fontScale = 1.3f, history = history)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpRiwayatKosong() = capture("hp_riwayat_kosong", LightDagaraColors, history = RiwayatHargaUiState(isOpen = true))

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletRiwayat() = capture("tablet_riwayat", LightDagaraColors, history = history)
}
