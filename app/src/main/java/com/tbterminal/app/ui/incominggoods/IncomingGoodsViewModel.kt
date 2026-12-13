package com.tbterminal.app.ui.incominggoods

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.local.database.PendingSubmissionScopes
import com.tbterminal.app.data.local.database.PendingSubmissionStore
import com.tbterminal.app.data.model.CreatePurchaseCommand
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.PurchaseItemCommand
import com.tbterminal.app.data.model.Supplier
import com.tbterminal.app.data.numbering.DocumentNumberGenerator
import com.tbterminal.app.data.numbering.DocumentNumberType
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.ui.common.SubmissionIdempotencyTracker
import com.tbterminal.app.ui.common.sanitizeIdrDecimalInput
import com.tbterminal.app.ui.common.sanitizeWholeRupiahInput
import com.tbterminal.app.ui.common.toIdrDecimalInputText
import com.tbterminal.app.ui.common.toNormalizedIdempotencyNumber
import com.tbterminal.app.ui.common.toWholeRupiahInputText
import com.tbterminal.app.ui.common.viewModelFactory
import java.math.BigDecimal
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private data class PurchaseItemIntent(
    val productId: String,
    val unitId: String? = null,
    val normalizedQty: String,
    val normalizedPrice: String
)

@Serializable
private data class PurchaseSubmissionIntent(
    val supplierId: String,
    val outletId: String? = null,
    val invoiceNo: String?,
    val paymentMethod: String,
    val normalizedAmountPaid: String,
    val notes: String?,
    val dueDays: Int,
    val items: List<PurchaseItemIntent>
)

class IncomingGoodsViewModel(
    private val inventoryRepository: InventoryRepository,
    private val purchasingRepository: PurchasingRepository,
    private val documentNumberGenerator: DocumentNumberGenerator,
    private val initialProductId: String? = null,
    private val autoSelectFirst: Boolean = true,
    private val idempotencyKeyGenerator: () -> String = { UUID.randomUUID().toString() },
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {
    private val _uiState = MutableStateFlow(IncomingGoodsUiState(isLoadingProducts = true))
    val uiState: StateFlow<IncomingGoodsUiState> = _uiState.asStateFlow()
    private var productSearchJob: Job? = null
    private var initialSelectionApplied = false
    private val purchaseIdempotency = SubmissionIdempotencyTracker<PurchaseSubmissionIntent>(
        prefix = "purchase",
        keyGenerator = idempotencyKeyGenerator,
        store = pendingSubmissionStore,
        scope = PendingSubmissionScopes.PURCHASE,
        intentSerializer = PurchaseSubmissionIntent.serializer(),
        clockMillis = clockMillis
    )
    private val restoreJob: Job

    init {
        restoreJob = viewModelScope.launch {
            purchaseIdempotency.restore()
        }
        refresh()
    }

    fun refresh() {
        loadOutlets()
        loadProducts()
        loadSuppliers()
    }

    private fun loadOutlets() {
        viewModelScope.launch {
            val result = runCatching { inventoryRepository.getOutlets() }.getOrNull()
            if (result is RepositoryResult.Success) {
                val active = result.data.filter { it.isActive }.ifEmpty { result.data }
                _uiState.update { state ->
                    val chosen = state.selectedOutletId?.takeIf { id -> active.any { it.id == id } }
                        ?: active.firstOrNull()?.id
                    state.copy(outlets = active, selectedOutletId = chosen)
                }
            }
        }
    }

    fun onOutletSelected(outletId: String) {
        if (_uiState.value.selectedOutletId == outletId) return
        _uiState.update { it.copy(selectedOutletId = outletId) }
        loadProducts()
    }

    fun onUnitSelected(unitId: String?) {
        _uiState.update { it.copy(selectedUnitId = unitId) }
    }

    fun addDraftItem() {
        val state = _uiState.value
        val product = state.selectedProduct ?: return setActionError("Pilih produk terlebih dahulu.")
        val qty = state.quantity ?: return setActionError("Jumlah masuk wajib diisi.")
        val price = state.buyPrice ?: return setActionError("Harga beli wajib diisi.")
        if (qty <= BigDecimal.ZERO) return setActionError("Jumlah masuk harus lebih dari nol.")
        if (price <= BigDecimal.ZERO) return setActionError("Harga beli harus lebih dari nol.")
        val unitId = state.selectedUnitId ?: product.baseUnitId
        val unitLabel = if (unitId != null && unitId == product.secondaryUnitId) {
            product.secondaryUnitName ?: product.unitName
        } else {
            product.unitName
        }
        val line = PurchaseDraftLine(
            productId = product.productId,
            productName = product.productName,
            unitId = unitId,
            unitLabel = unitLabel.ifBlank { "pcs" },
            qty = qty,
            unitCost = price,
        )
        _uiState.update { current ->
            current.copy(
                draftItems = current.draftItems + line,
                quantityInput = "",
                errorMessage = null,
            ).withSyncedCashPayment()
        }
    }

    fun removeDraftItem(index: Int) {
        _uiState.update { state ->
            if (index !in state.draftItems.indices) return@update state
            state.copy(
                draftItems = state.draftItems.toMutableList().apply { removeAt(index) }
            ).withSyncedCashPayment()
        }
    }

    fun loadProducts() {
        viewModelScope.launch {
            val query = _uiState.value.productSearchQuery.trim().takeIf(String::isNotBlank)
            _uiState.update { it.copy(isLoadingProducts = true, errorMessage = null) }
            when (
                val result = inventoryRepository.getProductStocks(
                    page = 1,
                    limit = INCOMING_GOODS_PRODUCT_LIMIT,
                    search = query,
                    outletId = _uiState.value.selectedOutletId,
                )
            ) {
                is RepositoryResult.Success -> applyProducts(result.data.data.filter(ProductStock::isActive))
                is RepositoryResult.Error -> setLoadError(result.message)
                is RepositoryResult.Exception -> setLoadError("Koneksi bermasalah. Produk gagal dimuat.")
            }
        }
    }

    fun loadSuppliers() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSuppliers = true, errorMessage = null) }
            when (val result = purchasingRepository.getSuppliers(page = 1, limit = INCOMING_GOODS_SUPPLIER_LIMIT)) {
                is RepositoryResult.Success -> applySuppliers(result.data.data.filter(Supplier::isActive))
                is RepositoryResult.Error -> setSupplierError(result.message)
                is RepositoryResult.Exception -> setSupplierError("Koneksi bermasalah. Supplier gagal dimuat.")
            }
        }
    }

    fun onProductSearchChanged(query: String) {
        _uiState.update { it.copy(productSearchQuery = query, currentPage = 1) }
        productSearchJob?.cancel()
        productSearchJob = viewModelScope.launch {
            delay(350)
            loadProducts()
        }
    }

    fun onCategoryFilterChanged(categoryName: String?) {
        _uiState.update { it.copy(categoryFilter = categoryName, currentPage = 1) }
    }

    fun onApplyFilters(
        categoryName: String?,
        stockStatus: IncomingStockStatusFilter,
        sortOrder: IncomingProductSortOrder
    ) {
        _uiState.update {
            it.copy(
                categoryFilter = categoryName,
                stockStatusFilter = stockStatus,
                sortOrder = sortOrder,
                currentPage = 1
            )
        }
    }

    fun onResetFilters() {
        _uiState.update {
            it.copy(
                categoryFilter = null,
                stockStatusFilter = IncomingStockStatusFilter.ALL,
                sortOrder = IncomingProductSortOrder.NEWEST,
                currentPage = 1
            )
        }
    }

    fun nextPage() {
        _uiState.update { state ->
            state.copy(currentPage = (state.tablePage + 1).coerceAtMost(state.totalTablePages))
        }
    }

    fun previousPage() {
        _uiState.update { state ->
            state.copy(currentPage = (state.tablePage - 1).coerceAtLeast(1))
        }
    }

    fun selectProduct(product: ProductStock) {
        _uiState.update { state ->
            val nextState = state.copy(
                selectedProduct = product,
                selectedUnitId = product.baseUnitId,
                buyPriceInput = state.buyPriceInput.ifBlank { product.priceBuy.toIdrDecimalInputText() },
                errorMessage = null,
                message = null
            )
            nextState.withSyncedCashPayment()
        }
    }

    fun selectSupplier(supplier: Supplier) {
        _uiState.update { it.copy(selectedSupplier = supplier, errorMessage = null, message = null) }
    }

    fun onSupplierCreatedExternally(supplier: Supplier) {
        _uiState.update { state ->
            state.copy(
                suppliers = (listOf(supplier) + state.suppliers).distinctBy(Supplier::id),
                selectedSupplier = supplier,
                dueDaysInput = supplier.paymentTermDays.toString(),
                errorMessage = null,
                message = null
            )
        }
        loadSuppliers()
    }

    fun onSupplierNameChanged(value: String) {
        _uiState.update { it.copy(newSupplierNameInput = value) }
    }

    fun createSupplier() {
        val name = _uiState.value.newSupplierNameInput.trim()
        if (name.isBlank()) return setActionError("Nama supplier wajib diisi.")
        if (_uiState.value.isSavingSupplier) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingSupplier = true, errorMessage = null, message = null) }
            when (val result = purchasingRepository.createSupplier(name = name, paymentTermDays = DEFAULT_DUE_DAYS)) {
                is RepositoryResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            suppliers = (state.suppliers + result.data).distinctBy(Supplier::id),
                            selectedSupplier = result.data,
                            newSupplierNameInput = "",
                            isSavingSupplier = false,
                            message = "Supplier ${result.data.name} berhasil ditambahkan."
                        )
                    }
                }
                is RepositoryResult.Error -> setActionError(result.message)
                is RepositoryResult.Exception -> setActionError("Supplier gagal disimpan karena koneksi bermasalah.")
            }
        }
    }

    fun onInvoiceChanged(value: String) {
        _uiState.update { it.copy(invoiceNoInput = value) }
    }

    fun generateInvoiceNumber() {
        _uiState.update {
            it.copy(
                invoiceNoInput = documentNumberGenerator.generate(DocumentNumberType.IncomingGoods),
                errorMessage = null,
                message = null
            )
        }
    }

    fun onQuantityChanged(value: String) {
        _uiState.update { it.copy(quantityInput = value.filter(Char::isDigit)).withSyncedCashPayment() }
    }

    fun onBuyPriceChanged(value: String) {
        _uiState.update { it.copy(buyPriceInput = sanitizeIdrDecimalInput(value)).withSyncedCashPayment() }
    }

    fun onAmountPaidChanged(value: String) {
        _uiState.update { it.copy(amountPaidInput = sanitizeWholeRupiahInput(value)) }
    }

    fun onDueDaysChanged(value: String) {
        _uiState.update { it.copy(dueDaysInput = value.filter(Char::isDigit)) }
    }

    fun onNotesChanged(value: String) {
        _uiState.update { it.copy(notesInput = value) }
    }

    fun onPaymentMethodChanged(method: IncomingPaymentMethod) {
        _uiState.update { state ->
            val amountPaid = when (method) {
                IncomingPaymentMethod.CASH,
                IncomingPaymentMethod.TRANSFER,
                IncomingPaymentMethod.QRIS -> state.total?.toWholeRupiahInputText().orEmpty()
                IncomingPaymentMethod.DEBT -> BigDecimal.ZERO.toWholeRupiahInputText()
                IncomingPaymentMethod.DOWN_PAYMENT -> state.amountPaidInput
            }
            state.copy(paymentMethod = method, amountPaidInput = amountPaid)
        }
    }

    fun submitIncomingGoods() {
        val state = _uiState.value
        val product = state.selectedProduct ?: return setActionError("Pilih produk yang akan direstok.")
        val supplier = state.selectedSupplier ?: return setActionError("Pilih supplier terlebih dahulu.")
        val quantity = state.quantity?.setScale(0, java.math.RoundingMode.HALF_UP)
            ?: return setActionError("Jumlah masuk wajib diisi dengan bilangan bulat valid.")
        val buyPrice = state.buyPrice ?: return setActionError("Harga beli wajib diisi dengan angka valid.")
        val total = state.total ?: return setActionError("Total pembelian tidak valid.")
        val amountPaid = state.effectiveAmountPaid ?: return setActionError("Jumlah bayar tidak valid.")
        val dueDays = state.dueDays ?: return setActionError("Termin bayar wajib berupa angka.")

        if (quantity <= BigDecimal.ZERO) return setActionError("Jumlah masuk harus lebih dari nol.")
        if (buyPrice <= BigDecimal.ZERO) return setActionError("Harga beli harus lebih dari nol.")
        if (amountPaid < BigDecimal.ZERO) return setActionError("Jumlah bayar tidak boleh negatif.")
        if (amountPaid > total) return setActionError("Jumlah bayar tidak boleh melebihi total pembelian.")
        if (state.paymentMethod == IncomingPaymentMethod.DOWN_PAYMENT && amountPaid <= BigDecimal.ZERO) {
            return setActionError("Nominal DP harus lebih dari nol.")
        }
        if (state.isSubmitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }
            val command = buildPurchaseCommand(
                supplierId = supplier.id,
                productId = product.productId,
                quantity = quantity,
                buyPrice = buyPrice,
                invoiceNo = state.invoiceNoInput,
                paymentMethod = state.paymentMethod,
                amountPaid = amountPaid,
                dueDays = dueDays,
                notes = state.notesInput
            ) ?: run {
                setActionError(UserFacingErrorMapper.message())
                return@launch
            }

            when (val result = purchasingRepository.createPurchase(command)) {
                is RepositoryResult.Success -> {
                    purchaseIdempotency.onSuccessAndPersist()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            quantityInput = "",
                            notesInput = "",
                            invoiceNoInput = "",
                            message = "Barang masuk berhasil dicatat untuk ${result.data.supplierName}."
                        )
                    }
                    loadProducts()
                }
                is RepositoryResult.Error -> {
                    purchaseIdempotency.onErrorAndPersist(result.code, result.message)
                    setActionError(result.message)
                }
                is RepositoryResult.Exception -> {
                    purchaseIdempotency.onExceptionAndPersist()
                    setActionError("Barang masuk gagal dicatat karena koneksi bermasalah.")
                }
            }
        }
    }

    fun submitOwnerIncomingGoods(
        invoiceNo: String?,
        paymentMethod: IncomingPaymentMethod,
        amountPaid: BigDecimal,
        dueDays: Int,
        notes: String?,
        onSuccess: () -> Unit
    ) {
        submitOwnerIncomingGoods(
            invoiceNo = invoiceNo,
            paymentMethod = paymentMethod,
            amountPaid = amountPaid,
            dueDays = dueDays,
            notes = notes,
            onSuccessWithNumber = { onSuccess() },
        )
    }

    fun submitOwnerIncomingGoods(
        invoiceNo: String?,
        paymentMethod: IncomingPaymentMethod,
        amountPaid: BigDecimal,
        dueDays: Int,
        notes: String?,
        onSuccessWithNumber: (String?) -> Unit,
    ) {
        val state = _uiState.value
        val supplier = state.selectedSupplier ?: return setActionError("Pilih supplier terlebih dahulu.")
        val items = collectSubmissionItems(state) ?: return
        val total = state.total ?: return setActionError("Total pembelian tidak valid.")

        if (amountPaid < BigDecimal.ZERO) return setActionError("Jumlah dibayar tidak boleh negatif.")
        if (amountPaid > total) return setActionError("Tidak boleh melebihi total pembelian.")
        if (state.isSubmitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, message = null) }
            val command = buildPurchaseCommand(
                supplierId = supplier.id,
                outletId = state.selectedOutletId,
                items = items,
                invoiceNo = invoiceNo,
                paymentMethod = paymentMethod,
                amountPaid = amountPaid,
                dueDays = dueDays,
                notes = notes,
            ) ?: run {
                setActionError(UserFacingErrorMapper.message())
                return@launch
            }

            when (val result = purchasingRepository.createPurchase(command)) {
                is RepositoryResult.Success -> {
                    purchaseIdempotency.onSuccessAndPersist()
                    _uiState.update { it.copy(isSubmitting = false, draftItems = emptyList(), errorMessage = null, message = null) }
                    onSuccessWithNumber(result.data.purchaseNumber.takeIf(String::isNotBlank))
                }
                is RepositoryResult.Error -> {
                    purchaseIdempotency.onErrorAndPersist(result.code, result.message)
                    setActionError(result.message)
                }
                is RepositoryResult.Exception -> {
                    purchaseIdempotency.onExceptionAndPersist()
                    setActionError("Barang masuk gagal dicatat karena koneksi bermasalah.")
                }
            }
        }
    }

    private fun collectSubmissionItems(state: IncomingGoodsUiState): List<PurchaseItemCommand>? {
        val list = state.draftItems.map {
            PurchaseItemCommand(productId = it.productId, qty = it.qty, price = it.unitCost, unitId = it.unitId)
        }.toMutableList()
        val product = state.selectedProduct
        val qty = state.quantity
        val price = state.buyPrice
        val hasActive = product != null && qty != null && qty > BigDecimal.ZERO && price != null && price > BigDecimal.ZERO
        if (hasActive && product != null && qty != null && price != null) {
            list += PurchaseItemCommand(
                productId = product.productId,
                qty = qty,
                price = price,
                unitId = state.selectedUnitId ?: product.baseUnitId,
            )
        }
        if (list.isEmpty()) {
            setActionError("Isi jumlah masuk dan harga beli minimal 1 produk.")
            return null
        }
        return list
    }

    private suspend fun buildPurchaseCommand(
        supplierId: String,
        outletId: String?,
        items: List<PurchaseItemCommand>,
        invoiceNo: String?,
        paymentMethod: IncomingPaymentMethod,
        amountPaid: BigDecimal,
        dueDays: Int,
        notes: String?,
    ): CreatePurchaseCommand? {
        restoreJob.join()
        val normalizedInvoiceNo = invoiceNo?.trim()?.takeIf(String::isNotBlank)
        val normalizedNotes = notes?.trim()?.takeIf(String::isNotBlank)
        val intent = PurchaseSubmissionIntent(
            supplierId = supplierId,
            outletId = outletId,
            invoiceNo = normalizedInvoiceNo,
            paymentMethod = paymentMethod.apiValue.uppercase(),
            normalizedAmountPaid = amountPaid.toNormalizedIdempotencyNumber(),
            notes = normalizedNotes,
            dueDays = dueDays,
            items = items.map {
                PurchaseItemIntent(
                    productId = it.productId,
                    unitId = it.unitId,
                    normalizedQty = it.qty.toNormalizedIdempotencyNumber(),
                    normalizedPrice = it.price.toNormalizedIdempotencyNumber(),
                )
            },
        )
        val idempotencyKey = purchaseIdempotency.resolveKeyForSubmission(intent) ?: return null
        return CreatePurchaseCommand(
            supplierId = supplierId,
            invoiceNo = normalizedInvoiceNo,
            paymentMethod = paymentMethod.apiValue,
            amountPaid = amountPaid,
            notes = normalizedNotes,
            dueDays = dueDays,
            items = items,
            idempotencyKey = idempotencyKey,
            outletId = outletId,
        )
    }

    private suspend fun buildPurchaseCommand(
        supplierId: String,
        productId: String,
        quantity: BigDecimal,
        buyPrice: BigDecimal,
        invoiceNo: String?,
        paymentMethod: IncomingPaymentMethod,
        amountPaid: BigDecimal,
        dueDays: Int,
        notes: String?
    ): CreatePurchaseCommand? = buildPurchaseCommand(
        supplierId = supplierId,
        outletId = _uiState.value.selectedOutletId,
        items = listOf(
            PurchaseItemCommand(
                productId = productId,
                qty = quantity,
                price = buyPrice,
                unitId = _uiState.value.selectedUnitId ?: _uiState.value.selectedProduct?.baseUnitId,
            )
        ),
        invoiceNo = invoiceNo,
        paymentMethod = paymentMethod,
        amountPaid = amountPaid,
        dueDays = dueDays,
        notes = notes,
    )

    fun clearMessage() {
        _uiState.update { it.copy(errorMessage = null, message = null) }
    }

    private fun applyProducts(products: List<ProductStock>) {
        _uiState.update { state ->
            val selectedProduct = resolveSelectedProduct(state, products)
            val categoryFilter = state.categoryFilter
                ?.takeIf { filter -> products.any { it.categoryName == filter } }
            state.copy(
                products = products,
                selectedProduct = selectedProduct,
                selectedUnitId = state.selectedUnitId ?: selectedProduct?.baseUnitId,
                categoryFilter = categoryFilter,
                currentPage = state.currentPage.coerceAtLeast(1),
                buyPriceInput = state.buyPriceInput.ifBlank { selectedProduct?.priceBuy?.toIdrDecimalInputText().orEmpty() },
                isLoadingProducts = false,
                errorMessage = null
            )
        }
        initialSelectionApplied = true
    }

    private fun resolveSelectedProduct(
        state: IncomingGoodsUiState,
        products: List<ProductStock>
    ): ProductStock? {
        val current = state.selectedProduct
            ?.let { selected -> products.firstOrNull { it.productId == selected.productId } }
        if (current != null) return current

        val initial = if (!initialSelectionApplied) {
            initialProductId?.let { id -> products.firstOrNull { it.productId == id } }
        } else {
            null
        }

        return initial ?: products.firstOrNull().takeIf { autoSelectFirst }
    }

    private fun applySuppliers(suppliers: List<Supplier>) {
        _uiState.update { state ->
            val selected = state.selectedSupplier
                ?.let { current -> suppliers.firstOrNull { it.id == current.id } }
                ?: suppliers.firstOrNull()

            state.copy(
                suppliers = suppliers,
                selectedSupplier = selected,
                isLoadingSuppliers = false,
                errorMessage = null
            )
        }
    }

    private fun setLoadError(message: String) {
        _uiState.update { it.copy(isLoadingProducts = false, errorMessage = message) }
    }

    private fun setSupplierError(message: String) {
        _uiState.update { it.copy(isLoadingSuppliers = false, errorMessage = message) }
    }

    private fun setActionError(message: String) {
        _uiState.update { it.copy(isSubmitting = false, isSavingSupplier = false, errorMessage = message) }
    }

    companion object {
        fun factory(
            inventoryRepository: InventoryRepository,
            purchasingRepository: PurchasingRepository,
            documentNumberGenerator: DocumentNumberGenerator,
            initialProductId: String? = null,
            autoSelectFirst: Boolean = true,
            pendingSubmissionStore: PendingSubmissionStore? = null
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                IncomingGoodsViewModel(
                    inventoryRepository = inventoryRepository,
                    purchasingRepository = purchasingRepository,
                    documentNumberGenerator = documentNumberGenerator,
                    initialProductId = initialProductId,
                    autoSelectFirst = autoSelectFirst,
                    pendingSubmissionStore = pendingSubmissionStore
                )
            }
        }
    }
}
