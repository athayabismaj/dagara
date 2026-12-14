package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.ui.receivables.ReceivableUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerPiutangLanjutanBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun detailPiutangPhoneShowsSummaryInvoicesPaymentsAndActions() {
        val today = LocalDate.of(2026, 12, 2)
        val state = sampleReferenceOwnerDetailPiutangState(today)
        var backClicks = 0
        var payAllClicks = 0
        var quickBillClicks = 0
        val paidInvoices = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailPiutangRoute(
                    uiState = state,
                    onRetry = {},
                    onPayAllClick = { payAllClicks++ },
                    onPayReceivable = { paidInvoices.add(it.id) },
                    onQuickBillClick = { quickBillClicks++ },
                    onDismissMessage = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onReceivablesClick = {},
                    today = today
                )
            }
        }

        composeRule.onNodeWithTag("receivable-detail-hero-customer").assertTextEquals("TB Sumber Rejeki")
        composeRule.onNodeWithTag("receivable-detail-hero-status").assertTextEquals("Ada lewat tempo")
        composeRule.onNodeWithTag("receivable-detail-hero-amount").assertTextEquals("2.950.000")
        composeRule.onNodeWithTag("receivable-detail-summary-paid", useUnmergedTree = true).assertTextEquals("Rp 750.000")

        composeRule.onNodeWithTag("receivable-detail-lazy-list").performScrollToNode(hasTestTag("receivable-detail-invoice-rcv-1"))
        composeRule.onNodeWithTag("receivable-detail-invoice-rcv-1").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-detail-invoice-rcv-1").performClick()

        composeRule.onNodeWithTag("receivable-detail-lazy-list").performScrollToNode(hasTestTag("receivable-detail-payment-pay-1"))
        composeRule.onNodeWithTag("receivable-detail-payment-pay-1").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-detail-lazy-list").performScrollToNode(hasTestTag("receivable-detail-footer"))
        composeRule.onNodeWithText("Semua nota dan pembayaran sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("receivable-detail-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("receivable-detail-pay-all-btn").performClick()
        composeRule.onNodeWithTag("receivable-detail-quick-bill-btn").performClick()
        composeRule.onNodeWithTag("receivable-detail-back-btn").performClick()

        assertEquals(listOf("rcv-1"), paidInvoices)
        assertEquals(1, payAllClicks)
        assertEquals(1, quickBillClicks)
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun detailPiutangTabletShowsNavRailAndDisablesPayAllWhenPaid() {
        val today = LocalDate.of(2026, 12, 2)
        val settled = sampleReferenceOwnerReceivables(today).last()
        val state = sampleReferenceOwnerDetailPiutangState(today).copy(
            receivables = listOf(settled),
            payments = emptyList()
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailPiutangRoute(
                    uiState = state,
                    onRetry = {},
                    onPayAllClick = {},
                    onPayReceivable = {},
                    onQuickBillClick = {},
                    onDismissMessage = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {},
                    today = today
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("receivable-detail-hero-status").assertTextEquals("Semua lunas")
        composeRule.onNodeWithTag("receivable-detail-pay-all-btn").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun saldoAwalUpdatesLedgerSummaryAndSubmitsWhenValid() {
        val customer = sampleReferenceOwnerReceivableCustomer()
        var uiState by mutableStateOf(
            ReceivableUiState(
                customers = listOf(customer),
                customerSummaries = listOf(
                    CustomerReceivableSummary(
                        customerId = "cust-1",
                        customerName = "TB Sumber Rejeki",
                        totalAmount = BigDecimal("2500000"),
                        totalPaid = BigDecimal("750000"),
                        totalRemaining = BigDecimal("1750000"),
                        unpaidCount = 1,
                        overdueCount = 1,
                        nearestDueDate = "2026-11-28"
                    )
                ),
                openingCustomerId = "cust-1",
                openingAmountInput = "",
                openingDebtDateInput = "2026-12-02",
                openingDueDateInput = "2026-12-16"
            )
        )
        var submits = 0
        var pickerOpens = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSaldoAwalPiutangRoute(
                    uiState = uiState,
                    onOpenCustomerPicker = { pickerOpens++ },
                    onAmountChanged = { uiState = uiState.copy(openingAmountInput = it) },
                    onLegacyInvoiceChanged = { uiState = uiState.copy(openingLegacyInvoiceInput = it) },
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = { uiState = uiState.copy(openingNotesInput = it) },
                    onSubmit = { submits++ },
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("opening-receivable-submit-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("opening-receivable-customer-field").performClick()
        assertEquals(1, pickerOpens)

        composeRule.onNodeWithTag("opening-receivable-quick-500000").performClick()
        composeRule.onNodeWithTag("opening-receivable-invoice-field").performTextInput("INV-LAMA-99")
        composeRule.onNodeWithTag("opening-receivable-summary-added").performScrollTo().assertTextEquals("+Rp 500.000")
        composeRule.onNodeWithTag("opening-receivable-summary-total").performScrollTo().assertTextEquals("Rp 2.250.000")

        composeRule.onNodeWithTag("opening-receivable-submit-btn").assertIsEnabled().performClick()
        assertEquals(1, submits)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun penyesuaianTabletRequiresAllFieldsAndSubmits() {
        val customer = sampleReferenceOwnerReceivableCustomer()
        val activeInvoice = Receivable(
            id = "rcv-1",
            customerId = "cust-1",
            customerName = "TB Sumber Rejeki",
            transactionId = "TRX-001",
            source = "SALE",
            amount = BigDecimal("2500000"),
            paidAmount = BigDecimal("750000"),
            remainingAmount = BigDecimal("1750000"),
            debtDate = "2026-11-20",
            dueDate = "2026-11-28",
            status = "PARTIAL",
            legacyInvoiceNumber = null,
            notes = null,
            createdBy = "owner-1",
            isActive = true,
            createdAt = "2026-11-20T10:00:00Z"
        )
        var uiState by mutableStateOf(
            ReceivableUiState(
                customers = listOf(customer),
                customerActiveInvoices = listOf(activeInvoice),
                adjustmentCustomerId = "cust-1",
                adjustmentAmountInput = "",
                adjustmentReferenceInput = "",
                adjustmentReasonInput = "",
                adjustmentDebtDateInput = "2026-12-02",
                adjustmentDueDateInput = "2026-12-16"
            )
        )
        var submits = 0
        var invoicePickerOpens = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenyesuaianPiutangRoute(
                    uiState = uiState,
                    onOpenCustomerPicker = {},
                    onOpenInvoicePicker = { invoicePickerOpens++ },
                    onClearSelectedInvoice = { uiState = uiState.copy(adjustmentReferenceInput = "") },
                    onAmountChanged = { uiState = uiState.copy(adjustmentAmountInput = it) },
                    onReferenceChanged = { uiState = uiState.copy(adjustmentReferenceInput = it) },
                    onReasonChanged = { uiState = uiState.copy(adjustmentReasonInput = it) },
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onSubmit = { submits++ },
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("adjustment-receivable-submit-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("adjustment-receivable-invoice-picker").performClick()
        assertEquals(1, invoicePickerOpens)

        composeRule.onNodeWithTag("adjustment-receivable-quick-100000").performClick()
        composeRule.onNodeWithTag("adjustment-receivable-reference-field").performTextInput("KOREKSI-01")
        composeRule.onNodeWithTag("adjustment-receivable-reason-field").performTextInput("Diskon proyek disetujui owner")
        composeRule.onNodeWithTag("adjustment-receivable-summary-amount").performScrollTo().assertTextEquals("Rp 100.000")

        composeRule.onNodeWithTag("adjustment-receivable-submit-btn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, submits)
    }
}
