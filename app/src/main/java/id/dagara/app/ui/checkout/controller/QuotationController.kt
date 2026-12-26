package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.QuotationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CartProductTracker
import id.dagara.app.ui.checkout.CheckoutReorderPlan
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.PendingReorderConflict
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.QuotationCartSource
import id.dagara.app.ui.checkout.QuotationLinePrice
import id.dagara.app.ui.checkout.ReorderResolvedProduct
import id.dagara.app.ui.checkout.buildCheckoutReorderPlan
import id.dagara.app.ui.checkout.buildCreateQuotationCommand
import id.dagara.app.ui.checkout.itemsWithoutOtherQuotation
import id.dagara.app.ui.checkout.mergeReorderItemsIntoCart
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.common.UiText
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Memuat nota lama atau RAB ke keranjang, dan menyimpan keranjang sebagai RAB. */
internal class QuotationController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val quotationRepository: QuotationRepository?,
    private val inventoryRepository: InventoryRepository,
    private val customerRepository: CustomerRepository,
    private val localLookup: LocalCheckoutLookupService?,
    private val productTracker: CartProductTracker,
    private val clockMillis: () -> Long,
    private val onCartReplaced: () -> Unit,
    private val allowChange: () -> Boolean,
    private val setError: (UiText) -> Unit,
) {
    fun reorderFromTransaction(transaction: CashTransactionDetail) {
        if (transaction.items.isEmpty()) {
            setError(UiText.DynamicString("Transaksi ini tidak memiliki item untuk disalin."))
            return
        }
        val receiptNum = transaction.receiptId.ifBlank { transaction.id }
        loadItemsForCartReorder(
            sourceItems = transaction.items,
            customerId = transaction.customerId,
            documentLabel = receiptNum,
            transactionDiscount = null,
            quotationId = null,
            quotationNumber = null,
        )
    }

    fun reorderFromQuotation(quotation: QuotationDetail) {
        if (quotation.items.isEmpty()) {
            setError(UiText.DynamicString("Penawaran ini tidak memiliki item untuk dikonversi."))
            return
        }
        val source = QuotationCartSource(quotation, clockMillis())
        loadItemsForCartReorder(
            sourceItems = source.items,
            customerId = quotation.customerId,
            documentLabel = quotation.quotationNumber,
            transactionDiscount = source.transactionDiscount,
            quotationId = quotation.id,
            quotationNumber = quotation.quotationNumber,
            quotationPrices = source.prices,
        )
    }

    private fun loadItemsForCartReorder(
        sourceItems: List<CashTransactionItem>,
        customerId: String?,
        documentLabel: String,
        transactionDiscount: CheckoutDiscount?,
        quotationId: String?,
        quotationNumber: String?,
        quotationPrices: Map<Pair<String, String>, QuotationLinePrice> = emptyMap(),
    ) {
        if (!allowChange()) return
        scope.launch {
            uiState.update { it.copy(isReordering = true) }

            val distinctProductIds = sourceItems.map { it.productId }.distinct()
            val resolvedMap = mutableMapOf<String, ReorderResolvedProduct>()

            for (productId in distinctProductIds) {
                val cachedFromUi = uiState.value.products.firstOrNull { it.productId == productId }
                val localLookup = localLookup?.findProductByServerId(productId)
                when (val detailResult = inventoryRepository.getProductDetail(productId)) {
                    is RepositoryResult.Success -> {
                        val detail = detailResult.data
                        val domainProduct = detail.product
                        val stock = detail.stock
                        val resolvedStockQty = stock?.quantity
                            ?: cachedFromUi?.stockQty
                            ?: localLookup?.stock
                            ?: BigDecimal.ZERO
                        val uiProduct = Product(
                            productId = domainProduct.id,
                            name = domainProduct.name,
                            unitPrice = domainProduct.priceRetail,
                            sku = domainProduct.sku,
                            barcode = domainProduct.sku,
                            unitName = stock?.unitName ?: cachedFromUi?.unitName.orEmpty(),
                            categoryName = stock?.categoryName ?: cachedFromUi?.categoryName.orEmpty(),
                            stockQty = resolvedStockQty,
                            secondaryUnitId = domainProduct.secondaryUnitId,
                            secondaryUnitName = stock?.secondaryUnitName ?: cachedFromUi?.secondaryUnitName,
                            secondaryUnitFactor = domainProduct.secondaryUnitFactor,
                            contractorPrice = domainProduct.priceContractor,
                            priceTiers = domainProduct.priceTiers,
                            masterDiscount = domainProduct.discount,
                            baseUnitId = domainProduct.baseUnitId,
                            catalogDiscountType = domainProduct.catalogDiscountType,
                            catalogDiscountValue = domainProduct.catalogDiscountValue,
                        )
                        resolvedMap[productId] = ReorderResolvedProduct(
                            product = uiProduct,
                            isActive = domainProduct.isActive,
                        )
                    }
                    else -> {
                        if (cachedFromUi != null) {
                            resolvedMap[productId] = ReorderResolvedProduct(
                                product = cachedFromUi,
                                isActive = true,
                            )
                        }
                    }
                }
            }

            val resolvedCustomer = customerId
                ?.takeIf { it.isNotBlank() }
                ?.let { cid ->
                    when (val custResult = customerRepository.getCustomerById(cid)) {
                        is RepositoryResult.Success -> custResult.data.takeIf { it.isActive }
                        else -> uiState.value.customers.firstOrNull { it.id == cid && it.isActive }
                    }
                }

            val plan = buildCheckoutReorderPlan(
                transactionItems = sourceItems,
                resolvedProducts = resolvedMap,
                quotationPrices = quotationPrices,
            )

            if (plan.items.isEmpty()) {
                uiState.update { it.copy(isReordering = false) }
                setError(UiText.DynamicString(plan.buildFeedbackMessage()))
                return@launch
            }

            resolvedMap.values.forEach { productTracker.remember(it.product) }

            if (uiState.value.cartItems.isEmpty()) {
                applyReorderReplace(
                    plan = plan,
                    customer = resolvedCustomer,
                    feedback = plan.buildFeedbackMessage(),
                    transactionDiscount = transactionDiscount,
                    quotationId = quotationId,
                    quotationNumber = quotationNumber,
                )
            } else {
                uiState.update { state ->
                    state.copy(
                        isReordering = false,
                        pendingReorderConflict = PendingReorderConflict(
                            receiptNumber = documentLabel,
                            plan = plan,
                            customer = resolvedCustomer,
                            resolvedProducts = resolvedMap,
                            quotationId = quotationId,
                            quotationNumber = quotationNumber,
                            transactionDiscount = transactionDiscount,
                        ),
                    )
                }
            }
        }
    }

    fun resolveReorderConflict(replaceExisting: Boolean) {
        val conflict = uiState.value.pendingReorderConflict ?: return
        if (!allowChange()) return
        if (replaceExisting) {
            applyReorderReplace(
                plan = conflict.plan,
                customer = conflict.customer,
                feedback = conflict.plan.buildFeedbackMessage(),
                transactionDiscount = conflict.transactionDiscount,
                quotationId = conflict.quotationId,
                quotationNumber = conflict.quotationNumber,
            )
        } else {
            val mergeResult = mergeReorderItemsIntoCart(
                existingItems = uiState.value.itemsWithoutOtherQuotation(conflict.quotationId),
                incomingItems = conflict.plan.items,
                resolvedProducts = conflict.resolvedProducts,
            )
            val feedback = buildString {
                append("${conflict.plan.items.size} item dari #${conflict.receiptNumber} ditambahkan ke keranjang")
                if (mergeResult.cappedItems.isNotEmpty()) {
                    append(" (${mergeResult.cappedItems.size} dibatasi stok tersedia)")
                }
                append(".")
            }
            uiState.update { state ->
                val resolvedCust = state.selectedCustomer ?: conflict.customer
                state.copy(
                    isReordering = false,
                    pendingReorderConflict = null,
                    selectedCustomer = resolvedCust,
                    customerSearchQuery = resolvedCust?.name ?: state.customerSearchQuery,
                    activeQuotationId = conflict.quotationId ?: state.activeQuotationId,
                    activeQuotationNumber = conflict.quotationNumber ?: state.activeQuotationNumber,
                    quickFeedbackMessage = feedback,
                ).recalculateCheckoutState(
                    items = mergeResult.items,
                    discount = state.transactionDiscount ?: conflict.transactionDiscount,
                )
            }
        }
    }

    fun dismissReorderConflict() {
        uiState.update { it.copy(pendingReorderConflict = null, isReordering = false) }
    }

    fun openSaveQuotationDialog() {
        if (uiState.value.cartItems.isEmpty()) {
            setError(UiText.DynamicString("Keranjang belanja masih kosong."))
            return
        }
        uiState.update {
            it.copy(
                isSaveQuotationDialogOpen = true,
                quotationError = null,
                quotationNameInput = it.customerSearchQuery.takeIf { _ -> it.selectedCustomer == null }.orEmpty(),
                quotationValidDaysInput = it.quotationValidDaysInput.ifBlank { "14" },
            )
        }
    }

    fun dismissSaveQuotationDialog() {
        if (uiState.value.isSavingQuotation) return
        uiState.update { it.copy(isSaveQuotationDialogOpen = false) }
    }

    fun onNameChanged(value: String) {
        uiState.update { it.copy(quotationNameInput = value.limitChars(QUOTATION_NAME_LIMIT)) }
    }

    fun onValidDaysChanged(value: String) {
        val clean = value.filter(Char::isDigit).take(3)
        uiState.update { it.copy(quotationValidDaysInput = clean) }
    }

    fun onNotesChanged(value: String) {
        uiState.update { it.copy(quotationNotesInput = value.limitChars(ServerTextLimit.ITEM_NOTE)) }
    }

    fun submitQuotation() {
        val repo = quotationRepository ?: run {
            setError(UiText.DynamicString("Fitur penawaran belum siap."))
            return
        }
        val state = uiState.value
        if (state.isSavingQuotation) return
        if (state.cartItems.isEmpty()) {
            setError(UiText.DynamicString("Keranjang belanja kosong."))
            return
        }
        val validDays = state.quotationValidDaysInput.toIntOrNull()?.coerceIn(1, 365) ?: 14

        scope.launch {
            uiState.update { it.copy(isSavingQuotation = true, quotationError = null) }
            val command = state.buildCreateQuotationCommand(validDays).getOrElse { error ->
                failSaving(error.message ?: "Keranjang belum valid.")
                return@launch
            }
            when (val result = repo.createQuotation(command)) {
                is RepositoryResult.Success -> {
                    uiState.update {
                        it.copy(
                            isSavingQuotation = false,
                            isSaveQuotationDialogOpen = false,
                            quotationNotesInput = "",
                            quickFeedbackMessage = "Penawaran ${result.data.quotationNumber} berhasil disimpan.",
                        )
                    }
                }
                is RepositoryResult.Error -> failSaving(result.message)
                is RepositoryResult.Exception -> failSaving("Simpan penawaran butuh internet. Coba lagi saat online.")
            }
        }
    }

    private fun failSaving(message: String) = uiState.update { it.copy(isSavingQuotation = false, quotationError = message) }

    private fun applyReorderReplace(
        plan: CheckoutReorderPlan,
        customer: Customer?,
        feedback: String,
        transactionDiscount: CheckoutDiscount? = null,
        quotationId: String? = null,
        quotationNumber: String? = null,
    ) {
        onCartReplaced()
        uiState.update { state ->
            // Isi keranjang diganti seluruhnya: ini pesanan baru dengan identitas sendiri.
            val customerAddress = customer?.address?.takeIf { it.isNotBlank() }.orEmpty()
            val customerPhone = customer?.phone?.takeIf { it.isNotBlank() }.orEmpty()
            state.copy(
                isReordering = false,
                pendingReorderConflict = null,
                activeOrderId = "",
                activeQuotationId = quotationId,
                activeQuotationNumber = quotationNumber,
                selectedCustomer = customer,
                customerSearchQuery = customer?.name.orEmpty(),
                customerError = null,
                isDeliveryEnabled = false,
                deliveryFee = BigDecimal.ZERO,
                deliveryFeeInput = "",
                deliveryAddress = customerAddress,
                deliveryCourier = "",
                deliveryFleet = "",
                deliveryRecipientPhone = customerPhone,
                deliveryVehiclePlate = "",
                deliverySpecialInstructions = "",
                isSplitPaymentEnabled = false,
                isSplitDpMode = false,
                splitPaymentLines = emptyList(),
                amountPaidInput = "",
                selectedPaymentMethod = PaymentMethod.TUNAI,
                quickFeedbackMessage = feedback,
            ).recalculateCheckoutState(
                items = plan.items,
                discount = transactionDiscount,
            )
        }
    }
}

/** Batas nama pelanggan di penawaran menurut server. */
private const val QUOTATION_NAME_LIMIT = 150
