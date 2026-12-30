package id.dagara.app.ui.produk.label

import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.printer.label.labelStoreName
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.domain.pricing.TaxMode
import java.math.BigDecimal
import java.math.RoundingMode

/** Harga umum satu satuan dasar sebelum dan sesudah diskon, sebelum pajak yang ditambahkan di kasir. */
internal data class LabelRetail(val normal: Long, val effective: Long)

/** Produk untuk label; harga beli sengaja tidak ada. [retail] kosong bila datanya dari penyimpanan perangkat. */
internal data class LabelProduct(
    val id: String,
    val name: String,
    val sku: String,
    val unitName: String,
    val categoryName: String = "",
    val retail: LabelRetail? = null,
    val isActive: Boolean = true,
)

internal data class LabelStore(val name: String, val tax: PricingSettings)

/** Data terbaru dari server; produk yang tidak ada di [products] sudah dihapus atau dinonaktifkan. */
internal data class LabelFresh(val products: Map<String, LabelProduct>, val store: LabelStore)

internal sealed interface LabelLoad<out T> {
    data class Success<T>(val data: T) : LabelLoad<T>
    data class Failure(val message: String, val isOffline: Boolean = false, val isGone: Boolean = false) : LabelLoad<Nothing>
}

/** Mengambil isi label dari server. */
internal class LabelProductSource(
    private val repository: ProductCatalogRepository,
    private val storeSettings: suspend () -> RepositoryResult<StoreSettings>,
    private val savedStore: suspend () -> CachedStoreConfig,
) {
    /**
     * Semua produk aktif. Hasilnya lengkap atau gagal; tidak pernah sebagian, supaya label tidak tercetak
     * kurang tanpa diketahui.
     */
    suspend fun all(onProgress: (loaded: Int, total: Long) -> Unit = { _, _ -> }): LabelLoad<List<LabelProduct>> {
        repeat(MAX_ATTEMPTS) {
            loadOnce(onProgress)?.let { return it }
        }
        return LabelLoad.Failure("Data produk berubah saat dimuat. Coba lagi.")
    }

    /** `null` bila data bergeser antarhalaman dan harus diulang. */
    private suspend fun loadOnce(onProgress: (Int, Long) -> Unit): LabelLoad<List<LabelProduct>>? {
        val byId = LinkedHashMap<String, LabelProduct>()
        var expectedTotal: Long? = null
        var page = 1
        while (true) {
            val result = repository.getPage(ACTIVE, page, PAGE_SIZE)
            val data = (result as? RepositoryResult.Success)?.data ?: return failure(result)
            if (expectedTotal == null) expectedTotal = data.total
            if (data.total != expectedTotal) return null
            data.items.forEach { byId[it.id] = it.product.toLabel(it.effectiveRetail) }
            onProgress(byId.size, data.total)
            if (page.toLong() * PAGE_SIZE >= data.total) break
            // Halaman tengah yang kosong berarti data bergeser, bukan selesai.
            if (data.items.isEmpty()) return null
            page++
        }
        return if (byId.size.toLong() == expectedTotal) LabelLoad.Success(byId.values.toList()) else null
    }

    suspend fun one(productId: String): LabelLoad<LabelProduct> = when (val result = repository.getDetail(productId)) {
        is RepositoryResult.Success -> LabelLoad.Success(result.data.product.toLabel(result.data.retail))
        else -> failure(result)
    }

    /** Dari penyimpanan perangkat; tanpa harga karena bisa sudah berubah. */
    suspend fun savedOne(productId: String): LabelProduct? = repository.cachedDetail(productId)?.data?.product?.toLabel(null)

    suspend fun store(): LabelLoad<LabelStore> = when (val result = storeSettings()) {
        is RepositoryResult.Success -> LabelLoad.Success(result.data.toLabelStore())
        else -> failure(result)
    }

    suspend fun savedStore(): LabelStore = savedStore.invoke().let { LabelStore(labelStoreName(it.storeName, it.branchLabel), PricingSettings()) }

    /** Data terbaru untuk [ids]. Dari beberapa produk, yang sudah nonaktif dianggap tidak dijual lagi. */
    suspend fun fresh(ids: Set<String>): LabelLoad<LabelFresh> {
        val store = when (val result = store()) {
            is LabelLoad.Success -> result.data
            is LabelLoad.Failure -> return result
        }
        val products = if (ids.size > MAX_SINGLE_LOADS) {
            when (val result = all()) {
                is LabelLoad.Success -> result.data.filter { it.id in ids }
                is LabelLoad.Failure -> return result
            }
        } else {
            ids.mapNotNull { id ->
                when (val result = one(id)) {
                    is LabelLoad.Success -> result.data.takeIf { it.isActive || ids.size == 1 }
                    is LabelLoad.Failure -> if (result.isGone) null else return result
                }
            }
        }
        return LabelLoad.Success(LabelFresh(products.associateBy(LabelProduct::id), store))
    }

    private fun failure(result: RepositoryResult<*>): LabelLoad.Failure {
        val error = result as? RepositoryResult.Error
        return when {
            ServerUnavailabilityClassifier.isServerUnavailable(result) ->
                LabelLoad.Failure("Tidak tersambung ke internet. Periksa internet, lalu coba lagi.", isOffline = true)
            error == null -> LabelLoad.Failure("Data produk gagal dimuat. Coba lagi.")
            error.code == "PRODUCT_NOT_FOUND" -> LabelLoad.Failure("Produk ini sudah dihapus.", isGone = true)
            error.code == "FORBIDDEN" -> LabelLoad.Failure("Kamu tidak punya akses untuk mencetak label.")
            error.retryAfterSeconds != null -> LabelLoad.Failure(
                "Terlalu banyak permintaan. Tunggu ${UserFacingErrorMapper.formatRetryWaitDuration(error.retryAfterSeconds)}, lalu coba lagi.",
            )
            else -> LabelLoad.Failure(error.message)
        }
    }

    companion object {
        const val PAGE_SIZE = 200
        const val MAX_ATTEMPTS = 3

        /** Sampai sekian produk dimuat satu per satu; lebih dari itu seluruh daftar. */
        const val MAX_SINGLE_LOADS = 10
        private val ACTIVE = ProductCatalogQuery(status = CatalogStatusFilter.ACTIVE)
    }
}

private fun ProductStock.toLabel(effective: CatalogEffectivePrice?) = LabelProduct(
    id = productId,
    name = productName,
    sku = sku,
    unitName = unitName,
    categoryName = categoryName,
    retail = effective?.let { LabelRetail(priceRetail.setScale(0, RoundingMode.HALF_UP).toLong(), it.price) },
    isActive = isActive,
)

private fun StoreSettings.toLabelStore() = LabelStore(
    name = labelStoreName(storeName, branchLabel),
    tax = PricingSettings(
        taxEnabled = taxEnabled,
        taxRate = if (taxEnabled) taxRate else BigDecimal.ZERO,
        taxMode = if (taxMode.equals("INCLUDE", ignoreCase = true)) TaxMode.INCLUDE else TaxMode.EXCLUDE,
        taxLabel = taxLabel,
    ),
)
