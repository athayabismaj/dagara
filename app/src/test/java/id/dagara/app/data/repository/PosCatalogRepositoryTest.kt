package id.dagara.app.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCategoryEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.sync.catalog.CatalogSyncReport
import id.dagara.app.data.sync.catalog.DeltaSyncOutcome
import java.time.Instant
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PosCatalogRepositoryTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var catalog: PosCatalogRepository
    private var report = CatalogSyncReport(emptyList(), settingsSynced = true)

    @Before fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())
        catalog = PosCatalogRepository(database.productDao(), database.appSettingDao(), { report })
    }

    @After fun tearDown() = database.close()

    /** 5.000 produk dalam 40 kategori; tiap produk ke-10 stoknya habis dan tiap produk ke-50 nonaktif. */
    private fun seedLargeStore() = runBlocking {
        database.categoryDao().upsertCategories(
            (0 until 40).map { LocalCategoryEntity(serverId = "c$it", clientGeneratedId = "c$it", name = "Kategori %02d".format(it)) }
        )
        database.productDao().upsertProducts((0 until 5_000).map(::largeStoreProduct))
    }

    private fun largeStoreProduct(i: Int) = product(
        id = "p$i", name = "Barang %04d".format((i * 7919) % 5_000), sku = "SKU-%05d".format(i), category = "c${i % 40}",
        price = 1_000L + (i * 37L) % 90_000, stock = if (i % 10 == 0) 0 else (i % 300 + 1).toLong(), active = i % 50 != 0,
    )

    private fun page(query: PosCatalogQuery = PosCatalogQuery(), limit: Int = 60) = runBlocking { catalog.observe(query, limit).first() }

    @Test fun `5000 produk - halaman utuh, terurut, dan tanpa produk nonaktif`() {
        seedLargeStore()
        val first = page()
        assertEquals(60, first.products.size)
        assertTrue(first.hasMore)

        val all = page(limit = 5_000)
        assertFalse(all.hasMore)
        assertEquals(4_900, all.products.size)
        assertEquals(4_900, all.products.map { it.productId }.distinct().size)
        assertEquals(all.products.map { it.productName }.sorted(), all.products.map { it.productName })
        assertEquals(first.products, all.products.take(60))
    }

    @Test fun `5000 produk - kategori, stok tersedia, dan urutan bisa digabung`() {
        seedLargeStore()
        assertEquals(40, runBlocking { catalog.categories.first() }.size)

        val inStock = page(PosCatalogQuery(categoryId = "c3", onlyInStock = true), limit = 5_000).products
        val expected = (0 until 5_000).filter { it % 40 == 3 && it % 10 != 0 && it % 50 != 0 }
        assertEquals(expected.map { "p$it" }.toSet(), inStock.map { it.productId }.toSet())

        val cheap = page(PosCatalogQuery(sort = PosCatalogSort.PRICE_LOW), 200).products.map { it.priceRetail }
        assertEquals(cheap.sorted(), cheap)
        val expensive = page(PosCatalogQuery(sort = PosCatalogSort.PRICE_HIGH), 200).products.map { it.priceRetail }
        assertEquals(expensive.sortedDescending(), expensive)
        val stocked = page(PosCatalogQuery(sort = PosCatalogSort.STOCK_HIGH), 200).products.map { it.quantity }
        assertEquals(stocked.sortedDescending(), stocked)
    }

    /** Batas longgar: yang dijaga adalah kueri yang tiba-tiba jauh lebih lambat, bukan kecepatan HP. */
    @Test fun `5000 produk - setiap saringan selesai cepat`() {
        seedLargeStore()
        page()
        val queries = PosCatalogSort.entries.map { PosCatalogQuery(sort = it) } +
            PosCatalogQuery(search = "sku-049") + PosCatalogQuery(search = "tidak ada") + PosCatalogQuery(categoryId = "c7", onlyInStock = true)
        queries.forEach { query ->
            val millis = (1..5).map { measureTimeMillis { page(query) } }.sorted()[2]
            println("katalog 5000: $millis ms untuk $query")
            assertTrue("$query butuh $millis ms", millis < 300)
        }
    }

    @Test fun `pencarian memakai nama atau SKU dan tanda khusus dicari apa adanya`() {
        seed(
            product("a", "Semen 50% kapur", "SMN_1"), product("b", "Semen putih", "SMNX1"), product("c", "Cat\\tembok", "CAT-1"),
        )
        fun found(text: String) = page(PosCatalogQuery(search = text)).products.map { it.productId }
        assertEquals(listOf("a", "b"), found(" semen "))
        assertEquals(listOf("a"), found("0%"))
        assertEquals(listOf("a"), found("N_1"))
        assertEquals(listOf("c"), found("t\\t"))
        assertEquals(listOf("c"), found("cat-1"))
    }

    @Test fun `produk yang dinonaktifkan dan harga baru langsung berlaku setelah data HP berubah`() {
        seed(product("a", "Semen", "A", price = 70_000), product("b", "Pasir", "B"))
        assertEquals(listOf("b", "a"), page().products.map { it.productId })

        val rows = runBlocking { listOf("a", "b").map { database.productDao().getByServerId(it)!! } }
        seed(rows[0].copy(priceRetail = ScaledDecimal2.ofWhole(72_000)), rows[1].copy(isActive = false))

        val shown = page().products.single()
        assertEquals("a", shown.productId)
        assertEquals("72000", shown.priceRetail.stripTrailingZeros().toPlainString())
    }

    @Test fun `nama kategori mengikuti perubahan terakhir dan kategori tanpa produk aktif tidak tampil`() = runBlocking {
        database.categoryDao().upsertCategories(
            listOf(
                LocalCategoryEntity(serverId = "c1", clientGeneratedId = "c1", name = "Semen & Pasir"),
                LocalCategoryEntity(serverId = "c2", clientGeneratedId = "c2", name = "Cat"),
            )
        )
        database.productDao().upsertProducts(
            listOf(product("a", "Semen", "A", category = "c1").copy(categoryName = "Semen"), product("b", "Cat", "B", category = "c2", active = false))
        )
        assertEquals(listOf("c1" to "Semen & Pasir"), catalog.categories.first().map { it.id to it.name })
    }

    @Test fun `data dianggap lengkap setelah produk dan stok selesai dan waktunya memakai yang paling lama`() = runBlocking {
        seed(product("a", "Semen", "A1"))
        assertEquals(PosCatalogStatus(isReady = false, syncedAt = null), catalog.status.first())
        settings.setDeltaCursor("products", "2026-12-25T03:30:00Z")
        assertFalse(catalog.status.first().isReady)
        assertNull("belum lengkap berarti server yang ditanya", catalog.findBySku("A1", null))

        settings.setDeltaCursor("stock", "2026-12-25T03:32:00Z")
        assertEquals(PosCatalogStatus(true, Instant.parse("2026-12-25T03:30:00Z")), catalog.status.first())
        assertEquals(listOf("a"), catalog.findBySku("a1", null)?.map { it.productId })
        assertEquals(emptyList<String>(), catalog.findBySku("A", null)?.map { it.productId })
    }

    @Test fun `penyegaran gagal bila produk atau stok gagal`() = runBlocking {
        fun synced(name: String) = DeltaSyncOutcome.Synced(name, fullSync = false, received = 0, applied = 0, serverTime = null)
        report = CatalogSyncReport(listOf(synced("products"), synced("stock"), DeltaSyncOutcome.Failed("customers", "X", "")), false)
        assertTrue(catalog.refresh())
        report = CatalogSyncReport(listOf(synced("products"), DeltaSyncOutcome.Failed("stock", "X", "")), true)
        assertFalse(catalog.refresh())
    }

    private fun seed(vararg products: LocalProductEntity) = runBlocking { database.productDao().upsertProducts(products.toList()) }

    private fun product(
        id: String, name: String, sku: String, category: String? = null, price: Long = 1_000, stock: Long = 5, active: Boolean = true,
    ) = LocalProductEntity(
        serverId = id, clientGeneratedId = id, name = name, sku = sku, categoryServerId = category, categoryName = category,
        priceRetail = ScaledDecimal2.ofWhole(price), stock = ScaledDecimal2.ofWhole(stock), isActive = active,
        stockUpdatedAt = "2026-12-25T03:00:00Z",
    )
}
