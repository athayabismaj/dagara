package id.dagara.app.data.repository

import id.dagara.app.data.model.StockListPage
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationQuery

/**
 * Stok untuk halaman Stok dan Mutasi stok: filter, urutan, ringkasan, dan jumlah dihitung server.
 * Kasir memakai [InventoryRepository] dan tidak melewati antarmuka ini.
 */
interface StockCatalogRepository {
    suspend fun getPage(
        query: StockListQuery,
        page: Int,
        limit: Int,
        includeSummary: Boolean = false,
        includeFacets: Boolean = false,
    ): RepositoryResult<StockListPage>

    suspend fun getMutations(query: StockMutationQuery, page: Int, limit: Int): RepositoryResult<StockMutationPage>
}
