package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred

internal fun stockOf(
    sku: String,
    name: String = "Produk $sku",
    quantity: String = "40",
    active: Boolean = true,
) = ProductStock(
    productId = "id-$sku",
    sku = sku,
    productName = name,
    categoryName = "Umum",
    unitName = "pcs",
    quantity = BigDecimal(quantity),
    minStock = BigDecimal.ZERO,
    priceBuy = BigDecimal.ZERO,
    priceRetail = BigDecimal("10000"),
    priceContractor = BigDecimal.ZERO,
    discount = BigDecimal.ZERO,
    isActive = active,
)

/** Meniru server: `ILIKE '%kode%'` pada nama atau SKU, urut nama, termasuk produk nonaktif, dipotong per halaman. */
internal class FakeStockServer(vararg products: ProductStock) : InventoryRepository by unusedProxy<InventoryRepository>() {
    var products: List<ProductStock> = products.toList()

    /** Jawaban untuk pencarian ini ditahan sampai diselesaikan test. */
    val held = mutableMapOf<String, CompletableDeferred<Unit>>()
    var failure: RepositoryResult<ProductStockPage>? = null
    val searches = mutableListOf<String?>()

    /** Jawaban rincian produk; tanpa isi berarti koneksinya putus. */
    val details = mutableMapOf<String, RepositoryResult<id.dagara.app.data.model.ProductDetail>>()

    override suspend fun getProductDetail(id: String): RepositoryResult<id.dagara.app.data.model.ProductDetail> =
        details[id] ?: RepositoryResult.Exception(java.io.IOException("putus"))

    fun hold(search: String) = CompletableDeferred<Unit>().also { held[search] = it }

    override suspend fun getProductStocks(page: Int, limit: Int, search: String?): RepositoryResult<ProductStockPage> {
        searches += search
        held[search]?.await()
        if (search != null) failure?.let { return it }
        val matching = products
            .filter { search == null || it.productName.contains(search, true) || it.sku.contains(search, true) }
            .sortedBy { it.productName }
        return RepositoryResult.Success(
            ProductStockPage(
                data = matching.drop((page - 1) * limit).take(limit),
                total = matching.size.toLong(),
                page = page,
                limit = limit,
                totalPages = ((matching.size + limit - 1) / limit).coerceAtLeast(1),
            )
        )
    }
}

internal class FakeScanCheckout : CheckoutRepository by unusedProxy<CheckoutRepository>() {
    val preview = CompletableDeferred<RepositoryResult<CheckoutPreview>>()
    override suspend fun previewCheckout(command: CheckoutPreviewCommand) = preview.await()
}

internal class FakeScanCustomers : CustomerRepository by unusedProxy<CustomerRepository>() {
    override suspend fun getUnsentCustomers(search: String?): List<Customer> = emptyList()
    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?) =
        RepositoryResult.Success(CustomerPage(emptyList(), 0L, page, limit, 1))
}

internal class FakeScanCashSessions(private val session: CashSession? = null) :
    CashReconciliationRepository by unusedProxy<CashReconciliationRepository>() {
    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(session)
}
