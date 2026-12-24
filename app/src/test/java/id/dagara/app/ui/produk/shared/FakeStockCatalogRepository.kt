package id.dagara.app.ui.produk.shared

import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.model.StockListPage
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockListSummary
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationQuery
import id.dagara.app.data.model.StockMutationSummary
import id.dagara.app.data.model.StockOpnameResult
import id.dagara.app.data.model.StockOpnameSummary
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockCatalogRepository
import java.math.BigDecimal

internal data class StockPageCall(
    val query: StockListQuery,
    val page: Int,
    val limit: Int,
    val includeSummary: Boolean,
    val includeFacets: Boolean,
)

internal data class MutationCall(val query: StockMutationQuery, val page: Int, val limit: Int)

/** Repository palsu: jawaban diatur lewat lambda, setiap panggilan dicatat. */
internal class FakeStockCatalogRepository : StockCatalogRepository {
    val pageCalls = mutableListOf<StockPageCall>()
    val mutationCalls = mutableListOf<MutationCall>()
    var onPage: suspend (StockPageCall) -> RepositoryResult<StockListPage> = { offline() }
    var onMutations: suspend (MutationCall) -> RepositoryResult<StockMutationPage> = { offline() }

    override suspend fun getPage(
        query: StockListQuery,
        page: Int,
        limit: Int,
        includeSummary: Boolean,
        includeFacets: Boolean,
    ): RepositoryResult<StockListPage> {
        val call = StockPageCall(query, page, limit, includeSummary, includeFacets)
        pageCalls += call
        return onPage(call)
    }

    override suspend fun getMutations(
        query: StockMutationQuery,
        page: Int,
        limit: Int,
    ): RepositoryResult<StockMutationPage> {
        val call = MutationCall(query, page, limit)
        mutationCalls += call
        return onMutations(call)
    }
}

internal fun testStockItem(
    id: String,
    name: String = "Produk $id",
    quantity: String = "40",
    status: CatalogStockStatus = CatalogStockStatus.SAFE,
    active: Boolean = true,
    outletId: String = "outlet-1",
    unit: String = "sak",
    minStock: String = "10",
    stockValue: Long? = 3_200_000,
    opname: StockOpnameResult? = null,
) = StockListItem(
    productId = id,
    outletId = outletId,
    sku = "SKU-$id",
    name = name,
    categoryName = "Semen & Perekat",
    unitName = unit,
    minStock = BigDecimal(minStock),
    quantity = BigDecimal(quantity),
    isActive = active,
    status = status,
    stockValue = stockValue,
    opname = opname,
)

/** Meniru server: status dan kondisi disaring, lalu dipotong per halaman. */
internal fun stockPage(server: List<StockListItem>, call: StockPageCall): StockListPage {
    val matching = server.filter { item ->
        item.name.contains(call.query.search, ignoreCase = true) &&
            when (call.query.status) {
                CatalogStatusFilter.ALL -> true
                CatalogStatusFilter.ACTIVE -> item.isActive
                CatalogStatusFilter.INACTIVE -> !item.isActive
            } &&
            when (call.query.condition) {
                StockCondition.ALL -> true
                StockCondition.RESTOCK -> item.status != CatalogStockStatus.SAFE
                StockCondition.LOW -> item.status == CatalogStockStatus.LOW
                StockCondition.OUT -> item.status == CatalogStockStatus.OUT
                StockCondition.SAFE -> item.status == CatalogStockStatus.SAFE
            }
    }
    val low = matching.count { it.status == CatalogStockStatus.LOW }.toLong()
    val out = matching.count { it.status == CatalogStockStatus.OUT }.toLong()
    return StockListPage(
        items = matching.drop((call.page - 1) * call.limit).take(call.limit),
        total = matching.size.toLong(),
        summary = StockListSummary(
            totalCount = matching.size.toLong(),
            restockCount = low + out,
            lowCount = low,
            outCount = out,
            stockValue = matching.mapNotNull { it.stockValue }.takeIf { it.isNotEmpty() }?.sum(),
            opname = StockOpnameSummary(countedCount = 0, differenceCount = 0),
        ).takeIf { call.includeSummary },
    )
}

internal fun testMutation(
    seq: Long,
    type: String = "SALE",
    change: String = "-1",
    balance: String = "0",
    occurredAt: String = "2026-12-20T03:00:00Z",
    document: String? = "TRX-$seq",
    notes: String? = null,
    createdBy: String? = null,
) = StockMutation(
    id = "m$seq",
    seq = seq,
    type = type,
    change = BigDecimal(change),
    balanceAfter = BigDecimal(balance),
    documentNumber = document,
    notes = notes,
    occurredAt = occurredAt,
    createdByName = createdBy,
)

/** Meniru server: terbaru dulu; ringkasan mencakup seluruh periode, bukan halaman ini. */
internal fun mutationPage(server: List<StockMutation>, call: MutationCall, reconciled: Boolean = true): StockMutationPage {
    val into = server.filter { it.change.signum() > 0 }.sumOf { it.change }
    val out = server.filter { it.change.signum() < 0 }.sumOf { it.change }.abs()
    val stock = server.firstOrNull()?.balanceAfter ?: BigDecimal.ZERO
    return StockMutationPage(
        outletId = call.query.outletId ?: "outlet-1",
        sku = "SKU-p1",
        productName = "Produk p1",
        categoryName = "Semen & Perekat",
        unitName = "sak",
        currentStock = stock,
        ledgerBalance = if (reconciled) stock else stock + BigDecimal.ONE,
        reconciled = reconciled,
        mutations = server.drop((call.page - 1) * call.limit).take(call.limit),
        total = server.size.toLong(),
        summary = StockMutationSummary(into, out, into - out, server.size.toLong()),
    )
}
