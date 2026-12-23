package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.local.mapper.toLocalProductEntity
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.ProductPricingBody
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.serialization.json.JsonObject

class V1ProductPricingRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
    private val productDao: ProductDao,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ProductPricingRepository {

    override suspend fun savePricing(
        productId: String,
        content: JsonObject,
        idempotencyKey: String,
    ): RepositoryResult<ProductCatalogDetail> = safeApiCall {
        inventoryApiProvider().updateProductPricing(productId, ProductPricingBody.withKey(content, idempotencyKey))
    }.toRepositoryResult { envelope ->
        val dto = envelope.data
            ?: return@toRepositoryResult RepositoryResult.Error(
                ApiErrorCodes.INVALID_RESPONSE,
                "Jawaban server tidak lengkap.",
            )
        runSuspendCatching {
            productDao.upsert(dto.product.toLocalProductEntity(productDao.getByServerId(dto.product.id), clockMillis()))
        }
        RepositoryResult.Success(dto.toDetail())
    }
}
