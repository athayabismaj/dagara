package id.dagara.app.data.repository

import id.dagara.app.data.model.OpeningStock
import id.dagara.app.data.model.SavedProduct
import java.math.BigDecimal
import kotlinx.serialization.json.JsonObject

/**
 * Menyimpan data produk (khusus pemilik). Setiap yang berhasil ikut ditulis ke database perangkat supaya Daftar,
 * Detail, dan kasir langsung memakainya, juga saat offline.
 */
interface ProductWriteRepository {
    /** [content] dari `ProductWriteBody.create`; kunci yang sama mengembalikan produk yang sama. */
    suspend fun create(content: JsonObject, idempotencyKey: String): RepositoryResult<SavedProduct>

    /** [content] dari `ProductWriteBody.update`. */
    suspend fun update(productId: String, content: JsonObject, idempotencyKey: String): RepositoryResult<SavedProduct>

    /** Aman dikirim ulang: server hanya menerima satu stok awal per produk. */
    suspend fun saveOpeningStock(stock: OpeningStock): OpeningStockResult

    suspend fun uploadPhoto(productId: String, jpeg: ByteArray): RepositoryResult<SavedProduct>

    suspend fun deletePhoto(productId: String): RepositoryResult<Unit>
}

sealed interface OpeningStockResult {
    /** Tersimpan, termasuk bila ternyata sudah tersimpan oleh pengiriman kita sebelumnya. */
    data object Saved : OpeningStockResult

    /** Stok awal sudah dicatat dengan isi lain atau oleh orang lain. */
    data class TakenByOther(val quantity: BigDecimal, val recordedBy: String?) : OpeningStockResult

    /** Stok produk sudah pernah bergerak, jadi stok awal tidak berlaku lagi. */
    data class StockMoved(val currentStock: BigDecimal?) : OpeningStockResult

    /** Server menyebut stok awal sudah ada, tetapi catatannya belum bisa dibaca. */
    data object Unverified : OpeningStockResult

    data class Failed(val cause: RepositoryResult<*>) : OpeningStockResult
}
