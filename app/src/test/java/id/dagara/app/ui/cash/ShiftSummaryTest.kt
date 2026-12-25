package id.dagara.app.ui.cash

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.ui.cashier.session.CashierCashSessionScreen
import id.dagara.app.ui.cashier.session.components.ShiftClosureBottomSheetModal
import id.dagara.app.ui.cashier.session.components.ShiftPaymentBreakdownBottomSheet
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun money(value: Long) = BigDecimal.valueOf(value)

/** Shift 25 nota: ringkasan server lengkap, sementara halaman transaksi hanya memuat 10 nota terakhir. */
private val session = CashSession(
    id = "ses-1", userId = "k1", openedAt = "2026-12-07T08:00:00+07:00", closedAt = null, openingCash = money(200_000),
    closingCash = null, systemCash = money(1_125_000), difference = null, totalExpenses = money(25_000), notes = null, status = "OPEN",
    totalCashSales = money(1_000_000), totalCashOutReversal = money(50_000), transactionCount = 25,
    totalSales = money(2_500_000), totalNonCashSales = money(900_000), netCashSales = money(950_000),
)

private fun sale(id: Int, total: Long, paid: Long = total, status: String = "PAID") = CashTransaction(
    id = "t$id", receiptId = "TRX-$id", sessionId = "ses-1", customerId = null, customerName = null, type = "SALE", status = status,
    total = money(total), paidAmount = money(paid), remainingAmount = money(total - paid), createdAt = "2026-12-07T09:15:00+07:00",
)

private val online = CashReconciliationUiState(activeSession = session, transactions = (1..10).map { sale(it, 10_000) }, total = 25)

class ShiftSummaryTest {
    @Test fun `angka shift memakai ringkasan server, bukan 10 transaksi`() {
        val summary = online.shiftSummary()!!
        assertEquals(listOf(2_500_000L, 950_000L, 900_000L, 650_000L), listOf(summary.omzet, summary.cash, summary.nonCash, summary.unpaid).map { it.toLong() })
        assertEquals(25L, summary.transactionCount)
        assertEquals(1_000_000L to 50_000L, summary.drawerCashSales.toLong() to summary.returnedCash.toLong())
        assertNull(online.shiftDataNote())
    }

    @Test fun `ringkasan yang belum termuat tidak diganti angka dari halaman transaksi`() =
        assertNull(online.copy(activeSession = session.copy(totalSales = null)).shiftSummary())

    @Test fun `offline hanya memakai data di HP ini dan nota batal tidak dihitung`() {
        val offline = CashReconciliationUiState(
            activeSession = session.copy(totalSales = null), isUsingLocalActiveSession = true, localCashSales = money(100_000),
            transactions = listOf(sale(1, 100_000), sale(2, 70_000), sale(3, 50_000, paid = 0), sale(4, 999_000, status = "VOIDED")),
        )
        val summary = offline.shiftSummary()!!
        assertEquals(listOf(220_000L, 100_000L, 70_000L, 50_000L), listOf(summary.omzet, summary.cash, summary.nonCash, summary.unpaid).map { it.toLong() })
        assertEquals(3L, summary.transactionCount)
        assertEquals("Hanya data di HP ini. Penjualan online pada shift ini belum termasuk.", offline.shiftDataNote())
        assertEquals("Hanya data di HP ini, belum masuk server.", offline.copy(activeSession = session.copy(id = "LOCAL-7")).shiftDataNote())
    }

    @Test fun `online menyebut data HP yang belum masuk server`() {
        assertEquals(
            "2 penjualan (Rp 150.000) dan 1 pengeluaran belum masuk server, jadi belum termasuk angka ini.",
            online.copy(unsentShiftData = UnsentShiftData(2, money(150_000), 1)).shiftDataNote(),
        )
        assertEquals(
            "1 pengeluaran belum masuk server, jadi belum termasuk angka ini.",
            online.copy(unsentShiftData = UnsentShiftData(expenseCount = 1)).shiftDataNote(),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1200dp-mdpi")
class ShiftSummaryScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private var retries = 0

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) = composeRule.setContent { DagaraTheme(darkTheme = dark) { content() } }

    @Composable private fun Screen(state: CashReconciliationUiState) = CashierCashSessionScreen(
        uiState = state, onOpeningCashChanged = {}, onOpenSession = {}, onClosingCashChanged = {}, onClosingNotesChanged = {},
        onCloseSession = {}, onShowExpenseDialog = {}, onTransactionHistoryClick = {}, onRetry = { retries++ },
    )

    @Test fun `omzet dan jumlah nota di kepala layar dari server`() {
        show { Screen(online) }
        composeRule.onNodeWithText("Rp 2.500.000").assertIsDisplayed()
        composeRule.onNodeWithText("25 transaksi").assertIsDisplayed()
        composeRule.onNodeWithTag("shift-data-note").assertDoesNotExist()
    }

    @Test fun `rincian memakai tunai, non-tunai, dan belum dibayar`() {
        show(dark = true) { ShiftPaymentBreakdownBottomSheet(online, onDismiss = {}) }
        listOf("Tunai" to "Rp 950.000", "Non-tunai" to "Rp 900.000", "Belum dibayar" to "Rp 650.000", "Penjualan tunai" to "+Rp 1.000.000", "Uang dikembalikan" to "-Rp 50.000")
            .forEach { (label, value) ->
                composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
                composeRule.onNodeWithText(value).performScrollTo().assertIsDisplayed()
            }
        composeRule.onNodeWithText("QRIS dan transfer").assertExists()
        composeRule.onNodeWithText("Transfer Bank").assertDoesNotExist()
    }

    @Test fun `ringkasan gagal termuat bisa dicoba lagi`() {
        show { Screen(online.copy(activeSession = session.copy(totalSales = null))) }
        composeRule.onNodeWithText("Belum termuat").assertIsDisplayed()
        composeRule.onNodeWithText("Ringkasan belum termuat.").assertIsDisplayed()
        composeRule.onNodeWithTag("shift-summary-retry").performClick()
        assertEquals(1, retries)
    }

    @Test fun `data yang belum masuk server disebut di layar dan form tutup shift`() {
        val state = online.copy(unsentShiftData = UnsentShiftData(2, money(150_000), 1))
        show { Screen(state) }
        composeRule.onNodeWithText(state.shiftDataNote()!!).assertIsDisplayed()
        composeRule.onNodeWithTag("kas-close-shift-btn").performClick()
        composeRule.onAllNodes(androidx.compose.ui.test.hasText(state.shiftDataNote()!!)).fetchSemanticsNodes().let { assertEquals(2, it.size) }
    }

    @Test fun `form tutup shift offline menjelaskan penjualan online belum termasuk`() {
        val offline = CashReconciliationUiState(activeSession = session, isUsingLocalActiveSession = true, localCashSales = money(100_000))
        show(dark = true) {
            ShiftClosureBottomSheetModal(onDismiss = {}, uiState = offline, cashAmount = "", notes = "", onCashChange = {}, onNotesChange = {}, onSubmit = {}, isSubmitting = false)
        }
        composeRule.onNodeWithText(offline.shiftDataNote()!!).assertIsDisplayed()
        composeRule.onNodeWithText("Tunai: +Rp 100.000").assertIsDisplayed()
    }
}
