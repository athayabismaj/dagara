package com.tbterminal.app.ui.cashier.session

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.ui.cash.CashReconciliationUiState
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class CashierCloseShiftModalResetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun closeShiftModal_doesNotReappearWhenNewShiftOpens() {
        val openSession = CashSession(
            id = "LOCAL-1",
            userId = "0195b8f0-0000-7000-8000-000000000001",
            userName = "Budi Kasir",
            openedAt = "2026-12-13T08:00:00+07:00",
            closedAt = null,
            openingCash = BigDecimal("200000"),
            closingCash = null,
            systemCash = BigDecimal("200000"),
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN",
            sessionNumber = "SHF-13122026-01-01",
        )
        var uiState by mutableStateOf(
            CashReconciliationUiState(
                activeSession = openSession,
                canOpenCashSession = true,
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                CashierCashSessionScreen(
                    cashierName = "Budi Kasir",
                    uiState = uiState,
                    onOpeningCashChanged = {},
                    onOpenSession = {},
                    onClosingCashChanged = {},
                    onClosingNotesChanged = {},
                    onCloseSession = {},
                    onShowExpenseDialog = {},
                    onTransactionHistoryClick = {},
                )
            }
        }

        // Open "Tutup Shift" modal while shift 1 is open
        composeRule.onNodeWithTag("kas-close-shift-btn").performClick()
        composeRule.onNodeWithText("Rekonsiliasi & Tutup Shift").assertIsDisplayed()

        // Shift 1 is closed
        uiState = uiState.copy(
            activeSession = openSession.copy(status = "CLOSED"),
            lastClosedSession = openSession.copy(status = "CLOSED"),
            closeSessionSuccessEventId = 1L,
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rekonsiliasi & Tutup Shift").assertDoesNotExist()

        // New shift 2 is opened -> modal must NOT reappear
        uiState = uiState.copy(
            activeSession = openSession.copy(id = "LOCAL-2", sessionNumber = "SHF-13122026-01-02"),
            lastClosedSession = null,
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rekonsiliasi & Tutup Shift").assertDoesNotExist()
    }
}
