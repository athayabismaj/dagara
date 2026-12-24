package id.dagara.app.ui.produk.sesuaikan

import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockAdjustmentRecord
import id.dagara.app.data.model.StockAdjustmentRecordPage
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockPosition
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockAdjustmentRepository
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Meniru aturan stok `dagara-be`: setiap mutasi menaikkan versi satu, opname ditolak bila versinya sudah berubah,
 * opname berselisih 0 tetap menaikkan versi, dan saldo awal hanya sekali untuk barang tanpa mutasi.
 */
internal class FakeStockServer(private val outletId: String = "outlet-1") : StockAdjustmentRepository {
    class Item(val name: String, var quantity: BigDecimal, var version: Long, var avgCost: Long?) {
        val mutations = mutableListOf<StockMutation>()
        val records = mutableListOf<StockAdjustmentRecord>()
    }

    val items = mutableMapOf<String, Item>()

    /** Semua kiriman yang dicoba, termasuk yang jawabannya hilang. */
    val commands = mutableListOf<StockAdjustmentCommand>()
    var user = "user-1"

    /** Membungkus satu kiriman: menahan jawaban, membuangnya, atau menolaknya. */
    var onSubmit: suspend (apply: () -> RepositoryResult<StockAdjustmentRecord>) -> RepositoryResult<StockAdjustmentRecord> = { it() }
    var onPosition: suspend (read: () -> RepositoryResult<StockPosition>) -> RepositoryResult<StockPosition> = { it() }

    fun add(id: String, quantity: String, version: Long = 5, avgCost: Long? = 46_000, isNew: Boolean = false): Item {
        val item = Item("Produk $id", BigDecimal(quantity), version, avgCost)
        if (!isNew) item.mutations += mutation(version, "PURCHASE", BigDecimal(quantity), item.quantity)
        items[id] = item
        return item
    }

    /** Penjualan dari perangkat lain. */
    fun sell(id: String, quantity: String) = move(items.getValue(id), "SALE", BigDecimal(quantity).negate())

    private fun move(item: Item, type: String, change: BigDecimal) {
        item.quantity += change
        item.version++
        item.mutations.add(0, mutation(item.version, type, change, item.quantity))
    }

    private fun mutation(seq: Long, type: String, change: BigDecimal, balance: BigDecimal) = StockMutation(
        id = "m$seq", seq = seq, type = type, change = change, balanceAfter = balance,
        documentNumber = null, notes = null, occurredAt = "2026-12-24T03:41:00Z", createdByName = null,
    )

    override suspend fun getPosition(productId: String, outletId: String?): RepositoryResult<StockPosition> = onPosition {
        val item = items[productId] ?: return@onPosition error("PRODUCT_NOT_FOUND", 404)
        RepositoryResult.Success(
            StockPosition(
                productId = productId, outletId = outletId ?: this.outletId, sku = "SKU-$productId", name = item.name,
                categoryName = "Atap", unitName = "lembar", quantity = item.quantity, version = item.version,
                avgCost = item.avgCost, mutations = item.mutations.toList(), mutationCount = item.mutations.size.toLong(),
            ),
        )
    }

    override suspend fun submit(command: StockAdjustmentCommand): RepositoryResult<StockAdjustmentRecord> {
        commands += command
        return onSubmit { apply(command) }
    }

    fun apply(command: StockAdjustmentCommand): RepositoryResult<StockAdjustmentRecord> {
        val item = items.getValue(command.productId)
        if (command.type == StockAdjustmentCommand.OPENING_BALANCE) {
            if (item.records.any { it.type == command.type }) return error(ApiErrorCodes.OPENING_BALANCE_EXISTS, 409)
            if (item.mutations.isNotEmpty()) return error(ApiErrorCodes.OPENING_BALANCE_NOT_ALLOWED, 422)
        } else if (command.expectedVersion != item.version) {
            return error(ApiErrorCodes.STOCK_VERSION_CONFLICT, 409)
        }
        move(item, command.type, command.quantity - item.quantity)
        val record = StockAdjustmentRecord(
            number = "ADJ-${command.productId}-${item.version}", type = command.type, quantityAfter = command.quantity,
            expectedVersion = command.expectedVersion, unitCost = command.unitCost,
            occurredOn = command.date ?: LocalDate.of(2026, 12, 24), createdBy = user,
        )
        item.records.add(0, record)
        return RepositoryResult.Success(record)
    }

    override suspend fun getAdjustments(productId: String, outletId: String, page: Int) =
        RepositoryResult.Success(StockAdjustmentRecordPage(items.getValue(productId).records.toList(), hasMore = false))

    companion object {
        fun <T> error(code: String, status: Int): RepositoryResult<T> =
            RepositoryResult.Error(code, "pesan server", httpStatus = status)
    }
}
