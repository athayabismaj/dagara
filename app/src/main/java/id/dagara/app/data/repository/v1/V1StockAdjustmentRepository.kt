package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockAdjustmentRecord
import id.dagara.app.data.model.StockAdjustmentRecordPage
import id.dagara.app.data.model.StockPosition
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.OpeningBalanceV1Request
import id.dagara.app.data.remote.v1.StockAdjustmentV1Dto
import id.dagara.app.data.remote.v1.StockCardV1Dto
import id.dagara.app.data.remote.v1.StockMovementV1Dto
import id.dagara.app.data.remote.v1.StockOpnameV1Request
import id.dagara.app.data.remote.v1.stockListMeta
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockAdjustmentRepository
import id.dagara.app.data.repository.toRepositoryResult
import java.time.LocalDate

class V1StockAdjustmentRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
) : StockAdjustmentRepository {

    override suspend fun getPosition(productId: String, outletId: String?): RepositoryResult<StockPosition> = safeApiCall {
        inventoryApiProvider().getStockCard(
            productId = productId,
            outletId = outletId?.takeIf(String::isNotBlank),
            page = 1,
            limit = RECENT_MUTATIONS,
            includeSummary = true,
        )
    }.toRepositoryResult { envelope ->
        val total = envelope.stockListMeta()?.total
        val card = envelope.data
        // Stok dan outlet tidak boleh ditebak: angka ini menjadi dasar stok akhir yang dikirim.
        if (total == null || card == null || card.outletId.isBlank()) {
            invalid("Stok dari server tidak lengkap. Coba lagi.")
        } else {
            RepositoryResult.Success(card.toPosition(total))
        }
    }

    override suspend fun submit(command: StockAdjustmentCommand): RepositoryResult<StockAdjustmentRecord> = safeApiCall {
        if (command.type == StockAdjustmentCommand.OPENING_BALANCE) {
            inventoryApiProvider().createOpeningBalance(
                OpeningBalanceV1Request(
                    outletId = command.outletId,
                    productId = command.productId,
                    date = requireNotNull(command.date).toString(),
                    quantity = command.quantity.stripTrailingZeros().toPlainString(),
                    unitCost = requireNotNull(command.unitCost),
                    note = command.notes,
                ),
            )
        } else {
            inventoryApiProvider().executeStockOpname(
                StockOpnameV1Request(
                    outletId = command.outletId,
                    productId = command.productId,
                    adjustmentType = command.type,
                    actualQty = command.quantity.stripTrailingZeros().toPlainString(),
                    expectedVersion = requireNotNull(command.expectedVersion),
                    unitCost = command.unitCost,
                    notes = command.notes.ifEmpty { null },
                ),
            )
        }
    }.toRepositoryResult { envelope ->
        envelope.data?.let { RepositoryResult.Success(it.toRecord()) } ?: invalid("Jawaban penyesuaian stok tidak lengkap.")
    }

    override suspend fun getAdjustments(
        productId: String,
        outletId: String,
        page: Int,
    ): RepositoryResult<StockAdjustmentRecordPage> = safeApiCall {
        inventoryApiProvider().listStockAdjustments(page = page, limit = PAGE_SIZE, outletId = outletId, productId = productId)
    }.toRepositoryResult { envelope ->
        val total = envelope.stockListMeta()?.total
        val rows = envelope.data
        if (total == null || rows == null) {
            invalid("Riwayat penyesuaian dari server tidak lengkap. Coba lagi.")
        } else {
            RepositoryResult.Success(StockAdjustmentRecordPage(rows.map { it.toRecord() }, hasMore = page.toLong() * PAGE_SIZE < total))
        }
    }

    private fun invalid(message: String) = RepositoryResult.Error(V1ProductCatalogRepository.INVALID_RESPONSE, message)

    companion object {
        const val RECENT_MUTATIONS = 50
        const val PAGE_SIZE = 100
    }
}

private fun StockCardV1Dto.toPosition(total: Long) = StockPosition(
    productId = productId,
    outletId = outletId,
    sku = sku,
    name = productName,
    categoryName = categoryName.orEmpty(),
    unitName = baseUnitSymbol,
    quantity = currentStock,
    version = version,
    avgCost = avgCost,
    mutations = movements.map(StockMovementV1Dto::toMutation),
    mutationCount = total,
)

private fun StockAdjustmentV1Dto.toRecord() = StockAdjustmentRecord(
    number = adjustmentNumber,
    type = adjustmentType,
    quantityAfter = qtyAfter,
    expectedVersion = expectedVersion,
    unitCost = unitCost,
    occurredOn = runCatching { LocalDate.parse(occurredOn) }.getOrNull(),
    createdBy = createdBy,
)
