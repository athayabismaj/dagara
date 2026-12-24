package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CreateBatchSupplierPaymentCommand
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.PurchaseItemCommand
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.v1.PurchasingV1Api
import id.dagara.app.data.repository.RepositoryResult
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

    private fun enqueue(code: Int, body: String) =
        server.enqueue(MockResponse().setResponseCode(code).setBody(body.trimIndent()))

    /** Jatuh tempo 0 hari harus terkirim: tanpa itu server memakai termin supplier. */
    @Test
    fun purchaseDueTodayIsSentAndMethodIsLeftOutWithoutPayment() = runBlocking {
        enqueue(201, """{"data":{"id":"pur-1","purchaseNumber":"PO-1","supplierId":"sup-1","total":100000,"items":null}}""")
        val command = CreatePurchaseCommand(
            supplierId = "sup-1",
            invoiceNo = " ",
            paymentMethod = "tunai",
            amountPaid = BigDecimal.ZERO,
            notes = null,
            dueDays = 0,
            items = listOf(PurchaseItemCommand("p-1", BigDecimal("2.50"), BigDecimal("40000"))),
            idempotencyKey = "pur-key-1",
            occurredAt = "2026-12-01T05:00:00Z",
        )
        repository.createPurchase(command)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"dueDays\":0"))
        assertTrue(body.contains("\"qty\":\"2.5\""))
        assertTrue(body.contains("\"occurredAt\":\"2026-12-01T05:00:00Z\""))
        assertFalse(body.contains("paymentMethod"))
        assertFalse(body.contains("invoiceNo"))
    }

    @Test
    fun voidedPurchasesAreOnlyRequestedWhenAskedFor() = runBlocking {
        val page = """{"data":[{"id":"pur-1","supplierId":"sup-1","status":"VOIDED","total":5000,"remainingAmount":0}],
            "meta":{"page":1,"limit":20,"total":1,"totalPages":1,
            "summary":{"totalAmount":0,"transactionCount":0,"voidedCount":1}}}"""
        repeat(2) { enqueue(200, page) }
        val result = repository.getPurchases(search = null, includeSummary = true, includeVoided = true)
        val data = (result as RepositoryResult.Success).data
        assertTrue(server.takeRequest().path!!.contains("includeVoided=true"))
        assertTrue(data.data.single().isVoided)
        assertEquals(0L, data.summary!!.transactionCount)
        assertEquals(1L, data.summary!!.voidedCount)

        repository.getPurchases(search = null, includeSummary = true)
        assertFalse(server.takeRequest().path!!.contains("includeVoided"))
    }

    @Test
    fun voidSendsReasonAndKeyAndReturnsWhatReallyHappened() = runBlocking {
        enqueue(
            201,
            """
            {"data":{"id":"pur-1","purchaseNumber":"PO-1","supplierId":"sup-1","status":"VOIDED","total":560000,
              "payable":{"id":"pay-1","amount":560000,"debtDate":"2026-12-01","dueDate":"2026-12-15","isActive":false},
              "void":{"voidNumber":"VPO-1","reason":"Salah jumlah","voidedAt":"2026-12-24T03:00:00Z","voidedBy":"u-1",
                "voidedByName":"Budi","recountedProducts":[{"productId":"p-1","productName":"Semen"}]},
              "items":[{"productId":"p-1","productNameSnapshot":"Semen","unitId":"u-dus","unitSymbolSnapshot":"dus",
                "unitFactor":"40","qty":"10","baseQty":"400","unitCost":56000,"subtotal":560000}]}}
            """,
        )
        val detail = (repository.voidPurchase("pur-1", "  Salah jumlah ", "void-key-1") as RepositoryResult.Success).data
        val request = server.takeRequest()
        assertEquals("/api/v1/purchasing/purchases/pur-1/void", request.path)
        assertEquals("""{"idempotencyKey":"void-key-1","reason":"Salah jumlah"}""", request.body.readUtf8())
        assertTrue(detail.isVoided)
        assertEquals("VPO-1", detail.void!!.voidNumber)
        assertEquals("Semen", detail.void!!.recountedProducts.single().productName)
        assertEquals("2026-12-15", detail.debtDueDate)
        assertNull("nomor pembelian bukan nomor nota supplier", detail.supplierInvoiceNo)
        assertEquals("u-dus", detail.items.single().unitId)
        assertEquals(0, BigDecimal(40).compareTo(detail.items.single().unitFactor))
    }

    @Test
    fun voidRejectionKeepsCodeAndDetails() = runBlocking {
        enqueue(
            422,
            """{"error":{"code":"STOCK_INSUFFICIENT","message":"kurang",
                "details":{"items":[{"productId":"p-1","available":"3.00","requested":"100.00"}]}}}""",
        )
        val error = repository.voidPurchase("pur-1", "Salah jumlah", "void-key-1") as RepositoryResult.Error
        assertEquals(ApiErrorCodes.STOCK_INSUFFICIENT, error.code)
        assertTrue(error.details.toString().contains("100.00"))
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

    @Test
    fun createBatchSupplierPaymentSendsPayloadAndHandlesReplayAndExceedsBalance() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "data": {
                    "id": "batch-1",
                    "paymentNumber": "SPY-21122026-010",
                    "isBatch": true,
                    "allocationCount": 2,
                    "payableId": null,
                    "supplierId": "sup-1",
                    "supplierName": "PT Baja",
                    "entryType": "PAYMENT",
                    "amount": 750000,
                    "method": "TRANSFER",
                    "balanceBefore": 1000000,
                    "balanceAfter": 250000,
                    "statusAfter": "PARTIAL",
                    "paidAt": "2026-12-21T09:00:00Z",
                    "reference": "TRF-001",
                    "notes": "Cicilan 2 nota",
                    "allocations": [
                      {"id":"a-1","allocationOrder":1,"payableId":"pay-1","payableNumber":"OBP-001","amount":500000,"balanceBefore":500000,"balanceAfter":0,"statusAfter":"PAID"},
                      {"id":"a-2","allocationOrder":2,"payableId":"pay-2","purchaseNumber":"PO-002","amount":250000,"balanceBefore":500000,"balanceAfter":250000,"statusAfter":"PARTIAL"}
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val receipt = (
            repository.createBatchSupplierPayment(
                CreateBatchSupplierPaymentCommand(
                    supplierId = "sup-1",
                    amount = BigDecimal("750000"),
                    method = "transfer",
                    reference = "TRF-001",
                    notes = "Cicilan 2 nota",
                    payableIds = listOf("pay-1", "pay-2"),
                    idempotencyKey = "batch-key-1",
                    paidAt = "2026-12-21T09:00:00Z",
                )
            ) as RepositoryResult.Success
        ).data

        val req = server.takeRequest()
        assertEquals("/api/v1/purchasing/supplier-payments/batch", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("batch-key-1"))
        assertTrue(body.contains("TRANSFER"))
        assertTrue(body.contains("pay-1"))
        assertTrue(body.contains("pay-2"))
        assertTrue(body.contains("2026-12-21T09:00:00Z"))
        assertTrue(receipt.isBatch)
        assertEquals(2, receipt.allocationCount)
        assertEquals(2, receipt.allocations.size)
        assertFalse(receipt.idempotentReplay)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "id": "batch-1",
                    "paymentNumber": "SPY-21122026-010",
                    "isBatch": true,
                    "allocationCount": 2,
                    "supplierId": "sup-1",
                    "supplierName": "PT Baja",
                    "amount": 750000,
                    "method": "TRANSFER",
                    "balanceBefore": 1000000,
                    "balanceAfter": 250000,
                    "statusAfter": "PARTIAL",
                    "paidAt": "2026-12-21T09:00:00Z"
                  },
                  "meta": {"idempotentReplay": true}
                }
                """.trimIndent()
            )
        )
        val replay = (
            repository.createBatchSupplierPayment(
                CreateBatchSupplierPaymentCommand(
                    supplierId = "sup-1",
                    amount = BigDecimal("750000"),
                    method = "transfer",
                    idempotencyKey = "batch-key-1",
                )
            ) as RepositoryResult.Success
        ).data
        assertTrue(replay.idempotentReplay)

        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"error":{"code":"SUPPLIER_PAYMENT_EXCEEDS_BALANCE","message":"raw"}}"""
            )
        )
        val err = repository.createBatchSupplierPayment(
            CreateBatchSupplierPaymentCommand(
                supplierId = "sup-1",
                amount = BigDecimal("9999999"),
                method = "tunai",
                idempotencyKey = "batch-key-2",
            )
        ) as RepositoryResult.Error
        assertEquals("SUPPLIER_PAYMENT_EXCEEDS_BALANCE", err.code)
        assertEquals("Nominal pembayaran melebihi sisa hutang supplier.", err.message)
    }

    @Test
    fun getSupplierPaymentsFilteredAndDetailAndReversalErrorsWork() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {
                      "id": "batch-1",
                      "paymentNumber": "SPY-21122026-010",
                      "batchId": null,
                      "isBatch": true,
                      "allocationCount": 3,
                      "supplierId": "sup-1",
                      "supplierName": "PT Baja",
                      "entryType": "PAYMENT",
                      "isReversed": true,
                      "reversedAt": "2026-12-21T10:00:00Z",
                      "reversedByName": "Hendra",
                      "reversalReason": "Salah nominal",
                      "amount": 500000,
                      "method": "QRIS",
                      "balanceBefore": 800000,
                      "balanceAfter": 300000,
                      "statusAfter": "PARTIAL",
                      "paidAt": "2026-12-21T08:00:00Z",
                      "createdBy": "usr-1",
                      "createdByName": "Hendra"
                    }
                  ],
                  "meta": {"page":1,"limit":100,"total":1,"totalPages":1}
                }
                """.trimIndent()
            )
        )
        val filtered = (
            repository.getSupplierPaymentsFiltered(
                page = 1,
                limit = 100,
                method = "qris",
                createdByUserId = "usr-1",
                entryType = "PAYMENT",
                search = "SPY-2112",
                startDate = "2026-12-01",
                endDate = "2026-12-21",
            ) as RepositoryResult.Success
        ).data
        val path = server.takeRequest().path!!
        assertTrue(path.contains("method=QRIS"))
        assertTrue(path.contains("createdByUserId=usr-1"))
        assertTrue(path.contains("entryType=PAYMENT"))
        assertTrue(path.contains("search=SPY-2112"))
        assertTrue(path.contains("startDate=2026-12-01"))
        assertTrue(path.contains("endDate=2026-12-21"))
        val item = filtered.data.single()
        assertTrue(item.isBatch)
        assertEquals(3, item.allocationCount)
        assertEquals("usr-1", item.createdBy)
        assertEquals("Hendra", item.reversedByName)
        assertEquals("Salah nominal", item.reversalReason)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "id": "batch-1",
                    "paymentNumber": "SPY-21122026-010",
                    "isBatch": true,
                    "allocationCount": 2,
                    "supplierId": "sup-1",
                    "supplierName": "PT Baja",
                    "amount": 500000,
                    "method": "TRANSFER",
                    "balanceBefore": 800000,
                    "balanceAfter": 300000,
                    "statusAfter": "PARTIAL",
                    "paidAt": "2026-12-21T08:00:00Z",
                    "allocations": [
                      {"id":"a-1","allocationOrder":1,"payableId":"pay-1","purchaseNumber":"PO-001","amount":300000,"balanceBefore":300000,"balanceAfter":0,"statusAfter":"PAID"},
                      {"id":"a-2","allocationOrder":2,"payableId":"pay-2","payableNumber":"OBP-002","amount":200000,"balanceBefore":500000,"balanceAfter":300000,"statusAfter":"PARTIAL"}
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val detail = (repository.getSupplierPaymentDetail("batch-1") as RepositoryResult.Success).data
        assertEquals(2, detail.allocations.size)
        assertEquals("PO-001", detail.allocations[0].purchaseNumber)
        assertEquals("lunas", detail.allocations[0].statusAfter)

        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """
                {
                  "error": {
                    "code": "SUPPLIER_PAYMENT_NOT_LATEST",
                    "message": "blocked",
                    "details": {
                      "blockingItems": [
                        {"payableId":"pay-1","documentNumber":"PO-01122026-001","latestPaymentId":"pmt-9","latestPaymentNumber":"SPY-21122026-009","latestBatchId":null}
                      ]
                    }
                  }
                }
                """.trimIndent()
            )
        )
        val notLatest = repository.reverseSupplierPayment("pmt-1", "Salah nominal", "rev-2") as RepositoryResult.Error
        assertEquals("SUPPLIER_PAYMENT_NOT_LATEST", notLatest.code)
        val blockers = V1PurchasingRepository.parseBatchReversalBlockers(notLatest.details)
        assertEquals(1, blockers.size)
        assertEquals("PO-01122026-001", blockers[0].documentNumber)
        assertEquals("SPY-21122026-009", blockers[0].latestPaymentNumber)

        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """
                {
                  "error": {
                    "code": "SUPPLIER_PAYMENT_PART_OF_BATCH",
                    "message": "part of batch",
                    "details": {"batchId":"batch-99","paymentNumber":"SPY-21122026-099"}
                  }
                }
                """.trimIndent()
            )
        )
        val partOfBatch = repository.reverseSupplierPayment("pmt-child", "Salah nominal", "rev-3") as RepositoryResult.Error
        assertEquals("SUPPLIER_PAYMENT_PART_OF_BATCH", partOfBatch.code)
        val batchInfo = V1PurchasingRepository.parsePaymentPartOfBatch(partOfBatch.details)
        assertEquals("batch-99", batchInfo?.batchId)
        assertEquals("SPY-21122026-099", batchInfo?.paymentNumber)
    }

    @Test
    fun listPurchasesAndDetailUseTopLevelStatusForDpInvoiceEvenWhenPayableIsUnpaid() = runBlocking {
        val dpJson = """
            {
              "id": "pur-dp-1",
              "purchaseNumber": "PB-22122026-001",
              "outletId": "out-1",
              "outletName": "Toko Pusat",
              "supplierId": "sup-1",
              "supplierName": "PT Sumber Makmur",
              "invoiceNo": "INV-DP-001",
              "paymentMethod": "CASH",
              "subtotal": 1000000,
              "total": 1000000,
              "amountPaid": 400000,
              "status": "PARTIAL",
              "remainingAmount": 600000,
              "dueDate": "2026-12-30",
              "occurredAt": "2026-12-22T08:00:00Z",
              "createdAt": "2026-12-22T08:00:00Z",
              "payable": {
                "id": "payb-dp-1",
                "amount": 600000,
                "paidAmount": 0,
                "remainingAmount": 600000,
                "status": "UNPAID",
                "debtDate": "2026-12-22",
                "dueDate": "2026-12-30",
                "isActive": true
              }
            }
        """.trimIndent()

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[$dpJson],"meta":{"page":1,"limit":20,"total":1,"totalPages":1}}"""
            )
        )
        val page = (repository.getPurchases(page = 1, limit = 20, includeSummary = true) as RepositoryResult.Success).data
        val summaryRow = page.data.single()
        assertEquals("sebagian", summaryRow.status)
        assertEquals("sebagian", summaryRow.payableStatus)
        assertEquals(BigDecimal("600000"), summaryRow.remainingAmount)
        assertEquals("2026-12-30", summaryRow.dueDate)
        val summaryDisplay = id.dagara.app.ui.transaksi.resolvePurchaseStatusDisplay(
            status = summaryRow.status,
            remainingAmount = summaryRow.remainingAmount,
            dueDate = summaryRow.dueDate,
            today = java.time.LocalDate.of(2026, 12, 22),
            colors = id.dagara.app.ui.theme.LightDagaraColors,
        )
        assertEquals("Sebagian", summaryDisplay.label)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":$dpJson}"""))
        val detail = (repository.getPurchaseById("pur-dp-1") as RepositoryResult.Success).data
        assertEquals("sebagian", detail.status)
        assertEquals(BigDecimal("600000"), detail.remainingAmount)
        assertEquals("payb-dp-1", detail.payableId)
        assertEquals("2026-12-30", detail.dueDate)
    }

    @Test
    fun detailMapsDpPlusOneInstallmentCorrectly() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "id": "pur-dp-cicil",
                    "purchaseNumber": "PB-22122026-002",
                    "outletId": "out-1",
                    "outletName": "Toko Pusat",
                    "supplierId": "sup-1",
                    "supplierName": "PT Sumber Makmur",
                    "paymentMethod": "CASH",
                    "subtotal": 1000000,
                    "total": 1000000,
                    "amountPaid": 300000,
                    "status": "PARTIAL",
                    "remainingAmount": 500000,
                    "dueDate": "2026-12-30",
                    "occurredAt": "2026-12-22T08:00:00Z",
                    "createdAt": "2026-12-22T08:00:00Z",
                    "payable": {
                      "id": "payb-cicil-1",
                      "amount": 700000,
                      "paidAmount": 200000,
                      "remainingAmount": 500000,
                      "status": "PARTIAL",
                      "debtDate": "2026-12-22",
                      "dueDate": "2026-12-30",
                      "isActive": true
                    }
                  }
                }
                """.trimIndent()
            )
        )
        val detail = (repository.getPurchaseById("pur-dp-cicil") as RepositoryResult.Success).data
        assertEquals(BigDecimal("1000000"), detail.total)
        assertEquals(BigDecimal("300000"), detail.amountPaid)
        assertEquals(BigDecimal("500000"), detail.remainingAmount)
        assertEquals("sebagian", detail.status)
        assertEquals("payb-cicil-1", detail.payableId)
        // Total dibayar sebenarnya = total - remainingAmount = 500.000 (DP 300.000 + cicilan 200.000)
        assertEquals(BigDecimal("500000"), detail.total.subtract(detail.remainingAmount!!))
    }
}
