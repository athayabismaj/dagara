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
import id.dagara.app.ui.payables.SupplierDebtUiState
import id.dagara.app.ui.theme.TbterminalappTheme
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
class OwnerHutangLanjutanBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun detailHutangPhoneShowsSummaryInvoicesAndPayActions() {
        val today = LocalDate.of(2026, 12, 2)
        val state = sampleReferenceOwnerDetailHutangState(today)
        var backClicks = 0
        val paidIds = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailHutangRoute(
                    uiState = state,
                    onRetry = {},
                    onPayPayable = { paidIds.add(it.id) },
                    onDismissMessage = {},
                    onBack = { backClicks++ },
                    onDashboardClick = {},
                    onSupplierDebtsClick = {},
                    today = today
                )
            }
        }

        composeRule.onNodeWithTag("supplier-debt-detail-hero-supplier").assertTextEquals("PT Semen Nusantara")
        composeRule.onNodeWithTag("supplier-debt-detail-hero-status").assertTextEquals("Ada lewat tempo")
        composeRule.onNodeWithTag("supplier-debt-detail-hero-amount").assertTextEquals("4.800.000")
        composeRule.onNodeWithTag("supplier-debt-detail-summary-paid", useUnmergedTree = true)
            .assertTextEquals("Rp 1.500.000")

        composeRule.onNodeWithTag("supplier-debt-detail-lazy-list")
            .performScrollToNode(hasTestTag("supplier-debt-detail-invoice-sp-1"))
        composeRule.onNodeWithTag("supplier-debt-detail-invoice-sp-1").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("supplier-debt-detail-lazy-list")
            .performScrollToNode(hasTestTag("supplier-debt-detail-footer"))
        composeRule.onNodeWithText("Semua nota hutang sudah ditampilkan").assertIsDisplayed()

        composeRule.onNodeWithTag("supplier-debt-detail-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("supplier-debt-detail-pay-btn").performClick()
        composeRule.onNodeWithTag("supplier-debt-detail-back-btn").performClick()

        assertEquals(listOf("sp-1", "sp-1"), paidIds)
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun detailHutangTabletShowsNavRailAndDisablesPayWhenSettled() {
        val today = LocalDate.of(2026, 12, 2)
        val settled = sampleReferenceOwnerSupplierPayables(today).last()
        val state = sampleReferenceOwnerDetailHutangState(today).copy(
            payables = listOf(settled)
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailHutangRoute(
                    uiState = state,
                    onRetry = {},
                    onPayPayable = {},
                    onDismissMessage = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {},
                    today = today
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("supplier-debt-detail-hero-status").assertTextEquals("Semua lunas")
        composeRule.onNodeWithTag("supplier-debt-detail-pay-btn").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun saldoAwalHutangUpdatesLedgerSummaryAndSubmitsWhenValid() {
        val supplier = sampleReferenceOwnerDebtSupplier()
        var uiState by mutableStateOf(
            SupplierDebtUiState(
                suppliers = listOf(supplier),
                payables = sampleReferenceOwnerSupplierPayables().take(1),
                openingSupplierId = "sup-1",
                openingAmountInput = "",
                openingDebtDateInput = "2026-12-02",
                openingDueDateInput = "2027-01-01"
            )
        )
        var submits = 0
        var pickerOpens = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSaldoAwalHutangRoute(
                    uiState = uiState,
                    onOpenSupplierPicker = { pickerOpens++ },
                    onAmountChanged = { uiState = uiState.copy(openingAmountInput = it) },
                    onLegacyInvoiceChanged = { uiState = uiState.copy(openingLegacyInvoiceInput = it) },
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = { uiState = uiState.copy(openingNotesInput = it) },
                    onSubmit = { submits++ },
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("opening-supplier-debt-submit-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("opening-supplier-debt-supplier-field").performClick()
        assertEquals(1, pickerOpens)

        composeRule.onNodeWithTag("opening-supplier-debt-quick-500000").performClick()
        composeRule.onNodeWithTag("opening-supplier-debt-summary-added").performScrollTo().assertTextEquals("+Rp 500.000")
        composeRule.onNodeWithTag("opening-supplier-debt-summary-total").performScrollTo().assertTextEquals("Rp 3.500.000")

        composeRule.onNodeWithTag("opening-supplier-debt-submit-btn").assertIsEnabled().performClick()
        assertEquals(1, submits)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun penyesuaianHutangTabletRequiresAllFieldsAndSubmits() {
        val supplier = sampleReferenceOwnerDebtSupplier()
        var uiState by mutableStateOf(
            SupplierDebtUiState(
                suppliers = listOf(supplier),
                supplierActiveDebts = sampleReferenceOwnerSupplierPayables().take(1),
                adjustmentSupplierId = "sup-1",
                adjustmentDebtDateInput = "2026-12-02",
                adjustmentDueDateInput = "2027-01-01"
            )
        )
        var submits = 0
        var debtPickerOpens = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenyesuaianHutangRoute(
                    uiState = uiState,
                    onOpenSupplierPicker = {},
                    onOpenDebtPicker = { debtPickerOpens++ },
                    onClearSelectedDebt = { uiState = uiState.copy(adjustmentReferenceInput = "") },
                    onAmountChanged = { uiState = uiState.copy(adjustmentAmountInput = it) },
                    onReferenceChanged = { uiState = uiState.copy(adjustmentReferenceInput = it) },
                    onReasonChanged = { uiState = uiState.copy(adjustmentReasonInput = it) },
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onSubmit = { submits++ },
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-FINANCE").assertIsDisplayed()
        composeRule.onNodeWithTag("adjustment-supplier-debt-submit-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("adjustment-supplier-debt-invoice-picker").performClick()
        assertEquals(1, debtPickerOpens)

        composeRule.onNodeWithTag("adjustment-supplier-debt-quick-100000").performClick()
        composeRule.onNodeWithTag("adjustment-supplier-debt-reference-field").performTextInput("KOREKSI-SUP-01")
        composeRule.onNodeWithTag("adjustment-supplier-debt-reason-field").performTextInput("Potongan faktur disetujui owner")
        composeRule.onNodeWithTag("adjustment-supplier-debt-summary-amount")
            .performScrollTo()
            .assertTextEquals("Rp 100.000")

        composeRule.onNodeWithTag("adjustment-supplier-debt-submit-btn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, submits)
    }
}
