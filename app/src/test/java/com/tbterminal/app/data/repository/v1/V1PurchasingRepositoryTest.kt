package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CreateOpeningPayableCommand
import com.tbterminal.app.data.model.CreatePayableAdjustmentCommand
import com.tbterminal.app.data.model.CreatePurchaseCommand
import com.tbterminal.app.data.model.CreateSupplierPaymentCommand
import com.tbterminal.app.data.model.PurchaseItemCommand
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.v1.PurchasingV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1PurchasingRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: V1PurchasingRepository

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
            .create(PurchasingV1Api::class.java)
        repository = V1PurchasingRepository(
            purchasingApiProvider = { api },
            idempotencyKeyGenerator = { "fixed-id" },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun suppliersMapCodeAndStatusAndHandleDuplicateName() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {"id":"sup-1","code":"SUP-0001","name":"PT Baja","paymentTermDays":14,"outstandingAmount":500000,"isActive":true}
                  ],
                  "meta": {"page":1,"limit":20,"total":1,"totalPages":1}
                }
                """.trimIndent()
            )
        )
        val page = (repository.getSuppliers(page = 1, limit = 20, status = "aktif") as RepositoryResult.Success).data
        assertTrue(server.takeRequest().path!!.contains("status=active"))
        assertEquals("SUP-0001", page.data.single().code)

        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"error":{"code":"DUPLICATE_NAME","message":"exists"}}"""
            )
        )
        val err = repository.createSupplier("PT Baja") as RepositoryResult.Error
        assertEquals(ApiErrorCodes.DUPLICATE_NAME, err.code)
    }

    @Test
    fun createPurchaseSendsIdempotencyUnitIdOutletAndParsesAvgCostBeforeAfterAndNullablePayable() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "data": {
                    "id": "pur-1",
                    "purchaseNumber": "PO-13122026-01-001",
                    "outletId": "out-1",
                    "outletName": "Toko Pusat",
                    "supplierId": "sup-1",
                    "supplierName": "PT Baja",
                    "subtotal": 1200000,
                    "total": 1200000,
                    "amountPaid": 1200000,
                    "paymentMethod": "CASH",
                    "occurredAt": "2026-12-13T09:00:00Z",
                    "payable": null,
                    "items": [
                      {
                        "id": "pi-1",
                        "productId": "p-1",
                        "productNameSnapshot": "Semen",
                        "unitId": "u-sak",
                        "unitSymbolSnapshot": "sak",
                        "unitFactor": "1",
                        "qty": "10",
                        "baseQty": "10",
                        "unitCost": 120000,
                        "baseUnitCost": 120000,
                        "subtotal": 1200000,
                        "avgCostBefore": 100000,
                        "avgCostAfter": 110000
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val receipt = (
            repository.createPurchase(
                CreatePurchaseCommand(
                    supplierId = "sup-1",
                    invoiceNo = null,
                    paymentMethod = "tunai",
                    amountPaid = BigDecimal("1200000"),
                    notes = null,
                    dueDays = 0,
                    items = listOf(PurchaseItemCommand("p-1", BigDecimal("10"), BigDecimal("120000"), unitId = "u-sak")),
                    idempotencyKey = "pur-key-1",
                    outletId = "out-1",
                )
            ) as RepositoryResult.Success
        ).data

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("pur-key-1"))
        assertTrue(body.contains("u-sak"))
        assertTrue(body.contains("out-1"))
        assertEquals("PO-13122026-01-001", receipt.purchaseNumber)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "id": "pur-1",
                    "purchaseNumber": "PO-13122026-01-001",
                    "outletName": "Toko Pusat",
                    "supplierId": "sup-1",
                    "supplierName": "PT Baja",
                    "total": 1200000,
                    "amountPaid": 1200000,
                    "occurredAt": "2026-12-13T09:00:00Z",
                    "payable": null,
                    "items": [
                      {
                        "id": "pi-1",
                        "productId": "p-1",
                        "productNameSnapshot": "Semen",
                        "unitSymbolSnapshot": "sak",
                        "qty": "10",
                        "baseQty": "10",
                        "unitCost": 120000,
                        "subtotal": 1200000,
                        "avgCostBefore": 100000,
                        "avgCostAfter": 110000
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val detail = (repository.getPurchaseById("pur-1") as RepositoryResult.Success).data
        assertNull(detail.payableStatus)
        assertEquals(0, BigDecimal("100000").compareTo(detail.items.single().avgCostBefore))
        assertEquals(0, BigDecimal("110000").compareTo(detail.items.single().avgCostAfter))
    }

    @Test
    fun payablesAndSupplierPaymentsAndReversalMapPrefixesAndStatusCleanly() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {
                      "id": "pay-1",
                      "payableNumber": "OBP-13122026-01-001",
                      "supplierId": "sup-1",
                      "supplierCode": "SUP-0001",
                      "supplierName": "PT Baja",
                      "source": "OPENING_BALANCE",
                      "amount": 500000,
                      "paidAmount": 200000,
                      "remainingAmount": 300000,
                      "status": "PARTIAL",
                      "dueDate": "2026-12-10",
                      "isOverdue": true,
                      "payments": [
                        {
                          "id": "pmt-1",
                          "paymentNumber": "SPY-13122026-01-001",
                          "payableId": "pay-1",
                          "supplierId": "sup-1",
                          "supplierName": "PT Baja",
                          "entryType": "PAYMENT",
                          "isReversed": false,
                          "amount": 200000,
                          "method": "CASH",
                          "balanceBefore": 500000,
                          "balanceAfter": 300000,
                          "statusAfter": "PARTIAL",
                          "paidAt": "2026-12-11T10:00:00Z"
                        }
                      ]
                    }
                  ],
                  "meta": {"page":1,"limit":20,"total":1,"totalPages":1}
                }
                """.trimIndent()
            )
        )
        val payables = (
            repository.getPayables(status = "sebagian", dueFilter = "OVERDUE") as RepositoryResult.Success
        ).data
        val qPath = server.takeRequest().path!!
        assertTrue(qPath.contains("status=PARTIAL"))
        assertTrue(qPath.contains("dueFilter=OVERDUE"))
        val p = payables.data.single()
        assertEquals("OBP-13122026-01-001", p.payableNumber)
        assertEquals("sebagian", p.status)
        assertEquals("SPY-13122026-01-001", p.payments.single().paymentNumber)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "id": "pmt-rev-1",
                    "paymentNumber": "SPY-13122026-01-002",
                    "payableId": "pay-1",
                    "supplierId": "sup-1",
                    "supplierName": "PT Baja",
                    "entryType": "REVERSAL",
                    "reversesPaymentId": "pmt-1",
                    "isReversed": false,
                    "amount": 200000,
                    "method": "CASH",
                    "balanceBefore": 300000,
                    "balanceAfter": 500000,
                    "statusAfter": "UNPAID",
                    "paidAt": "2026-12-13T11:00:00Z"
                  }
                }
                """.trimIndent()
            )
        )
        val rev = (repository.reverseSupplierPayment("pmt-1", "Salah nominal bayar", "rev-key-1") as RepositoryResult.Success).data
        val revReq = server.takeRequest()
        assertEquals("/api/v1/purchasing/supplier-payments/pmt-1/reversal", revReq.path)
        assertEquals("REVERSAL", rev.entryType)
        assertEquals("belum_lunas", rev.statusAfter)
        assertFalse(rev.id.isBlank())
    }
}
