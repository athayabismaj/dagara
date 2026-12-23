package id.dagara.app.data.repository

import id.dagara.app.data.model.ProductCatalogDetail
import kotlinx.serialization.json.JsonObject

/** Menyimpan harga satu produk (khusus pemilik). */
interface ProductPricingRepository {
    /**
     * Mengirim [content] dari `ProductPricingBody.content` dengan [idempotencyKey]. Bila berhasil, database perangkat
     * ikut diperbarui supaya kasir langsung memakai harga baru.
     */
    suspend fun savePricing(
        productId: String,
        content: JsonObject,
        idempotencyKey: String,
    ): RepositoryResult<ProductCatalogDetail>
}
