package id.dagara.app.ui.produk.harga

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tangkapan layar Edit harga: `app/build/roborazzi/edit_harga_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class EditHargaScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sample = sampleEditHargaState()
    private val edited = sample.copy(
        form = sample.form!!.copy(cost = "7600", discountKind = DiscountKind.PERCENT, discountValue = "5"),
    )
    private val wrong = sample.copy(
        form = sample.form!!.copy(retail = "8800", tiers = listOf(TierInput(1, "100", "9000"), TierInput(2, "80", "7000"))),
    )
    private val unconfirmed = sample.copy(
        form = sample.form!!.copy(retail = "9800"),
        phase = SavePhase.UNCONFIRMED,
        notice = PriceNotice(
            "Belum dipastikan tersimpan",
            "Internet putus, jadi belum pasti tersimpan. Isian dikunci supaya harga tidak tersimpan dua kali. " +
                "Ketuk Periksa lagi untuk memastikannya.",
        ),
    )

    private fun capture(
        name: String,
        colors: DagaraColorTokens,
        state: EditHargaUiState = sample,
        fontScale: Float = 1f,
        toBottom: Boolean = false,
    ) {
        val scroll = ScrollState(0)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                EditHargaScreen(
                    state = state,
                    actions = EditHargaActions(),
                    tax = PricingSettings(),
                    sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi"),
                    scrollState = scroll,
                    colors = colors,
                )
            }
        }
        composeRule.waitForIdle()
        if (toBottom) composeRule.runOnIdle { runBlocking { scroll.scrollTo(scroll.maxValue) } }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            file = File("build/roborazzi/edit_harga_$name.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerang() = capture("hp_terang", LightDagaraColors)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangBawah() = capture("hp_terang_bawah", LightDagaraColors, toBottom = true)

    @Test @Config(qualifiers = "w390dp-h1400dp-night-mdpi")
    fun hpGelapDiubah() = capture("hp_gelap_diubah", DarkDagaraColors, edited)

    @Test @Config(qualifiers = "w390dp-h1400dp-mdpi")
    fun hpSalah() = capture("hp_salah", LightDagaraColors, wrong)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpBelumPasti() = capture("hp_belum_pasti", LightDagaraColors, unconfirmed)

    @Test @Config(qualifiers = "w360dp-h1700dp-mdpi")
    fun hp360HurufBesar() = capture("hp360_huruf_besar", LightDagaraColors, edited, fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpOffline() = capture(
        "hp_offline_gelap",
        DarkDagaraColors,
        EditHargaUiState(isLoading = false, loadError = "Edit harga butuh internet supaya harganya yang terbaru. Periksa internet, lalu coba lagi."),
    )

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegak() = capture("tablet_tegak", LightDagaraColors, edited)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("tablet_mendatar_gelap", DarkDagaraColors, edited)
}
