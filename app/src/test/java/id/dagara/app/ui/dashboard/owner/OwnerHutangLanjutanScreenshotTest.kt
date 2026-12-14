package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.payables.SupplierDebtUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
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
class OwnerHutangLanjutanScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun captureOwnerDetailHutangPhone() {
        val today = LocalDate.of(2026, 12, 2)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailHutangRoute(
                    uiState = sampleReferenceOwnerDetailHutangState(today),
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
        val output = File("build/roborazzi/owner_detail_hutang_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerDetailHutangTablet() {
        val today = LocalDate.of(2026, 12, 2)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailHutangRoute(
                    uiState = sampleReferenceOwnerDetailHutangState(today),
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
        val output = File("build/roborazzi/owner_detail_hutang_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun captureOwnerSaldoAwalHutangPhone() {
        val today = LocalDate.of(2026, 12, 2)
        val sampleSupplier = sampleReferenceOwnerDebtSupplier()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerSaldoAwalHutangRoute(
                    uiState = SupplierDebtUiState(
                        suppliers = listOf(sampleSupplier),
                        payables = sampleReferenceOwnerSupplierPayables(today).take(2),
                        openingSupplierId = "sup-1",
                        openingAmountInput = "750000",
                        openingLegacyInvoiceInput = "INV-SUP-2025-018",
                        openingDebtDateInput = "2026-12-02",
                        openingDueDateInput = "2027-01-01"
                    ),
                    onOpenSupplierPicker = {},
                    onAmountChanged = {},
                    onLegacyInvoiceChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_saldo_awal_hutang_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerSaldoAwalHutangTablet() {
        val today = LocalDate.of(2026, 12, 2)
        val sampleSupplier = sampleReferenceOwnerDebtSupplier()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerSaldoAwalHutangRoute(
                    uiState = SupplierDebtUiState(
                        suppliers = listOf(sampleSupplier),
                        payables = sampleReferenceOwnerSupplierPayables(today).take(2),
                        openingSupplierId = "sup-1",
                        openingAmountInput = "750000",
                        openingLegacyInvoiceInput = "INV-SUP-2025-018",
                        openingDebtDateInput = "2026-12-02",
                        openingDueDateInput = "2027-01-01"
                    ),
                    onOpenSupplierPicker = {},
                    onAmountChanged = {},
                    onLegacyInvoiceChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onNotesChanged = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_saldo_awal_hutang_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-mdpi")
    fun captureOwnerPenyesuaianHutangPhone() {
        val today = LocalDate.of(2026, 12, 2)
        val sampleSupplier = sampleReferenceOwnerDebtSupplier()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenyesuaianHutangRoute(
                    uiState = SupplierDebtUiState(
                        suppliers = listOf(sampleSupplier),
                        supplierActiveDebts = sampleReferenceOwnerSupplierPayables(today).take(1),
                        adjustmentSupplierId = "sup-1",
                        adjustmentAmountInput = "350000",
                        adjustmentReferenceInput = "PO-20261115-001",
                        adjustmentReasonInput = "Potongan retur barang rusak sesuai kesepakatan supplier",
                        adjustmentDebtDateInput = "2026-12-02",
                        adjustmentDueDateInput = "2027-01-01"
                    ),
                    onOpenSupplierPicker = {},
                    onOpenDebtPicker = {},
                    onClearSelectedDebt = {},
                    onAmountChanged = {},
                    onReferenceChanged = {},
                    onReasonChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_penyesuaian_hutang_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPenyesuaianHutangTablet() {
        val today = LocalDate.of(2026, 12, 2)
        val sampleSupplier = sampleReferenceOwnerDebtSupplier()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPenyesuaianHutangRoute(
                    uiState = SupplierDebtUiState(
                        suppliers = listOf(sampleSupplier),
                        supplierActiveDebts = sampleReferenceOwnerSupplierPayables(today).take(1),
                        adjustmentSupplierId = "sup-1",
                        adjustmentAmountInput = "350000",
                        adjustmentReferenceInput = "PO-20261115-001",
                        adjustmentReasonInput = "Potongan retur barang rusak sesuai kesepakatan supplier",
                        adjustmentDebtDateInput = "2026-12-02",
                        adjustmentDueDateInput = "2027-01-01"
                    ),
                    onOpenSupplierPicker = {},
                    onOpenDebtPicker = {},
                    onClearSelectedDebt = {},
                    onAmountChanged = {},
                    onReferenceChanged = {},
                    onReasonChanged = {},
                    onPickDebtDate = {},
                    onPickDueDate = {},
                    onSubmit = {},
                    onDismissError = {},
                    onBack = {},
                    onDashboardClick = {},
                    onSupplierDebtsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_penyesuaian_hutang_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
