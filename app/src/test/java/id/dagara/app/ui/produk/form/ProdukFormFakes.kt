package id.dagara.app.ui.produk.form

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.OpeningStock
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.SavedProduct
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.OpeningStockResult
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.repository.ProductWriteRepository
import id.dagara.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
import kotlinx.serialization.json.JsonObject

internal val SAVED = SavedProduct("p-baru", "PRD-00001", "Semen Tiga Roda 50kg", "v1", null)

/** Mencatat urutan semua permintaan simpan. */
internal class FakeWriteRepository(private val log: MutableList<String>) : ProductWriteRepository {
    val creates = mutableListOf<Pair<JsonObject, String>>()
    val updates = mutableListOf<Pair<JsonObject, String>>()
    val stocks = mutableListOf<OpeningStock>()
    var onCreate: suspend () -> RepositoryResult<SavedProduct> = { RepositoryResult.Success(SAVED) }
    var onUpdate: suspend () -> RepositoryResult<SavedProduct> = {
        RepositoryResult.Success(SavedProduct("p-1", "PSR-005", "x", "v2", null))
    }
    var onStock: suspend () -> OpeningStockResult = { OpeningStockResult.Saved }
    var onPhoto: suspend () -> RepositoryResult<SavedProduct> = { RepositoryResult.Success(SAVED.copy(updatedAt = "v9")) }

    override suspend fun create(content: JsonObject, idempotencyKey: String): RepositoryResult<SavedProduct> {
        log += "produk"
        creates += content to idempotencyKey
        return onCreate()
    }

    override suspend fun update(productId: String, content: JsonObject, idempotencyKey: String): RepositoryResult<SavedProduct> {
        log += "ubah"
        updates += content to idempotencyKey
        return onUpdate()
    }

    override suspend fun saveOpeningStock(stock: OpeningStock): OpeningStockResult {
        log += "stok"
        stocks += stock
        return onStock()
    }

    override suspend fun uploadPhoto(productId: String, jpeg: ByteArray): RepositoryResult<SavedProduct> {
        log += "foto"
        return onPhoto()
    }

    override suspend fun deletePhoto(productId: String): RepositoryResult<Unit> {
        log += "hapus-foto"
        return RepositoryResult.Success(Unit)
    }
}

internal class FakeTierRepository(private val log: MutableList<String>) : ProductPricingRepository {
    val calls = mutableListOf<Pair<JsonObject, String>>()
    lateinit var onSave: suspend () -> RepositoryResult<ProductCatalogDetail>

    override suspend fun savePricing(
        productId: String,
        content: JsonObject,
        idempotencyKey: String,
    ): RepositoryResult<ProductCatalogDetail> {
        log += "grosir"
        calls += content to idempotencyKey
        return onSave()
    }
}

internal class FakeActiveRepository(private val log: MutableList<String>) : InventoryRepository by (
    Proxy.newProxyInstance(
        InventoryRepository::class.java.classLoader,
        arrayOf(InventoryRepository::class.java),
    ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
    ) {
    var onDeactivate: suspend () -> RepositoryResult<Unit> = { RepositoryResult.Success(Unit) }

    override suspend fun deleteProduct(id: String): RepositoryResult<Unit> {
        log += "nonaktif"
        return onDeactivate()
    }

    override suspend fun activateProduct(id: String): RepositoryResult<Product> {
        log += "aktif"
        return RepositoryResult.Error("X", "tidak dipakai")
    }
}

internal class FakePhotoFiles : ProductPhotoFiles {
    val files = mutableMapOf<String, ByteArray>()
    val deleted = mutableListOf<String>()
    var isReadable = true

    override suspend fun prepare(source: String): String? {
        if (!isReadable) return null
        return "siap/${files.size}".also { files[it] = byteArrayOf(1) }
    }

    override suspend fun read(path: String) = files[path]

    override suspend fun delete(path: String) {
        deleted += path
        files.remove(path)
    }
}

internal class FakeStore : PendingSubmissionStore {
    val records = mutableMapOf<String, PendingSubmissionRecord>()
    var canSave = true

    override suspend fun load(scope: String) = records[scope]

    override suspend fun loadByScopePrefix(scopePrefix: String) = records.values.filter { it.scope.startsWith(scopePrefix) }

    override suspend fun save(record: PendingSubmissionRecord): Boolean {
        // Sama dengan penyimpanan di HP: kiriman yang sama tetap memakai waktu kirim pertamanya.
        val firstSentAt = records[record.scope]?.takeIf { it.idempotencyKey == record.idempotencyKey }?.createdAt ?: record.createdAt
        if (canSave) records[record.scope] = record.copy(createdAt = minOf(firstSentAt, record.createdAt))
        return canSave
    }

    override suspend fun clear(scope: String) {
        records.remove(scope)
    }

    override suspend fun purgeExpired() = Unit
}
