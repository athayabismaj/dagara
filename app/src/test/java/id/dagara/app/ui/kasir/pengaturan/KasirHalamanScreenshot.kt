package id.dagara.app.ui.kasir.pengaturan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onLast
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.local.database.CachedTerminalConfig
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.robolectric.RuntimeEnvironment

/** Ukuran layar yang dipotret untuk setiap halaman kasir. */
internal val ukuranKasir: List<Array<Any>> = listOf(
    "hp" to "w390dp-h844dp-mdpi",
    "tegak" to "w820dp-h1180dp-mdpi",
    "datar" to "w1180dp-h820dp-mdpi",
).flatMap { (nama, layar) -> listOf(false, true).map { gelap -> arrayOf<Any>(nama, layar, gelap) } }

/** Memotret halaman kasir ke `build/roborazzi/kasir_*.png` dengan nama toko dan perangkat contoh. */
@OptIn(ExperimentalRoborazziApi::class)
internal fun ComposeContentTestRule.potretKasir(
    nama: String,
    ukuran: String,
    qualifiers: String,
    gelap: Boolean,
    signals: KasirSidebarSignals = KasirSidebarSignals(outletName = "Pusat"),
    skalaHuruf: Float = 1f,
    sebelumPotret: ComposeContentTestRule.() -> Unit = {},
    isi: @Composable (DagaraColorTokens) -> Unit,
) {
    RuntimeEnvironment.setQualifiers(if (gelap) qualifiers.replace("-mdpi", "-night-mdpi") else qualifiers)
    RuntimeEnvironment.setFontScale(skalaHuruf)
    val colors = if (gelap) DarkDagaraColors else LightDagaraColors
    setContent {
        DagaraTheme(darkTheme = gelap) {
            CompositionLocalProvider(
                LocalDagaraColors provides colors,
                LocalStoreIdentity provides CachedStoreConfig(storeName = "Toko Bangunan Demo"),
                LocalTerminalIdentity provides CachedTerminalConfig(terminalCode = "04"),
                LocalKasirSidebarSignals provides signals,
            ) { isi(colors) }
        }
    }
    waitForIdle()
    sebelumPotret()
    waitForIdle()
    onAllNodes(isRoot()).onLast().captureRoboImage(
        file = File("build/roborazzi/kasir_${nama}_${ukuran}_${if (gelap) "gelap" else "terang"}.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )
}
