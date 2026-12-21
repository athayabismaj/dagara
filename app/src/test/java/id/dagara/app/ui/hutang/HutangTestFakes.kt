package id.dagara.app.ui.hutang

import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.BatchSupplierPaymentReceipt
import id.dagara.app.data.model.CreateBatchSupplierPaymentCommand
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.SupplierPayableSummary
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.model.SupplierPaymentPage
import id.dagara.app.data.model.SupplierPaymentReceipt
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.ReportsRepository
import java.math.BigDecimal
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class FakeHutangPurchasingRepository(
    var summaries: List<SupplierPayableSummary> = sampleHutangSuppliers(),
    var payables: List<SupplierPayable> = sampleHutangPayables(),
    var payments: List<SupplierPaymentEntry> = sampleHutangPayments(),
    var paymentDetailById: Map<String, SupplierPaymentEntry> = emptyMap(),
) : PurchasingRepository {
    var lastSearchQuery: String? = null
    var lastActorFilter: String? = null
    var lastMethodFilter: String? = null
    var batchCallCount: Int = 0
    val batchCommands = mutableListOf<CreateBatchSupplierPaymentCommand>()
    val reverseKeys = mutableListOf<String>()
    var batchResultProvider: ((CreateBatchSupplierPaymentCommand) -> RepositoryResult<BatchSupplierPaymentReceipt>)? = null
    var reverseResultProvider: ((String, String, String) -> RepositoryResult<SupplierPaymentEntry>)? = null
    var pendingBatchGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<SupplierPage> =
        RepositoryResult.Success(SupplierPage(emptyList(), 0L, page, limit, 1))

    override suspend fun getSupplierById(id: String, includeInactive: Boolean): RepositoryResult<Supplier> =
        RepositoryResult.Success(Supplier(id, "PT Semen Nusantara", null, null, 30, true, "", ""))

    override suspend fun activateSupplier(id: String): RepositoryResult<Supplier> = error("unused")
    override suspend fun createSupplier(name: String, phone: String?, address: String?, paymentTermDays: Int): RepositoryResult<Supplier> = error("unused")
    override suspend fun updateSupplier(id: String, name: String, phone: String?, address: String?, paymentTermDays: Int): RepositoryResult<Supplier> = error("unused")
    override suspend fun deleteSupplier(id: String): RepositoryResult<Unit> = error("unused")
    override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> = error("unused")
    override suspend fun getPurchases(page: Int, limit: Int, supplierId: String?, startDate: String?, endDate: String?): RepositoryResult<PurchaseSummaryPage> = error("unused")
    override suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail> = error("unused")

    override suspend fun getPayables(page: Int, limit: Int, supplierId: String?, status: String?): RepositoryResult<SupplierPayablePage> {
        val list = if (supplierId.isNullOrBlank()) payables else payables.filter { it.supplierId == supplierId }
        return RepositoryResult.Success(SupplierPayablePage(list, list.size.toLong(), page, limit, 1))
    }

    override suspend fun getPayableById(id: String): RepositoryResult<SupplierPayable> =
        payables.firstOrNull { it.id == id }?.let { RepositoryResult.Success(it) }
            ?: RepositoryResult.Error("PAYABLE_NOT_FOUND", "Tidak ditemukan")

    override suspend fun getPayableSupplierSummaries(): RepositoryResult<List<SupplierPayableSummary>> =
        RepositoryResult.Success(summaries)

    override suspend fun createSupplierPayment(command: CreateSupplierPaymentCommand): RepositoryResult<SupplierPaymentReceipt> =
        error("Bayar hutang harus memakai batch endpoint")

    override suspend fun createBatchSupplierPayment(command: CreateBatchSupplierPaymentCommand): RepositoryResult<BatchSupplierPaymentReceipt> {
        batchCallCount++
        batchCommands.add(command)
        pendingBatchGate?.await()
        batchResultProvider?.let { return it(command) }
        return RepositoryResult.Success(
            BatchSupplierPaymentReceipt(
                id = "batch-new-$batchCallCount",
                paymentNumber = "SPY-21122026-099",
                supplierId = command.supplierId,
                supplierName = "PT Semen Nusantara",
                amount = command.amount,
                method = command.method,
                reference = command.reference,
                notes = command.notes,
                paidAt = "2026-12-21T10:00:00Z",
                isBatch = true,
                allocationCount = command.payableIds.size.coerceAtLeast(1),
            )
        )
    }

    override suspend fun getSupplierPaymentsFiltered(
        page: Int,
        limit: Int,
        supplierId: String?,
        payableId: String?,
        method: String?,
        createdByUserId: String?,
        entryType: String?,
        search: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<SupplierPaymentPage> {
        lastSearchQuery = search
        lastActorFilter = createdByUserId
        lastMethodFilter = method
        val list = payments
            .filter { supplierId.isNullOrBlank() || it.supplierId == supplierId }
            .filter { createdByUserId.isNullOrBlank() || it.createdBy == createdByUserId }
            .filter { method.isNullOrBlank() || it.method.equals(method, ignoreCase = true) }
        return RepositoryResult.Success(SupplierPaymentPage(list, list.size.toLong(), page, limit, 1))
    }

    override suspend fun getSupplierPaymentDetail(paymentId: String): RepositoryResult<SupplierPaymentEntry> {
        val found = paymentDetailById[paymentId] ?: payments.firstOrNull { it.id == paymentId }
        return found?.let { RepositoryResult.Success(it) }
            ?: RepositoryResult.Error("SUPPLIER_PAYMENT_NOT_FOUND", "Pembayaran tidak ditemukan.")
    }

    override suspend fun reverseSupplierPayment(
        paymentId: String,
        reason: String,
        idempotencyKey: String,
    ): RepositoryResult<SupplierPaymentEntry> {
        reverseKeys.add(idempotencyKey)
        reverseResultProvider?.let { return it(paymentId, reason, idempotencyKey) }
        val existing = payments.firstOrNull { it.id == paymentId } ?: sampleHutangPayments().first()
        return RepositoryResult.Success(existing.copy(entryType = "REVERSAL", reversesPaymentId = paymentId))
    }

    override suspend fun createOpeningBalance(command: CreateOpeningPayableCommand): RepositoryResult<SupplierPayable> = error("unused")
    override suspend fun createAdjustment(command: CreatePayableAdjustmentCommand): RepositoryResult<SupplierPayable> = error("unused")
}

internal class FakePayablesAgingReportsRepository(
    var reportResult: RepositoryResult<AgingReport> = RepositoryResult.Success(
        AgingReport(
            asOfDate = "2026-12-19",
            timezone = "Asia/Jakarta",
            totals = AgingBuckets(
                current = 36_806_800L,
                days1To30 = 12_500_000L,
                days31To60 = 14_000_000L,
                days61To90 = 3_000_000L,
                over90 = 2_500_000L,
                totalOutstanding = 68_806_800L,
                documentCount = 9L,
            ),
            parties = emptyList(),
        )
    ),
) : ReportsRepository {
    var agingCalls = 0

    override suspend fun getPayablesAgingReport(asOfDate: String?, supplierId: String?): RepositoryResult<AgingReport> {
        agingCalls++
        return reportResult
    }

    override suspend fun getDashboardReport(outletId: String?): RepositoryResult<id.dagara.app.data.repository.v1.DashboardReport> = error("unused")
    override suspend fun getSalesReport(filter: id.dagara.app.data.repository.v1.SalesReportFilter): RepositoryResult<id.dagara.app.data.repository.v1.SalesReport> = error("unused")
    override suspend fun getCashSessionsReport(filter: id.dagara.app.data.repository.v1.CashSessionReportFilter): RepositoryResult<id.dagara.app.data.repository.v1.CashSessionReport> = error("unused")
    override suspend fun getStockValuationReport(
        outletId: String?,
        categoryId: String?,
        search: String?,
        includeZero: Boolean,
    ): RepositoryResult<id.dagara.app.data.repository.v1.StockValuationReport> = error("unused")
    override suspend fun getReceivablesAgingReport(asOfDate: String?, customerId: String?): RepositoryResult<AgingReport> = error("unused")
}

internal fun supplierNotLatestDetails(
    docNo: String = "PO-20112026-001",
    latestPayNo: String = "SPY-20122026-011",
): JsonObject = buildJsonObject {
    put(
        "blockingItems",
        buildJsonArray {
            add(
                buildJsonObject {
                    put("payableId", "pay-1")
                    put("documentNumber", docNo)
                    put("latestPaymentId", "pmt-latest")
                    put("latestPaymentNumber", latestPayNo)
                }
            )
        },
    )
}

internal fun supplierPartOfBatchDetails(
    batchId: String = "sp-batch-1",
    paymentNumber: String = "SPY-19122026-003",
): JsonObject = buildJsonObject {
    put("batchId", batchId)
    put("paymentNumber", paymentNumber)
}
