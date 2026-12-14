package id.dagara.app.ui.sync

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncQueueUiModel
import id.dagara.app.data.sync.SyncErrorCategory
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerSyncCenterBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun phoneRendersHeroSummaryQueueGroupsConflictDetailsAndActions() {
        var retriedItemId: Long? = null
        var reviewedItemId: Long? = null
        var retryAllPendingCount = 0
        var retryAllFailedCount = 0
        var backClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = sampleOwnerSyncState(),
                    onRetryItem = { retriedItemId = it },
                    onMarkConflictReviewed = { reviewedItemId = it },
                    onRetryAllPending = { retryAllPendingCount++ },
                    onRetryAllFailed = { retryAllFailedCount++ },
                    onDismissMessage = {},
                    onBack = { backClicks++ }
                )
            }
        }

        composeRule.onNodeWithTag("owner-sync-center-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-hero-count").assertIsDisplayed().assertTextEquals("3")
        composeRule.onNodeWithText("Antrean data offline").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-retry-failed").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-all-pending").assertIsDisplayed()

        listOf("sync-back-btn", "sync-open-status-sheet", "sync-retry-failed", "sync-all-pending").forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).getBoundsInRoot()
            assertTrue(
                "Expected $tag height >= 48.dp, got ${bounds.bottom - bounds.top}",
                (bounds.bottom - bounds.top) >= 48.dp
            )
        }

        composeRule.onNodeWithTag("sync-retry-failed").performClick()
        composeRule.onNodeWithTag("sync-all-pending").performClick()
        assertEquals(1, retryAllFailedCount)
        assertEquals(1, retryAllPendingCount)

        composeRule.onNodeWithTag("sync-lazy-list")
            .performScrollToNode(hasTestTag("sync-queue-row-3"))
        composeRule.onAllNodesWithText("Perlu ditinjau").assertCountEquals(2)
        composeRule.onNodeWithText("Periksa konflik data").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sesi kas sudah ditutup oleh perangkat lain.").assertIsDisplayed()

        composeRule.onNodeWithTag("sync-lazy-list")
            .performScrollToNode(hasTestTag("sync-review-item-3"))
        composeRule.onNodeWithTag("sync-review-item-3").performClick()
        assertEquals(3L, reviewedItemId)

        composeRule.onNodeWithTag("sync-lazy-list")
            .performScrollToNode(hasTestTag("sync-retry-item-1"))
        composeRule.onNodeWithTag("sync-retry-item-1").performClick()
        assertEquals(1L, retriedItemId)

        composeRule.onNodeWithTag("sync-lazy-list")
            .performScrollToNode(hasText("Ringkasan status"))
        composeRule.onNodeWithText("Ringkasan status").assertIsDisplayed()

        composeRule.onNodeWithTag("sync-lazy-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("sync-back-btn").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun tabletRendersNavRailAndStatusSheetActionsDismissModal() {
        var showSheet by mutableStateOf(false)
        var selectedNav: DashboardNavDestination? = null
        var retryAllPendingCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = sampleOwnerSyncState(),
                    onRetryItem = {},
                    onMarkConflictReviewed = {},
                    onRetryAllPending = { retryAllPendingCount++ },
                    onRetryAllFailed = {},
                    onDismissMessage = {},
                    showStatusSheet = showSheet,
                    onOpenStatusSheet = { showSheet = true },
                    onDismissStatusSheet = { showSheet = false },
                    onNavSelect = { selectedNav = it }
                )
            }
        }

        composeRule.onNodeWithTag("sync-hero-count").assertIsDisplayed().assertTextEquals("3")
        composeRule.onNodeWithText("Antrean data offline").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-lazy-list")
            .performScrollToNode(hasText("Ringkasan status"))
        composeRule.onNodeWithText("Ringkasan status").assertIsDisplayed()

        composeRule.onNodeWithText("Beranda").performClick()
        assertEquals(DashboardNavDestination.BERANDA, selectedNav)

        composeRule.onNodeWithTag("sync-open-status-sheet").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync-status-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Rincian sinkronisasi").assertIsDisplayed()

        composeRule.onNodeWithTag("sync-sheet-all-pending").performClick()
        composeRule.waitForIdle()
        assertEquals(1, retryAllPendingCount)
        assertEquals(false, showSheet)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun loadingSkeletonTransitionsToEmptyAllSyncedState() {
        var uiState by mutableStateOf(SyncCenterUiState(isInitialLoading = true, canRetry = true))

        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = uiState,
                    onRetryItem = {},
                    onMarkConflictReviewed = {},
                    onRetryAllPending = {},
                    onRetryAllFailed = {},
                    onDismissMessage = {}
                )
            }
        }

        composeRule.onNodeWithTag("sync-initial-skeleton").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-hero-count").assertTextEquals("\u2014")

        uiState = SyncCenterUiState(
            totalSyncedToday = 14,
            isInitialLoading = false,
            canRetry = true
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sync-hero-count").assertTextEquals("0")
        composeRule.onNodeWithTag("sync-lazy-list")
            .performScrollToNode(hasText("Semua data sudah tersinkron"))
        composeRule.onNodeWithText("Semua data sudah tersinkron").assertIsDisplayed()
    }
}

internal fun sampleOwnerSyncState(): SyncCenterUiState {
    val txPending = sampleQueueItem(
        id = 1L,
        entityType = SyncEntityType.TRANSACTION,
        entityId = 101L,
        status = SyncStatus.PENDING,
        retryCount = 0
    )
    val failedExpense = sampleQueueItem(
        id = 2L,
        entityType = SyncEntityType.CASH_EXPENSE,
        entityId = 204L,
        status = SyncStatus.FAILED,
        retryCount = 2,
        lastError = "Koneksi server terputus saat mengunggah pengeluaran kas."
    )
    val conflict = sampleQueueItem(
        id = 3L,
        entityType = SyncEntityType.CASH_SESSION,
        entityId = 309L,
        status = SyncStatus.CONFLICT,
        retryCount = 3,
        lastError = "Sesi kas sudah ditutup oleh perangkat lain."
    )

    return SyncCenterUiState(
        totalPending = 1,
        totalSyncing = 0,
        totalFailed = 1,
        totalConflict = 1,
        totalSyncedToday = 8,
        otherUsersPendingSyncCount = 2,
        queueItems = listOf(conflict, failedExpense, txPending),
        groupedItems = mapOf(
            SyncEntityType.TRANSACTION to listOf(txPending),
            SyncEntityType.CASH_EXPENSE to listOf(failedExpense),
            SyncEntityType.CASH_SESSION to listOf(conflict)
        ),
        isInitialLoading = false,
        canRetry = true
    )
}

private fun sampleQueueItem(
    id: Long,
    entityType: SyncEntityType,
    entityId: Long,
    status: SyncStatus,
    retryCount: Int,
    lastError: String? = null
): SyncQueueUiModel {
    val baseTs = 1711875600000L
    return SyncQueueUiModel(
        localId = id,
        entityType = entityType,
        entityId = entityId,
        syncStatus = status,
        retryCount = retryCount,
        lastError = lastError,
        lastErrorCode = if (status == SyncStatus.CONFLICT) "CONFLICT" else null,
        errorCategory = if (status == SyncStatus.CONFLICT) SyncErrorCategory.CONFLICT else SyncErrorCategory.NETWORK,
        conflictTitle = if (status == SyncStatus.CONFLICT) "Konflik Versi Data" else null,
        recommendation = "Periksa status sesi kas di perangkat utama sebelum menandai selesai.",
        createdAt = baseTs,
        updatedAt = baseTs + (id * 120_000L)
    )
}
