package id.dagara.app.ui.produk.label

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogPage
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.printer.label.FakeLabelPrinter
import id.dagara.app.data.printer.label.LabelOwner
import id.dagara.app.data.printer.label.LabelPrintJob
import id.dagara.app.data.printer.label.PreferencesLabelQueueStore
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.CatalogPageCall
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testProduct
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope

/** Server, printer, dan penyimpanan antrean palsu untuk alur cetak label. */
internal class LabelTestKit(private val scope: CoroutineScope) {
    val repository = FakeProductCatalogRepository()
    val printer = FakeLabelPrinter()
    var now = 1_000_000_000_000L
    var products: List<ProductCatalogItem> = emptyList()
    var settings = StoreSettings(storeName = "Toko Demo", branchLabel = "Pusat")
    var isOffline = false
    val owner = LabelOwner("usaha-1", "pemilik-1")

    val store = PreferencesLabelQueueStore(
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("kit", Context.MODE_PRIVATE),
    ) { now }
    val job = LabelPrintJob(printer, store, scope)
    val source = LabelProductSource(
        repository,
        storeSettings = { if (isOffline) offline() else RepositoryResult.Success(settings) },
        savedStore = { CachedStoreConfig(storeName = "Toko Demo", branchLabel = "Pusat", taxEnabled = true) },
    )

    init {
        repository.onPage = { if (isOffline) offline() else serve(it) }
        repository.onDetail = { id ->
            val item = products.find { it.id == id }
            when {
                isOffline -> offline()
                item == null -> RepositoryResult.Error("PRODUCT_NOT_FOUND", "tidak ada", httpStatus = 404)
                else -> RepositoryResult.Success(ProductCatalogDetail(item.product, item.stock, item.effectiveRetail))
            }
        }
    }

    private fun serve(call: CatalogPageCall): RepositoryResult<ProductCatalogPage> {
        val active = products.filter { it.product.isActive }
        return RepositoryResult.Success(
            ProductCatalogPage(
                items = active.drop((call.page - 1) * call.limit).take(call.limit),
                total = active.size.toLong(),
                page = call.page,
                totalPages = (active.size + call.limit - 1) / call.limit,
            ),
        )
    }

    fun flow(scope: CoroutineScope = this.scope, owner: LabelOwner? = this.owner) =
        LabelPrintFlow(scope, source, job, printer, store, owner) { now }

    fun change(id: String, transform: (ProductCatalogItem) -> ProductCatalogItem) {
        products = products.map { if (it.id == id) transform(it) else it }
    }

    fun changePrice(id: String, normal: Long, effective: Long = normal) = change(id) { item(id, normal, effective, item = it) }

    fun saveDetail(id: String) {
        val item = products.first { it.id == id }
        repository.cachedDetailValue = CachedCatalog(ProductCatalogDetail(item.product, null, null), savedAt = null)
    }

    companion object {
        fun item(id: String, normal: Long = 60_000, effective: Long = normal, item: ProductCatalogItem? = null) = ProductCatalogItem(
            product = (item?.product ?: testProduct(id)).copy(priceRetail = BigDecimal(normal)),
            stock = null,
            effectiveRetail = CatalogEffectivePrice(effective, effective),
        )

        fun item(id: String, sku: String) = item(id).let { it.copy(product = it.product.copy(sku = sku)) }

        fun many(count: Int) = (1..count).map { item("p%04d".format(it)) }
    }
}
