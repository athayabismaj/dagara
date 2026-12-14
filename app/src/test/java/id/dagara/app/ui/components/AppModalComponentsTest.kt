package id.dagara.app.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.theme.TbterminalappTheme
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
class AppModalComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun sheetModalOnPhoneCapsHeightAtTwoThirdsHasMinTouchTargetsAndDismissesOnScrim() {
        var dismissed = 0
        var primaryClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                AppSheetModal(
                    title = "Judul modal",
                    subtitle = "Subjudul informasi",
                    onDismiss = { dismissed++ },
                    maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
                    sheetTestTag = "test-sheet",
                    scrimTestTag = "test-scrim",
                    closeTestTag = "test-close",
                    footer = { isTablet ->
                        AppSheetFooter(
                            isTablet = isTablet,
                            primaryText = "Simpan",
                            onPrimaryClick = { primaryClicks++ },
                            secondaryText = "Batal",
                            onSecondaryClick = { dismissed++ },
                            primaryTestTag = "test-primary",
                            secondaryTestTag = "test-secondary"
                        )
                    }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        repeat(24) { idx ->
                            Text("Baris konten $idx")
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("test-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Judul modal").assertIsDisplayed()

        val sheetBounds = composeRule.onNodeWithTag("test-sheet").getBoundsInRoot()
        val sheetHeight = sheetBounds.bottom - sheetBounds.top
        val maxAllowedHeight = 915.dp * OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION + 2.dp
        assertTrue(
            "Expected compact phone sheet height ($sheetHeight) <= $maxAllowedHeight",
            sheetHeight <= maxAllowedHeight
        )

        val closeBounds = composeRule.onNodeWithTag("test-close").getBoundsInRoot()
        assertTrue(
            "Expected close target >= 48.dp, got ${closeBounds.right - closeBounds.left}x${closeBounds.bottom - closeBounds.top}",
            (closeBounds.right - closeBounds.left) >= 47.dp && (closeBounds.bottom - closeBounds.top) >= 47.dp
        )

        val primaryBounds = composeRule.onNodeWithTag("test-primary").getBoundsInRoot()
        assertTrue(
            "Expected footer primary button height >= 52.dp, got ${primaryBounds.bottom - primaryBounds.top}",
            (primaryBounds.bottom - primaryBounds.top) >= 51.dp
        )

        composeRule.onNodeWithTag("test-primary").performClick()
        assertTrue("Expected primary click to increment", primaryClicks == 1)

        composeRule.onNodeWithTag("test-scrim").performTouchInput { click(Offset(centerX, 24f)) }
        assertTrue("Expected scrim click to dismiss", dismissed == 1)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun sheetModalOnTabletUsesCentered560DpDialog() {
        composeRule.setContent {
            TbterminalappTheme {
                AppSheetModal(
                    title = "Modal tablet",
                    onDismiss = {},
                    sheetTestTag = "tablet-sheet"
                ) {
                    Text("Konten tablet")
                }
            }
        }

        val sheetBounds = composeRule.onNodeWithTag("tablet-sheet").getBoundsInRoot()
        val sheetWidth = sheetBounds.right - sheetBounds.left
        assertTrue(
            "Expected tablet dialog width near 560.dp, got $sheetWidth",
            sheetWidth in 556.dp..564.dp
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun alertDialogCapsWidthAndFiresConfirmAndDismissCallbacks() {
        var confirmed = 0
        var dismissed = 0

        composeRule.setContent {
            TbterminalappTheme {
                AppAlertDialog(
                    title = "Hapus item?",
                    message = "Item yang dihapus tidak dapat dikembalikan.",
                    confirmText = "Hapus",
                    onConfirm = { confirmed++ },
                    dismissText = "Batal",
                    onDismiss = { dismissed++ },
                    isDestructive = true,
                    dialogTestTag = "test-alert",
                    confirmTestTag = "test-alert-confirm",
                    dismissTestTag = "test-alert-dismiss"
                )
            }
        }

        val dialogBounds = composeRule.onNodeWithTag("test-alert").getBoundsInRoot()
        val dialogWidth = dialogBounds.right - dialogBounds.left
        assertTrue(
            "Expected alert dialog width <= 420.dp, got $dialogWidth",
            dialogWidth <= 420.dp
        )

        val confirmBounds = composeRule.onNodeWithTag("test-alert-confirm").getBoundsInRoot()
        val dismissBounds = composeRule.onNodeWithTag("test-alert-dismiss").getBoundsInRoot()
        assertTrue(
            "Expected alert confirm button height >= 48.dp, got ${confirmBounds.bottom - confirmBounds.top}",
            (confirmBounds.bottom - confirmBounds.top) >= 47.dp
        )
        assertTrue(
            "Expected alert dismiss button height >= 48.dp, got ${dismissBounds.bottom - dismissBounds.top}",
            (dismissBounds.bottom - dismissBounds.top) >= 47.dp
        )

        composeRule.onNodeWithTag("test-alert-confirm").performClick()
        composeRule.onNodeWithTag("test-alert-dismiss").performClick()
        assertTrue("Expected confirm=1 and dismiss=1", confirmed == 1 && dismissed == 1)
    }
}
