package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.cashexpenses.CashExpenseHistoryUiState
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
class OwnerPengeluaranKasScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerPengeluaranKasPhone() {
        val sample = sampleReferenceOwnerCashExpenses()
        val summary = computeOwnerCashExpenseSummary(
            displayedExpenses = sample,
            totalLoadedSourceCount = sample.size,
            totalExpensesFromServer = 12L
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasDataScreen(
                    summary = summary,
                    expenses = sample,
                    panelTitle = "Hari ini",
                    sortLabel = "Urut: Terbaru",
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onExpenseClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_pengeluaran_kas_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPengeluaranKasTablet() {
        val sample = sampleReferenceOwnerCashExpenses()
        val summary = computeOwnerCashExpenseSummary(
            displayedExpenses = sample,
            totalLoadedSourceCount = sample.size,
            totalExpensesFromServer = 12L
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasDataScreen(
                    summary = summary,
                    expenses = sample,
                    panelTitle = "Hari ini",
                    sortLabel = "Urut: Terbaru",
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onExpenseClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_pengeluaran_kas_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerPengeluaranKasFilterPhone() {
        val sample = sampleReferenceOwnerCashExpenses()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPengeluaranKasFilterModal(
                    state = CashExpenseHistoryUiState(
                        expenses = sample,
                        selectedPreset = "Hari ini",
                        isLoading = false
                    ),
                    availableCashiers = listOf(ALL_EXPENSE_CASHIERS, "Budi Santoso", "Siti Rahma"),
                    selectedCashier = "Budi Santoso",
                    selectedSort = CashExpenseSortOrder.HIGHEST_AMOUNT,
                    onDismiss = {},
                    onApplyFilter = { _, _, _, _, _ -> }
                )
            }
        }
        val output = File("build/roborazzi/owner_pengeluaran_kas_filter_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
