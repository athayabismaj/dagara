package id.dagara.app.ui.settings.pages

import android.app.Application
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.help.AboutContent
import id.dagara.app.ui.help.HelpContent
import id.dagara.app.ui.help.SupportContact
import id.dagara.app.ui.help.previewSupportInfo
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.settings.CashierDeviceUiState
import id.dagara.app.ui.settings.DeviceSettingsUiState
import id.dagara.app.ui.settings.ProfileScreen
import id.dagara.app.ui.settings.ProfileScreenUiModel
import id.dagara.app.ui.sync.SyncPageContent
import id.dagara.app.ui.sync.previewSyncState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Gambar halaman yang dipakai bersama kasir, seperti yang dilihat pemilik: `build/roborazzi/bersama_pemilik_*.png`.
 * Dibandingkan sebelum dan sesudah perubahan halaman kasir; tampilan pemilik harus tetap sama.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
internal class HalamanBersamaPemilikScreenshotTest(private val ukuran: String, private val qualifiers: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val colors = if (gelap) DarkDagaraColors else LightDagaraColors
    private val sidebar = ProdukSidebarModel(
        userName = "Hendra Wijaya",
        role = "OWNER",
        storeName = "TB Maju Jaya",
        isPrinterConfigured = true,
        onOpenDestination = {},
    ).takeIf { ukuran != "hp" }

    @Test
    fun perangkat() = capture("perangkat", "Perangkat & printer") { isTablet ->
        ThisDeviceCard(
            CashierDeviceUiState(
                deviceId = "android-1a2b3c4d",
                ownCode = "01",
                ownLabel = "Kasir depan",
                devices = listOf(PosTerminalDto("t1", "01", "android-1a2b3c4d", "Kasir depan", lastSeenAt = "2026-12-25T03:32:00Z")),
            ),
            colors, "Asia/Jakarta", {}, "",
        )
        DeviceSettingsContent(
            DeviceSettingsUiState(isLoaded = true),
            DeviceSettingsActions({}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _, _ -> }, {}),
            isOwner = true, canUseBiometric = true, isTablet = isTablet, colors = colors,
        )
    }

    @Test
    fun sinkronisasi() = capture("sinkronisasi", "Pengiriman data") {
        SyncPageContent(previewSyncState, colors, {}, {}, {}, { _, _ -> }, {})
    }

    @Test
    fun bantuan() = capture("bantuan", "Bantuan & dukungan") {
        HelpContent(previewSupportInfo, SupportContact("6281234567890", "bantuan@contoh.id"), null, colors, {}, {}, {}, {})
    }

    @Test
    fun tentang() = capture("tentang", "Tentang Dagara") { AboutContent("1.0.0", colors) }

    @Test
    fun profil() = render("profil") {
        ProfileScreen(
            model = ProfileScreenUiModel("Hendra Wijaya", "OWNER", "hendra@usaha.id", userId = "OWN-540", storeName = "TB Maju Jaya"),
            onBack = {},
            onEditProfileClick = {},
            onCopyUserId = {},
            onChangePasswordClick = {},
            onChangePinClick = {},
            onLogoutClick = {},
            colors = colors,
        )
    }

    private fun capture(name: String, title: String, content: @Composable ColumnScope.(Boolean) -> Unit) =
        render(name) { SettingsPageFrame(title, sidebar, colors, onBack = {}, content = content) }

    private fun render(name: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        rule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides colors, LocalAdminDestinationNavigator provides { _: AdminDestination -> }) {
                content()
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(
            file = File("build/roborazzi/bersama_pemilik_${name}_${ukuran}_${if (gelap) "gelap" else "terang"}.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran(): List<Array<Any>> = listOf(
            "hp" to "w390dp-h1400dp-mdpi",
            "tegak" to "w820dp-h1180dp-mdpi",
            "datar" to "w1180dp-h1000dp-mdpi",
        ).flatMap { (nama, layar) -> listOf(false, true).map { gelap -> arrayOf<Any>(nama, layar, gelap) } }
    }
}
