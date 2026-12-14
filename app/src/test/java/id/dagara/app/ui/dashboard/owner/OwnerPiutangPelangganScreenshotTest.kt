package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.receivables.ReceivableSortOrder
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
class OwnerPiutangPelangganScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerPiutangPelangganPhone() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerReceivables(today)
        val groups = buildOwnerCustomerReceivableGroups(sample, ReceivableSortOrder.NearestDueDate, today)
        val summary = computeOwnerReceivablesSummary(sample, today)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganDataScreen(
                    summary = summary,
                    customerGroups = groups,
                    canAdjust = true,
                    panelTitle = "Semua piutang",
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
                    onQuickBillClick = {},
                    onCustomerClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    today = today
                )
            }
        }
        val output = File("build/roborazzi/owner_piutang_pelanggan_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPiutangPelangganTablet() {
        val today = LocalDate.of(2026, 12, 2)
        val sample = sampleReferenceOwnerReceivables(today)
        val groups = buildOwnerCustomerReceivableGroups(sample, ReceivableSortOrder.NearestDueDate, today)
        val summary = computeOwnerReceivablesSummary(sample, today)
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPiutangPelangganDataScreen(
                    summary = summary,
                    customerGroups = groups,
                    canAdjust = true,
                    panelTitle = "Semua piutang",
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
                    onQuickBillClick = {},
                    onCustomerClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    today = today
                )
            }
        }
        val output = File("build/roborazzi/owner_piutang_pelanggan_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
