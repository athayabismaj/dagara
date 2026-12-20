package id.dagara.app.ui.keuangan

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot Roborazzi halaman Keuangan: `app/build/roborazzi/keuangan_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KeuanganScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    @Composable
    private fun Keuangan(colors: DagaraColorTokens, state: KeuanganUiState = sampleKeuanganUiState()) {
        KeuanganScreen(state = state, onAction = {}, colors = colors)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerang() = capture("keuangan_hp_terang") { Keuangan(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelap() = capture("keuangan_hp_gelap") { Keuangan(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangSemuaTutup() = capture("keuangan_hp_terang_tutup") {
        Keuangan(LightDagaraColors, sampleKeuanganUiState().copy(openShiftCount = 0, openCashTotal = 0L, receivablesOverdueCount = 0L, payablesOverdueCount = 0L))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangMemuat() = capture("keuangan_hp_terang_memuat") {
        Keuangan(LightDagaraColors, sampleKeuanganUiState().copy(hasLoadedCash = false, hasLoadedDashboard = false, loading = true))
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegakTerang() = capture("keuangan_tablet_tegak_terang") { Keuangan(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun tabletTegakGelap() = capture("keuangan_tablet_tegak_gelap") { Keuangan(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletMendatarTerang() = capture("keuangan_tablet_mendatar_terang") { Keuangan(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("keuangan_tablet_mendatar_gelap") { Keuangan(DarkDagaraColors) }
}
