package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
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
class OwnerLaporanBisnisScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureLaporanBisnisPhoneSummary() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_laporan_bisnis_phone_summary.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h2500dp-mdpi")
    fun captureLaporanBisnisPhoneSummaryFull() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_laporan_bisnis_phone_summary_full.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureLaporanBisnisPhoneSalesTab() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("reports-tab-transaksi").performClick()
        composeRule.waitForIdle()
        val output = File("build/roborazzi/owner_laporan_bisnis_phone_sales.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureLaporanBisnisPhoneProductsCashiersTab() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("reports-tab-produk-kasir").performClick()
        composeRule.waitForIdle()
        val output = File("build/roborazzi/owner_laporan_bisnis_phone_products_cashiers.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureLaporanBisnisTablet() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerLaporanBisnisScreen(
                    uiState = sampleReferenceLaporanBisnisState(),
                    onDateRangeChanged = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onSalesReportRetry = {},
                    onTransactionsRetry = {},
                    onPreviousTransactionPage = {},
                    onNextTransactionPage = {},
                    onExportCsv = {},
                    onDashboardClick = {},
                    onSalesTransactionsClick = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_laporan_bisnis_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
