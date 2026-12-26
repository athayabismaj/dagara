package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.local.mapper.toLocalProductEntity
import id.dagara.app.data.local.stock.UnsentStockReader
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.OpeningStock
import id.dagara.app.data.model.SavedProduct
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.safeUnitApiCall
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.OpeningBalanceV1Request
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.ProductPricingBody
import id.dagara.app.data.remote.v1.StockAdjustmentV1Dto
import id.dagara.app.data.repository.OpeningStockResult
import id.dagara.app.data.repository.ProductWriteRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

class V1ProductWriteRepository(
    private val inventoryApiProvider: () -> InventoryV1Api,
    private val productDao: ProductDao,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val unsentStock: UnsentStockReader? = null,
) : ProductWriteRepository {

    override suspend fun create(content: JsonObject, idempotencyKey: String): RepositoryResult<SavedProduct> =
        saveProduct { createProduct(ProductPricingBody.withKey(content, idempotencyKey)) }

    override suspend fun update(
        productId: String,
        content: JsonObject,
        idempotencyKey: String,
    ): RepositoryResult<SavedProduct> =
        saveProduct { updateProduct(productId, ProductPricingBody.withKey(content, idempotencyKey)) }

    override suspend fun uploadPhoto(productId: String, jpeg: ByteArray): RepositoryResult<SavedProduct> {
        val file = MultipartBody.Part.createFormData("file", "product.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
        return saveProduct { uploadProductPhoto(productId, file) }
    }

    override suspend fun deletePhoto(productId: String): RepositoryResult<Unit> =
        safeUnitApiCall { inventoryApiProvider().deleteProductPhoto(productId) }.toRepositoryResult {
            runSuspendCatching {
                productDao.getByServerId(productId)?.let {
                    productDao.upsert(it.copy(photoUrl = null, photoFilename = null, updatedAt = clockMillis()))
                }
            }
            RepositoryResult.Success(Unit)
        }

    override suspend fun saveOpeningStock(stock: OpeningStock): OpeningStockResult {
        val result = safeApiCall {
            inventoryApiProvider().createOpeningBalance(
                OpeningBalanceV1Request(
                    productId = stock.productId,
                    date = stock.date,
                    quantity = stock.quantity.stripTrailingZeros().toPlainString(),
                    unitCost = stock.unitCost,
                    note = stock.note,
                ),
            )
        }.toRepositoryResult { envelope -> envelope.data.orInvalid() }
        return when {
            result is RepositoryResult.Success -> {
                storeOpeningStock(result.data)
                OpeningStockResult.Saved
            }
            result is RepositoryResult.Error && result.code == ApiErrorCodes.OPENING_BALANCE_EXISTS -> compareWithRecorded(stock)
            result is RepositoryResult.Error && result.code == ApiErrorCodes.OPENING_BALANCE_NOT_ALLOWED -> {
                val current = (result.details?.get("currentStock") as? JsonPrimitive)?.contentOrNull
                OpeningStockResult.StockMoved(current?.toBigDecimalOrNull())
            }
            else -> OpeningStockResult.Failed(result)
        }
    }

    /**
     * `OPENING_BALANCE_EXISTS` sendirian tidak menjelaskan siapa yang mencatat. Setelah jawaban pertama hilang, catatan
     * itu bisa saja milik kita, jadi isinya dibandingkan dengan yang kita kirim.
     */
    private suspend fun compareWithRecorded(stock: OpeningStock): OpeningStockResult {
        val recorded = safeApiCall {
            inventoryApiProvider().listStockAdjustments(
                page = 1,
                limit = 1,
                productId = stock.productId,
                type = OPENING_BALANCE,
            )
        }.toRepositoryResult { envelope -> envelope.data?.firstOrNull { it.productId == stock.productId }.orInvalid() }
        val row = (recorded as? RepositoryResult.Success)?.data ?: return OpeningStockResult.Unverified
        if (!row.isSameAs(stock)) {
            return OpeningStockResult.TakenByOther(row.qtyAfter, row.createdByName.takeIf(String::isNotBlank))
        }
        storeOpeningStock(row)
        return OpeningStockResult.Saved
    }

    private fun StockAdjustmentV1Dto.isSameAs(stock: OpeningStock): Boolean =
        qtyAfter.compareTo(stock.quantity) == 0 &&
            (unitCost ?: 0L) == stock.unitCost &&
            occurredOn == stock.date &&
            notes == stock.note &&
            createdBy == stock.userId

    /** Kasir offline memakai jumlah ini; sinkron stok yang lebih baru tidak ditimpa. */
    private suspend fun storeOpeningStock(row: StockAdjustmentV1Dto) {
        runSuspendCatching {
            val local = productDao.getByServerId(row.productId) ?: return@runSuspendCatching
            val recordedAt = runCatching { Instant.parse(row.createdAt) }.getOrNull()
            val knownAt = local.stockUpdatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
            if (recordedAt != null && knownAt != null && knownAt > recordedAt) return@runSuspendCatching
            val unsent = unsentStock?.read()?.quantities?.get(row.productId) ?: BigDecimal.ZERO
            productDao.upsert(
                local.copy(
                    stock = (row.qtyAfter - unsent).toScaled(),
                    priceBuy = row.unitCost?.takeIf { it > 0L }?.let(ScaledDecimal2::ofWhole) ?: local.priceBuy,
                    // `/inventory/stock` menulis waktu sampai detik. Tanpa dibulatkan, mutasi pada detik yang sama
                    // akan dianggap lebih lama dan terlewat saat sinkron.
                    stockUpdatedAt = recordedAt?.truncatedTo(ChronoUnit.SECONDS)?.toString() ?: local.stockUpdatedAt,
                    updatedAt = clockMillis(),
                ),
            )
        }
    }

    private suspend fun saveProduct(
        call: suspend InventoryV1Api.() -> Response<ApiEnvelope<ProductDataDto>>,
    ): RepositoryResult<SavedProduct> =
        safeApiCall { inventoryApiProvider().call() }.toRepositoryResult { envelope ->
            val dto = when (val data = envelope.data.orInvalid()) {
                is RepositoryResult.Success -> data.data
                is RepositoryResult.Error -> return@toRepositoryResult data
                is RepositoryResult.Exception -> return@toRepositoryResult data
            }
            runSuspendCatching {
                productDao.upsert(dto.toLocalProductEntity(productDao.getByServerId(dto.id), clockMillis()))
            }
            RepositoryResult.Success(SavedProduct(dto.id, dto.sku, dto.name, dto.updatedAt, dto.photoUrl))
        }

    private companion object {
        const val OPENING_BALANCE = "OPENING_BALANCE"
    }
}

private fun BigDecimal.toScaled(): ScaledDecimal2 = ScaledDecimal2.ofExact(setScale(2, RoundingMode.HALF_UP))

/** Jawaban berhasil tanpa isi tidak dianggap tersimpan. */
private fun <T : Any> T?.orInvalid(): RepositoryResult<T> =
    if (this != null) RepositoryResult.Success(this)
    else RepositoryResult.Error(ApiErrorCodes.INVALID_RESPONSE, "Jawaban server tidak lengkap.")
