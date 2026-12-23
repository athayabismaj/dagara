package id.dagara.app.ui.produk.daftar

import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult

internal sealed interface LabelProductResult {
    data class Success(val products: List<ProductStock>) : LabelProductResult
    data class Failure(val message: String) : LabelProductResult
}

/**
 * Memuat semua produk aktif untuk label massal. Hasilnya lengkap atau gagal; tidak pernah sebagian,
 * supaya label tidak tercetak kurang tanpa diketahui.
 */
internal class LabelProductLoader(private val repository: ProductCatalogRepository) {

    suspend fun loadAll(onProgress: (loaded: Int, total: Long) -> Unit): LabelProductResult {
        repeat(MAX_ATTEMPTS) {
            when (val attempt = loadOnce(onProgress)) {
                is Attempt.Complete -> return if (attempt.products.isEmpty()) {
                    LabelProductResult.Failure("Belum ada produk aktif untuk dicetak labelnya.")
                } else {
                    LabelProductResult.Success(attempt.products)
                }
                is Attempt.Failed -> return LabelProductResult.Failure(attempt.message)
                Attempt.Changed -> Unit
            }
        }
        return LabelProductResult.Failure("Data produk berubah saat dimuat. Coba lagi.")
    }

    private suspend fun loadOnce(onProgress: (Int, Long) -> Unit): Attempt {
        val byId = LinkedHashMap<String, ProductStock>()
        var expectedTotal: Long? = null
        var page = 1
        while (true) {
            val result = repository.getPage(QUERY, page, PAGE_SIZE)
            val data = when (result) {
                is RepositoryResult.Success -> result.data
                else -> return Attempt.Failed(failureMessage(result))
            }
            if (expectedTotal == null) expectedTotal = data.total
            if (data.total != expectedTotal) return Attempt.Changed
            data.items.forEach { byId[it.id] = it.product }
            onProgress(byId.size, data.total)
            val isLastPage = page.toLong() * PAGE_SIZE >= data.total
            if (isLastPage) break
            // Halaman tengah yang kosong berarti data bergeser, bukan selesai.
            if (data.items.isEmpty()) return Attempt.Changed
            page++
        }
        return if (byId.size.toLong() == expectedTotal) Attempt.Complete(byId.values.toList()) else Attempt.Changed
    }

    private fun failureMessage(result: RepositoryResult<*>): String = when {
        ServerUnavailabilityClassifier.isServerUnavailable(result) ->
            "Koneksi terputus saat memuat produk. Belum ada label yang dicetak."
        result is RepositoryResult.Error -> "${result.message} Belum ada label yang dicetak."
        else -> "Produk gagal dimuat. Belum ada label yang dicetak."
    }

    private sealed interface Attempt {
        data class Complete(val products: List<ProductStock>) : Attempt
        data class Failed(val message: String) : Attempt
        data object Changed : Attempt
    }

    companion object {
        const val PAGE_SIZE = 200
        const val MAX_ATTEMPTS = 3
        private val QUERY = ProductCatalogQuery(status = CatalogStatusFilter.ACTIVE)
    }
}
