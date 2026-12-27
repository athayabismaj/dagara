package id.dagara.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.flow.Flow

data class PosCategoryRow(val id: String, val name: String)

data class PosCatalogCountRow(val total: Int, val inStock: Int)

@Dao
interface ProductDao {
    /** Daftar Kasir. [sort] berisi nama `PosCatalogSort`; [pattern] sudah berupa pola LIKE dengan `\` sebagai escape. */
    @Query(
        """
        SELECT * FROM local_products
        WHERE deletedAt IS NULL AND isActive = 1 AND serverId IS NOT NULL
            AND (:pattern IS NULL OR name LIKE :pattern ESCAPE '\' OR sku LIKE :pattern ESCAPE '\')
            AND (:categoryId IS NULL OR categoryServerId = :categoryId)
            AND (:onlyInStock = 0 OR stock > 0)
        ORDER BY
            CASE WHEN :sort = 'PRICE_LOW' THEN priceRetail END ASC,
            CASE WHEN :sort = 'PRICE_HIGH' THEN priceRetail END DESC,
            CASE WHEN :sort = 'STOCK_HIGH' THEN stock END DESC,
            name COLLATE NOCASE ASC, localId ASC
        LIMIT :limit
        """
    )
    fun observePosCatalog(
        pattern: String?,
        categoryId: String?,
        onlyInStock: Boolean,
        sort: String,
        limit: Int,
    ): Flow<List<LocalProductEntity>>

    @Query(
        """
        SELECT COUNT(*) AS total, COALESCE(SUM(stock > 0), 0) AS inStock FROM local_products
        WHERE deletedAt IS NULL AND isActive = 1 AND serverId IS NOT NULL
            AND (:pattern IS NULL OR name LIKE :pattern ESCAPE '\' OR sku LIKE :pattern ESCAPE '\')
            AND (:categoryId IS NULL OR categoryServerId = :categoryId)
        """
    )
    fun observePosCatalogCount(pattern: String?, categoryId: String?): Flow<PosCatalogCountRow>

    /** Kategori yang punya produk aktif, dengan nama terbarunya. */
    @Query(
        """
        SELECT p.categoryServerId AS id, COALESCE(MAX(c.name), MAX(p.categoryName), '') AS name
        FROM local_products p LEFT JOIN local_categories c ON c.serverId = p.categoryServerId
        WHERE p.deletedAt IS NULL AND p.isActive = 1 AND p.serverId IS NOT NULL AND p.categoryServerId IS NOT NULL
        GROUP BY p.categoryServerId
        ORDER BY name COLLATE NOCASE ASC
        """
    )
    fun observePosCategories(): Flow<List<PosCategoryRow>>

    /** SKU persis, termasuk yang nonaktif supaya kasir tahu sebabnya. */
    @Query(
        """
        SELECT * FROM local_products
        WHERE deletedAt IS NULL AND serverId IS NOT NULL AND (sku = :code COLLATE NOCASE OR sku = :twin COLLATE NOCASE)
        """
    )
    suspend fun findBySku(code: String, twin: String): List<LocalProductEntity>

    @Query("UPDATE local_products SET priceBuy = 0 WHERE priceBuy != 0")
    suspend fun clearPurchasePrices(): Int

    @Query("SELECT * FROM local_products WHERE deletedAt IS NULL ORDER BY name ASC")
    fun observeProducts(): Flow<List<LocalProductEntity>>

    @Query("SELECT * FROM local_products WHERE deletedAt IS NULL AND isActive = 1 ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<LocalProductEntity>>

    @Query(
        """
        SELECT * FROM local_products
        WHERE deletedAt IS NULL
            AND (:query IS NULL OR name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%')
        ORDER BY name ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getCachedProducts(
        query: String?,
        limit: Int,
        offset: Int
    ): List<LocalProductEntity>

    @Query(
        """
        SELECT COUNT(*) FROM local_products
        WHERE deletedAt IS NULL
            AND (:query IS NULL OR name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%')
        """
    )
    suspend fun countCachedProducts(query: String?): Long

    @Query("SELECT COUNT(*) FROM local_products WHERE deletedAt IS NULL AND isActive = 1")
    suspend fun countCachedActiveProducts(): Long

    /** Sama dengan aturan server: aktif dan stok <= stok minimum, termasuk 0. */
    @Query("SELECT COUNT(*) FROM local_products WHERE deletedAt IS NULL AND isActive = 1 AND stockUpdatedAt IS NOT NULL AND stock <= minimumStock")
    suspend fun countCachedRestockProducts(): Long

    @Query("SELECT COUNT(*) FROM local_products WHERE deletedAt IS NULL AND isActive = 1 AND stockUpdatedAt IS NOT NULL AND stock <= minimumStock")
    fun observeRestockCount(): Flow<Int>

    @Query("SELECT * FROM local_products WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): LocalProductEntity?

    @Query("SELECT * FROM local_products WHERE serverId IN (:serverIds)")
    fun observeByServerIds(serverIds: List<String>): Flow<List<LocalProductEntity>>

    @Query("SELECT * FROM local_products WHERE serverId = :serverId LIMIT 1")
    suspend fun getByServerId(serverId: String): LocalProductEntity?

    /** Aturan server untuk "perlu restok"; produk yang stoknya belum pernah diterima dari server dilewati. */
    @Query(
        """
        SELECT * FROM local_products
        WHERE deletedAt IS NULL AND isActive = 1 AND stockUpdatedAt IS NOT NULL AND stock <= minimumStock
        ORDER BY stock ASC
        """
    )
    suspend fun getLowStockProducts(): List<LocalProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: LocalProductEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<LocalProductEntity>): Unit

    @Query("UPDATE local_products SET syncStatus = :status, updatedAt = :updatedAt WHERE localId = :localId")
    suspend fun updateSyncStatus(
        localId: Long,
        status: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query("UPDATE local_products SET stock = stock - :quantity, syncStatus = :status, updatedAt = :updatedAt WHERE localId = :localId AND deletedAt IS NULL")
    suspend fun decrementStock(
        localId: Long,
        quantity: ScaledDecimal2,
        status: SyncStatus,
        updatedAt: Long
    ): Unit

    @Query("UPDATE local_products SET deletedAt = :deletedAt, syncStatus = :status WHERE localId = :localId")
    suspend fun markDeleted(
        localId: Long,
        deletedAt: Long,
        status: SyncStatus
    ): Unit
}
