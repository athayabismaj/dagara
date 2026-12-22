package id.dagara.app.ui.cashier.transactions

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.theme.DagaraTheme
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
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
                flags: List<String>?,
                sort: String?,
                includeSummary: Boolean,
            ): RepositoryResult<CashTransactionPage> = getTransactions(
                page = page,
                limit = limit,
                sessionId = sessionId,
                search = search,
                receiptNumber = receiptNumber,
                cashierId = cashierId,
                customerId = customerId,
                paymentMethod = paymentMethod,
                status = status,
                startDate = startDate,
                endDate = endDate,
            )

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
            DagaraTheme {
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

        // Pilih preset "Semua" lewat lembar periode baru
        composeRule.onNodeWithTag("riwayat-penjualan-period-btn").performClick()
        composeRule.onNodeWithTag("periode-option-semua").performClick()
        composeRule.onNodeWithTag("periode-apply-btn").performClick()

        waitUntilIdle { !viewModel.uiState.value.isLoading && viewModel.uiState.value.transactions.isNotEmpty() }
        composeRule.onNodeWithTag("transaksi-sale-row-tx-semua-1").assertIsDisplayed()
        composeRule.onNodeWithText("Pak Suryadi").assertIsDisplayed()
        composeRule.onNodeWithText("Lunas", substring = true).assertIsDisplayed()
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
