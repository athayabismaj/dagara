package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.checkout.CheckoutReorderPlan
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.QuotationLinePrice
import id.dagara.app.ui.checkout.ReorderResolvedProduct
import id.dagara.app.ui.checkout.buildCheckoutReorderPlan
import java.math.BigDecimal
import kotlinx.coroutines.flow.StateFlow

/** Nota lama atau penawaran yang barang dan pelanggannya sudah disamakan dengan data toko sekarang. */
class LoadedOrder(
    val plan: CheckoutReorderPlan,
    val customer: Customer?,
    /** Sebab pelanggannya tidak ikut dimuat. */
    val customerProblem: String?,
    val products: Map<String, ReorderResolvedProduct>,
)

/** Mengambil produk dan pelanggan untuk nota lama atau penawaran yang akan masuk keranjang. */
internal class OrderSourceLoader(
    private val uiState: StateFlow<CheckoutUiState>,
    private val inventoryRepository: InventoryRepository,
    private val customerRepository: CustomerRepository,
    private val localLookup: LocalCheckoutLookupService?,
) {
    /** `null` bila ada produk yang belum bisa diperiksa, misalnya karena koneksi putus. Memuat sebagian akan menghilangkan barang. */
    suspend fun load(
        items: List<CashTransactionItem>,
        customerId: String?,
        customerName: String?,
        quotationPrices: Map<Pair<String, String>, QuotationLinePrice> = emptyMap(),
    ): LoadedOrder? {
        val products = mutableMapOf<String, ReorderResolvedProduct>()
        for (productId in items.map { it.productId }.distinct()) {
            val shown = uiState.value.products.firstOrNull { it.productId == productId }
            val answer = inventoryRepository.getProductDetail(productId)
            when {
                answer is RepositoryResult.Success -> products[productId] = answer.data.toResolved(shown)
                answer is RepositoryResult.Error && answer.code in PRODUCT_GONE_CODES -> Unit
                shown != null -> products[productId] = ReorderResolvedProduct(shown)
                else -> return null
            }
        }
        val (customer, problem) = findCustomer(customerId, customerName)
        return LoadedOrder(buildCheckoutReorderPlan(items, products, quotationPrices, uiState.value.isOfflineMode), customer, problem, products)
    }

    private suspend fun ProductDetail.toResolved(shown: Product?): ReorderResolvedProduct {
        val stock = stock
        val cached = if (stock == null && shown == null) localLookup?.findProductByServerId(product.id) else null
        return ReorderResolvedProduct(
            product = Product(
                productId = product.id,
                name = product.name,
                unitPrice = product.priceRetail,
                sku = product.sku,
                barcode = product.sku,
                unitName = stock?.unitName ?: shown?.unitName.orEmpty(),
                categoryName = stock?.categoryName ?: shown?.categoryName.orEmpty(),
                stockQty = stock?.quantity ?: shown?.stockQty ?: cached?.stock ?: BigDecimal.ZERO,
                isStockKnown = stock?.isStockKnown ?: shown?.isStockKnown ?: cached?.isStockKnown ?: false,
                secondaryUnitId = product.secondaryUnitId,
                secondaryUnitName = stock?.secondaryUnitName ?: shown?.secondaryUnitName,
                secondaryUnitFactor = product.secondaryUnitFactor,
                contractorPrice = product.priceContractor,
                priceTiers = product.priceTiers,
                masterDiscount = product.discount,
                baseUnitId = product.baseUnitId,
                catalogDiscountType = product.catalogDiscountType,
                catalogDiscountValue = product.catalogDiscountValue,
            ),
            isActive = product.isActive,
        )
    }

    private suspend fun findCustomer(id: String?, name: String?): Pair<Customer?, String?> {
        if (id.isNullOrBlank()) return null to null
        val label = name?.trim()?.ifEmpty { null } ?: "Pelanggan"
        val found = (customerRepository.getCustomerById(id) as? RepositoryResult.Success)?.data
            ?: uiState.value.customerList.items.firstOrNull { it.id == id }
        return when {
            found == null -> null to "$label belum bisa dimuat. Pilih pelanggannya sebelum membayar."
            !found.isActive -> null to "$label sudah nonaktif. Pilih pelanggan lain sebelum membayar."
            else -> found to null
        }
    }
}

private val PRODUCT_GONE_CODES = setOf("NOT_FOUND", "PRODUCT_NOT_FOUND")
