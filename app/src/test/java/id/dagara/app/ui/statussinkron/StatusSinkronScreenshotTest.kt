package id.dagara.app.ui.statussinkron

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.ui.theme.DagaraTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Tangkapan layar strip Offline/Online dan tombol bundar sinkron di layar asli (HP & tablet, terang &
 * gelap): `app/build/roborazzi/status_*.png`. Inset status bar 24dp disuntikkan agar strip menutup
 * area status bar seperti di perangkat.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class StatusSinkronScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)
    private val injector = StatusBarInsetInjector()

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun render(
        dark: Boolean,
        isTablet: Boolean,
        phase: OfflineStripPhase,
        controller: SyncButtonController? = null,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            DagaraTheme(darkTheme = dark) {
                injector.Capture()
                CompositionLocalProvider(LocalSyncButtonController provides controller) {
                    OfflineStatusStripFrame(
                        phase = phase,
                        enabled = true,
                        isTablet = isTablet,
                        reduceMotion = true,
                        statusBarHeight = TestStatusBarHeight,
                        content = content,
                    )
                }
            }
        }
        injector.inject(composeRule)
    }

    private fun captureStrip(
        name: String,
        screen: StripSampleScreen,
        phase: OfflineStripPhase,
        dark: Boolean,
        isTablet: Boolean,
    ) {
        render(dark, isTablet, phase) { StripSampleScreenContent(screen, isTablet) }
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    private fun controllerWith(state: SyncIndicatorState, boxOpen: Boolean = false) =
        SyncButtonController(InMemorySyncButtonPositionStore(), onRetry = {}, onOpenSyncPage = {}).apply {
            this.state = state
            this.boxOpen = boxOpen
        }

    private fun captureButton(name: String, state: SyncIndicatorState, dark: Boolean, isTablet: Boolean, boxOpen: Boolean = false) {
        val controller = controllerWith(state, boxOpen)
        render(dark, isTablet, OfflineStripPhase.HIDDEN, controller) {
            StripSampleScreenContent(StripSampleScreen.BERANDA, isTablet)
        }
        composeRule.waitForIdle()
        if (boxOpen) {
            captureScreenRoboImage(file = output(name), roborazziOptions = options)
        } else {
            composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
        }
    }

    private val syncing = SyncIndicatorState(mode = SyncButtonMode.SYNCING, total = 5, unsent = 3, progress = 0.4f)
    private val done = SyncIndicatorState(mode = SyncButtonMode.DONE, total = 5, unsent = 0, progress = 1f)
    private val failed = SyncIndicatorState(
        mode = SyncButtonMode.FAILED,
        total = 4,
        unsent = 3,
        progress = 0.25f,
        autoRetrying = true,
        canRetry = true,
        conflict = 1,
    )

    // Strip di Beranda.
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun stripOfflinePhoneLight() = captureStrip("status_strip_offline_hp_terang", StripSampleScreen.BERANDA, OfflineStripPhase.OFFLINE, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun stripOfflinePhoneDark() = captureStrip("status_strip_offline_hp_gelap", StripSampleScreen.BERANDA, OfflineStripPhase.OFFLINE, true, false)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun stripOnlinePhoneLight() = captureStrip("status_strip_online_hp_terang", StripSampleScreen.BERANDA, OfflineStripPhase.ONLINE, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun stripOnlinePhoneDark() = captureStrip("status_strip_online_hp_gelap", StripSampleScreen.BERANDA, OfflineStripPhase.ONLINE, true, false)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun stripOfflineTabletLight() = captureStrip("status_strip_offline_tablet_terang", StripSampleScreen.BERANDA, OfflineStripPhase.OFFLINE, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun stripOfflineTabletDark() = captureStrip("status_strip_offline_tablet_gelap", StripSampleScreen.BERANDA, OfflineStripPhase.OFFLINE, true, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun stripOnlineTabletLight() = captureStrip("status_strip_online_tablet_terang", StripSampleScreen.BERANDA, OfflineStripPhase.ONLINE, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun stripOnlineTabletDark() = captureStrip("status_strip_online_tablet_gelap", StripSampleScreen.BERANDA, OfflineStripPhase.ONLINE, true, true)

    // Strip Offline di POS kasir dan Transaksi.
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun stripOfflinePosPhoneLight() = captureStrip("status_strip_offline_pos_hp_terang", StripSampleScreen.POS, OfflineStripPhase.OFFLINE, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun stripOfflinePosPhoneDark() = captureStrip("status_strip_offline_pos_hp_gelap", StripSampleScreen.POS, OfflineStripPhase.OFFLINE, true, false)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun stripOfflinePosTabletLight() = captureStrip("status_strip_offline_pos_tablet_terang", StripSampleScreen.POS, OfflineStripPhase.OFFLINE, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun stripOfflinePosTabletDark() = captureStrip("status_strip_offline_pos_tablet_gelap", StripSampleScreen.POS, OfflineStripPhase.OFFLINE, true, true)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun stripOfflineTransaksiPhoneLight() = captureStrip("status_strip_offline_transaksi_hp_terang", StripSampleScreen.TRANSAKSI, OfflineStripPhase.OFFLINE, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun stripOfflineTransaksiPhoneDark() = captureStrip("status_strip_offline_transaksi_hp_gelap", StripSampleScreen.TRANSAKSI, OfflineStripPhase.OFFLINE, true, false)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun stripOfflineTransaksiTabletLight() = captureStrip("status_strip_offline_transaksi_tablet_terang", StripSampleScreen.TRANSAKSI, OfflineStripPhase.OFFLINE, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun stripOfflineTransaksiTabletDark() = captureStrip("status_strip_offline_transaksi_tablet_gelap", StripSampleScreen.TRANSAKSI, OfflineStripPhase.OFFLINE, true, true)

    // Tiga keadaan tombol bundar sinkron.
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun buttonSyncingPhoneLight() = captureButton("status_tombol_menyinkronkan_hp_terang", syncing, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun buttonSyncingPhoneDark() = captureButton("status_tombol_menyinkronkan_hp_gelap", syncing, true, false)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun buttonDonePhoneLight() = captureButton("status_tombol_selesai_hp_terang", done, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun buttonDonePhoneDark() = captureButton("status_tombol_selesai_hp_gelap", done, true, false)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun buttonFailedPhoneLight() = captureButton("status_tombol_gagal_hp_terang", failed, false, false)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun buttonFailedPhoneDark() = captureButton("status_tombol_gagal_hp_gelap", failed, true, false)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun buttonSyncingTabletLight() = captureButton("status_tombol_menyinkronkan_tablet_terang", syncing, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun buttonSyncingTabletDark() = captureButton("status_tombol_menyinkronkan_tablet_gelap", syncing, true, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun buttonDoneTabletLight() = captureButton("status_tombol_selesai_tablet_terang", done, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun buttonDoneTabletDark() = captureButton("status_tombol_selesai_tablet_gelap", done, true, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun buttonFailedTabletLight() = captureButton("status_tombol_gagal_tablet_terang", failed, false, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi")
    fun buttonFailedTabletDark() = captureButton("status_tombol_gagal_tablet_gelap", failed, true, true)

    // Kotak info.
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun boxFailedPhoneLight() = captureButton("status_kotak_gagal_hp_terang", failed, false, false, boxOpen = true)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun boxFailedPhoneDark() = captureButton("status_kotak_gagal_hp_gelap", failed, true, false, boxOpen = true)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun boxSyncingPhoneLight() = captureButton("status_kotak_menyinkronkan_hp_terang", syncing, false, false, boxOpen = true)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun boxSyncingPhoneDark() = captureButton("status_kotak_menyinkronkan_hp_gelap", syncing, true, false, boxOpen = true)

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun boxFailedTabletLight() = captureButton("status_kotak_gagal_tablet_terang", failed, false, true, boxOpen = true)
}
