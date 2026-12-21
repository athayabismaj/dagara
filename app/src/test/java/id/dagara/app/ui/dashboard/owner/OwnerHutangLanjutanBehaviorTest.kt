package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import id.dagara.app.ui.payables.SupplierDebtUiState
import id.dagara.app.ui.theme.DagaraTheme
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
            DagaraTheme {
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
            DagaraTheme {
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
