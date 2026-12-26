package id.dagara.app.data.repository

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.dao.PosCatalogCountRow
import id.dagara.app.data.local.dao.PosCategoryRow
import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.local.model.AppSettingKeys
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.repository.v1.toProductStock
import id.dagara.app.data.local.stock.StockRecheck
import id.dagara.app.data.sync.catalog.CatalogSyncReport
import id.dagara.app.data.sync.catalog.CatalogSyncRepository
import id.dagara.app.data.sync.catalog.DeltaSyncOutcome
import id.dagara.app.data.sync.catalog.DeltaSyncPolicy
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

enum class PosCatalogSort { NAME, PRICE_LOW, PRICE_HIGH, STOCK_HIGH }

data class PosCatalogQuery(
    val search: String = "",
    val categoryId: String? = null,
    val onlyInStock: Boolean = false,
    val sort: PosCatalogSort = PosCatalogSort.NAME,
)

data class PosCatalogPage(val products: List<ProductStock>, val hasMore: Boolean)

/**
 * [isReady] baru `true` setelah semua produk dan stok pernah selesai disalin ke HP; sebelum itu daftar di HP belum
 * lengkap. [syncedAt] = waktu server saat harga dan stok terakhir berhasil disamakan.
 */
data class PosCatalogStatus(val isReady: Boolean, val syncedAt: Instant?)

/** Daftar produk Kasir dari data di HP. Harga dan stoknya mengikuti sinkron terakhir, dan server tetap memeriksanya saat menyimpan. */
class PosCatalogRepository(
    private val productDao: ProductDao,
    appSettingDao: AppSettingDao,
    private val syncCatalog: suspend () -> CatalogSyncReport,
    private val mappingDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val stockRecheck = StockRecheck(appSettingDao)

    val status: Flow<PosCatalogStatus> = appSettingDao.observeSettings()
        .map { rows ->
            val times = rows.filter { it.key in CURSOR_KEYS }.mapNotNull { DeltaSyncPolicy.parseInstant(it.value) }
            PosCatalogStatus(isReady = times.size == CURSOR_KEYS.size, syncedAt = times.minOrNull())
        }
        .distinctUntilChanged()

    val categories: Flow<List<PosCategoryRow>> = productDao.observePosCategories().distinctUntilChanged()

    /** Produk aktif saja; daftarnya ikut berubah setiap kali data di HP berubah. */
    fun observe(query: PosCatalogQuery, limit: Int): Flow<PosCatalogPage> = productDao.observePosCatalog(
        pattern = query.search.toPattern(),
        categoryId = query.categoryId,
        onlyInStock = query.onlyInStock,
        sort = query.sort.name,
        // Satu lebih banyak untuk mengetahui apakah masih ada halaman berikutnya.
        limit = limit + 1,
    )
        .conflate()
        .map { rows -> PosCatalogPage(rows.take(limit).map { it.toProductStock() }, hasMore = rows.size > limit) }
        .distinctUntilChanged()
        .flowOn(mappingDispatcher)

    /** Banyaknya produk yang cocok dengan pencarian dan kategori, sebelum disaring stoknya. */
    fun observeCount(search: String, categoryId: String?): Flow<PosCatalogCountRow> =
        productDao.observePosCatalogCount(search.toPattern(), categoryId).distinctUntilChanged()

    /** `null` bila daftar di HP belum lengkap, jadi hasilnya tidak bisa dipercaya. */
    suspend fun findBySku(code: String, twin: String?): List<ProductStock>? {
        if (!status.first().isReady) return null
        return productDao.findBySku(code, twin ?: code).map { it.toProductStock() }
    }

    /** Samakan harga, produk, dan stok dengan server. `false` bila salah satunya gagal. */
    suspend fun refresh(): Boolean {
        val outcomes = syncCatalog().outcomes
        val synced = outcomes.filterIsInstance<DeltaSyncOutcome.Synced>().map { it.resource }
        return CURSOR_RESOURCES.all(synced::contains)
    }

    /** Penjualan yang mulai dikirim pada [startedAtMillis] baru pasti sekarang; stoknya diminta ulang pada [refresh] berikutnya. */
    suspend fun recheckStockSince(startedAtMillis: Long) = stockRecheck.requestSinceSale(startedAtMillis)

    private companion object {
        val CURSOR_RESOURCES = listOf(CatalogSyncRepository.RESOURCE_PRODUCTS, CatalogSyncRepository.RESOURCE_STOCK)
        val CURSOR_KEYS = CURSOR_RESOURCES.map { AppSettingKeys.DELTA_CURSOR_PREFIX + it }

        fun String.toPattern(): String? = trim().takeIf(String::isNotEmpty)?.let(::containsPattern)

        /** `%` dan `_` yang diketik kasir dicari apa adanya. */
        fun containsPattern(text: String): String =
            "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
    }
}
