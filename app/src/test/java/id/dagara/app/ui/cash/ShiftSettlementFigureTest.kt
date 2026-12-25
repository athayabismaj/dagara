package id.dagara.app.ui.cash

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionAdjustment
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun rupiah(value: Long) = BigDecimal.valueOf(value)

/** 200.000 + 1.000.000 + 40.000 - 25.000 - 50.000 = 1.165.000, sama dengan rumus kas seharusnya di server. */
private val closedShift = CashSession(
    id = "ses-1", userId = "k1", userName = "Ahmad", openedAt = "2026-12-07T08:00:00+07:00", closedAt = "2026-12-07T17:00:00+07:00",
    openingCash = rupiah(200_000), closingCash = rupiah(1_165_000), systemCash = rupiah(1_165_000), difference = BigDecimal.ZERO,
    totalExpenses = rupiah(25_000), totalCashIn = rupiah(40_000), notes = null, status = "CLOSED",
    totalCashSales = rupiah(1_000_000), totalCashOutReversal = rupiah(50_000),
    totalSales = rupiah(2_500_000), totalNonCashSales = rupiah(900_000), netCashSales = rupiah(950_000),
)

private fun slip(session: CashSession, paperSize: String = "58mm") =
    String(CashSessionSummaryFormatter.buildShiftSettlementBytes(session, paperSize = paperSize), Charsets.ISO_8859_1)

private fun String.lineWith(label: String): String = lines().first { label in it }

class ShiftSettlementTextTest {
    @Test fun `slip memakai penjualan tunai dari server dan menyebut uang dikembalikan`() = listOf("58mm", "80mm").forEach { paper ->
        val text = slip(closedShift, paper)
        assertTrue(text.lineWith("Penjualan Tunai").contains("Rp 1.000.000"))
        assertTrue(text.lineWith("Uang Dikembalikan").contains("- Rp 50.000"))
        assertTrue(text.lineWith("Kas Masuk").contains("+ Rp 40.000"))
        assertTrue(text.lineWith("Kas Keluar").contains("- Rp 25.000"))
        assertTrue(text.lineWith("Kas Diharapkan").contains("Rp 1.165.000"))
    }

    @Test fun `laporan WhatsApp memakai angka yang sama`() {
        val text = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(closedShift)
        assertTrue(text.lineWith("Penjualan Tunai").endsWith("Rp 1.000.000"))
        assertTrue(text.lineWith("Uang Dikembalikan").endsWith("-Rp 50.000"))
        assertTrue(text.lineWith("Kas Seharusnya").endsWith("Rp 1.165.000"))
    }

    @Test fun `shift susulan yang belum dihitung tidak pernah ditulis pas`() {
        val change = CashSessionAdjustment("2026-12-08T09:00:00+07:00", null, "checkout_sync", rupiah(900_000), rupiah(1_165_000), rupiah(0), rupiah(0))
        val session = closedShift.copy(isRecovered = true, isCashCounted = false, adjustmentsAfterClose = listOf(change))
        val whatsApp = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session)
        listOf(slip(session), whatsApp).forEach { text ->
            assertTrue(text.contains("Shift susulan"))
            assertTrue(text.contains("Belum dihitung"))
            assertTrue(text.contains("semula Rp 900.000"))
            assertFalse(text.contains("SESUAI"))
        }
        assertFalse(slip(closedShift).contains("berubah setelah shift ditutup"))
    }

    @Test fun `uang dikembalikan tidak ditulis bila tidak ada`() {
        val session = closedShift.copy(totalCashOutReversal = BigDecimal.ZERO, systemCash = rupiah(1_215_000))
        assertFalse(slip(session).contains("Uang Dikembalikan"))
        assertFalse(CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session).contains("Uang Dikembalikan"))
    }

    @Test fun `shift yang ditutup offline hanya perkiraan dan selisihnya tidak dipastikan`() {
        val session = closedShift.copy(isEstimate = true, difference = rupiah(-300_000))
        val whatsApp = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(session)
        listOf(slip(session), whatsApp).forEach { text ->
            assertTrue(text.contains("Perkiraan Kas"))
            assertTrue(text.contains("Belum pasti"))
            assertTrue(text.replace(Regex("\\s+"), " ").contains("Penjualan online pada shift ini belum termasuk"))
            assertFalse(text.contains("300.000"))
            assertFalse(text.contains("KURANG"))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1600dp-mdpi")
class ShiftSettlementDialogTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(session: CashSession) =
        composeRule.setContent { DagaraTheme { ShiftSettlementDialog(session = session, onDismiss = {}) } }

    @Test fun `rincian dialog sama dengan ringkasan server`() {
        show(closedShift)
        val summary = CashReconciliationUiState(activeSession = closedShift).shiftSummary()!!
        assertEquals(1_000_000L, summary.drawerCashSales.toLong())
        listOf("Penjualan Tunai", "Rp 1.000.000", "Kas Masuk", "+ Rp 40.000", "Uang Dikembalikan", "- Rp 50.000", "- Rp 25.000")
            .forEach { composeRule.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
    }
}
