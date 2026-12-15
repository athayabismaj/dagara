package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerDashboardScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun captureBeranda(fileName: String, dark: Boolean, drawerOpen: Boolean = false) {
        val colors = if (dark) DarkDagaraColors else LightDagaraColors
        val state = sampleReferenceDashboardState(recentCount = 5).copy(
            notifications = OwnerNotificationsBuilder.build(
                dashboard = sampleReferenceDashboardState().v1Summary,
                isPrinterConfigured = false,
                role = "OWNER",
                readFingerprints = emptyMap(),
            ),
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides colors) {
                DashboardScreenContent(
                    state = state,
                    onPeriodChange = { _, _ -> },
                    onToggleHidden = {},
                    onTileClick = {},
                    onSeeAll = {},
                    onNavSelect = {},
                    onProfile = {},
                    initialDrawerOpen = drawerOpen,
                    colors = colors,
                )
            }
        }
        composeRule.waitForIdle()
        val output = File("build/roborazzi/$fileName").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private fun captureSettings(fileName: String, dark: Boolean, drawerOpen: Boolean = false) {
        val colors = if (dark) DarkDagaraColors else LightDagaraColors
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides colors) {
                OwnerSettingsScreen(
                    state = sampleOwnerSettingsUiState(showDevServerOption = true),
                    initialDrawerOpen = drawerOpen,
                    colors = colors,
                )
            }
        }
        composeRule.waitForIdle()
        val output = File("build/roborazzi/$fileName").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    // ─── HP (390x844) ──────────────────────────────────────────────────────────
    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureBerandaHpTerang() = captureBeranda("owner_beranda_hp_terang.png", dark = false)

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureBerandaHpGelap() = captureBeranda("owner_beranda_hp_gelap.png", dark = true)

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureSidebarHpTerang() = captureBeranda("owner_sidebar_hp_terang.png", dark = false, drawerOpen = true)

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureSidebarHpGelap() = captureBeranda("owner_sidebar_hp_gelap.png", dark = true, drawerOpen = true)

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePengaturanHpTerang() = captureSettings("owner_pengaturan_hp_terang.png", dark = false)

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun capturePengaturanHpGelap() = captureSettings("owner_pengaturan_hp_gelap.png", dark = true)

    // ─── Tablet Tegak (820x1180) ───────────────────────────────────────────────
    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureBerandaTabletTegakTerang() = captureBeranda("owner_beranda_tablet_tegak_terang.png", dark = false)

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureBerandaTabletTegakGelap() = captureBeranda("owner_beranda_tablet_tegak_gelap.png", dark = true)

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureSidebarTabletTegakTerang() = captureBeranda("owner_sidebar_tablet_tegak_terang.png", dark = false, drawerOpen = true)

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun captureSidebarTabletTegakGelap() = captureBeranda("owner_sidebar_tablet_tegak_gelap.png", dark = true, drawerOpen = true)

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePengaturanTabletTegakTerang() = captureSettings("owner_pengaturan_tablet_tegak_terang.png", dark = false)

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun capturePengaturanTabletTegakGelap() = captureSettings("owner_pengaturan_tablet_tegak_gelap.png", dark = true)

    // ─── Tablet Mendatar (1180x820) ────────────────────────────────────────────
    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureBerandaTabletMendatarTerang() = captureBeranda("owner_beranda_tablet_mendatar_terang.png", dark = false)

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureBerandaTabletMendatarGelap() = captureBeranda("owner_beranda_tablet_mendatar_gelap.png", dark = true)

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePengaturanTabletMendatarTerang() = captureSettings("owner_pengaturan_tablet_mendatar_terang.png", dark = false)

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capturePengaturanTabletMendatarGelap() = captureSettings("owner_pengaturan_tablet_mendatar_gelap.png", dark = true)
}
