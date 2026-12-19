package id.dagara.app.ui.kategorisatuan

import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductCategoryPage
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.ProductUnitPage
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred

/** Repo palsu hanya untuk endpoint kategori & satuan; panggilan lain gagal keras. */
internal class FakeKategoriSatuanRepository(
    categories: List<ProductCategory> = sampleCategories(),
    units: List<ProductUnit> = sampleUnits(),
) : InventoryRepository by (
    Proxy.newProxyInstance(
        InventoryRepository::class.java.classLoader,
        arrayOf(InventoryRepository::class.java),
    ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
    ) {
    val categories = categories.toMutableList()
    val units = units.toMutableList()

    var categoryPageFailure: ((page: Int) -> RepositoryResult<ProductCategoryPage>?)? = null
    var unitPageFailure: ((page: Int) -> RepositoryResult<ProductUnitPage>?)? = null
    var saveResult: RepositoryResult<*>? = null
    var deleteResult: RepositoryResult<Unit>? = null
    /** `productCount` di respons tambah (server baru: 0; `null` meniru server lama). */
    var newProductCount: Long? = null
    /** Bila diisi, pemuatan halaman pertama kategori menunggu sampai diselesaikan (keadaan memuat). */
    var categoryGate: CompletableDeferred<Unit>? = null

    val categoryPagesRequested = mutableListOf<Int>()
    val created = mutableListOf<Pair<String, String?>>()
    val updated = mutableListOf<Triple<String, String, String?>>()
    val deleted = mutableListOf<String>()

    override suspend fun getCategoryPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductCategoryPage> {
        categoryPagesRequested += page
        categoryGate?.await()
        categoryPageFailure?.invoke(page)?.let { return it }
        val chunks = categories.chunked(limit)
        return RepositoryResult.Success(
            ProductCategoryPage(
                data = chunks.getOrElse(page - 1) { emptyList() },
                total = categories.size.toLong(),
                page = page,
                limit = limit,
                totalPages = chunks.size.coerceAtLeast(1),
            )
        )
    }

    override suspend fun getUnitPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductUnitPage> {
        unitPageFailure?.invoke(page)?.let { return it }
        val chunks = units.chunked(limit)
        return RepositoryResult.Success(
            ProductUnitPage(
                data = chunks.getOrElse(page - 1) { emptyList() },
                total = units.size.toLong(),
                page = page,
                limit = limit,
                totalPages = chunks.size.coerceAtLeast(1),
            )
        )
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun createCategory(name: String): RepositoryResult<ProductCategory> {
        created += name to null
        (saveResult as? RepositoryResult<ProductCategory>)?.let { return it }
        val category = ProductCategory(
            id = "c-new-${created.size}", name = name, createdAt = "", productCount = newProductCount,
        )
        categories += category
        return RepositoryResult.Success(category)
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun updateCategory(id: String, name: String): RepositoryResult<ProductCategory> {
        updated += Triple(id, name, null)
        (saveResult as? RepositoryResult<ProductCategory>)?.let { return it }
        // Seperti server: respons PUT membawa jumlah produk terkini.
        val count = categories.firstOrNull { it.id == id }?.productCount
        return RepositoryResult.Success(ProductCategory(id = id, name = name, createdAt = "", productCount = count))
    }

    override suspend fun deleteCategory(id: String): RepositoryResult<Unit> {
        deleted += id
        return deleteResult ?: RepositoryResult.Success(Unit)
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun createUnit(name: String, symbol: String): RepositoryResult<ProductUnit> {
        created += name to symbol
        (saveResult as? RepositoryResult<ProductUnit>)?.let { return it }
        val unit = ProductUnit(
            id = "u-new-${created.size}", name = name, symbol = symbol, createdAt = "", productCount = newProductCount,
        )
        units += unit
        return RepositoryResult.Success(unit)
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun updateUnit(id: String, name: String, symbol: String): RepositoryResult<ProductUnit> {
        updated += Triple(id, name, symbol)
        (saveResult as? RepositoryResult<ProductUnit>)?.let { return it }
        val count = units.firstOrNull { it.id == id }?.productCount
        return RepositoryResult.Success(
            ProductUnit(id = id, name = name, symbol = symbol, createdAt = "", productCount = count),
        )
    }

    override suspend fun deleteUnit(id: String): RepositoryResult<Unit> {
        deleted += id
        return deleteResult ?: RepositoryResult.Success(Unit)
    }

    companion object {
        fun sampleCategories() = listOf(
            "Semen & Mortar", "Alat Tukang", "Besi & Baja", "Cat & Pelapis", "Pipa & Sanitasi", "Listrik",
        ).mapIndexed { i, n -> ProductCategory(id = "c-$i", name = n, createdAt = "") }

        fun sampleUnits() = listOf(
            "Sak" to "sak", "Kilogram" to "kg", "Batang" to "btg", "Lusin" to "lusin", "Meter kubik" to "m³",
        ).mapIndexed { i, (n, s) -> ProductUnit(id = "u-$i", name = n, symbol = s, createdAt = "") }

        /** Data server baru dengan `productCount` (urut A–Z: Alat Tukang 31, Besi & Baja 24, …, Semen & Mortar 0). */
        fun countedCategories() = listOf(
            "Semen & Mortar" to 0L, "Alat Tukang" to 31L, "Besi & Baja" to 24L, "Listrik" to 38L,
        ).mapIndexed { i, (n, c) -> ProductCategory(id = "c-$i", name = n, createdAt = "", productCount = c) }

        fun countedUnits() = listOf(
            Triple("Sak", "sak", 18L), Triple("Lusin", "lusin", 0L), Triple("Kilogram", "kg", 12L),
        ).mapIndexed { i, (n, s, c) -> ProductUnit(id = "u-$i", name = n, symbol = s, createdAt = "", productCount = c) }
    }
}

internal class MemoryTabPreference(var value: String? = null) : KategoriSatuanTabPreference {
    override suspend fun read(): String? = value
    override suspend fun write(key: String) {
        value = key
    }
}
