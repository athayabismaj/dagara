package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.ui.receivables.ReceivableUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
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
class OwnerPiutangLanjutanScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1120dp-mdpi")
    fun captureOwnerDetailPiutangPhone() {
        val today = LocalDate.of(2026, 12, 2)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailPiutangRoute(
                    uiState = sampleReferenceOwnerDetailPiutangState(today),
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
        val output = File("build/roborazzi/owner_detail_piutang_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerDetailPiutangTablet() {
        val today = LocalDate.of(2026, 12, 2)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailPiutangRoute(
                    uiState = sampleReferenceOwnerDetailPiutangState(today),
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
        val output = File("build/roborazzi/owner_detail_piutang_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun captureOwnerSaldoAwalPhone() {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerSaldoAwalPiutangRoute(
                    uiState = ReceivableUiState(
                        customers = listOf(sampleCustomer),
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
                        openingAmountInput = "500000",
                        openingLegacyInvoiceInput = "INV-2025-018",
                        openingDebtDateInput = "2026-12-02",
                        openingDueDateInput = "2026-12-16"
                    ),
                    onOpenCustomerPicker = {},
                    onAmountChanged = {},
                    onLegacyInvoiceChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_saldo_awal_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerSaldoAwalTablet() {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerSaldoAwalPiutangRoute(
                    uiState = ReceivableUiState(
                        customers = listOf(sampleCustomer),
                        openingCustomerId = "cust-1",
                        openingAmountInput = "500000",
                        openingLegacyInvoiceInput = "INV-2025-018",
                        openingDebtDateInput = "2026-12-02",
                        openingDueDateInput = "2026-12-16"
                    ),
                    onOpenCustomerPicker = {},
                    onAmountChanged = {},
                    onLegacyInvoiceChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_saldo_awal_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h1000dp-mdpi")
    fun captureOwnerPenyesuaianPiutangPhone() {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenyesuaianPiutangRoute(
                    uiState = ReceivableUiState(
                        customers = listOf(sampleCustomer),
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
                        customerActiveInvoices = sampleReferenceOwnerReceivables().take(1),
                        adjustmentCustomerId = "cust-1",
                        adjustmentAmountInput = "250000",
                        adjustmentReferenceInput = "TRX-20261120-001",
                        adjustmentReasonInput = "Koreksi potongan proyek",
                        adjustmentDebtDateInput = "2026-12-02",
                        adjustmentDueDateInput = "2026-12-16"
                    ),
                    onOpenCustomerPicker = {},
                    onOpenInvoicePicker = {},
                    onClearSelectedInvoice = {},
                    onAmountChanged = {},
                    onReferenceChanged = {},
                    onReasonChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_penyesuaian_piutang_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPenyesuaianPiutangTablet() {
        val sampleCustomer = sampleReferenceOwnerReceivableCustomer()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenyesuaianPiutangRoute(
                    uiState = ReceivableUiState(
                        customers = listOf(sampleCustomer),
                        customerActiveInvoices = sampleReferenceOwnerReceivables().take(1),
                        adjustmentCustomerId = "cust-1",
                        adjustmentAmountInput = "250000",
                        adjustmentReferenceInput = "TRX-20261120-001",
                        adjustmentReasonInput = "Koreksi potongan proyek",
                        adjustmentDebtDateInput = "2026-12-02",
                        adjustmentDueDateInput = "2026-12-16"
                    ),
                    onOpenCustomerPicker = {},
                    onOpenInvoicePicker = {},
                    onClearSelectedInvoice = {},
                    onAmountChanged = {},
                    onReferenceChanged = {},
                    onReasonChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onReceivablesClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_penyesuaian_piutang_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
