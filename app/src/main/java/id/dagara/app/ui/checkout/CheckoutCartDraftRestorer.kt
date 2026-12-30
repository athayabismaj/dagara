package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import java.math.BigDecimal

internal class CheckoutCartDraftRestorer(
    private val productLocalDataSource: ProductLocalDataSource?,
    private val customerLocalDataSource: CustomerLocalDataSource?,
    private val inventoryRepository: InventoryRepository,
    private val customerRepository: CustomerRepository
) {
    /** Harga dan nama barang yang masih dijual menurut katalog di HP, atau server bila HP belum mengenalnya. */
    suspend fun latestProducts(productIds: Collection<String>): Map<String, CartProduct> =
        productIds.filter(String::isNotBlank).distinct().mapNotNull { id -> latestProduct(id)?.let { id to it } }.toMap()

    /** Isi keranjang persis seperti saat ditinggalkan. [latest] hanya mengisi yang belum disimpan versi sebelumnya. */
    fun restoreCartItems(drafts: List<PersistedCartItemDraft>, latest: Map<String, CartProduct>): List<CartItem> =
        drafts.mapNotNull { draft ->
            val item = draft.toFallbackCartItemOrNull() ?: return@mapNotNull null
            if (draft.priceTiers != null) item else item.copy(priceTiers = latest[draft.productId]?.product?.priceTiers.orEmpty())
        }

    suspend fun restoreCustomer(snapshot: PersistedCustomerSnapshot?): Customer? {
        val snap = snapshot ?: return null
        val cached = customerLocalDataSource?.let { ds ->
            runSuspendCatching { ds.getCachedCustomerByServerId(snap.id) }.getOrNull()
        }
        if (cached != null) {
            return cached.toDomainCustomer()
        }
        val remote = runSuspendCatching { customerRepository.getCustomerById(snap.id) }.getOrNull()
        if (remote is RepositoryResult.Success) {
            return remote.data
        }
        // Fallback snapshot keeps selected customer intact when offline & uncached.
        return snap.toFallbackCustomerOrNull()
    }

    suspend fun restoreHeldCarts(drafts: List<PersistedHeldCartDraft>, latest: Map<String, CartProduct>): List<HeldCart> =
        drafts.mapNotNull { draft ->
            val items = restoreCartItems(draft.items, latest)
            if (items.isEmpty()) return@mapNotNull null
            HeldCart(
                id = draft.id,
                note = draft.note,
                customer = restoreCustomer(draft.customer),
                items = items,
                transactionDiscount = draft.parsedTransactionDiscount(),
                deliveryFee = draft.parsedDeliveryFee(),
                deliveryAddress = draft.deliveryAddress,
                deliveryCourier = draft.deliveryCourier,
                deliveryFleet = draft.deliveryFleet,
                deliveryRecipientPhone = draft.deliveryRecipientPhone,
                deliveryVehiclePlate = draft.deliveryVehiclePlate,
                deliverySpecialInstructions = draft.deliverySpecialInstructions,
                isDeliveryEnabled = draft.isDeliveryEnabled,
                subtotal = draft.subtotal.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                finalTotal = draft.finalTotal.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                createdAt = draft.createdAt,
                quotationId = draft.quotationId,
                quotationNumber = draft.quotationNumber,
            )
        }

    private suspend fun latestProduct(productId: String): CartProduct? {
        cachedProduct(productId)?.let { return it }
        val remote = runSuspendCatching { inventoryRepository.getProductDetail(productId) }.getOrNull()
        val detail = (remote as? RepositoryResult.Success)?.data?.takeIf { it.product.isActive } ?: return null
        // Detail dari server langsung disimpan ke HP; bila gagal tersimpan, jawabannya dipakai apa adanya.
        return cachedProduct(productId) ?: CartProduct(detail.toCheckoutProduct(), isActive = true)
    }

    private suspend fun cachedProduct(productId: String): CartProduct? = productLocalDataSource
        ?.let { source -> runSuspendCatching { source.getCachedProductByServerId(productId) }.getOrNull() }
        ?.toCartProduct()
        ?.takeIf { it.isActive }

    private fun ProductDetail.toCheckoutProduct() = Product(
        productId = product.id,
        name = product.name,
        unitPrice = product.priceRetail,
        sku = product.sku,
        unitName = stock?.unitName.orEmpty(),
        stockQty = stock?.quantity ?: BigDecimal.ZERO,
        secondaryUnitId = product.secondaryUnitId,
        secondaryUnitName = stock?.secondaryUnitName,
        secondaryUnitFactor = product.secondaryUnitFactor,
        contractorPrice = product.priceContractor,
        priceTiers = product.priceTiers,
        masterDiscount = product.discount,
        baseUnitId = product.baseUnitId,
        catalogDiscountType = product.catalogDiscountType,
        catalogDiscountValue = product.catalogDiscountValue,
        isStockKnown = stock?.isStockKnown == true,
    )

    private fun LocalCustomerEntity.toDomainCustomer(): Customer {
        return Customer(
            id = serverId ?: clientGeneratedId,
            name = name,
            phone = phone,
            address = address,
            isContractor = isContractor,
            creditLimit = creditLimit.toBigDecimal(),
            paymentTermDays = paymentTermDays,
            isActive = isActive,
            createdAt = remoteCreatedAt.orEmpty(),
            updatedAt = remoteUpdatedAt.orEmpty()
        )
    }
}
