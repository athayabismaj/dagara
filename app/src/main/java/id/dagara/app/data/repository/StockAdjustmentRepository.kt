package id.dagara.app.data.repository

import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockAdjustmentRecord
import id.dagara.app.data.model.StockAdjustmentRecordPage
import id.dagara.app.data.model.StockPosition

/** Stok, versi, dan penyesuaian untuk form Sesuaikan stok. Server tidak menyediakan kunci idempotensi di sini. */
interface StockAdjustmentRepository {
    /** [outletId] kosong = outlet bawaan; outlet sebenarnya ada di jawabannya. */
    suspend fun getPosition(productId: String, outletId: String?): RepositoryResult<StockPosition>

    suspend fun submit(command: StockAdjustmentCommand): RepositoryResult<StockAdjustmentRecord>

    /** Terbaru lebih dulu, tanpa koreksi harga beli. */
    suspend fun getAdjustments(productId: String, outletId: String, page: Int): RepositoryResult<StockAdjustmentRecordPage>
}
