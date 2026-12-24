package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PurchaseQuantityHistoryTest {
    private var movements: RepositoryResult<List<StockMovement>> = RepositoryResult.Success(emptyList())
    private var voided: RepositoryResult<PurchaseSummaryPage> = page()
    private val voidedQueries = mutableListOf<Pair<String?, String?>>()

    private val history = PurchaseQuantityHistory(
        object : InventoryRepository by proxy<InventoryRepository>() {
            override suspend fun getPurchaseMovements(productId: String, limit: Int) = movements
        },
        object : PurchasingRepository by proxy<PurchasingRepository>() {
            override suspend fun getPurchases(
                page: Int, limit: Int, supplierId: String?, startDate: String?, endDate: String?, search: String?,
                status: String?, sort: String?, includeSummary: Boolean, includeVoided: Boolean,
            ): RepositoryResult<PurchaseSummaryPage> {
                voidedQueries += status to startDate
                return voided
            }
        },
    )

    private fun load(excluded: String? = null, block: (List<Int>?) -> Unit) = runTest {
        block(history.load("p-1", excluded)?.map { it.toInt() })
    }

    @Test fun `nota batal tidak ikut dan satu nota dua satuan dijumlah`() {
        movements = RepositoryResult.Success(
            listOf(move("PO-5", 1000), move("PO-4", 40), move("PO-4", 5), move("PO-3", 40), move("PO-2", 30), move("PO-1", 20)),
        )
        voided = page("PO-5")
        load { assertEquals(listOf(45, 40, 30, 20), it) }
        assertEquals(listOf("VOIDED" to "2026-12-09"), voidedQueries)
    }

    @Test fun `nota yang sedang diganti tidak ikut`() {
        movements = RepositoryResult.Success((1..4).map { move("PO-$it", it * 10) })
        load(excluded = "PO-1") { assertEquals(listOf(20, 30, 40), it) }
    }

    @Test fun `paling banyak lima pembelian terakhir`() {
        movements = RepositoryResult.Success((1..8).map { move("PO-$it", it) })
        load { assertEquals(listOf(1, 2, 3, 4, 5), it) }
    }

    @Test fun `kurang dari tiga pembelian tidak perlu memeriksa nota batal`() {
        movements = RepositoryResult.Success(listOf(move("PO-1", 1), move("PO-2", 2)))
        load { assertEquals(emptyList<Int>(), it) }
        assertEquals(0, voidedQueries.size)
    }

    @Test fun `gagal dimuat atau tidak pasti berarti tidak ada peringatan`() {
        val enough = RepositoryResult.Success((1..3).map { move("PO-$it", it) })
        movements = RepositoryResult.Exception(IOException())
        load { assertNull(it) }
        movements = enough
        voided = RepositoryResult.Exception(IOException())
        load { assertNull(it) }
        voided = RepositoryResult.Success(PurchaseSummaryPage(emptyList(), 200, 1, 100, 2))
        load { assertNull(it) }
        movements = RepositoryResult.Success(enough.data + move(null, 1))
        load { assertNull(it) }
    }

    private companion object {
        inline fun <reified T> proxy(): T = Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as T

        fun move(number: String?, qty: Int) = StockMovement(
            id = "$number-$qty", productId = "p-1", sku = "", productName = "", unitName = "", type = "PURCHASE",
            balanceBefore = BigDecimal.ZERO, qtyIn = BigDecimal(qty), qtyOut = BigDecimal.ZERO, balanceAfter = BigDecimal.ZERO,
            referenceType = "PURCHASE", referenceNumber = number, occurredAt = "2026-12-10T03:00:00Z",
        )

        fun page(vararg numbers: String): RepositoryResult<PurchaseSummaryPage> = RepositoryResult.Success(
            PurchaseSummaryPage(
                numbers.map { PurchaseSummary(it, "s", "S", null, BigDecimal.ONE, "", "", purchaseNumber = it, status = "VOIDED") },
                numbers.size.toLong(), 1, 100, 1,
            ),
        )
    }
}
