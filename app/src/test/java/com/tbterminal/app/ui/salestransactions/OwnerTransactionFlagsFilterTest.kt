package com.tbterminal.app.ui.salestransactions

import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.model.CashTransactionPage
import com.tbterminal.app.data.remote.v1.CashSessionV1Api
import com.tbterminal.app.data.remote.v1.TransactionV1Api
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.IdempotencyKeyLedger
import com.tbterminal.app.data.repository.v1.V1CashReconciliationRepository
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerTransactionFlagsFilterTest {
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
    fun v1RepositoryForwardsFlagsQueryParamsAndMapsResponseFlags() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val json = Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(TransactionV1Api::class.java)

            val legacyStub = Proxy.newProxyInstance(
                CashReconciliationRepository::class.java.classLoader,
                arrayOf(CashReconciliationRepository::class.java),
            ) { _, _, _ -> throw AssertionError("Unexpected fallback to legacy") } as CashReconciliationRepository

            val cashSessionApiStub = Proxy.newProxyInstance(
                CashSessionV1Api::class.java.classLoader,
                arrayOf(CashSessionV1Api::class.java),
            ) { _, _, _ -> throw AssertionError("Unexpected CashSessionV1Api call") } as CashSessionV1Api

            val repo = V1CashReconciliationRepository(
                apiProvider = { cashSessionApiStub },
                legacy = legacyStub,
                keyLedger = IdempotencyKeyLedger(null),
                deviceIdProvider = { "dev-1" },
                currentUserIdProvider = { "owner-1" },
                localTerminalCodeProvider = { "01" },
                transactionApiProvider = { api },
            )

            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "data": [
                        {
                          "id": "trx-1",
                          "receiptNumber": "TRX-20261213-0001",
                          "cashSessionId": "sess-1",
                          "cashierName": "Dian",
                          "paymentType": "CREDIT",
                          "status": "CREDIT",
                          "total": 450000,
                          "paidAmount": 0,
                          "remainingAmount": 450000,
                          "occurredAt": "2026-12-13T10:00:00Z",
                          "flags": ["CREDIT_LIMIT_EXCEEDED_OFFLINE", "CLIENT_VALUES_ACCEPTED_BY_OWNER"]
                        }
                      ],
                      "meta": { "page": 1, "limit": 50, "total": 1, "totalPages": 1 }
                    }
                    """.trimIndent(),
                ),
            )

            val res = repo.getTransactions(
                page = 1,
                limit = 50,
                sessionId = null,
                flags = listOf("CREDIT_LIMIT_EXCEEDED_OFFLINE", "CLIENT_VALUES_ACCEPTED_BY_OWNER"),
            ) as RepositoryResult.Success

            val req = server.takeRequest()
            assertTrue(req.path!!.contains("flags=CREDIT_LIMIT_EXCEEDED_OFFLINE"))
            assertTrue(req.path!!.contains("flags=CLIENT_VALUES_ACCEPTED_BY_OWNER"))
            assertEquals(
                listOf("CREDIT_LIMIT_EXCEEDED_OFFLINE", "CLIENT_VALUES_ACCEPTED_BY_OWNER"),
                res.data.data.single().flags,
            )
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun adminHistoryViewModelForwardsSelectedFlagsToRepository() = runTest(dispatcher) {
        var capturedFlags: List<String>? = null
        val repo = Proxy.newProxyInstance(
            CashReconciliationRepository::class.java.classLoader,
            arrayOf(CashReconciliationRepository::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getTransactions" -> {
                    @Suppress("UNCHECKED_CAST")
                    capturedFlags = if ((args?.size ?: 0) >= 12) args!![11] as? List<String> else null
                    RepositoryResult.Success(
                        CashTransactionPage(
                            data = listOf(
                                CashTransaction(
                                    id = "trx-2",
                                    receiptId = "TRX-002",
                                    sessionId = "sess-1",
                                    customerId = null,
                                    customerName = "Pak Adi",
                                    cashierName = "Dian",
                                    paymentMethods = listOf("tunai"),
                                    type = "SALE",
                                    status = "Lunas",
                                    total = BigDecimal("100000"),
                                    paidAmount = BigDecimal("100000"),
                                    remainingAmount = BigDecimal.ZERO,
                                    createdAt = "2026-12-13T09:00:00Z",
                                    flags = listOf("OCCURRED_AT_ADJUSTED_BY_OWNER"),
                                ),
                            ),
                            total = 1L,
                            page = 1,
                            limit = 50,
                            totalPages = 1,
                        ),
                    )
                }
                "observeActiveSessionTransactions" -> null
                else -> null
            }
        } as CashReconciliationRepository

        val vm = AdminTransactionHistoryViewModel(repository = repo)
        advanceUntilIdle()

        vm.applyFilters(
            status = "Semua",
            paymentMethod = "Semua",
            startDateStr = null,
            endDateStr = null,
            preset = "Semua",
            sortOrder = SalesSortOrder.Newest,
            selectedFlags = listOf("OCCURRED_AT_ADJUSTED_BY_OWNER"),
        )
        advanceUntilIdle()

        assertEquals(listOf("OCCURRED_AT_ADJUSTED_BY_OWNER"), capturedFlags)
        assertEquals(listOf("OCCURRED_AT_ADJUSTED_BY_OWNER"), vm.uiState.value.selectedFlags)
        assertEquals(listOf("OCCURRED_AT_ADJUSTED_BY_OWNER"), vm.uiState.value.transactions.single().flags)
    }
}
