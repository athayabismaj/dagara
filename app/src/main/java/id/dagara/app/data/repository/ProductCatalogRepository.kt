package id.dagara.app.data.repository

import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CachedCatalogCounts
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.data.model.CatalogPriceHistoryPage
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.ProductCatalogQuery

/**
 * Katalog untuk halaman Produk pemilik: filter, ringkasan, dan margin dihitung server.
 * Kasir memakai [InventoryRepository] lewat POS dan tidak melewati antarmuka ini.
 */
interface ProductCatalogRepository {
    /** Gagal jaringan dikembalikan apa adanya; pemanggil memutuskan memakai `cached…`. */
    suspend fun getPage(
        query: ProductCatalogQuery,
        page: Int,
        limit: Int,
        includeSummary: Boolean = false,
        includeFacets: Boolean = false,
    ): RepositoryResult<ProductCatalogPage>

    /** [outletId] kosong = outlet utama. */
    suspend fun getDetail(productId: String, outletId: String? = null): RepositoryResult<ProductCatalogDetail>

    /** Khusus pemilik. [fields] kosong = semua jenis. */
    suspend fun getPriceHistory(
        productId: String,
        fields: Set<CatalogPriceField>,
        page: Int,
        limit: Int,
    ): RepositoryResult<CatalogPriceHistoryPage>

    /** `null` bila katalog belum pernah dimuat di perangkat ini. Hanya mendukung pencarian. */
    suspend fun cachedPage(search: String, page: Int, limit: Int): CachedCatalog<ProductCatalogPage>?

    suspend fun cachedDetail(productId: String): CachedCatalog<ProductCatalogDetail>?

    suspend fun cachedCounts(): CachedCatalog<CachedCatalogCounts>?

    /** Barang yang stoknya sudah di batas minimum, paling kritis dulu; aturannya sama dengan `stockStatus=restock`. */
    suspend fun cachedRestock(): CachedCatalog<List<ProductCatalogItem>>? = null
}
