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
class OwnerPembayaranPiutangScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerPembayaranPiutangPhone() {
        val sample = sampleReferenceOwnerPembayaranPiutangState(LocalDate.of(2026, 12, 2))
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPembayaranPiutangRoute(
                    uiState = sample,
                    canReverse = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = {},
                    onDismissDetail = {},
                    onOpenReversal = {},
                    onReversalReasonChanged = {},
                    onDismissReversal = {},
                    onSubmitReversal = {},
                    onDismissReversalReceipt = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissFeedback = {},
                    autoFocusSearch = false
                )
            }
        }
        val output = File("build/roborazzi/owner_pembayaran_piutang_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerPembayaranPiutangTablet() {
        val sample = sampleReferenceOwnerPembayaranPiutangState(LocalDate.of(2026, 12, 2))
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPembayaranPiutangRoute(
                    uiState = sample,
                    canReverse = true,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onShowDetail = {},
                    onDismissDetail = {},
                    onOpenReversal = {},
                    onReversalReasonChanged = {},
                    onDismissReversal = {},
                    onSubmitReversal = {},
                    onDismissReversalReceipt = {},
                    onBack = {},
                    onDashboardClick = {},
                    onFinanceClick = {},
                    onDismissFeedback = {},
                    autoFocusSearch = false
                )
            }
        }
        val output = File("build/roborazzi/owner_pembayaran_piutang_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerDetailPembayaranSheetPhone() {
        val sample = sampleReferenceOwnerPembayaranPiutangState(LocalDate.of(2026, 12, 2))
        val selected = sample.payments.first()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerPaymentDetailDialog(
                    payment = selected,
                    canReverse = true,
                    onDismiss = {},
                    onOpenReversal = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_detail_pembayaran_sheet_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
