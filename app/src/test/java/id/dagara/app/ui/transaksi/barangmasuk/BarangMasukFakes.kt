package id.dagara.app.ui.transaksi.barangmasuk

import id.dagara.app.data.local.database.PurchaseVoidReminders
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.StockMovement
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.lang.reflect.Proxy
import java.math.BigDecimal

internal inline fun <reified T> unusedProxy(): T = Proxy.newProxyInstance(
    T::class.java.classLoader,
    arrayOf(T::class.java),
) { _, method, _ -> error("unexpected ${method.name}") } as T

internal val RECEIPT = PurchaseReceipt(
    id = "nota-baru",
    supplierId = "sup-1",
    supplierName = "PT Sumber Makmur",
    invoiceNo = null,
    total = BigDecimal("465000"),
    receivedAt = "",
    purchaseNumber = "PO-20261224-0007",
)

internal class FakePurchasing : PurchasingRepository by unusedProxy<PurchasingRepository>() {
    val commands = mutableListOf<CreatePurchaseCommand>()
    val supplierQueries = mutableListOf<Pair<String?, Int>>()
    var onCreate: suspend () -> RepositoryResult<PurchaseReceipt> = { RepositoryResult.Success(RECEIPT) }
    var purchase: RepositoryResult<PurchaseDetail> = offline()
    var supplier: RepositoryResult<Supplier> = RepositoryResult.Success(testSupplier())
    var onSuppliers: (search: String?, page: Int, limit: Int) -> RepositoryResult<SupplierPage> = { _, _, _ -> offline() }

    override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> {
        commands += command
        return onCreate()
    }

    override suspend fun getPurchaseById(id: String) = purchase
    override suspend fun getSupplierById(id: String, includeInactive: Boolean) = supplier

    override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<SupplierPage> {
        supplierQueries += search to page
        return onSuppliers(search, page, limit)
    }

    override suspend fun getPurchases(
        page: Int, limit: Int, supplierId: String?, startDate: String?, endDate: String?, search: String?,
        status: String?, sort: String?, includeSummary: Boolean, includeVoided: Boolean,
    ): RepositoryResult<PurchaseSummaryPage> = offline()
}

internal class FakePurchaseInventory : InventoryRepository by unusedProxy<InventoryRepository>() {
    var outlets: RepositoryResult<List<OutletSummary>> = RepositoryResult.Success(listOf(OutletSummary("outlet-1", "U", "Utama")))
    var movements: RepositoryResult<List<StockMovement>> = offline()
    override suspend fun getOutlets() = outlets
    override suspend fun getPurchaseMovements(productId: String, limit: Int) = movements
}

internal class FakeVoidReminders : PurchaseVoidReminders {
    val values = mutableMapOf<String, String>()
    override suspend fun get(purchaseId: String) = values[purchaseId]
    override suspend fun set(purchaseId: String, replacementNumber: String) { values[purchaseId] = replacementNumber }
    override suspend fun clear(purchaseId: String) { values.remove(purchaseId) }
}

internal fun testSupplier(id: String = "sup-1", name: String = "PT Sumber Makmur", isActive: Boolean = true) =
    Supplier(id, name, null, null, 14, isActive, "", "")

internal fun catalogDetail(id: String, isActive: Boolean = true, quantity: String = "9", factor: String? = null): RepositoryResult<ProductCatalogDetail> =
    RepositoryResult.Success(
        ProductCatalogDetail(
            product = testProduct(id, active = isActive).copy(
                baseUnitId = "u-dasar",
                secondaryUnitId = factor?.let { "u-dus" },
                secondaryUnitName = factor?.let { "dus" },
                secondaryUnitFactor = factor?.let(::BigDecimal),
            ),
            stock = testStock(quantity).copy(avgCost = 46_000),
            retail = null,
        ),
    )

internal fun oldPurchase() = PurchaseDetail(
    id = "nota-lama",
    supplierId = "sup-1",
    supplierName = "PT Sumber Makmur",
    invoiceNo = "INV-9",
    supplierInvoiceNo = "INV-9",
    total = BigDecimal("4600000"),
    notes = "Kiriman pagi",
    receivedAt = "2026-12-20T18:30:00Z",
    createdAt = "2026-12-20T18:30:00Z",
    items = listOf(
        PurchaseItemDetail(
            productId = "p-1",
            productName = "Produk p-1",
            quantity = BigDecimal("100.00"),
            priceAtTransaction = BigDecimal("46000"),
            subtotal = BigDecimal("4600000"),
            unitSymbol = "sak",
            unitId = "u-dasar",
        ),
    ),
    purchaseNumber = "PO-20261221-0001",
    paymentMethod = "transfer",
    amountPaid = BigDecimal("1000000"),
    outletId = "outlet-1",
    debtDate = "2026-12-21",
    debtDueDate = "2027-01-20",
)
