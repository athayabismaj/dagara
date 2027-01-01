package id.dagara.app.ui.sync

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.local.isolation.TenantRecoveryStep
import id.dagara.app.data.local.isolation.TenantRecoveryUiState
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.sync.OtherUserUncertain
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.ui.cashier.sync.CashierSyncErrorFormatter
import id.dagara.app.ui.auth.TenantRecoveryContent
import id.dagara.app.ui.cashier.sync.CashierSyncUiState
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1100dp-mdpi")
class SyncPageTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var sends = 0
    private var reviewsOpened = 0
    private val openReviews: () -> Unit = { reviewsOpened++ }
    private val shared = mutableListOf<CashierSyncItemUi>()

    private fun show(
        state: CashierSyncUiState,
        isOwner: Boolean = false,
        reviewCount: Int? = null,
        colors: DagaraColorTokens = LightDagaraColors,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides colors) {
                SettingsPageFrame("Sinkronisasi", sidebar = null, colors = colors, onBack = {}) {
                    SyncPageContent(state, colors, { sends++ }, {}, { shared += it }, { _, _ -> }, openReviews.takeIf { isOwner }, reviewCount)
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun capture(name: String) = composeRule.onRoot().captureRoboImage(
        file = File("build/roborazzi/sinkron_$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    @Test
    fun unsentDataIsCountedExplainedAndSentWithOneButton() {
        show(previewSyncState)
        composeRule.onNodeWithText("3 data belum terkirim").assertIsDisplayed()
        composeRule.onNodeWithText(KEEP_APP_WARNING).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync-send-now").performScrollTo().performClick()
        assertEquals(1, sends)
        composeRule.onNodeWithTag("sync-share-queue-1").performScrollTo().performClick()
        assertEquals("queue-1", shared.single().id)
    }

    @Test
    fun problemsAreExplainedWithoutTheirCode() {
        val refused = previewSyncState.items.first().copy(
            id = "queue-9", status = CashierSyncItemStatus.WAITING_OWNER, errorCode = "OFFLINE_STOCK_INSUFFICIENT",
            failureReason = "Stok tercatat tidak cukup. Menunggu keputusan pemilik.",
        )
        show(previewSyncState.copy(items = listOf(refused)))
        composeRule.onNodeWithText("Stok tercatat tidak cukup.", substring = true).performScrollTo().assertIsDisplayed()
        listOf("OFFLINE_", "Kode masalah", "kalibrasi").forEach {
            composeRule.onAllNodesWithText(it, substring = true, ignoreCase = true).assertCountEquals(0)
        }
    }

    @Test
    fun nothingOnThePageDeletesOrHidesData() {
        show(previewSyncState, isOwner = true)
        listOf("Hapus", "Tandai", "Abaikan").forEach {
            composeRule.onAllNodesWithText(it, substring = true).assertCountEquals(0)
        }
    }

    @Test
    fun theOwnerOpensReviewsFromHereEvenWhenThisPhoneHasNothingUnsent() {
        show(CashierSyncUiState(isInitialLoading = false, isServerOnline = true), isOwner = true, reviewCount = 2)
        composeRule.onNodeWithText("2 data dari kasir menunggu keputusanmu.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync-open-reviews").performScrollTo().performClick()
        assertEquals(1, reviewsOpened)
    }

    @Test
    fun reviewsAreHiddenWhenNoneAreWaitingOrTheCountIsUnknown() {
        var count by mutableStateOf<Int?>(0)
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                SettingsPageFrame("Sinkronisasi", sidebar = null, colors = LightDagaraColors, onBack = {}) {
                    SyncPageContent(previewSyncState, LightDagaraColors, {}, {}, {}, { _, _ -> }, openReviews, count)
                }
            }
        }
        composeRule.onAllNodesWithTag("sync-reviews").assertCountEquals(0)
        count = null
        composeRule.onAllNodesWithTag("sync-reviews").assertCountEquals(0)
        count = 1
        composeRule.onNodeWithTag("sync-reviews").assertIsDisplayed()
    }

    @Test
    fun thePageReadsStatusThenButtonThenReviewsThenUnsentThenHistory() {
        show(previewSyncState, isOwner = true, reviewCount = 2)
        fun top(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().positionInRoot.y
        val order = listOf(
            composeRule.onNodeWithText("3 data belum terkirim"),
            composeRule.onNodeWithText("Terakhir terkirim", substring = true),
            composeRule.onNodeWithTag("sync-send-now"),
            composeRule.onNodeWithTag("sync-reviews"),
            composeRule.onNodeWithTag("sync-unsent"),
            composeRule.onNodeWithTag("sync-history"),
        ).map(::top)

        assertEquals(order.sorted(), order)
        composeRule.onNodeWithText("Sinkronkan sekarang").assertExists()
        composeRule.onAllNodesWithText("%", substring = true).assertCountEquals(0)
    }

    @Test
    fun sentDataStaysFoldedUntilOpened() {
        show(previewSyncState)
        composeRule.onNodeWithText("1 data sudah terkirim").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("sync-item-queue-4").assertCountEquals(0)

        composeRule.onNodeWithTag("sync-history-toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("sync-item-queue-4").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("sync-history-toggle").performScrollTo().performClick()
        composeRule.onAllNodesWithTag("sync-item-queue-4").assertCountEquals(0)
    }

    @Test
    fun dataTheOwnerDidNotRecordIsNotCountedAsSent() {
        val sent = previewSyncState.items.last()
        assertEquals("1 data sudah terkirim", historySummary(listOf(sent)))
        assertEquals(
            "2 data sudah terkirim, 1 data tidak dicatat",
            historySummary(listOf(sent, sent, sent.copy(status = CashierSyncItemStatus.NOT_RECORDED))),
        )
    }

    @Test
    fun offlineExplainsWhyAndStillOffersACheck() {
        show(previewSyncState.copy(isServerOnline = false, isInternetOnline = false))
        composeRule.onNodeWithText("Tidak ada internet.", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync-check-connection").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theKeepAppWarningStaysWhileAnythingIsUnsentAndLeavesWhenAllIsSent() {
        val sent = previewSyncState.items.filter { it.status == CashierSyncItemStatus.SYNCED }
        var state by mutableStateOf(previewSyncState)
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                SettingsPageFrame("Sinkronisasi", sidebar = null, colors = LightDagaraColors, onBack = {}) {
                    SyncPageContent(state, LightDagaraColors, {}, {}, {}, { _, _ -> }, null)
                }
            }
        }
        fun warnings() = composeRule.onAllNodesWithText(KEEP_APP_WARNING).fetchSemanticsNodes().size
        val allSent = previewSyncState.copy(items = sent, otherUsersPendingSyncCount = 0, otherUsersUncertain = emptyList())

        assertEquals(1, warnings())
        CashierSyncItemStatus.entries
            .filter { it != CashierSyncItemStatus.SYNCED && it != CashierSyncItemStatus.NOT_RECORDED }
            .forEach { status ->
                state = allSent.copy(items = listOf(previewSyncState.items.first().copy(status = status)))
                composeRule.waitForIdle()
                assertEquals("$status", 1, warnings())
            }
        state = allSent.copy(otherUsersPendingSyncCount = 2)
        composeRule.waitForIdle()
        assertEquals("data akun lain yang belum terkirim", 1, warnings())
        state = allSent.copy(otherUsersUncertain = listOf(OtherUserUncertain("Andi", 1, 2)))
        composeRule.waitForIdle()
        assertEquals("catatan akun lain yang belum pasti", 1, warnings())

        state = allSent.copy(hasUncertainRecords = true)
        composeRule.waitForIdle()
        assertEquals("catatan akun lain yang umurnya belum sehari", 1, warnings())

        state = allSent
        composeRule.waitForIdle()
        assertEquals(0, warnings())
    }

    @Test
    fun theKeepAppAdviceIsWrittenOnlyOnceEvenWithARefusedItem() {
        val refused = previewSyncState.items.first().copy(
            failureReason = CashierSyncErrorFormatter.formatReason(SyncStatus.FAILED, null, "VALIDATION_ERROR"),
        )
        show(previewSyncState.copy(items = listOf(refused), isServerOnline = false))

        composeRule.onAllNodesWithText("Jangan hapus", substring = true).assertCountEquals(1)
        composeRule.onNodeWithText("Buka Bantuan & info.", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theOwnerOpensOldDecisionsFromTheFoldedHistoryEvenWithoutSentData() {
        show(CashierSyncUiState(isInitialLoading = false, isServerOnline = true), isOwner = true, reviewCount = 0)
        composeRule.onNodeWithText("Keputusan Perlu ditinjau yang sudah lewat").assertIsDisplayed()
        composeRule.onAllNodesWithTag("sync-review-history").assertCountEquals(0)

        composeRule.onNodeWithTag("sync-history-toggle").performClick()
        composeRule.onNodeWithTag("sync-review-history").performScrollTo().performClick()
        assertEquals(1, reviewsOpened)
    }

    @Test
    fun theCashierHistoryHasNoReviewDecisions() {
        show(previewSyncState)
        composeRule.onNodeWithTag("sync-history-toggle").performScrollTo().performClick()
        composeRule.onAllNodesWithTag("sync-review-history").assertCountEquals(0)
    }

    @Test
    fun cashierHasNoReviewShortcut() {
        show(previewSyncState)
        composeRule.onAllNodesWithTag("sync-reviews").assertCountEquals(0)
        composeRule.onAllNodesWithTag("sync-open-reviews").assertCountEquals(0)
    }

    @Test
    fun emptyQueueSaysEverythingWasSent() {
        show(CashierSyncUiState(isInitialLoading = false, isServerOnline = true))
        composeRule.onNodeWithText("Semua data sudah terkirim").assertIsDisplayed()
        listOf("sync-unsent", "sync-history", "sync-reviews", "sync-keep-app").forEach { composeRule.onAllNodesWithTag(it).assertCountEquals(0) }
    }

    @Test
    fun oldShiftWarningIsShownRightUnderTheStatus() {
        val openedAt = 1_700_000_000_000L
        val alert = OfflineSessionAgePolicy.evaluateOpenedAt(openedAt, openedAt + 66 * OfflineSessionAgePolicy.MILLIS_PER_HOUR)!!
        show(previewSyncState.copy(offlineSessionAgeAlert = alert))
        composeRule.onNodeWithTag("offline-session-age-critical-banner").assertIsDisplayed()
        composeRule.onNodeWithText(alert.message).assertIsDisplayed()
    }

    private val withOldRecords = previewSyncState.copy(
        otherUsersUncertain = listOf(OtherUserUncertain("Andi", 2, 9), OtherUserUncertain(null, 1, 2)),
        items = previewSyncState.items + CashierSyncItemUi(
            id = "pending-1", kind = CashierSyncItemKind.PURCHASE, title = "Barang masuk", summary = "Nota barang masuk",
            createdAtMillis = 1_794_600_000_000L, status = CashierSyncItemStatus.NEEDS_CHECK, isPendingSubmission = true, ageDays = 5,
            failureReason = "Belum pasti tersimpan karena internet sempat terputus. Buka Transaksi, ketuk Barang masuk, lalu ketuk Periksa lagi.",
        ),
    )

    @Test
    fun oldUncertainRecordsShowTheirAge_andTheOwnerSeesWhoMustLogIn() {
        show(withOldRecords, isOwner = true)
        composeRule.onNodeWithText("Andi punya 2 catatan belum pasti di HP ini, yang terlama sudah 9 hari.", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Akun lain punya 1 catatan belum pasti di HP ini, sudah 2 hari.", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("· sudah 5 hari", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cashierDoesNotSeeRecordsOfOtherAccounts() {
        show(withOldRecords)
        composeRule.onAllNodesWithTag("sync-other-uncertain").assertCountEquals(0)
    }

    @Test fun catatanLamaTerang() { show(withOldRecords, isOwner = true); capture("catatan_lama_terang") }
    @Test fun catatanLamaGelap() { show(withOldRecords, isOwner = true, colors = DarkDagaraColors); capture("catatan_lama_gelap") }

    @Test fun kasirTerang() { show(previewSyncState); capture("kasir_terang") }
    @Test fun pemilikGelap() { show(previewSyncState.copy(isServerOnline = false), isOwner = true, reviewCount = 2, colors = DarkDagaraColors); capture("pemilik_gelap") }

    private fun showRecovery(confirmation: String, colors: DagaraColorTokens = LightDagaraColors) {
        val state = TenantRecoveryUiState(
            step = TenantRecoveryStep.CONFIRM_DELETE,
            pinVerified = true,
            exportCompleted = true,
            exportedFileName = "dagara-backup-lokal-toko-lama.json",
            confirmationInput = confirmation,
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides colors) { TenantRecoveryContent(state, "usaha Toko Lama", colors, {}) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Langkah 3 dari 3", substring = true).assertIsDisplayed()
    }

    private fun captureRecovery(name: String, colors: DagaraColorTokens) {
        showRecovery("HAPUS", colors)
        composeRule.onNodeWithTag("tenant-dialog").captureRoboImage(
            file = File("build/roborazzi/pemulihan_$name.png"),
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test
    fun oldStoreDataCannotBeDeletedBeforeTypingHapus() {
        showRecovery("hapu")
        composeRule.onNodeWithTag("tenant-dialog-confirm").assertIsNotEnabled()
    }

    @Test fun pemulihanTerang() = captureRecovery("terang", LightDagaraColors)
    @Test fun pemulihanGelap() = captureRecovery("gelap", DarkDagaraColors)
}
