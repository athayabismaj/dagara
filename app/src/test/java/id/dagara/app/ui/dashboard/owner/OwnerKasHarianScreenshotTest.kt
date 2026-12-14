package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
class OwnerKasHarianScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerKasHarianPhone() {
        val sample = sampleReferenceOwnerCashSessions()
        val summary = computeOwnerCashSessionSummary(
            displayedSessions = sample,
            totalLoadedSourceCount = sample.size,
            totalSessionsFromServer = 8L
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerKasHarianDataScreen(
                    summary = summary,
                    sessions = sample,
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
                    onSessionClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_kas_harian_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerKasHarianTablet() {
        val sample = sampleReferenceOwnerCashSessions()
        val summary = computeOwnerCashSessionSummary(
            displayedSessions = sample,
            totalLoadedSourceCount = sample.size,
            totalSessionsFromServer = 8L
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerKasHarianDataScreen(
                    summary = summary,
                    sessions = sample,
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
                    onSessionClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_kas_harian_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
