package id.dagara.app.ui.settings.pages

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.settings.DeviceSettingsUiState
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Mencari printer tidak pernah diam: setiap penghalang punya pesan dan tombol jalan keluarnya. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PencarianBluetoothTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var state by mutableStateOf(DeviceSettingsUiState(isLoaded = true))
    private var pencarian = 0
    private var permintaanIzin = 0

    /** Dialog izin Android yang selalu ditolak. */
    private val izinDitolak = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                permintaanIzin++
                dispatchResult(requestCode, false)
            }
        }
    }

    @Before
    fun tampilkan() {
        val actions = DeviceSettingsActions({}, {}, {}, {}, { pencarian++ }, {}, {}, {}, {}, { _, _, _ -> }, {})
        rule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors, LocalActivityResultRegistryOwner provides izinDitolak) {
                SettingsPageFrame("Perangkat & printer", null, LightDagaraColors, {}) { isTablet ->
                    DeviceSettingsContent(state, actions, isOwner = false, canUseBiometric = false, isTablet = isTablet, colors = LightDagaraColors)
                }
            }
        }
    }

    @Test
    fun `izin yang bisa ditanyakan lagi meminta ulang, yang ditolak seterusnya menunjukkan langkahnya`() {
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT, true)
        cari()
        pesan(BluetoothObstacle.DENIED)
        potret("izin_ditolak")

        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT, false)
        ketuk("settings-bluetooth-solve")
        assertEquals(2, permintaanIzin)
        pesan(BluetoothObstacle.DENIED_FOREVER)
        potret("izin_ditolak_seterusnya")

        ketuk("settings-bluetooth-solve")
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", shadowOf(rule.activity).nextStartedActivity.action)
        assertEquals(0, pencarian)
    }

    @Test
    fun `sepulang dari pengaturan HP dengan izin baru, printer langsung dicari`() {
        cari()
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(true)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()

        assertEquals(1, pencarian)
        rule.onNodeWithTag("settings-bluetooth-obstacle").assertDoesNotExist()
    }

    @Test
    fun `Bluetooth mati diberitahukan, dan tanpa printer ditunjukkan cara memasangkannya`() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(false)
        cari()
        pesan(BluetoothObstacle.BLUETOOTH_OFF)
        assertEquals(0, pencarian)

        shadowOf(adapter).setEnabled(true)
        cari()
        assertEquals(1, pencarian)
        rule.onNodeWithTag("settings-no-printer").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cari lagi").assertIsDisplayed()
        potret("tanpa_printer")
    }

    private fun cari() = ketuk("settings-scan-printers")

    private fun ketuk(tag: String) {
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun pesan(obstacle: BluetoothObstacle) {
        rule.onNodeWithText(obstacle.message).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(obstacle.actionLabel).assertIsDisplayed()
    }

    private fun potret(nama: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage(
        file = File("build/roborazzi/printer_$nama.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )
}
