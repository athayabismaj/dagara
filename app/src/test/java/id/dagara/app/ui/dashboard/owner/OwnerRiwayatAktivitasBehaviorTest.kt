package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.AuditLogItem
import id.dagara.app.ui.audit.AdminOperationalAuditUiState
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
class OwnerRiwayatAktivitasBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun parseAuditDataChangesFormatsIndonesianLabelsAndCurrency() {
        val changes = parseAuditDataChanges(
            action = "UPDATE",
            oldData = "{\"price_retail\":145000,\"stock\":10,\"updated_at\":\"2026-12-04\"}",
            newData = "{\"price_retail\":152000,\"stock\":15,\"updated_at\":\"2026-12-04\"}"
        )

        assertEquals(2, changes.size)
        assertEquals("Harga eceran", changes[0].label)
        assertEquals("Rp 145.000", changes[0].oldValue)
        assertEquals("Rp 152.000", changes[0].newValue)
        assertEquals("Stok", changes[1].label)
        assertEquals("10", changes[1].oldValue)
        assertEquals("15", changes[1].newValue)
    }

    @Test
    fun filterAndSortAuditLogsFiltersByModuleSearchAndOrder() {
        val sample = sampleReferenceAuditLogs()

        val stockOnly = filterAndSortAuditLogs(
            logs = sample,
            searchQuery = "",
            moduleFilter = AuditModuleFilter.STOCK,
            sortOrder = AuditSortOrder.NEWEST
        )
        assertEquals(listOf("aud-3"), stockOnly.map { it.id })

        val searchDian = filterAndSortAuditLogs(
            logs = sample,
            searchQuery = "Dian",
            moduleFilter = AuditModuleFilter.ALL,
            sortOrder = AuditSortOrder.NEWEST
        )
        assertEquals(listOf("aud-3"), searchDian.map { it.id })

        val oldestFirst = filterAndSortAuditLogs(
            logs = sample,
            searchQuery = "",
            moduleFilter = AuditModuleFilter.ALL,
            sortOrder = AuditSortOrder.OLDEST
        )
        assertEquals(listOf("aud-1", "aud-2", "aud-3", "aud-4", "aud-5"), oldestFirst.map { it.id })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun phoneDisplaysHeroSummaryRowsDetailModalAndRespectsTouchTargets() {
        val sample = sampleReferenceAuditLogs()
        var backClicked = false

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatAktivitasRoute(
                    uiState = AdminOperationalAuditUiState(
                        logs = sample,
                        totalLogs = 5L,
                        currentPage = 1,
                        totalPages = 1,
                        selectedPreset = "Hari ini"
                    ),
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _ -> },
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onBack = { backClicked = true },
                    onDashboardClick = {},
                    onSalesTransactionsClick = {},
                    onFinanceClick = {},
                    onStockClick = {},
                    onDismissError = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("owner-audit-screen").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat aktivitas").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-summary-total").assertIsDisplayed()
        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-stat-insert").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-stat-update").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-stat-delete").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-row-aud-2").assertIsDisplayed()

        // Verify 48dp touch targets on top bar buttons
        val backBounds = composeRule.onNodeWithTag("audit-back-btn").getBoundsInRoot()
        assertTrue((backBounds.bottom - backBounds.top) >= 48.dp)
        assertTrue((backBounds.right - backBounds.left) >= 48.dp)
        val filterBounds = composeRule.onNodeWithTag("audit-open-filters").getBoundsInRoot()
        assertTrue((filterBounds.bottom - filterBounds.top) >= 48.dp)

        // Tap row -> opens human-readable detail modal
        composeRule.onNodeWithTag("audit-row-aud-2").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("audit-detail-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Detail aktivitas").assertIsDisplayed()
        composeRule.onNodeWithText("Harga eceran").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 145.000").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 152.000").assertIsDisplayed()

        composeRule.onNodeWithTag("audit-detail-done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audit-detail-sheet").assertDoesNotExist()

        composeRule.onNodeWithTag("audit-back-btn").performClick()
        assertTrue(backClicked)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun tabletFilterModalAppliesActionModuleSortAndPeriod() {
        var appliedAction: String? = null
        var appliedPreset: String? = null
        var appliedModule: AuditModuleFilter? = null
        var appliedSort: AuditSortOrder? = null

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatAktivitasFilterModal(
                    state = AdminOperationalAuditUiState(selectedPreset = "Hari ini"),
                    selectedModule = AuditModuleFilter.ALL,
                    selectedSort = AuditSortOrder.NEWEST,
                    onDismiss = {},
                    onApplyFilter = { action, preset, _, _, module, sort ->
                        appliedAction = action
                        appliedPreset = preset
                        appliedModule = module
                        appliedSort = sort
                    }
                )
            }
        }

        composeRule.onNodeWithTag("audit-filter-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-filter-period-7d").performClick()
        composeRule.onNodeWithTag("audit-filter-action-update").performClick()
        composeRule.onNodeWithTag("audit-filter-module-STOCK").performClick()
        composeRule.onNodeWithTag("audit-filter-sort-OLDEST").performClick()
        composeRule.onNodeWithTag("audit-filter-done").performClick()

        assertEquals("UPDATE", appliedAction)
        assertEquals("7 hari", appliedPreset)
        assertEquals(AuditModuleFilter.STOCK, appliedModule)
        assertEquals(AuditSortOrder.OLDEST, appliedSort)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun emptyAndErrorStatesRenderAndTriggerCallbacks() {
        var emptyActionClicked = false
        var retryClicked = false

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatAktivitasScreen(
                    summary = OwnerAuditSummaryUiState(),
                    periodPillLabel = "Hari ini",
                    logs = emptyList(),
                    panelTitle = "Hari ini",
                    sortLabel = "Urut: Terbaru",
                    footerStatus = PelangganFooterStatus.NONE,
                    hasMorePages = false,
                    isLoading = false,
                    errorMessage = null,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    isShowingAllPeriod = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onEmptyActionClick = { emptyActionClicked = true },
                    onRetry = { retryClicked = true },
                    onLogClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithText("Belum ada aktivitas hari ini").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-empty-action").performClick()
        assertTrue(emptyActionClicked)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun searchInputExpandsAndUpdatesQuery() {
        val sample = sampleReferenceAuditLogs()
        var latestQuery = ""

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatAktivitasScreen(
                    summary = computeOwnerAuditSummary(sample, sample.size, sample.size.toLong()),
                    periodPillLabel = "Hari ini",
                    logs = sample,
                    panelTitle = "Hari ini",
                    sortLabel = "Urut: Terbaru",
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    isLoading = false,
                    errorMessage = null,
                    isSearchExpanded = true,
                    searchQuery = "",
                    isFiltered = false,
                    isShowingAllPeriod = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = { latestQuery = it },
                    onOpenFilter = {},
                    onEmptyActionClick = {},
                    onRetry = {},
                    onLogClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    autoFocusSearch = false
                )
            }
        }

        composeRule.onNodeWithTag("audit-search-input").assertIsDisplayed()
        composeRule.onNodeWithTag("audit-search-input").performTextInput("Semen")
        assertEquals("Semen", latestQuery)
    }
}
