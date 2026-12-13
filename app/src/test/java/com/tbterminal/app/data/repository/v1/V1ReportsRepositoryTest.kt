package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.v1.ReportsV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1ReportsRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: V1ReportsRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ReportsV1Api::class.java)
        repository = V1ReportsRepository(reportsApiProvider = { api })
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getDashboardReport_mapsServerNumbersVerbatim() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "businessDate": "2026-12-13",
                    "timezone": "Asia/Jakarta",
                    "today": {
                      "transactionCount": 14,
                      "grossSales": 4500000,
                      "discounts": 150000,
                      "netSales": 4000000,
                      "tax": 440000,
                      "rounding": 0,
                      "totalBilled": 4440000,
                      "cogs": 2900000,
                      "grossProfit": 1100000,
                      "refunds": 222000,
                      "refundCount": 1,
                      "refundTaxableBase": 200000,
                      "refundCogsReturned": 140000,
                      "netSalesAfterRefunds": 3800000,
                      "grossProfitAfterRefunds": 1040000
                    },
                    "thisMonth": {
                      "transactionCount": 120,
                      "netSales": 42000000,
                      "totalBilled": 46620000,
                      "grossProfit": 11500000
                    },
                    "receivables": {
                      "outstandingAmount": 8500000,
                      "outstandingCount": 5,
                      "overdueAmount": 2100000,
                      "overdueCount": 2
                    },
                    "payables": {
                      "outstandingAmount": 6000000,
                      "outstandingCount": 3,
                      "overdueAmount": 1500000,
                      "overdueCount": 1
                    },
                    "lowStockProductCount": 7,
                    "openCashSessionCount": 2,
                    "pendingSyncReviewCount": 3
                  }
                }
                """.trimIndent(),
            ),
        )

        val res = repository.getDashboardReport(outletId = "outlet-1") as RepositoryResult.Success
        val req = server.takeRequest()
        assertEquals("/api/v1/reports/dashboard?outletId=outlet-1", req.path)
        assertEquals("2026-12-13", res.data.businessDate)
        assertEquals(4_000_000L, res.data.today.netSales)
        assertEquals(4_440_000L, res.data.today.totalBilled)
        assertEquals(1_100_000L, res.data.today.grossProfit)
        assertEquals(222_000L, res.data.today.refunds)
        assertEquals(3_800_000L, res.data.today.netSalesAfterRefunds)
        assertEquals(1_040_000L, res.data.today.grossProfitAfterRefunds)
        assertEquals(2_100_000L, res.data.receivables.overdueAmount)
        assertEquals(1_500_000L, res.data.payables.overdueAmount)
        assertEquals(7L, res.data.lowStockProductCount)
        assertEquals(2L, res.data.openCashSessionCount)
        assertEquals(3L, res.data.pendingSyncReviewCount)
    }

    @Test
    fun getSalesReport_sendsAllFiltersAndPreservesSeparateRefundMetrics() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "startDate": "2026-11-14",
                    "endDate": "2026-12-13",
                    "timezone": "Asia/Jakarta",
                    "summary": {
                      "transactionCount": 30,
                      "netSales": 10000000,
                      "totalBilled": 11100000,
                      "grossProfit": 3000000,
                      "refunds": 555000,
                      "refundCount": 2,
                      "refundTaxableBase": 500000,
                      "refundCogsReturned": 350000,
                      "netSalesAfterRefunds": 9500000,
                      "grossProfitAfterRefunds": 2850000
                    },
                    "daily": [
                      {
                        "date": "2026-12-12",
                        "transactionCount": 0,
                        "netSales": 0,
                        "totalBilled": 0,
                        "refunds": 555000,
                        "refundCount": 2,
                        "netSalesAfterRefunds": -500000,
                        "grossProfitAfterRefunds": -150000
                      }
                    ],
                    "byPaymentMethod": [
                      { "method": "CASH", "transactionCount": 20, "amount": 7000000 }
                    ],
                    "byCashier": [
                      { "cashierUserId": "u-1", "cashierName": "Budi", "transactionCount": 20, "netSales": 7000000, "grossProfit": 2100000 }
                    ],
                    "topProducts": [
                      { "productId": "p-1", "sku": "SMN-50", "productName": "Semen 50kg", "categoryName": "Material", "baseUnitSymbol": "zak", "quantitySold": "120.5", "sales": 7200000, "cogs": 5000000, "grossProfit": 2200000 }
                    ],
                    "byCategory": [
                      { "categoryId": "cat-1", "categoryName": "Material", "quantitySold": "120.5", "sales": 7200000, "cogs": 5000000, "grossProfit": 2200000 }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )

        val res = repository.getSalesReport(
            SalesReportFilter(
                startDate = "2026-11-14",
                endDate = "2026-12-13",
                outletId = "out-1",
                cashierId = "u-1",
                customerId = "c-1",
                productId = "p-1",
                categoryId = "cat-1",
                paymentMethod = "cash",
                topProductsLimit = 15,
            ),
        ) as RepositoryResult.Success

        val req = server.takeRequest()
        val path = req.path!!
        assertTrue(path.startsWith("/api/v1/reports/sales?"))
        assertTrue(path.contains("startDate=2026-11-14"))
        assertTrue(path.contains("endDate=2026-12-13"))
        assertTrue(path.contains("outletId=out-1"))
        assertTrue(path.contains("cashierId=u-1"))
        assertTrue(path.contains("customerId=c-1"))
        assertTrue(path.contains("productId=p-1"))
        assertTrue(path.contains("categoryId=cat-1"))
        assertTrue(path.contains("paymentMethod=CASH"))
        assertTrue(path.contains("topProductsLimit=15"))

        assertEquals(555_000L, res.data.summary.refunds)
        assertEquals(9_500_000L, res.data.summary.netSalesAfterRefunds)
        assertEquals(1, res.data.daily.size)
        assertEquals(555_000L, res.data.daily.single().metrics.refunds)
        assertEquals(0, BigDecimal("120.5").compareTo(res.data.topProducts.single().quantitySold))
        assertEquals("CASH", res.data.byPaymentMethod.single().method)
        assertEquals("Budi", res.data.byCashier.single().cashierName)
        assertEquals("Material", res.data.byCategory.single().categoryName)
    }

    @Test
    fun validateMaxReportRange_accepts366Days_andRejects367DaysLocally() = runBlocking {
        assertNull(V1ReportsRepository.validateMaxReportRange("2025-12-13", "2026-12-13"))
        val reversed = V1ReportsRepository.validateMaxReportRange("2026-12-13", "2026-12-01")
        assertEquals(ApiErrorCodes.VALIDATION_ERROR, reversed?.code)

        val err = repository.getSalesReport(
            SalesReportFilter(startDate = "2025-12-12", endDate = "2026-12-13"),
        ) as RepositoryResult.Error
        assertEquals(ApiErrorCodes.REPORT_DATE_RANGE_EXCEEDED, err.code)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun cashSessionsStockValuationAndAgingEndpoints_mapResponses() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "startDate": "2026-12-01",
                    "endDate": "2026-12-13",
                    "timezone": "Asia/Jakarta",
                    "summary": { "sessionCount": 2, "openCount": 1, "closedCount": 1, "totalExpectedCash": 1500000, "totalDifference": -5000 },
                    "byCashierTerminal": [
                      { "cashierUserId": "u-1", "cashierName": "Budi", "terminalId": "t-1", "terminalCode": "01", "sessionCount": 2, "totalExpectedCash": 1500000, "totalDifference": -5000 }
                    ],
                    "sessions": []
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "outletId": "out-1",
                    "outletName": "Toko Pusat",
                    "totalSkuCount": 1,
                    "totalQuantity": "25",
                    "totalValuation": 1250000,
                    "items": [
                      { "productId": "p-1", "sku": "CAT-5", "productName": "Cat 5kg", "categoryId": "c-1", "categoryName": "Cat", "baseUnitSymbol": "kaleng", "quantity": "25", "avgCost": 50000, "valuation": 1250000 }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "asOfDate": "2026-12-13",
                    "timezone": "Asia/Jakarta",
                    "totals": { "current": 100000, "days1To30": 200000, "days31To60": 0, "days61To90": 0, "over90": 50000, "totalOutstanding": 350000, "documentCount": 2 },
                    "parties": [
                      { "partyId": "cust-1", "partyCode": "CUS-0001", "partyName": "CV Maju", "current": 100000, "days1To30": 200000, "over90": 50000, "totalOutstanding": 350000, "documentCount": 2 }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "asOfDate": "2026-12-13",
                    "timezone": "Asia/Jakarta",
                    "totals": { "totalOutstanding": 900000, "documentCount": 1 },
                    "parties": [
                      { "partyId": "sup-1", "partyCode": "SUP-0001", "partyName": "PT Semen", "totalOutstanding": 900000, "documentCount": 1 }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )

        val sessions = repository.getCashSessionsReport(CashSessionReportFilter(startDate = "2026-12-01", endDate = "2026-12-13", status = "open")) as RepositoryResult.Success
        val reqSessions = server.takeRequest()
        assertTrue(reqSessions.path!!.startsWith("/api/v1/reports/cash-sessions?"))
        assertTrue(reqSessions.path!!.contains("status=OPEN"))
        assertEquals(2L, sessions.data.summary.sessionCount)

        val valuation = repository.getStockValuationReport(outletId = "out-1", categoryId = "c-1", search = "cat", includeZero = true) as RepositoryResult.Success
        val reqVal = server.takeRequest()
        assertTrue(reqVal.path!!.startsWith("/api/v1/reports/stock-valuation?"))
        assertTrue(reqVal.path!!.contains("includeZero=true"))
        assertEquals(1_250_000L, valuation.data.totalValuation)

        val recvAging = repository.getReceivablesAgingReport(asOfDate = "2026-12-13", customerId = "cust-1") as RepositoryResult.Success
        assertEquals("/api/v1/reports/receivables/aging?asOfDate=2026-12-13&customerId=cust-1", server.takeRequest().path)
        assertEquals("CUS-0001", recvAging.data.parties.single().partyCode)

        val payAging = repository.getPayablesAgingReport(asOfDate = "2026-12-13", supplierId = "sup-1") as RepositoryResult.Success
        assertEquals("/api/v1/reports/payables/aging?asOfDate=2026-12-13&supplierId=sup-1", server.takeRequest().path)
        assertEquals(900_000L, payAging.data.totals.totalOutstanding)
    }
}
