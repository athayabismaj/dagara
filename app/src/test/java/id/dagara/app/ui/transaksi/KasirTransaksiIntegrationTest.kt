package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.ui.offline.LocalPendingTransactionUi
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class KasirTransaksiIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun cashierHistoryRendersPendingCardOfflineLabelAndTriggersSyncCallbacks() {
        var syncedId: Long? = null
        var syncAllClicked = false
        val pending = listOf(
            LocalPendingTransactionUi(
                localId = 42L,
                transactionCode = "LOK-2212-042",
                occurredAt = 1_766_373_300_000L,
                total = BigDecimal("150000"),
                paidAmount = BigDecimal("150000"),
                remainingAmount = BigDecimal.ZERO,
                syncStatus = SyncStatus.PENDING,
            )
        )

        composeRule.setContent {
            DagaraTheme {
                RiwayatPenjualanScreen(
                    state = RiwayatPenjualanUiState(
                        items = emptyList(),
                        localPendingTransactions = pending,
                        isLoading = false,
                        isOfflineData = true,
                        offlineDataLabel = "Data offline per 22 Des 10:15",
                        today = sampleToday,
                    ),
                    canViewReviewFlags = false,
                    showBackButton = false,
                    onBack = {},
                    onSearchQueryChange = {},
                    onApplyPeriod = { _, _, _ -> },
                    onSeeAllDates = {},
                    onApplyFilter = {},
                    onRemoveFilterChip = {},
                    onResetFilters = {},
                    onFilterDraftChanged = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onRefresh = null,
                    onDismissError = {},
                    onSaleClick = {},
                    onSyncLocalClick = { syncedId = it },
                    onSyncAllLocalClick = { syncAllClicked = true },
                    colors = LightDagaraColors,
                )
            }
        }

        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("Data offline per 22 Des 10:15").assertIsDisplayed()
        composeRule.onNodeWithText("Transaksi Offline Belum Tersinkron").assertIsDisplayed()
        composeRule.onNodeWithText("LOK-2212-042").assertIsDisplayed()

        composeRule.onNodeWithText("Sinkronkan").performClick()
        assertEquals(42L, syncedId)

        composeRule.onNodeWithText("Sinkronkan Semua").performClick()
        assertTrue(syncAllClicked)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierHistoryScreenDisplaysServerSummaryAndDailyTotalsOnlineAndHidesOffline() {
        val summary = HistoryListSummary(
            totalAmount = 650_000L,
            transactionCount = 4L,
            voidedCount = 1L,
            unpaidAmount = 150_000L,
            unpaidCount = 1L,
        )
        val dailyTotals = mapOf(
            "2026-12-22" to HistoryDailyTotal("2026-12-22", 650_000L, 4L, 1L),
        )
        var isOffline by androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            DagaraTheme {
                RiwayatPenjualanScreen(
                    state = RiwayatPenjualanUiState(
                        items = listOf(sampleSalesList().first()),
                        summary = if (isOffline) null else summary,
                        dailyTotals = if (isOffline) emptyMap() else dailyTotals,
                        totalCount = 4L,
                        isLoading = false,
                        isOfflineData = isOffline,
                        offlineDataLabel = if (isOffline) "Data offline per 22 Des 10:15" else null,
                        today = sampleToday,
                    ),
                    canViewReviewFlags = false,
                    showBackButton = false,
                    onBack = {},
                    onSearchQueryChange = {},
                    onApplyPeriod = { _, _, _ -> },
                    onSeeAllDates = {},
                    onApplyFilter = {},
                    onRemoveFilterChip = {},
                    onResetFilters = {},
                    onFilterDraftChanged = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onRefresh = null,
                    onDismissError = {},
                    onSaleClick = {},
                    colors = LightDagaraColors,
                )
            }
        }

        // Online: ringkasan server + voidedCount + total harian tampil.
        composeRule.onNodeWithText("Rp 650.000").assertIsDisplayed()
        composeRule.onNodeWithText("4 transaksi · 1 dibatalkan").assertIsDisplayed()
        composeRule.onNodeWithText("4 transaksi · 1 dibatalkan · Rp 650.000").assertIsDisplayed()

        // Offline: nominal ringkasan & total harian disembunyikan, label offline tampil.
        isOffline = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 650.000").assertDoesNotExist()
        composeRule.onNodeWithText("4 transaksi · 1 dibatalkan · Rp 650.000").assertDoesNotExist()
    }
}
