package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.payables.SupplierDebtSortOrder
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
class OwnerHutangSupplierScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerHutangSupplierPhone() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        val groups = buildOwnerSupplierPayableGroups(sample, SupplierDebtSortOrder.NearestDueDate, today)
        val summary = computeOwnerSupplierDebtSummary(sample, today)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerHutangSupplierDataScreen(
                    summary = summary,
                    supplierGroups = groups,
                    canAdjust = true,
                    panelTitle = "Semua hutang",
                    sortLabel = "Urut: Tempo terdekat",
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
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onSupplierClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    today = today
                )
            }
        }
        val output = File("build/roborazzi/owner_hutang_supplier_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerHutangSupplierTablet() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerSupplierPayables(today)
        val groups = buildOwnerSupplierPayableGroups(sample, SupplierDebtSortOrder.NearestDueDate, today)
        val summary = computeOwnerSupplierDebtSummary(sample, today)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerHutangSupplierDataScreen(
                    summary = summary,
                    supplierGroups = groups,
                    canAdjust = true,
                    panelTitle = "Semua hutang",
                    sortLabel = "Urut: Tempo terdekat",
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
                    onAddOpeningBalance = {},
                    onAddAdjustment = {},
                    onSupplierClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    today = today
                )
            }
        }
        val output = File("build/roborazzi/owner_hutang_supplier_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
