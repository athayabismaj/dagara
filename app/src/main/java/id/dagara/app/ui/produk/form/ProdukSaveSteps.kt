package id.dagara.app.ui.produk.form

import id.dagara.app.data.model.OpeningStock
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.model.SavedProduct
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.v1.ProductPricingBody
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.OpeningStockResult
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.repository.ProductWriteRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.harga.buildPricingUpdate
import id.dagara.app.ui.produk.harga.hasSameSellingPrices
import id.dagara.app.ui.produk.harga.matches
import id.dagara.app.ui.produk.harga.toPriceBase
import id.dagara.app.ui.produk.shared.SendStatus
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.isServerError
import id.dagara.app.ui.produk.shared.sendStatus

internal const val OPENING_STOCK_NOTE = "Stok awal"

internal sealed interface StepOutcome {
    data class Done(val plan: SavePlan) : StepOutcome

    /** Kirim lagi dengan [plan] yang sudah disesuaikan; permintaan sebelumnya pasti tidak tersimpan. */
    data class Retry(val plan: SavePlan) : StepOutcome

    /** Tidak mungkin berhasil lagi; langkah berikutnya tetap dikerjakan. */
    data class Skipped(val reason: String, val offersAdjustStock: Boolean = false) : StepOutcome

    /** Pasti belum tersimpan. [needsNewKey]: kunci lama sudah terpakai isi lain. */
    data class Stopped(val rejection: Rejection, val needsNewKey: Boolean = false) : StepOutcome

    /** Tidak diketahui apakah tersimpan. */
    data object Unknown : StepOutcome
    data object ProductChanged : StepOutcome
    data object CostChanged : StepOutcome
}

private val OFFLINE = StepOutcome.Stopped(Rejection(OFFLINE_REJECTION))
private const val CHECKED_NOT_SAVED = "Sudah diperiksa: belum tersimpan di server. Simpan lagi."

/** Mengerjakan satu langkah simpan dan menerjemahkan jawabannya. Tidak menyimpan keadaan apa pun. */
internal class ProdukSaveSteps(
    private val writeRepository: ProductWriteRepository,
    private val pricingRepository: ProductPricingRepository,
    private val catalogRepository: ProductCatalogRepository,
    private val inventoryRepository: InventoryRepository,
    private val photoFiles: ProductPhotoFiles,
    private val userId: String?,
) {
    /** Isi dan kunci harus sudah lengkap sebelum dicatat di perangkat, jadi disiapkan terpisah dari pengirimannya. */
    fun prepare(plan: SavePlan, form: ProdukForm, newKey: () -> String): SavePlan {
        if (plan.steps.firstOrNull() != SaveStep.TIERS || plan.tierContent != null) return plan
        val base = form.priceBase(null).copy(updatedAt = plan.updatedAt)
        return plan.copy(tierContent = ProductPricingBody.content(buildPricingUpdate(form.price, base)), tierKey = newKey())
    }

    /** [isRecheck] = langkah ini pernah dikirim dan jawabannya hilang. */
    suspend fun run(plan: SavePlan, form: ProdukForm, isRecheck: Boolean): StepOutcome = when (plan.steps.first()) {
        SaveStep.PRODUCT -> saveProduct(plan, form, isRecheck)
        SaveStep.TIERS -> saveTiers(plan, form, isRecheck)
        SaveStep.STOCK -> saveStock(plan, form, isRecheck)
        SaveStep.ACTIVE -> saveActive(plan, form.isActive)
        SaveStep.PHOTO -> savePhoto(plan, form.photo, isRecheck)
    }

    private suspend fun saveProduct(plan: SavePlan, form: ProdukForm, isRecheck: Boolean): StepOutcome {
        val result = if (plan.productId == null) {
            writeRepository.create(plan.content, plan.key)
        } else {
            writeRepository.update(plan.productId, plan.content, plan.key)
        }
        if (result is RepositoryResult.Success) return StepOutcome.Done(plan.with(result.data))
        return when (result.sendStatus(isRecheck)) {
            SendStatus.NOT_SENT -> OFFLINE
            // Server hidup tetapi terus gagal: baca datanya untuk memastikan.
            SendStatus.UNKNOWN -> if (isRecheck && result.isServerError) verifyProduct(plan, form, false) else StepOutcome.Unknown
            SendStatus.ANSWERED -> {
                val error = result as? RepositoryResult.Error ?: return StepOutcome.Unknown
                when (error.code) {
                    ApiErrorCodes.PRODUCT_CHANGED -> StepOutcome.ProductChanged
                    ApiErrorCodes.COST_CHANGED -> StepOutcome.CostChanged
                    ApiErrorCodes.IDEMPOTENCY_KEY_REUSED -> verifyProduct(plan, form, needsNewKey = true)
                    else -> StepOutcome.Stopped(productRejection(error))
                }
            }
        }
    }

    private suspend fun verifyProduct(plan: SavePlan, form: ProdukForm, needsNewKey: Boolean): StepOutcome {
        val notSaved = StepOutcome.Stopped(Rejection(CHECKED_NOT_SAVED), needsNewKey)
        if (plan.productId == null) {
            // Produk baru belum punya id; bila tidak ada satu pun yang bernama sama, pasti belum tersimpan.
            val name = form.name.trim()
            val found = catalogRepository.getPage(ProductCatalogQuery(search = name), page = 1, limit = 50)
            val page = (found as? RepositoryResult.Success)?.data ?: return StepOutcome.Unknown
            val mayExist = page.totalPages > 1 || page.items.any { it.product.productName.equals(name, ignoreCase = true) }
            return if (mayExist) StepOutcome.Unknown else notSaved
        }
        val latest = readDetail(plan.productId)?.toProdukBase() ?: return StepOutcome.Unknown
        return if (latest.hasContentOf(form)) StepOutcome.Done(plan.copy(updatedAt = latest.updatedAt)) else notSaved
    }

    private suspend fun saveTiers(plan: SavePlan, form: ProdukForm, isRecheck: Boolean): StepOutcome {
        val productId = requireNotNull(plan.productId)
        val result = pricingRepository.savePricing(productId, requireNotNull(plan.tierContent), plan.tierKey)
        if (result is RepositoryResult.Success) return StepOutcome.Done(plan.copy(updatedAt = result.data.updatedAt))
        return when (result.sendStatus(isRecheck)) {
            SendStatus.NOT_SENT -> OFFLINE
            SendStatus.UNKNOWN -> if (isRecheck && result.isServerError) compareTiers(plan, form) else StepOutcome.Unknown
            SendStatus.ANSWERED -> {
                val error = result as? RepositoryResult.Error ?: return StepOutcome.Unknown
                when (error.code) {
                    ApiErrorCodes.PRODUCT_CHANGED, ApiErrorCodes.IDEMPOTENCY_KEY_REUSED -> compareTiers(plan, form)
                    ApiErrorCodes.PRICE_RULE_INVALID, ApiErrorCodes.VALIDATION_ERROR -> TIERS_SKIPPED
                    else -> StepOutcome.Stopped(generalRejection(error))
                }
            }
        }
    }

    /** Produk berubah sejak dibuat (misalnya fotonya); grosir dikirim lagi hanya bila harga jualnya masih yang kita isi. */
    private suspend fun compareTiers(plan: SavePlan, form: ProdukForm): StepOutcome {
        val latest = readDetail(requireNotNull(plan.productId))?.toPriceBase() ?: return StepOutcome.Unknown
        return when {
            latest.matches(form.price) -> StepOutcome.Done(plan.copy(updatedAt = latest.updatedAt))
            latest.hasSameSellingPrices(form.price) ->
                StepOutcome.Retry(plan.copy(updatedAt = latest.updatedAt, tierContent = null, tierKey = ""))
            else -> TIERS_SKIPPED
        }
    }

    private suspend fun saveStock(plan: SavePlan, form: ProdukForm, isRecheck: Boolean): StepOutcome {
        val stock = OpeningStock(
            productId = requireNotNull(plan.productId),
            date = plan.stockDate,
            quantity = requireNotNull(form.openingQuantity),
            unitCost = form.price.costValue,
            note = OPENING_STOCK_NOTE,
            userId = userId,
        )
        val unit = form.unitName
        return when (val result = writeRepository.saveOpeningStock(stock)) {
            OpeningStockResult.Saved -> StepOutcome.Done(plan)
            OpeningStockResult.Unverified -> StepOutcome.Unknown
            is OpeningStockResult.TakenByOther -> {
                val by = result.recordedBy?.let { " oleh $it" }.orEmpty()
                StepOutcome.Skipped(
                    "Stok awal tidak disimpan karena sudah dicatat sebelumnya: ${formatProdukQty(result.quantity)} $unit$by.",
                    offersAdjustStock = true,
                )
            }
            is OpeningStockResult.StockMoved -> {
                val current = result.currentStock?.let { " Stok sekarang ${formatProdukQty(it)} $unit." }.orEmpty()
                StepOutcome.Skipped(
                    "Stok awal tidak disimpan karena stok produk ini sudah pernah bergerak.$current",
                    offersAdjustStock = true,
                )
            }
            is OpeningStockResult.Failed -> when (result.cause.sendStatus(isRecheck)) {
                SendStatus.NOT_SENT -> OFFLINE
                SendStatus.UNKNOWN -> StepOutcome.Unknown
                SendStatus.ANSWERED -> (result.cause as? RepositoryResult.Error)
                    ?.let { StepOutcome.Stopped(generalRejection(it)) } ?: StepOutcome.Unknown
            }
        }
    }

    /** Aman diulang: mengaktifkan yang sudah aktif atau sebaliknya tidak mengubah apa pun. */
    private suspend fun saveActive(plan: SavePlan, active: Boolean): StepOutcome {
        val productId = requireNotNull(plan.productId)
        val result: RepositoryResult<*> =
            if (active) inventoryRepository.activateProduct(productId) else inventoryRepository.deleteProduct(productId)
        if (result is RepositoryResult.Success) return StepOutcome.Done(plan)
        return when (result.sendStatus(isRecheck = false)) {
            SendStatus.NOT_SENT -> OFFLINE
            SendStatus.ANSWERED -> (result as? RepositoryResult.Error)
                ?.let { StepOutcome.Stopped(generalRejection(it)) } ?: StepOutcome.Unknown
            SendStatus.UNKNOWN -> {
                val latest = readDetail(productId) ?: return StepOutcome.Unknown
                if (latest.product.isActive == active) StepOutcome.Done(plan)
                else StepOutcome.Stopped(Rejection(CHECKED_NOT_SAVED))
            }
        }
    }

    /** Aman diulang: foto baru menggantikan yang lama. */
    private suspend fun savePhoto(plan: SavePlan, photo: FormPhoto, isRecheck: Boolean): StepOutcome {
        val productId = requireNotNull(plan.productId)
        val result: RepositoryResult<*> = if (photo.newPath != null) {
            val bytes = photoFiles.read(photo.newPath)
                ?: return StepOutcome.Skipped("Foto tidak tersimpan karena berkasnya sudah terhapus. Pilih lagi lewat Edit produk.")
            writeRepository.uploadPhoto(productId, bytes)
        } else {
            writeRepository.deletePhoto(productId)
        }
        if (result is RepositoryResult.Success) {
            return StepOutcome.Done((result.data as? SavedProduct)?.let { plan.copy(updatedAt = it.updatedAt) } ?: plan)
        }
        val known = (result as? RepositoryResult.Error)?.let(::photoRejection)
        if (known != null) return StepOutcome.Stopped(known)
        return when (result.sendStatus(isRecheck)) {
            SendStatus.NOT_SENT -> OFFLINE
            SendStatus.UNKNOWN -> StepOutcome.Unknown
            SendStatus.ANSWERED -> (result as? RepositoryResult.Error)
                ?.let { StepOutcome.Stopped(generalRejection(it)) } ?: StepOutcome.Unknown
        }
    }

    private suspend fun readDetail(productId: String) =
        (catalogRepository.getDetail(productId) as? RepositoryResult.Success)?.data

    private fun SavePlan.with(saved: SavedProduct) =
        copy(productId = saved.id, updatedAt = saved.updatedAt, sku = saved.sku)

    private companion object {
        val TIERS_SKIPPED = StepOutcome.Skipped("Harga grosir tidak tersimpan. Atur lewat Edit harga.")
    }
}
