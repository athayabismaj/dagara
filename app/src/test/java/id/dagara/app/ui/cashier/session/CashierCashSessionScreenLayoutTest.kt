package id.dagara.app.ui.cashier.session

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.ui.cash.CashMovementItem
import id.dagara.app.ui.cash.CashReconciliationUiState
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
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
class CashierCashSessionScreenLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneOpenShiftRendersCleanPresetsAndSubmits() {
        val cashChanges = mutableListOf<String>()
        var openCalls = 0
        val state = CashReconciliationUiState(
            openingCashInput = "200000",
            canOpenCashSession = true,
        )

        composeRule.setContent {
            DagaraTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.CashSession,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onLogout = {},
                    showHeader = false,
                ) { contentModifier ->
                    CashierCashSessionScreen(
                        modifier = contentModifier,
                        cashierName = "Andi",
                        uiState = state,
                        onOpeningCashChanged = { cashChanges.add(it) },
                        onOpenSession = { openCalls++ },
                        onClosingCashChanged = {},
                        onClosingNotesChanged = {},
                        onCloseSession = {},
                        onShowExpenseDialog = {},
                        onTransactionHistoryClick = {},
                    )
                }
            }
        }

        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_kas_buka_shift_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )

        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat").assertIsDisplayed()
        composeRule.onNodeWithText("Piutang").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithText("Menu").assertIsDisplayed()

        composeRule.onNodeWithText("Kas Shift").assertIsDisplayed()
        composeRule.onNodeWithText("Shift belum dibuka").assertIsDisplayed()
        composeRule.onNodeWithText("Buka Shift Kasir").assertIsDisplayed()
        composeRule.onNodeWithText("Modal awal di laci kasir").assertIsDisplayed()
        composeRule.onNodeWithText("Online").assertDoesNotExist()

        composeRule.onNodeWithText("Rp 300 rb").performClick()
        assertEquals(listOf("300000"), cashChanges)

        composeRule.onNodeWithTag("open-shift-submit-btn").performClick()
        assertEquals(1, openCalls)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneActiveShiftAvoidsDuplicateUiTriggersActionsAndSheet() {
        var expenseCalls = 0
        var printCalls = 0
        var historyCalls = 0
        val state = activeShiftSampleState()

        composeRule.setContent {
            DagaraTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.CashSession,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onLogout = {},
                    showHeader = false,
                ) { contentModifier ->
                    CashierCashSessionScreen(
                        modifier = contentModifier,
                        cashierName = "Andi",
                        uiState = state,
                        onOpeningCashChanged = {},
                        onOpenSession = {},
                        onClosingCashChanged = {},
                        onClosingNotesChanged = {},
                        onCloseSession = {},
                        onShowExpenseDialog = { expenseCalls++ },
                        onTransactionHistoryClick = { historyCalls++ },
                        onPrintShiftSummary = { printCalls++ },
                    )
                }
            }
        }

        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_kas_active_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )

        composeRule.onNodeWithTag("cashier-bottom-nav").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat").assertIsDisplayed()
        composeRule.onNodeWithText("Piutang").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithText("Menu").assertIsDisplayed()

        composeRule.onNodeWithText("Kas Shift").assertIsDisplayed()
        composeRule.onNodeWithText("Estimasi kas di laci").assertIsDisplayed()
        composeRule.onNodeWithText("Omzet shift").assertIsDisplayed()
        composeRule.onNodeWithText("Aktivitas kas shift ini").assertIsDisplayed()
        composeRule.onNodeWithText("Buka Riwayat Transaksi Shift").assertIsDisplayed()
        composeRule.onNodeWithText("Kas Masuk").assertIsDisplayed()
        composeRule.onNodeWithText("Kas Keluar").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi shift ini").assertDoesNotExist()
        composeRule.onNodeWithText("#TRX-0012").assertDoesNotExist()
        composeRule.onNodeWithText("Online").assertDoesNotExist()

        composeRule.onNodeWithTag("kas-expense-btn").performClick()
        assertEquals(1, expenseCalls)

        composeRule.onNodeWithTag("kas-print-slip-btn").performClick()
        assertEquals(1, printCalls)

        composeRule.onNodeWithTag("kas-view-all-history").performClick()
        assertEquals(1, historyCalls)

        composeRule.onNodeWithTag("kas-privacy-toggle").performClick()
        composeRule.onNodeWithTag("kas-open-breakdown-btn").performClick()
        composeRule.onNodeWithText("Rincian Shift & Arus Kas").assertIsDisplayed()
        composeRule.onNodeWithText("Tutup").performClick()

        composeRule.onNodeWithTag("kas-close-shift-btn").performClick()
        composeRule.onNodeWithText("Rekonsiliasi & Tutup Shift").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletActiveShiftShowsTwoColumnWorkspaceWithInlineBreakdown() {
        var historyCalls = 0
        val state = activeShiftSampleState()

        composeRule.setContent {
            DagaraTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.CashSession,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onLogout = {},
                    showHeader = false,
                ) { contentModifier ->
                    CashierCashSessionScreen(
                        modifier = contentModifier,
                        cashierName = "Andi",
                        uiState = state,
                        onOpeningCashChanged = {},
                        onOpenSession = {},
                        onClosingCashChanged = {},
                        onClosingNotesChanged = {},
                        onCloseSession = {},
                        onShowExpenseDialog = {},
                        onTransactionHistoryClick = { historyCalls++ },
                    )
                }
            }
        }

        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/cashier_kas_active_tablet.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )

        composeRule.onNodeWithTag("cashier-tablet-nav-rail").assertIsDisplayed()
        composeRule.onNodeWithText("POS").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat").assertIsDisplayed()
        composeRule.onNodeWithText("Piutang").assertIsDisplayed()
        composeRule.onNodeWithText("Kas").assertIsDisplayed()
        composeRule.onNodeWithText("Menu").assertIsDisplayed()
        composeRule.onNodeWithText("Terminal Kasir").assertDoesNotExist()

        composeRule.onNodeWithText("Kas Shift").assertIsDisplayed()
        composeRule.onNodeWithText("Metode pembayaran").assertIsDisplayed()
        composeRule.onNodeWithText("Arus kas laci").assertIsDisplayed()
        composeRule.onNodeWithText("Aktivitas kas shift ini").assertIsDisplayed()
        composeRule.onNodeWithText("Buka Riwayat Transaksi Shift").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi shift ini").assertDoesNotExist()
        composeRule.onNodeWithText("#TRX-0012").assertDoesNotExist()
        composeRule.onNodeWithTag("kas-open-breakdown-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Total omzet penjualan").assertDoesNotExist()

        composeRule.onNodeWithTag("kas-view-all-history").performClick()
        assertEquals(1, historyCalls)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneActiveShiftEmptyMovementsShowsCalmEmptyStateAndHistoryLink() {
        var historyCalls = 0
        val emptyMovementsState = activeShiftSampleState().copy(
            cashMovements = emptyList(),
            totalCashIn = BigDecimal.ZERO,
            totalCashOut = BigDecimal.ZERO,
        )

        composeRule.setContent {
            DagaraTheme {
                CashierDashboardShell(
                    userName = "Andi",
                    role = "kasir",
                    activeDestination = CashierDestination.CashSession,
                    onDashboardClick = {},
                    onPosClick = {},
                    onCashSessionClick = {},
                    onTransactionHistoryClick = {},
                    onLogout = {},
                    showHeader = false,
                ) { contentModifier ->
                    CashierCashSessionScreen(
                        modifier = contentModifier,
                        cashierName = "Andi",
                        uiState = emptyMovementsState,
                        onOpeningCashChanged = {},
                        onOpenSession = {},
                        onClosingCashChanged = {},
                        onClosingNotesChanged = {},
                        onCloseSession = {},
                        onShowExpenseDialog = {},
                        onTransactionHistoryClick = { historyCalls++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Aktivitas kas shift ini").assertIsDisplayed()
        composeRule.onNodeWithText("Belum ada kas masuk atau kas keluar").assertIsDisplayed()
        composeRule.onNodeWithText("Buka Riwayat Transaksi Shift").assertIsDisplayed()
        composeRule.onNodeWithTag("kas-view-all-history").performClick()
        assertEquals(1, historyCalls)
    }

    private fun activeShiftSampleState(): CashReconciliationUiState {
        val session = CashSession(
            id = "ses-1",
            userId = "kasir-1",
            userName = "Andi",
            openedAt = "2026-12-07T08:00:00+07:00",
            closedAt = null,
            openingCash = BigDecimal("200000"),
            closingCash = null,
            systemCash = BigDecimal("397000"),
            difference = null,
            totalExpenses = BigDecimal("15000"),
            totalCashIn = BigDecimal("50000"),
            notes = null,
            status = "OPEN",
            totalCashSales = BigDecimal("162000"),
            transactionCount = 2,
            totalSales = BigDecimal("407000"),
            netCashSales = BigDecimal("162000"),
            totalNonCashSales = BigDecimal("245000"),
        )
        val transactions = listOf(
            CashTransaction(
                id = "tx-1",
                receiptId = "TRX-0012",
                sessionId = "ses-1",
                customerId = null,
                customerName = "Pelanggan Umum",
                paymentMethods = listOf("TUNAI"),
                type = "SALE",
                status = "COMPLETED",
                total = BigDecimal("162000"),
                paidAmount = BigDecimal("200000"),
                createdAt = "2026-12-07T09:15:00+07:00",
            ),
            CashTransaction(
                id = "tx-2",
                receiptId = "TRX-0011",
                sessionId = "ses-1",
                customerId = "cust-1",
                customerName = "Pak Budi Kontraktor",
                paymentMethods = listOf("QRIS"),
                type = "SALE",
                status = "COMPLETED",
                total = BigDecimal("245000"),
                paidAmount = BigDecimal("245000"),
                createdAt = "2026-12-07T08:42:00+07:00",
            ),
        )
        val movements = listOf(
            CashMovementItem(
                id = "mov-1",
                title = "Tambah Modal Kembalian",
                categoryLabel = "Kembalian",
                isCashIn = true,
                amount = BigDecimal("50000"),
                createdAt = "2026-12-07T08:20:00+07:00",
            ),
            CashMovementItem(
                id = "mov-2",
                title = "Bensin Armada",
                categoryLabel = "Operasional",
                isCashIn = false,
                amount = BigDecimal("15000"),
                createdAt = "2026-12-07T09:05:00+07:00",
            ),
        )
        return CashReconciliationUiState(
            activeSession = session,
            transactions = transactions,
            cashMovements = movements,
            total = 2,
            totalCashIn = BigDecimal("50000"),
            totalCashOut = BigDecimal("15000"),
        )
    }
}
