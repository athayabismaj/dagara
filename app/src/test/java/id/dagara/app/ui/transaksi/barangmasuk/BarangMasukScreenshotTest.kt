package id.dagara.app.ui.transaksi.barangmasuk

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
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

/** Tangkapan layar Barang masuk: `app/build/roborazzi/barang_masuk_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class BarangMasukScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val twoItems = filledForm().let { form ->
        val dus = formProduct("p-2", "Paku beton 5 cm", stock = "120", cost = 1_000, selling = 2_000, factor = "40")
        form.copy(
            items = form.items + ItemInput(2, dus, BuyUnit.SECOND, "10", "80000"),
            invoiceNo = "INV-1203",
            method = PayMethod.TEMPO,
            downPayment = "200000",
            downPaymentMethod = PayMethod.CASH,
        )
    }
    private val filled = formState(twoItems).copy(
        history = mapOf("p-2" to List(3) { BigDecimal(80) }),
        outlets = listOf(OutletSummary("outlet-1", "U", "Toko Utama"), OutletSummary("outlet-2", "G", "Gudang")),
    )
    private val again = filledForm("100", "46000").let { form ->
        val old = form.copy(date = "2026-12-01", items = form.items.map { it.copy(old = OldLine("100", "lembar", 46_000)) }, method = PayMethod.TEMPO)
        formState(old).copy(source = FormSource("n", "PO-20261201-0004", "PT", RecordMode.CORRECT, old, "2026-12-01T03:00:00Z"))
    }

    private fun capture(
        name: String,
        colors: DagaraColorTokens,
        state: BarangMasukUiState,
        picker: PurchasePickerState = PurchasePickerState(),
        fontScale: Float = 1f,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                BarangMasukScreen(
                    state = state,
                    picker = picker,
                    actions = BarangMasukActions(picker = PurchasePickerActions(onAddProduct = {}, onAddSupplier = {})),
                    sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi"),
                    scrollState = ScrollState(0),
                    colors = colors,
                )
            }
        }
        composeRule.waitForIdle()
        val node = if (picker.open != null) composeRule.onNode(isDialog()) else composeRule.onRoot()
        node.captureRoboImage(
            file = File("build/roborazzi/barang_masuk_$name.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test @Config(qualifiers = "w390dp-h1050dp-mdpi")
    fun kosongTerang() = capture("kosong", LightDagaraColors, formState(BarangMasukForm(TODAY.toString())))

    @Test @Config(qualifiers = "w390dp-h2050dp-mdpi")
    fun terisiTerang() = capture("terisi", LightDagaraColors, filled)

    @Test @Config(qualifiers = "w390dp-h2050dp-night-mdpi")
    fun terisiGelap() = capture("terisi_gelap", DarkDagaraColors, filled)

    private val dotted = formState(filledForm("1.500", "46000"))

    @Test @Config(qualifiers = "w390dp-h1050dp-mdpi")
    fun artiAngka() = capture("arti_angka", LightDagaraColors, dotted)

    @Test @Config(qualifiers = "w390dp-h1050dp-night-mdpi")
    fun artiAngkaGelapHurufBesar() = capture("arti_angka_gelap_besar", DarkDagaraColors, dotted, fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h1500dp-mdpi")
    fun catatYangBenar() = capture("catat_benar", LightDagaraColors, again)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun belumPasti() = capture(
        "belum_pasti",
        DarkDagaraColors,
        formState().copy(
            phase = SavePhase.UNCONFIRMED,
            notice = SaveNotice("Belum dipastikan tersimpan", "Internet putus, jadi belum pasti tersimpan. Isian dikunci.", isWarning = true),
        ),
    )

    @Test @Config(qualifiers = "w360dp-h2600dp-mdpi")
    fun hurufBesar() = capture("huruf_besar", LightDagaraColors, filled, fontScale = 1.3f)

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun tabletTegakGelap() = capture("tablet_tegak_gelap", DarkDagaraColors, filled)

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletMendatar() = capture("tablet_mendatar", LightDagaraColors, filled)

    private val products = PurchasePickerState(
        open = PurchasePicker.PRODUCT,
        products = listOf(formProduct(), formProduct("p-2", "Paku beton 5 cm", stock = "120", cost = null), formProduct("p-3", "Semen 50 kg")),
        total = 132,
        hasMore = true,
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pilihProduk() = capture("pilih_produk", LightDagaraColors, filled, products)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun pilihProdukTabletGelap() = capture("pilih_produk_tablet_gelap", DarkDagaraColors, filled, products)
}
