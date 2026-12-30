package id.dagara.app.ui.components.notifications

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Memotret tiga jenis pop up notif dan kotak menetap ke `build/roborazzi/notif_*.png`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class NotifScreenshotTest(private val ukuran: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun huruf_biasa() = potret("notif", 1f)

    @Test
    fun huruf_besar() = potret("notif_huruf15", 1.5f)

    @OptIn(ExperimentalRoborazziApi::class)
    private fun potret(nama: String, skalaHuruf: Float) {
        RuntimeEnvironment.setQualifiers(if (gelap) layar.replace("-mdpi", "-night-mdpi") else layar)
        RuntimeEnvironment.setFontScale(skalaHuruf)
        val colors = if (gelap) DarkDagaraColors else LightDagaraColors
        rule.setContent {
            DagaraTheme(darkTheme = gelap) {
                Column(
                    modifier = Modifier.fillMaxSize().background(colors.latar).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val lebar = Modifier.widthIn(max = 400.dp)
                    listOf(
                        Notif(NotifKind.BERHASIL, "Barang masuk tersimpan", "10 sak Semen Gresik 40kg"),
                        Notif(NotifKind.TERTAHAN, "Butuh internet", "Sambungkan dulu, lalu coba lagi"),
                        Notif(NotifKind.INFO, "Hubungi pemilik", "Pemilik bisa mengatur ulang sandimu"),
                        Notif(NotifKind.BERHASIL, "Pelanggan diaktifkan", "Toko Sumber Rejeki Abadi Sentosa Makmur", NotifAction("Batalkan") {}),
                    ).forEach { NotifCard(it, colors, onDismiss = {}, modifier = lebar) }
                    FailureBox("Belum berhasil. Periksa internet, lalu coba lagi.", colors, lebar, onRetry = {}, onClose = {})
                    WarningBox("Kas shift 12 berkurang Rp 50.000.", colors, onClose = {}, modifier = lebar)
                }
            }
        }
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(
            file = File("build/roborazzi/${nama}_${ukuran}_${if (gelap) "gelap" else "terang"}.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran(): List<Array<Any>> = listOf("hp" to "w390dp-h844dp-mdpi", "tablet" to "w1180dp-h820dp-mdpi")
            .flatMap { (nama, layar) -> listOf(false, true).map { gelap -> arrayOf<Any>(nama, layar, gelap) } }
    }
}
