package id.dagara.app.ui.dashboard

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.dashboard.owner.DashboardScreen
import id.dagara.app.ui.dashboard.owner.LocalOwnerAccountAnchorReporter
import id.dagara.app.ui.dashboard.owner.sampleReferenceDashboardState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
import kotlin.math.roundToInt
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
class BackofficeAccountPopoverScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerAccountPopoverPhoneOnline() {
        renderAnchoredDashboardPopover(
            offlineStatus = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED),
            devicePreferences = DevicePreferences(
                paperSize = "80mm",
                printerBluetoothName = "Epson TM-T82",
                printerBluetoothAddress = "00:11:22:33:44:55"
            )
        )
        val output = File("build/roborazzi/owner_account_popover_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerAccountPopoverTabletOffline() {
        renderAnchoredDashboardPopover(
            offlineStatus = OfflineStatus(
                isInternetOnline = false,
                backendStatus = BackendStatus.UNREACHABLE,
                pendingSyncCount = 5
            ),
            devicePreferences = DevicePreferences(paperSize = "58mm")
        )
        val output = File("build/roborazzi/owner_account_popover_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    private fun renderAnchoredDashboardPopover(
        offlineStatus: OfflineStatus,
        devicePreferences: DevicePreferences
    ) {
        composeRule.setContent {
            var screenAnchor by remember { mutableStateOf<IntRect?>(null) }
            var rootScreenOrigin by remember { mutableStateOf(IntOffset.Zero) }
            val rootView = LocalView.current
            val screenCoords = remember { IntArray(2) }

            val localAnchor = remember(screenAnchor, rootScreenOrigin) {
                screenAnchor?.let { anchor ->
                    IntRect(
                        left = anchor.left - rootScreenOrigin.x,
                        top = anchor.top - rootScreenOrigin.y,
                        right = anchor.right - rootScreenOrigin.x,
                        bottom = anchor.bottom - rootScreenOrigin.y
                    )
                }
            }

            TbterminalappTheme {
                CompositionLocalProvider(
                    LocalOwnerAccountAnchorReporter provides { screenAnchor = it }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                if (!coords.isAttached) return@onGloballyPositioned
                                rootView.getLocationOnScreen(screenCoords)
                                val bounds = coords.boundsInRoot()
                                rootScreenOrigin = IntOffset(
                                    x = screenCoords[0] + bounds.left.roundToInt(),
                                    y = screenCoords[1] + bounds.top.roundToInt()
                                )
                            }
                    ) {
                        DashboardScreen(
                            state = sampleReferenceDashboardState(recentCount = 3),
                            onPeriodChange = { _, _ -> },
                            onToggleHidden = {},
                            onQuickAction = {},
                            onTileClick = {},
                            onSeeAll = {},
                            onNavSelect = {},
                            onProfile = {}
                        )
                        BackofficeAccountPopoverOverlay(
                            userName = "H. Barokah",
                            role = "OWNER",
                            offlineStatus = offlineStatus,
                            devicePreferences = devicePreferences,
                            onDismiss = {},
                            onProfileClick = {},
                            onSettingsClick = {},
                            onSyncCenterClick = {},
                            onStoreSettingsClick = {},
                            onDeviceSettingsClick = {},
                            onReceiptSettingsClick = {},
                            onRequestLogout = {},
                            anchorBounds = localAnchor
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }
}
