package id.dagara.app.ui.dashboard

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.theme.TbterminalappTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class BackofficeAccountBottomSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun phoneRendersIndustryBottomSheetWithInteractiveHeaderAndPrinterStatus() {
        composeRule.setContent {
            TbterminalappTheme {
                BackofficeAccountPopoverOverlay(
                    userName = "H. Barokah",
                    role = "OWNER",
                    offlineStatus = OfflineStatus(
                        isInternetOnline = true,
                        backendStatus = BackendStatus.CONNECTED
                    ),
                    devicePreferences = DevicePreferences(
                        paperSize = "80mm",
                        printerBluetoothName = "Epson TM-T82",
                        printerBluetoothAddress = "00:11:22:33:44:55"
                    ),
                    onDismiss = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onSyncCenterClick = {},
                    onStoreSettingsClick = {},
                    onDeviceSettingsClick = {},
                    onReceiptSettingsClick = {},
                    onRequestLogout = {}
                )
            }
        }

        val sheetNode = composeRule.onNodeWithTag("backoffice-account-bottom-sheet")
        sheetNode.assertIsDisplayed()
        composeRule.onNodeWithTag("account-sheet-handle").assertIsDisplayed()

        val scrimBounds = composeRule.onNodeWithTag("account-popover-scrim").getBoundsInRoot()
        val sheetBounds = sheetNode.getBoundsInRoot()
        assertTrue("Expected full-width bottom sheet left=0 (${sheetBounds.left})", sheetBounds.left <= 1.dp)
        assertTrue(
            "Expected full-width bottom sheet right=${scrimBounds.right} (${sheetBounds.right})",
            abs(sheetBounds.right.value - scrimBounds.right.value) <= 2f
        )
        assertTrue(
            "Expected bottom-anchored sheet bottom=${scrimBounds.bottom} (${sheetBounds.bottom})",
            abs(sheetBounds.bottom.value - scrimBounds.bottom.value) <= 2f
        )

        // Header itself acts as the Profile trigger, omitting redundant row
        composeRule.onNodeWithTag("account-row-profile").assertIsDisplayed()
        composeRule.onNodeWithText("H. Barokah").assertIsDisplayed()
        composeRule.onNodeWithText("Pemilik · Lihat profil").assertIsDisplayed()
        composeRule.onNodeWithTag("account-popover-sync-dot", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Profil saya").assertDoesNotExist()

        // Concise direct store/print actions + single-word printer readiness indicator
        composeRule.onNodeWithTag("account-row-store-settings").assertIsDisplayed()
        composeRule.onNodeWithText("Identitas toko").assertIsDisplayed()
        composeRule.onNodeWithTag("account-row-device-settings").assertIsDisplayed()
        composeRule.onNodeWithText("Perangkat & printer").assertIsDisplayed()
        composeRule.onNodeWithText("Siap").assertIsDisplayed()
        composeRule.onNodeWithTag("account-row-receipt-settings").assertIsDisplayed()
        composeRule.onNodeWithText("Tampilan struk").assertIsDisplayed()
        composeRule.onNodeWithTag("account-sheet-logout-btn").assertIsDisplayed()
        composeRule.onNodeWithText("Keluar dari akun").assertIsDisplayed()

        // No wrapper menus or verbose subtitles
        composeRule.onNodeWithTag("account-row-settings").assertDoesNotExist()
        composeRule.onNodeWithTag("account-row-sync-data").assertDoesNotExist()
        composeRule.onNodeWithText("Pengaturan").assertDoesNotExist()
        composeRule.onNodeWithText("Detail akun, PIN, dan kata sandi").assertDoesNotExist()

        val minTouchHeight = 48.dp
        listOf(
            "account-row-profile",
            "account-row-store-settings",
            "account-row-device-settings",
            "account-row-receipt-settings",
            "account-sheet-logout-btn"
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).getBoundsInRoot()
            assertTrue(
                "Touch target $tag height ${bounds.bottom - bounds.top} < $minTouchHeight",
                (bounds.bottom - bounds.top) >= minTouchHeight - 0.5.dp
            )
        }
    }

    @Test
    fun clickingHeaderAndDirectMenusInvokesSeparateDestinationsAndDismisses() {
        var dismissedCount = 0
        var profileClicks = 0
        var storeClicks = 0
        var deviceClicks = 0
        var receiptClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                BackofficeAccountPopoverOverlay(
                    userName = "Pemilik Toko",
                    role = "OWNER",
                    offlineStatus = OfflineStatus(),
                    devicePreferences = DevicePreferences(),
                    onDismiss = { dismissedCount++ },
                    onProfileClick = { profileClicks++ },
                    onSettingsClick = {},
                    onStoreSettingsClick = { storeClicks++ },
                    onDeviceSettingsClick = { deviceClicks++ },
                    onReceiptSettingsClick = { receiptClicks++ },
                    onRequestLogout = {}
                )
            }
        }

        composeRule.onNodeWithTag("account-row-profile").performClick()
        composeRule.onNodeWithTag("account-row-store-settings").performClick()
        composeRule.onNodeWithTag("account-row-device-settings").performClick()
        composeRule.onNodeWithTag("account-row-receipt-settings").performClick()

        assertEquals(1, profileClicks)
        assertEquals(1, storeClicks)
        assertEquals(1, deviceClicks)
        assertEquals(1, receiptClicks)
        assertEquals(4, dismissedCount)
    }

    @Test
    fun scrimTapDismissesMenu() {
        var dismissed = false
        composeRule.setContent {
            TbterminalappTheme {
                BackofficeAccountPopoverOverlay(
                    userName = "Pemilik Toko",
                    role = "OWNER",
                    offlineStatus = OfflineStatus(),
                    devicePreferences = DevicePreferences(),
                    onDismiss = { dismissed = true },
                    onProfileClick = {},
                    onSettingsClick = {},
                    onStoreSettingsClick = {},
                    onDeviceSettingsClick = {},
                    onReceiptSettingsClick = {},
                    onRequestLogout = {}
                )
            }
        }

        composeRule.onNodeWithTag("account-popover-scrim").performTouchInput {
            click(Offset(centerX, top + 24f))
        }
        assertTrue(dismissed)
    }

    @Test
    fun offlinePendingShowsSingleLineSyncPillUnconfiguredPrinterTagAndLogoutWarning() {
        var syncClicks = 0
        var logoutClicks = 0
        var dismissClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                BackofficeAccountBottomSheet(
                    userName = "Pemilik Toko",
                    role = "OWNER",
                    offlineStatus = OfflineStatus(
                        isInternetOnline = false,
                        backendStatus = BackendStatus.UNREACHABLE,
                        pendingSyncCount = 7
                    ),
                    devicePreferences = DevicePreferences(paperSize = "58mm"),
                    onDismiss = { dismissClicks++ },
                    onProfileClick = {},
                    onSettingsClick = {},
                    onSyncCenterClick = { syncClicks++ },
                    onStoreSettingsClick = {},
                    onDeviceSettingsClick = {},
                    onReceiptSettingsClick = {},
                    onLogout = { logoutClicks++ }
                )
            }
        }

        composeRule.onNodeWithTag("account-row-sync-data").assertIsDisplayed()
        composeRule.onNodeWithText("Offline · 7 antrean").assertIsDisplayed()
        composeRule.onNodeWithText("Atur").assertIsDisplayed()
        composeRule.onNodeWithTag("account-sheet-logout-btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-logout-dialog").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Ada 7 data belum tersinkron ke server. Data tetap aman di perangkat ini."
        ).assertIsDisplayed()

        composeRule.onNodeWithTag("account-confirm-logout").performClick()
        assertEquals(1, logoutClicks)
        assertEquals(1, dismissClicks)
        assertEquals(0, syncClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun tabletRendersSlimFloatingPopoverRightAlignedBelowHeroAvatar() {
        composeRule.setContent {
            TbterminalappTheme {
                val tabletAnchor = with(composeRule.density) {
                    IntRect(
                        left = 452.dp.roundToPx(),
                        top = 48.dp.roundToPx(),
                        right = 492.dp.roundToPx(),
                        bottom = 88.dp.roundToPx()
                    )
                }
                BackofficeAccountPopoverOverlay(
                    userName = "H. Barokah",
                    role = "OWNER",
                    offlineStatus = OfflineStatus(),
                    devicePreferences = DevicePreferences(),
                    onDismiss = {},
                    onProfileClick = {},
                    onSettingsClick = {},
                    onStoreSettingsClick = {},
                    onDeviceSettingsClick = {},
                    onReceiptSettingsClick = {},
                    onRequestLogout = {},
                    anchorBounds = tabletAnchor
                )
            }
        }

        composeRule.onNodeWithTag("account-sheet-handle").assertDoesNotExist()
        val cardBounds = composeRule.onNodeWithTag("backoffice-account-bottom-sheet").getBoundsInRoot()
        assertTrue(
            "Expected tablet popover right (${cardBounds.right}) aligned with left-panel hero avatar right (492.dp)",
            abs(cardBounds.right.value - 492f) <= 2f
        )
        assertTrue(
            "Expected tablet popover left (${cardBounds.left}) clear of 88.dp nav rail",
            cardBounds.left > 88.dp
        )
        assertTrue(
            "Expected tablet popover top (${cardBounds.top}) 8.dp below avatar bottom (96.dp)",
            abs(cardBounds.top.value - 96f) <= 2f
        )
        assertTrue(
            "Expected slim floating card width ~284.dp, got ${cardBounds.right - cardBounds.left}",
            abs((cardBounds.right - cardBounds.left).value - 284f) <= 2f
        )
    }
}
