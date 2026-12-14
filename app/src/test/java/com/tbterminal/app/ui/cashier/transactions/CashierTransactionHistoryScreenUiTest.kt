package com.tbterminal.app.ui.cashier.transactions

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.model.CashTransactionPage
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.ui.dashboard.owner.OwnerRiwayatPenjualanRoute
import com.tbterminal.app.ui.dashboard.owner.OwnerSalesFilterModal
import com.tbterminal.app.ui.salestransactions.AdminTransactionHistoryUiState
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class CashierTransactionHistoryScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun datePickerDialogInMonthModePreservesMultiDayRangeInSalesFilterModal() {
        var appliedStart: String? = null
        var appliedEnd: String? = null
        var appliedPreset: String? = null

        composeRule.setContent {
            TbterminalappTheme {
                OwnerSalesFilterModal(
                    state = AdminTransactionHistoryUiState(
                        selectedPreset = "Hari ini",
                        startDate = "2026-12-14",
                        endDate = "2026-12-14",
                    ),
                    onDismiss = {},
                    onApplyFilter = { _, _, start, end, preset, _ ->
                        appliedStart = start
                        appliedEnd = end
                        appliedPreset = preset
                    },
                    businessZone = ZoneId.of("Asia/Jakarta"),
                )
            }
        }

        // Pilih chip Bulan ini agar dialog terbuka dalam mode Bulan, lalu buka pemilih tanggal
        composeRule.onNodeWithTag("sales-filter-period-Bulan ini").performClick()
        composeRule.onNodeWithTag("sales-history-custom-date-btn").performClick()
        composeRule.onNodeWithText("Pilih Bulan").assertIsDisplayed()
        composeRule.onAllNodesWithText("Terapkan").onLast().performClick()

        // Terapkan filter dari OwnerSalesFilterModal -> startDate dan endDate harus tetap rentang multi-hari
        composeRule.onNodeWithTag("sales-history-filter-done").performClick()

        assertEquals("Kustom", appliedPreset)
        assertNotNull(appliedStart)
        assertNotNull(appliedEnd)
        assertNotEquals("Rentang multi-hari tidak boleh terlipat menjadi 1 hari", appliedStart, appliedEnd)
        val start = LocalDate.parse(appliedStart)
        val end = LocalDate.parse(appliedEnd)
        assertEquals(1, start.dayOfMonth)
        assertEquals(start.lengthOfMonth(), end.dayOfMonth)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun ownerRiwayatPenjualanRouteAccumulatesPaginatedPagesAndSurfacesErrors() {
        val stateHolder = androidx.compose.runtime.mutableStateOf(
            AdminTransactionHistoryUiState(
                transactions = listOf(
                    CashTransaction(
                        id = "tx-1",
                        receiptId = "TRX-001",
                        sessionId = "s-1",
                        customerId = null,
                        customerName = "Pelanggan Satu",
                        cashierName = "Budi Santoso",
                        paymentMethods = listOf("cash"),
                        type = "SALE",
                        status = "PAID",
                        total = BigDecimal("100000"),
                        paidAmount = BigDecimal("100000"),
                        remainingAmount = BigDecimal.ZERO,
                        createdAt = "2026-12-13T10:00:00Z",
                    )
                ),
                page = 1,
                totalPages = 2,
                total = 2,
                isLoading = false,
                hasMorePages = true,
                selectedPreset = "Semua",
                startDate = null,
                endDate = null,
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerRiwayatPenjualanRoute(
                    uiState = stateHolder.value,
                    isSearchExpanded = false,
                    showFilterPopup = false,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onDismissFilter = {},
                    onApplyFilter = { _, _, _, _, _, _ -> },
                    onResetAllFilters = {},
                    onSyncClick = {},
                    onSyncAllClick = {},
                    onRefresh = {},
                    onLoadNextPage = {},
                    onRetryLoadMore = {},
                    onReceiptClick = {},
                    onBack = {},
                    onDashboardClick = {},
                    onProductsClick = {},
                    onReceivablesClick = {},
                    onSettingsClick = {},
                    onDismissError = {},
                    autoFocusSearch = false,
                )
            }
        }

        composeRule.onNodeWithTag("owner-sales-lazy-list")
            .performScrollToNode(hasTestTag("sales-row-tx-1"))
        composeRule.onNodeWithText("TRX-001 \u00B7 Lunas").assertIsDisplayed()

        // Simulasikan halaman 2 masuk
        composeRule.runOnIdle {
            stateHolder.value = stateHolder.value.copy(
                transactions = listOf(
                    CashTransaction(
                        id = "tx-2",
                        receiptId = "TRX-002",
                        sessionId = "s-1",
                        customerId = null,
                        customerName = "Pelanggan Dua",
                        cashierName = "Budi Santoso",
                        paymentMethods = listOf("qris"),
                        type = "SALE",
                        status = "PAID",
                        total = BigDecimal("250000"),
                        paidAmount = BigDecimal("250000"),
                        remainingAmount = BigDecimal.ZERO,
                        createdAt = "2026-12-12T10:00:00Z",
                    )
                ),
                page = 2,
                totalPages = 2,
                total = 2,
                hasMorePages = false,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("owner-sales-lazy-list")
            .performScrollToNode(hasTestTag("sales-row-tx-2"))
        composeRule.onNodeWithText("TRX-002 \u00B7 Lunas").assertIsDisplayed()
        composeRule.onNodeWithTag("sales-summary-count").assertTextEquals("2 transaksi")

        // Simulasikan error server pada muat ulang filter halaman 1
        composeRule.runOnIdle {
            stateHolder.value = AdminTransactionHistoryUiState(
                transactions = emptyList(),
                page = 1,
                totalPages = 1,
                total = 0,
                isLoading = false,
                error = "Filter status tidak valid",
                selectedPreset = "Semua",
                startDate = null,
                endDate = null,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Filter status tidak valid").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierTransactionHistoryScreenLoadsOnceOnEntryAndDisplaysSemuaDataAfterSwitch() {
        var getTransactionsCalls = 0
        val proxy = Proxy.newProxyInstance(
            CashReconciliationRepository::class.java.classLoader,
            arrayOf(CashReconciliationRepository::class.java),
        ) { _, _, _ -> throw AssertionError("Unexpected call") } as CashReconciliationRepository

        val repo = object : CashReconciliationRepository by proxy {
            override suspend fun getActiveSession(): RepositoryResult<CashSession?> =
                RepositoryResult.Success(null)

            override suspend fun getTransactions(
                page: Int,
                limit: Int,
                sessionId: String?,
                search: String?,
                receiptNumber: String?,
                cashierId: String?,
                customerId: String?,
                paymentMethod: String?,
                status: String?,
                startDate: String?,
                endDate: String?,
            ): RepositoryResult<CashTransactionPage> {
                getTransactionsCalls++
                val rows = if (startDate == null && endDate == null) {
                    listOf(
                        CashTransaction(
                            id = "tx-semua-1",
                            receiptId = "TRX-SEMUA-001",
                            sessionId = "s-1",
                            customerId = null,
                            customerName = "Pak Suryadi",
                            cashierId = "kasir-1",
                            cashierName = "Budi Santoso",
                            paymentMethods = listOf("qris"),
                            type = "SALE",
                            status = "PAID",
                            total = BigDecimal("350000"),
                            paidAmount = BigDecimal("350000"),
                            remainingAmount = BigDecimal.ZERO,
                            createdAt = "2026-12-10T08:00:00Z",
                        )
                    )
                } else {
                    emptyList()
                }
                return RepositoryResult.Success(
                    CashTransactionPage(
                        data = rows,
                        total = rows.size.toLong(),
                        page = page,
                        limit = limit,
                        totalPages = 1,
                    )
                )
            }
        }

        val viewModel = CashierTransactionHistoryViewModel(
            repository = repo,
            clockMillis = { Instant.parse("2026-12-14T03:00:00Z").toEpochMilli() },
        )

        composeRule.setContent {
            TbterminalappTheme {
                CashierTransactionHistoryScreen(
                    name = "Budi Santoso",
                    role = "KASIR",
                    cashReconciliationRepository = repo,
                    onDashboardClick = {},
                    onPosClick = {},
                    onReceiptClick = {},
                    onLogout = {},
                    businessZone = ZoneId.of("Asia/Jakarta"),
                    viewModel = viewModel,
                )
            }
        }

        waitUntilIdle { !viewModel.uiState.value.isLoading }
        assertEquals(1, getTransactionsCalls)

        // Pilih preset "Semua" lewat modal filter
        composeRule.onNodeWithTag("sales-history-open-filters").performClick()
        composeRule.onNodeWithTag("sales-filter-period-Semua").performClick()
        composeRule.onNodeWithTag("sales-history-filter-done").performClick()

        waitUntilIdle { !viewModel.uiState.value.isLoading && viewModel.uiState.value.transactions.isNotEmpty() }
        composeRule.onNodeWithTag("owner-sales-lazy-list")
            .performScrollToNode(hasTestTag("sales-row-tx-semua-1"))
        composeRule.onNodeWithText("TRX-SEMUA-001 \u00B7 Lunas").assertIsDisplayed()
        assertEquals(2, getTransactionsCalls)
    }

    private fun waitUntilIdle(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            if (condition()) return
            Thread.sleep(10L)
        }
        composeRule.waitForIdle()
    }
}
