package id.dagara.app.ui.syncreviews

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import id.dagara.app.ui.syncreviews.components.SyncReviewDetailSheet
import id.dagara.app.ui.syncreviews.components.SyncReviewSheetActions
import id.dagara.app.ui.theme.LightDagaraColors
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
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class OwnerSyncReviewScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sheet(state: SyncReviewDetailState, actions: SyncReviewSheetActions = SyncReviewSheetActions()) =
        composeRule.setContent { SyncReviewDetailSheet(state, isTablet = false, LightDagaraColors, actions) }

    private fun ready(review: id.dagara.app.data.repository.v1.OwnerSyncReviewItem = sampleSyncReview()) =
        SyncReviewDetailState(review, isLoading = false)

    @Test
    fun everyReasonAndKindOffersAcceptAndDismiss() {
        var state by mutableStateOf(ready())
        composeRule.setContent { SyncReviewDetailSheet(state, false, LightDagaraColors, SyncReviewSheetActions()) }
        val reasons = id.dagara.app.data.repository.v1.SyncReviewReasons.knownCodes + "KODE_BARU"
        listOf("CHECKOUT", "CASH_EXPENSE", "CASH_IN", "CASH_SESSION_OPEN", "CASH_SESSION_CLOSE").forEach { kind ->
            (if (kind == "CHECKOUT") reasons else listOf("SESSION_ALREADY_CLOSED")).forEach { reason ->
                state = ready(sampleSyncReview(kind = kind, reason = reason))
                composeRule.onNodeWithTag("sync-review-accept").assertIsEnabled().assertHeightIsAtLeast(48.dp)
                composeRule.onNodeWithTag("sync-review-dismiss").assertIsEnabled().assertHeightIsAtLeast(48.dp)
            }
        }
    }

    @Test
    fun confirmationNamesAmountServerDateCashierAndConsequences() {
        val clockAhead = SyncReviewRecordedTime(LocalDate.of(2026, 12, 24), "x", "1 Feb 2027, 10.00", isServerReceiveTime = true)
        sheet(ready(sampleSyncReview(recordedTime = clockAhead, cash = 0L)).copy(step = SyncReviewStep.ACCEPT))
        composeRule.onNodeWithText("Rp 330.000").assertExists()
        composeRule.onNodeWithText("24 Des 2026").assertExists()
        composeRule.onNodeWithText("Rani").assertExists()
        composeRule.onNodeWithText("• Omzet 24 Des 2026 bertambah dari nota Rp\u00A0330.000.").assertExists()
        composeRule.onNodeWithText("• Kas shift 24 Des 2026 tidak berubah, karena tidak ada uang tunai yang masuk.").assertExists()
        composeRule.onNodeWithTag("sync-review-confirm-date-note", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("sync-review-accept-confirm").assertIsNotEnabled()
    }

    @Test
    fun uncertainDecisionOffersCheckAndCloseInsteadOfSendingAgain() {
        var checked = 0
        sheet(
            ready().copy(step = SyncReviewStep.ACCEPT, note = "Oke", issue = uncertainIssue),
            SyncReviewSheetActions(onCheckDecision = { checked++ }),
        )
        composeRule.onNodeWithTag("sync-review-accept-confirm").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-review-note").assertIsNotEnabled()
        composeRule.onNodeWithTag("sync-review-done").assertIsEnabled()
        composeRule.onNodeWithTag("sync-review-check").performClick()
        assertEquals(1, checked)
    }

    @Test
    fun notAcceptableShowsProblemsAndReadableItemsButNoAccept() {
        val issue = SyncReviewIssue(SyncReviewIssueKind.NOT_ACCEPTABLE, "Tidak bisa", points = listOf("Total tidak cocok"))
        sheet(ready().copy(issue = issue, canAccept = false))
        composeRule.onNodeWithTag("sync-review-accept").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-review-dismiss").assertIsEnabled()
        composeRule.onNodeWithText("• Total tidak cocok").assertExists()
        composeRule.onNodeWithText("Semen Tiga Roda 50 kg").assertExists()
        composeRule.onNodeWithText("2,5 kg · Campur ukuran").assertExists()
    }

    @Test
    fun stockLinksOpenTheRightProductInTheRightOutlet() {
        val opened = mutableListOf<Pair<String, String?>>()
        sheet(
            ready().copy(stockCheck = SyncReviewStockCheck.Done("o-1")),
            SyncReviewSheetActions(onAdjustStock = { product, outlet -> opened += product to outlet }),
        )
        composeRule.onNodeWithTag("sync-review-adjust-p-2").performScrollTo().assertHasClickAction().performClick()
        assertEquals(listOf<Pair<String, String?>>("p-2" to "o-1"), opened)
    }

    @Test
    fun uncheckedStockIsSaidOutLoud() {
        sheet(ready(sampleSyncReview(reason = "RECEIPT_NUMBER_CONFLICT")).copy(stockCheck = SyncReviewStockCheck.Done(null, unchecked = listOf("Semen"))))
        composeRule.onNodeWithTag("sync-review-stock-unchecked", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Stok belum bisa diperiksa").assertExists()
        composeRule.onAllNodesWithTag("sync-review-adjust-p-1").assertCountEquals(0)
    }

    @Test
    fun decidedReviewShowsWhoDecidedAndNoDecisionButtons() {
        sheet(ready(sampleSyncReview(status = "DISMISSED")))
        composeRule.onNodeWithTag("sync-review-accept").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-review-dismiss").assertDoesNotExist()
        composeRule.onNodeWithText("Diputuskan Pak Budi", substring = true).assertExists()
        composeRule.onNodeWithText("Tidak dicatat").assertExists()
    }

    @Test
    fun listUsesOwnerTermsAndOpensReview() {
        var opened: String? = null
        composeRule.setContent {
            OwnerSyncReviewScreen(
                sampleSyncReviewList(),
                SyncReviewListActions(onOpenReview = { opened = it.id }),
                SyncReviewSheetActions(),
                today = LocalDate.of(2026, 12, 24),
                colors = LightDagaraColors,
            )
        }
        composeRule.onNodeWithTag("sync-review-count").assertTextContains("4 data menunggu keputusanmu")
        composeRule.onNodeWithText("Nomor nota sudah dipakai").assertExists()
        composeRule.onNodeWithTag("sync-review-row-r-2").performClick()
        assertEquals("r-2", opened)
    }
}
