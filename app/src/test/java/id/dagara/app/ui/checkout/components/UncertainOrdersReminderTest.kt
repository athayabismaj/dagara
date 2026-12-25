package id.dagara.app.ui.checkout.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.ui.cash.CashReconciliationUiState
import id.dagara.app.ui.cashier.session.components.ShiftClosureBottomSheetModal
import id.dagara.app.ui.checkout.openShift
import id.dagara.app.ui.dashboard.cashier.CashierLogoutConfirmDialog
import id.dagara.app.ui.settings.ProfileLogoutConfirmDialog
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class UncertainOrdersReminderTest {
    @get:Rule val composeRule = createComposeRule()

    private var checked = 0
    private var left = 0

    private fun show(count: Int, content: @Composable () -> Unit) = composeRule.setContent {
        DagaraTheme {
            CompositionLocalProvider(LocalUncertainOrders provides UncertainOrders(count) { checked++ }, content = content)
        }
    }

    private fun assertOffersCheck() {
        composeRule.onNodeWithText(uncertainOrdersReminderText(2)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("uncertain-orders-check").performScrollTo().performClick()
        assertEquals(listOf(1, 1), listOf(checked, left))
    }

    @Composable private fun CloseShift() = ShiftClosureBottomSheetModal(
        onDismiss = { left++ }, uiState = CashReconciliationUiState(activeSession = openShift()),
        cashAmount = "", notes = "", onCashChange = {}, onNotesChange = {}, onSubmit = {}, isSubmitting = false,
    )

    @Test fun `tutup shift mengingatkan dan menawarkan pemeriksaan`() {
        show(2) { CloseShift() }
        assertOffersCheck()
    }

    @Test fun `tutup shift tanpa pesanan belum pasti tidak berubah`() {
        show(0) { CloseShift() }
        composeRule.onNodeWithTag("uncertain-orders-reminder").assertDoesNotExist()
    }

    @Test fun `keluar dari menu kasir mengingatkan dan menawarkan pemeriksaan`() {
        show(2) { CashierLogoutConfirmDialog(false, 0, onDismiss = { left++ }, onConfirmLogout = {}) }
        composeRule.onNodeWithText("Tetap keluar").assertIsDisplayed()
        composeRule.onNodeWithTag("uncertain-orders-check").performClick()
        assertEquals(listOf(1, 1), listOf(checked, left))
    }

    @Test fun `keluar dari profil mengingatkan dan menawarkan pemeriksaan`() {
        show(2) { ProfileLogoutConfirmDialog(isBusy = false, onDismiss = { left++ }, onConfirm = {}, colors = LocalDagaraColors.current) }
        composeRule.onNodeWithText("Tetap keluar").assertIsDisplayed()
        composeRule.onNodeWithTag("uncertain-orders-check").performClick()
        assertEquals(listOf(1, 1), listOf(checked, left))
    }
}
