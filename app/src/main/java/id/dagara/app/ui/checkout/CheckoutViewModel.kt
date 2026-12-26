package id.dagara.app.ui.checkout

import androidx.compose.ui.semantics.error
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.customer.CustomerCreditReader
import id.dagara.app.data.local.database.AtomicLocalWrite
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.database.CheckoutDraftStore
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.mapper.displaySessionNumber
import id.dagara.app.data.local.mapper.hasUnsyncedLocalChanges
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.CheckoutV1Errors
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.OfflineSyncScheduler
import id.dagara.app.data.sync.SyncNowScheduleResult
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.sync.isEffectivelyOffline
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.NewCustomerResult
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.ui.auth.QuickPinLockController
import id.dagara.app.ui.checkout.controller.CartController
import id.dagara.app.ui.checkout.controller.CatalogController
import id.dagara.app.ui.checkout.controller.CustomerCreditController
import id.dagara.app.ui.checkout.controller.CustomerSelectionController
import id.dagara.app.ui.checkout.controller.DeliveryController
import id.dagara.app.ui.checkout.controller.DiscountApprovalController
import id.dagara.app.ui.checkout.controller.HeldCartController
import id.dagara.app.ui.checkout.controller.PaymentController
import id.dagara.app.ui.checkout.controller.QuotationController
import id.dagara.app.ui.checkout.submit.CheckoutAftermath
import id.dagara.app.ui.checkout.submit.CheckoutConnection
import id.dagara.app.ui.checkout.submit.CheckoutSubmitter
import id.dagara.app.ui.checkout.submit.OfflineCheckoutSubmitter
import id.dagara.app.ui.checkout.submit.OnlineCheckoutSubmitter
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CheckoutEvent {
    data object OpenPayment : CheckoutEvent
}

class CheckoutViewModel(
    private val checkoutRepository: CheckoutRepository,
    private val inventoryRepository: InventoryRepository,
    private val customerRepository: CustomerRepository,
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val cashSessionLocalDataSource: CashSessionLocalDataSource? = null,
    private val localCheckoutLookupService: LocalCheckoutLookupService? = null,
    private val localCheckoutService: LocalCheckoutService? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val offlineSyncScheduler: OfflineSyncScheduler? = null,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val storeSettingsRepository: StoreSettingsRepository? = null,
    private val quotationRepository: id.dagara.app.data.repository.QuotationRepository? = null,
    private val actorRole: String = "KASIR",
    private val pinUnlockService: PinUnlockService? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val lockoutTickIntervalMillis: Long = 1_000L,
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val checkoutDraftStore: CheckoutDraftStore? = null,
    private val productLocalDataSource: ProductLocalDataSource? = null,
    private val customerLocalDataSource: CustomerLocalDataSource? = null,
    private val cartDraftSaveDebounceMs: Long = CheckoutCartDraftCoordinator.DEFAULT_DEBOUNCE_MILLIS,
    private val localCashSessionService: LocalCashSessionService? = null,
    private val cashierUserId: String? = null,
    private val cashierNameFallback: String? = null,
    private val sessionManager: SessionManager? = null,
    private val logoutFlushDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
    /** Daftar produk dari data di HP; tanpa ini daftar dibaca langsung dari server. */
    private val posCatalog: PosCatalogRepository? = null,
    private val customerCreditReader: CustomerCreditReader? = null,
    private val atomicLocalWrite: AtomicLocalWrite = AtomicLocalWrite { it() },
    /** Zona waktu usaha: hari ini, dan karenanya jatuh tempo, mengikuti toko walau zona HP berbeda. */
    private val businessZone: () -> ZoneId = { ReceiptNumberFormatter.WIB_ZONE },
    /** Penjualan sudah pasti tersimpan. [isActive]: pesanan di keranjang, bukan yang diparkir. */
    private val onSaleCompleted: (sale: CompletedSale, isActive: Boolean) -> Unit = { _, _ -> },
    /** Mengirim pelanggan yang dibuat saat offline sebelum dipakai membayar online. */
    private val sendNewCustomer: (suspend (customerLocalId: Long) -> NewCustomerResult)? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        CheckoutUiState(
            canOpenCashSession = AppAccessPolicy.canOpenCashSession(actorRole),
            isCashSessionLoading = true,
            isProductLoading = true,
            businessToday = businessToday(),
        )
    )
    val uiState: StateFlow<CheckoutUiState> = _uiState.asStateFlow()

    private val _checkoutEvents = MutableSharedFlow<CheckoutEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val checkoutEvents: SharedFlow<CheckoutEvent> = _checkoutEvents.asSharedFlow()
    val errorEvent: Flow<UiText?> = uiState
        .map { state -> state.errorEvent }
        .distinctUntilChanged()
    private val catalog =
        CatalogController(_uiState, viewModelScope, inventoryRepository, posCatalog, elapsedRealtimeMillis, ::fitRestoredCartToStock)
    private val barcodeLookup = BarcodeProductLookup(findLocal = { code, twin -> posCatalog?.findBySku(code, twin) }) { page, limit, search ->
        inventoryRepository.getProductStocks(page = page, limit = limit, search = search)
    }

    /** Naik setiap kali isi keranjang diganti seluruhnya, supaya jawaban pindaian lama tidak masuk ke keranjang baru. */
    private var cartGeneration = 0

    /** Pesanan yang dibuka lagi bersama aplikasi; jumlahnya dicocokkan sekali dengan stok yang baru disegarkan. */
    private var reopenedOrderId: String? = null
    private var scanCount = 0
    private val customerSelection = CustomerSelectionController(
        uiState = _uiState,
        scope = viewModelScope,
        customerRepository = customerRepository,
        allowChange = ::allowCheckoutIntentMutation,
        setError = ::setError,
    )
    private val quickPinLockController = QuickPinLockController(
        scope = viewModelScope,
        pinUnlockService = pinUnlockService,
        clockMillis = clockMillis,
        elapsedRealtimeMillis = elapsedRealtimeMillis,
        lockoutTickIntervalMillis = lockoutTickIntervalMillis,
        onStateChanged = { lockState ->
            _uiState.update {
                it.copy(
                    isScreenLocked = lockState.isScreenLocked,
                    lockPinInput = lockState.pinInput,
                    lockPinError = lockState.errorMessage,
                    isUnlockingScreen = lockState.isUnlocking,
                    lockScreenLockedUntilEpochMillis = lockState.lockedUntilEpochMillis,
                    lockScreenRemainingSeconds = lockState.remainingLockSeconds,
                )
            }
        },
    )
    private val connection = CheckoutConnection(offlineStatusRepository)
    private val cartProductTracker = CartProductTracker(_uiState, productLocalDataSource, clockMillis)
    private val uncertainOrders = CheckoutUncertainOrders(pendingSubmissionStore, clockMillis)
    private val customerCredit = CustomerCreditController(_uiState, viewModelScope, customerCreditReader, customerRepository)
    private val cartDraftCoordinator: CheckoutCartDraftCoordinator? = checkoutDraftStore?.let { store ->
        CheckoutCartDraftCoordinator(
            store = store,
            restorer = CheckoutCartDraftRestorer(
                productLocalDataSource = productLocalDataSource,
                customerLocalDataSource = customerLocalDataSource,
                inventoryRepository = inventoryRepository,
                customerRepository = customerRepository,
            ),
            debounceMillis = cartDraftSaveDebounceMs,
        )
    }
    private val completedSales = CompletedSaleStore(pendingSubmissionStore, clockMillis)
    private val orderClosing = OrderClosing(_uiState, cartDraftCoordinator, uncertainOrders, completedSales)
    private var pendingSubmissionRestoreJob: Job? = null
    private val heldCarts = HeldCartController(
        uiState = _uiState,
        scope = viewModelScope,
        isUncertain = { it in uncertainOrders },
        onCartReplaced = { cartGeneration++ },
        saveDraft = ::saveDraftNow,
        awaitRestored = { pendingSubmissionRestoreJob?.join() },
        setError = ::setError,
    )
    private val delivery = DeliveryController(_uiState, ::allowCheckoutIntentMutation)
    private val payment = PaymentController(_uiState, ::allowCheckoutIntentMutation, ::businessToday, customerCredit::refresh)
    private val cart = CartController(
        uiState = _uiState,
        productTracker = cartProductTracker,
        onCartReplaced = { cartGeneration++ },
        allowChange = ::allowCheckoutIntentMutation,
        setError = ::setError,
    )
    private val quotations = QuotationController(
        uiState = _uiState,
        scope = viewModelScope,
        quotationRepository = quotationRepository,
        inventoryRepository = inventoryRepository,
        customerRepository = customerRepository,
        localLookup = localCheckoutLookupService,
        productTracker = cartProductTracker,
        clockMillis = clockMillis,
        onCartReplaced = { cartGeneration++ },
        allowChange = ::allowCheckoutIntentMutation,
        setError = ::setError,
    )
    private val approvals = DiscountApprovalController(
        uiState = _uiState,
        scope = viewModelScope,
        preview = { submitter.preview(it) },
        adoptSyncedCustomer = { onRefused, onUnreachable -> submitter.adoptSyncedCustomer(onRefused, onUnreachable) },
        clockMillis = clockMillis,
        allowChange = ::allowCheckoutIntentMutation,
        openPayment = { _checkoutEvents.tryEmit(CheckoutEvent.OpenPayment) },
        setItemNote = cart::setItemNote,
        setError = ::setError,
    )
    private val offlineSubmitter: OfflineCheckoutSubmitter = OfflineCheckoutSubmitter(
        uiState = _uiState,
        service = localCheckoutService,
        commandBuilder = CheckoutLocalCommandAssembler(localCheckoutLookupService, customerCreditReader),
        orderClosing = orderClosing,
        atomicLocalWrite = atomicLocalWrite,
        onActiveOrderClosed = ::forgetActiveOrder,
        onSold = { sale -> onSaleCompleted(sale, true) },
        requestSync = ::triggerAutoSyncAfterLocalSave,
    )
    private val onlineSubmitter: OnlineCheckoutSubmitter = OnlineCheckoutSubmitter(
        uiState = _uiState,
        checkoutRepository = checkoutRepository,
        cashReconciliationRepository = cashReconciliationRepository,
        uncertainOrders = uncertainOrders,
        drafts = cartDraftCoordinator,
        orderClosing = orderClosing,
        receipts = terminalReceiptSequenceManager,
        offline = offlineSubmitter,
        connection = connection,
        products = productLocalDataSource,
        customers = customerLocalDataSource,
        atomicLocalWrite = atomicLocalWrite,
        clockMillis = clockMillis,
        businessToday = ::businessToday,
        cashierUserId = ::resolveCashierUserId,
        aftermath = object : CheckoutAftermath {
            override fun onActiveOrderClosed() = forgetActiveOrder()
            override fun onSold(order: UncertainOrder, sale: CompletedSale, isActive: Boolean) {
                onSaleCompleted(sale, isActive)
                refreshAfterSale(order, sale)
            }
            override fun onRefused(code: String) = refreshAfterRefusal(code)
        },
    )
    private val submitter: CheckoutSubmitter = CheckoutSubmitter(
        uiState = _uiState,
        scope = viewModelScope,
        checkoutRepository = checkoutRepository,
        uncertainOrders = uncertainOrders,
        online = onlineSubmitter,
        offline = offlineSubmitter,
        connection = connection,
        receipts = terminalReceiptSequenceManager,
        localLookup = localCheckoutLookupService,
        posCatalog = posCatalog,
        clockMillis = clockMillis,
        awaitRestored = { pendingSubmissionRestoreJob?.join() },
        requestApproval = approvals::requestFor,
        onRefused = ::refreshAfterRefusal,
        sendNewCustomer = sendNewCustomer,
    )
    private var cashSessionLoadJob: Job? = null
    private var hasCompletedInitialCashSessionLoad = false
    private var hasAmbiguousOpenCashSession = false
    private var beforeSessionClearedListener: (() -> Unit)? = null

    init {
        sessionManager?.let { manager ->
            val listener = {
                val outgoingOwner = manager.resolveOwnerUserId()
                    ?: cashierUserId?.trim()?.takeIf(String::isNotBlank)
                cartDraftCoordinator?.stopForLogout()
                CoroutineScope(SupervisorJob() + logoutFlushDispatcher).launch {
                    if (outgoingOwner == null) return@launch
                    val saveUncertain: suspend () -> Unit = { uncertainOrders.saveForOwner(outgoingOwner) }
                    cartDraftCoordinator?.flushForOwner(outgoingOwner, { _uiState.value }, saveUncertain) ?: saveUncertain()
                }
                Unit
            }
            manager.addBeforeSessionClearedListener(listener)
            beforeSessionClearedListener = listener
        }
        pendingSubmissionRestoreJob = viewModelScope.launch {
            restorePersistedCheckoutState()
        }
        observeOfflineStatus()
        cartProductTracker.startObserving(viewModelScope)
        customerCredit.start()
        loadStoreConfig()
        loadCashSession()
        syncTerminalStateBestEffort()
        catalog.open()
        loadCustomers()
    }

    private suspend fun restorePersistedCheckoutState() {
        val latestProducts = restoreCartDraftIfAvailable()
        completedSales.load()?.let { last -> _uiState.update { if (it.completedSale == null) it.copy(completedSale = last) else it } }
        restoreUncertainOrders()
        _uiState.update { it.withLatestPrices(latestProducts, storeDate(clockMillis())).withParkedTotalsRefreshed() }
        reopenedOrderId = _uiState.value.activeOrderId.takeIf(String::isNotEmpty)
        cartDraftCoordinator?.startObserving(viewModelScope, _uiState)
    }

    private suspend fun restoreCartDraftIfAvailable(): Map<String, CartProduct> {
        val coordinator = cartDraftCoordinator ?: return emptyMap()
        val restored = coordinator.restore() ?: return emptyMap()
        _uiState.update { state ->
            val userModifiedActive = state.cartItems.isNotEmpty() ||
                state.selectedCustomer != null ||
                state.transactionDiscount != null ||
                state.isDeliveryEnabled ||
                !state.activeQuotationId.isNullOrBlank()
            val mergedHeldCarts = if (state.heldCarts.isEmpty()) restored.heldCarts else state.heldCarts
            if (userModifiedActive) {
                state.copy(heldCarts = mergedHeldCarts)
            } else {
                state.copy(
                    activeOrderId = restored.activeOrderId,
                    heldCarts = mergedHeldCarts,
                    selectedCustomer = restored.selectedCustomer,
                    customerSearchQuery = restored.customerSearchQuery,
                    selectedPaymentMethod = restored.selectedPaymentMethod,
                    isDeliveryEnabled = restored.isDeliveryEnabled,
                    deliveryFee = restored.deliveryFee,
                    deliveryFeeInput = restored.deliveryFeeInput,
                    deliveryAddress = restored.deliveryAddress,
                    deliveryCourier = restored.deliveryCourier,
                    deliveryFleet = restored.deliveryFleet,
                    deliveryRecipientPhone = restored.deliveryRecipientPhone,
                    deliveryVehiclePlate = restored.deliveryVehiclePlate,
                    deliverySpecialInstructions = restored.deliverySpecialInstructions,
                    activeQuotationId = restored.activeQuotationId,
                    activeQuotationNumber = restored.activeQuotationNumber,
                ).recalculateCheckoutState(
                    items = restored.activeItems,
                    discount = restored.transactionDiscount,
                ).withStoreQris(state.storeQris)
            }
        }
        // Keranjang dari versi sebelumnya belum beridentitas; identitas barunya langsung disimpan.
        if (_uiState.value.activeOrderId != restored.activeOrderId) coordinator.flushNow { _uiState.value }
        return restored.latestProducts
    }

    /** Hanya pada penyegaran pertama; sesudah itu stok yang turun cukup ditandai di kartu barangnya. */
    private suspend fun fitRestoredCartToStock(isSynced: Boolean) {
        pendingSubmissionRestoreJob?.join()
        val orderId = reopenedOrderId ?: return
        reopenedOrderId = null
        if (!isSynced || orderId != _uiState.value.activeOrderId) return
        cartProductTracker.reload()
        _uiState.update { it.withQuantitiesFittedToStock() }
    }

    /** Keranjang beridentitas disimpan dulu, baru catatan bentuk lama dipindah, supaya keduanya selalu bisa dicocokkan. */
    private suspend fun restoreUncertainOrders() {
        val restored = uncertainOrders.load().map { it.copy(orderId = it.orderIdIn(_uiState.value)) }
        if (uncertainOrders.unreadableCount > 0) setError(UiText.DynamicString(UNREADABLE_ORDER_MESSAGE))
        if (restored.isEmpty()) return
        _uiState.update { it.withUncertainOrders(restored) }
        cartDraftCoordinator?.flushNow { _uiState.value }
        uncertainOrders.adopt(restored)
        restored.forEach { offlineSubmitter.closeIfSold(it) }
    }

    fun loadStoreConfig() {
        viewModelScope.launch {
            localAppSettingsDataSource?.let { ds ->
                val limitPct = runCatching { ds.getReceiptIdentityExtras().cashierDiscountLimitPct }.getOrNull()
                runCatching { ds.getCachedStoreConfig() }.getOrNull()?.let { cached ->
                    _uiState.update { state ->
                        state.copy(
                            cashierDiscountLimitPct = limitPct ?: state.cashierDiscountLimitPct,
                            storeName = cached.storeName,
                            storeNpwp = cached.storeNpwp,
                            taxEnabled = cached.taxEnabled,
                            taxMode = cached.taxMode,
                            taxRate = cached.taxRate,
                            taxLabel = cached.taxLabel,
                            cashRoundingUnit = cached.cashRoundingUnit,
                            cashRoundingRule = cached.cashRoundingRule,
                        ).withStoreSettingsApplied()
                    }
                }
            }
            val settingsRepo = storeSettingsRepository ?: return@launch
            when (val result = settingsRepo.getStoreSettings()) {
                is RepositoryResult.Success -> {
                    val settings = result.data
                    runCatching { localAppSettingsDataSource?.setCachedStoreConfig(settings) }
                    _uiState.update { state ->
                        state.copy(
                            cashierDiscountLimitPct = settings.cashierDiscountLimitPercent,
                            storeName = settings.storeName.trim(),
                            storeNpwp = settings.storeNpwp,
                            taxEnabled = settings.taxEnabled,
                            taxMode = settings.taxMode,
                            taxRate = settings.taxRate,
                            taxLabel = settings.taxLabel,
                            cashRoundingUnit = settings.cashRoundingUnit,
                            cashRoundingRule = settings.cashRoundingRule,
                        ).withStoreSettingsApplied()
                    }
                }
                else -> Unit
            }
        }
    }

    private fun observeOfflineStatus() {
        val repository = offlineStatusRepository ?: return
        viewModelScope.launch {
            repository.status.collect { status ->
                connection.onStatusChanged(status)
                val offline = status.isEffectivelyOffline()
                if (_uiState.value.isOfflineMode != offline) {
                    _uiState.update { it.copy(isOfflineMode = offline) }
                    if (!offline) catalog.refreshIfDue()
                }
            }
        }
    }

    private fun businessToday(): LocalDate = ReceiptNumberFormatter.dateWibFromMillis(clockMillis(), businessZone())

    fun refreshCashSessionOnResume() {
        _uiState.update { it.copy(businessToday = businessToday()) }
        syncTerminalStateBestEffort()
        if (!hasCompletedInitialCashSessionLoad) return
        if (cashSessionLoadJob?.isActive == true) return
        loadCashSessionInternal(showLoading = false)
    }

    private fun syncTerminalStateBestEffort() {
        val manager = terminalReceiptSequenceManager ?: return
        viewModelScope.launch {
            if (!connection.isOffline()) {
                runSuspendCatching { manager.syncFromServer() }
            }
        }
    }

    fun loadCashSession() {
        loadCashSessionInternal(showLoading = true)
    }

    private fun loadCashSessionInternal(showLoading: Boolean) {
        cashSessionLoadJob?.cancel()
        cashSessionLoadJob = viewModelScope.launch {
            try {
                clearSessionIfClosedLocally()
                if (showLoading) {
                    _uiState.update { state ->
                        state.copy(isCashSessionLoading = true, cashSessionError = null)
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(cashSessionError = null)
                    }
                }

                if (connection.isOffline()) {
                    if (!restoreLocalOpenCashSessionIfAvailable()) {
                        _uiState.update { state ->
                            state.copy(
                                activeCashSession = null,
                                hasActiveCashSession = false,
                                isCashSessionLoading = false,
                                cashSessionError = null
                            )
                        }
                    }
                    return@launch
                }

                when (val result = cashReconciliationRepository.getActiveSession()) {
                    is RepositoryResult.Success -> {
                        hasAmbiguousOpenCashSession = false
                        val remoteSession = result.data
                        val activeCashSession = if (remoteSession == null) {
                            reconcileNoActiveRemoteSessionSafely()
                            null
                        } else {
                            remoteSession.toResolvedRemoteActiveCashSessionUi()
                        }
                        _uiState.update { state ->
                            state.copy(
                                activeCashSession = activeCashSession,
                                hasActiveCashSession = activeCashSession != null,
                                isCashSessionLoading = false,
                                cashSessionError = null
                            )
                        }
                    }
                    is RepositoryResult.Error -> {
                        val serverUnavailable = ServerUnavailabilityClassifier.isServerUnavailable(result)
                        if (serverUnavailable) {
                            connection.markServerUnreachable()
                        }
                        if (!serverUnavailable || !restoreLocalOpenCashSessionIfAvailable()) {
                            _uiState.update { state ->
                                state.copy(
                                    activeCashSession = null,
                                    hasActiveCashSession = false,
                                    isCashSessionLoading = false,
                                    cashSessionError = UiText.DynamicString(result.message)
                                )
                            }
                        }
                    }
                    is RepositoryResult.Exception -> {
                        val serverUnavailable = ServerUnavailabilityClassifier.isServerUnavailable(result)
                        if (serverUnavailable) {
                            connection.markServerUnreachable()
                        }
                        if (!serverUnavailable || !restoreLocalOpenCashSessionIfAvailable()) {
                            _uiState.update { state ->
                                state.copy(
                                    activeCashSession = null,
                                    hasActiveCashSession = false,
                                    isCashSessionLoading = false,
                                    cashSessionError = UiText.DynamicString("Sesi kasir gagal dicek.")
                                )
                            }
                        }
                    }
                }
            } finally {
                hasCompletedInitialCashSessionLoad = true
            }
        }
    }

    private suspend fun clearSessionIfClosedLocally() {
        val currentActive = _uiState.value.activeCashSession ?: return
        val localDataSource = cashSessionLocalDataSource ?: return
        val serverId = currentActive.serverId.trim()
        val isLocalOnly = serverId.isBlank() || serverId.startsWith("LOCAL-", ignoreCase = true)
        val isClosed = if (!isLocalOnly) {
            val cached = runSuspendCatching {
                localDataSource.getCachedCashSessionByServerId(serverId)
            }.getOrNull()
            cached != null && !cached.status.equals("OPEN", ignoreCase = true)
        } else {
            val openLocal = runSuspendCatching {
                localDataSource.getLatestOpenSession(resolveCashierUserId())
            }.getOrNull()
            openLocal == null
        }
        if (isClosed) {
            _uiState.update { state ->
                state.copy(
                    activeCashSession = null,
                    hasActiveCashSession = false,
                    cashSessionError = null
                )
            }
        }
    }

    fun onStartingCashChanged(value: String) {
        hasAmbiguousOpenCashSession = false
        val sanitized = sanitizeWholeRupiahInput(value, MAX_CASH_INPUT_LENGTH)
        _uiState.update { state ->
            state.copy(startingCashInput = sanitized, cashSessionError = null)
        }
    }

    fun openCashSession() {
        if (!_uiState.value.canOpenCashSession) {
            _uiState.update { state ->
                state.copy(cashSessionError = UiText.DynamicString("Hanya kasir yang dapat membuka sesi kas."))
            }
            return
        }
        val startingCash = parseWholeRupiahInput(_uiState.value.startingCashInput)
        if (startingCash == null || startingCash < BigDecimal.ZERO) {
            _uiState.update { state ->
                state.copy(cashSessionError = UiText.DynamicString("Modal awal kas belum valid."))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(isOpeningCashSession = true, cashSessionError = null)
            }

            val wasAmbiguous = hasAmbiguousOpenCashSession
            if (connection.isOfflineForCash(forceProbe = wasAmbiguous)) {
                hasAmbiguousOpenCashSession = false
                openOrReuseLocalCashSession(startingCash, adoptRemoteIfActive = wasAmbiguous)
                return@launch
            }

            if (wasAmbiguous) {
                when (val activeCheck = cashReconciliationRepository.getActiveSession()) {
                    is RepositoryResult.Success -> {
                        val existingRemote = activeCheck.data
                        if (existingRemote != null && existingRemote.status.equals("OPEN", ignoreCase = true)) {
                            hasAmbiguousOpenCashSession = false
                            syncTerminalStateBestEffort()
                            val activeCashSession = existingRemote.toMirroredActiveCashSessionUi()
                            _uiState.update { state ->
                                state.copy(
                                    activeCashSession = activeCashSession,
                                    hasActiveCashSession = true,
                                    isOpeningCashSession = false,
                                    startingCashInput = "",
                                    cashSessionError = null,
                                    errorEvent = UiText.DynamicString("Sesi kasir berhasil dibuka.")
                                )
                            }
                            return@launch
                        }
                    }
                    is RepositoryResult.Error -> {
                        if (ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(activeCheck)) {
                            hasAmbiguousOpenCashSession = false
                            connection.markServerUnreachable()
                            openOrReuseLocalCashSession(startingCash, adoptRemoteIfActive = true)
                            return@launch
                        }
                        if (ServerUnavailabilityClassifier.isServerUnavailable(activeCheck)) {
                            connection.markServerUnreachable()
                        }
                    }
                    is RepositoryResult.Exception -> {
                        if (ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(activeCheck)) {
                            hasAmbiguousOpenCashSession = false
                            connection.markServerUnreachable()
                            openOrReuseLocalCashSession(startingCash, adoptRemoteIfActive = true)
                            return@launch
                        }
                        if (ServerUnavailabilityClassifier.isServerUnavailable(activeCheck)) {
                            connection.markServerUnreachable()
                        }
                    }
                }
            }

            when (val result = cashReconciliationRepository.openSession(startingCash)) {
                is RepositoryResult.Success -> {
                    hasAmbiguousOpenCashSession = false
                    syncTerminalStateBestEffort()
                    val activeCashSession = result.data.toMirroredActiveCashSessionUi()
                    _uiState.update { state ->
                        state.copy(
                            activeCashSession = activeCashSession,
                            hasActiveCashSession = true,
                            isOpeningCashSession = false,
                            startingCashInput = "",
                            cashSessionError = null,
                            errorEvent = UiText.DynamicString("Sesi kasir berhasil dibuka.")
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    if (ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(result)) {
                        hasAmbiguousOpenCashSession = false
                        connection.markServerUnreachable()
                        openOrReuseLocalCashSession(startingCash)
                    } else {
                        if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                            hasAmbiguousOpenCashSession = true
                            connection.markServerUnreachable()
                        }
                        _uiState.update { state ->
                            state.copy(
                                isOpeningCashSession = false,
                                cashSessionError = UiText.DynamicString(result.message)
                            )
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    if (ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(result)) {
                        hasAmbiguousOpenCashSession = false
                        connection.markServerUnreachable()
                        openOrReuseLocalCashSession(startingCash)
                    } else {
                        if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                            hasAmbiguousOpenCashSession = true
                            connection.markServerUnreachable()
                        }
                        _uiState.update { state ->
                            state.copy(
                                isOpeningCashSession = false,
                                cashSessionError = UiText.DynamicString("Koneksi bermasalah. Sesi kasir gagal dibuka.")
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun openOrReuseLocalCashSession(
        startingCash: BigDecimal,
        adoptRemoteIfActive: Boolean = false,
    ) {
        val resolvedCashierId = resolveCashierUserId()
        val existingOpenSession = findExistingOpenSessionForCashier(resolvedCashierId)
        if (existingOpenSession != null) {
            _uiState.update { state ->
                state.copy(
                    activeCashSession = existingOpenSession.toActiveCashSessionUi(),
                    hasActiveCashSession = true,
                    isOpeningCashSession = false,
                    startingCashInput = "",
                    cashSessionError = null,
                    errorEvent = UiText.DynamicString(
                        "Sesi kas aktif dari data lokal. Server tidak tersambung; transaksi akan disimpan lokal."
                    )
                )
            }
            return
        }

        val service = localCashSessionService
        if (service == null || resolvedCashierId == null) {
            _uiState.update { state ->
                state.copy(
                    isOpeningCashSession = false,
                    cashSessionError = UiText.DynamicString("Koneksi bermasalah. Sesi kasir gagal dibuka.")
                )
            }
            return
        }

        when (
            val result = service.openLocalSession(
                cashierUserId = resolvedCashierId,
                startingCash = startingCash,
                adoptRemoteIfActive = adoptRemoteIfActive,
            )
        ) {
            is LocalCashSessionResult.Success -> {
                triggerAutoSyncAfterLocalSave()
                _uiState.update { state ->
                    state.copy(
                        activeCashSession = result.session.toActiveCashSessionUi(),
                        hasActiveCashSession = true,
                        isOpeningCashSession = false,
                        startingCashInput = "",
                        cashSessionError = null,
                        errorEvent = UiText.DynamicString("Sesi kasir berhasil dibuka.")
                    )
                }
            }
            is LocalCashSessionResult.Failed -> {
                _uiState.update { state ->
                    state.copy(
                        isOpeningCashSession = false,
                        cashSessionError = UiText.DynamicString(result.message)
                    )
                }
            }
        }
    }

    private suspend fun triggerAutoSyncAfterLocalSave() {
        val scheduler = offlineSyncScheduler ?: return
        if (scheduler.scheduleSyncNowIfConnected(includeFailed = false) != SyncNowScheduleResult.ENQUEUED) {
            scheduler.scheduleIfEnabled()
        }
    }

    private fun resolveCashierUserId(): String? {
        return cashierUserId
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: _uiState.value.activeCashSession?.cashierUserId?.takeIf(String::isNotBlank)
    }

    private fun resolveCashierNameFallback(): String? {
        return cashierNameFallback
            ?.trim()
            ?.takeIf(String::isNotBlank)
    }

    private suspend fun findExistingOpenSessionForCashier(
        cashierId: String?,
    ): LocalCashSessionEntity? {
        val dataSource = cashSessionLocalDataSource ?: return null
        val effectiveCashierId = cashierId?.trim()?.takeIf(String::isNotBlank)
        val fallbackCashierId = resolveCashierNameFallback()
        return runSuspendCatching {
            if (effectiveCashierId == null) {
                dataSource.getLatestOpenSession(fallbackCashierId)
            } else {
                dataSource.getLatestOpenSession(effectiveCashierId)
                    ?: fallbackCashierId
                        ?.takeIf { it != effectiveCashierId }
                        ?.let { dataSource.getLatestOpenSession(it) }
            }
        }.getOrNull()
    }

    fun replaceProducts(products: List<Product>) {
        _uiState.update { state ->
            state.copy(products = products)
        }
    }

    fun refreshProducts() = catalog.refreshProducts()

    fun loadMoreProducts() = catalog.loadMoreProducts()

    fun refreshProductsIfDue() = catalog.refreshIfDue()

    fun selectCategory(categoryId: String?) = catalog.selectCategory(categoryId)

    fun setProductFilter(onlyInStock: Boolean, sort: PosCatalogSort) = catalog.setFilter(onlyInStock, sort)

    fun onSearchChanged(query: String) = catalog.onSearchChanged(query)

    fun loadCustomers() = customerSelection.loadCustomers()

    fun onCustomerSearchChanged(query: String) = customerSelection.onCustomerSearchChanged(query)

    fun selectCustomer(customer: Customer) = customerSelection.selectCustomer(customer)

    fun clearSelectedCustomer() = customerSelection.clearSelectedCustomer()

    fun openCustomerPicker() = customerSelection.openCustomerPicker()

    fun dismissCustomerPicker() = customerSelection.dismissCustomerPicker()

    fun openQuickAddCustomer() = customerSelection.openQuickAddCustomer()

    fun dismissQuickAddCustomer() = customerSelection.dismissQuickAddCustomer()

    fun quickCreateCustomer(name: String, phone: String, address: String) =
        customerSelection.quickCreateCustomer(name, phone, address)

    fun replaceCart(items: List<CartItem>) = cart.replaceCart(items)

    fun reorderFromTransaction(transaction: id.dagara.app.data.model.CashTransactionDetail) =
        quotations.reorderFromTransaction(transaction)

    fun reorderFromQuotation(quotation: id.dagara.app.data.model.QuotationDetail) = quotations.reorderFromQuotation(quotation)

    fun resolveReorderConflict(replaceExisting: Boolean) = quotations.resolveReorderConflict(replaceExisting)

    fun dismissReorderConflict() = quotations.dismissReorderConflict()

    fun openSaveQuotationDialog() = quotations.openSaveQuotationDialog()

    fun dismissSaveQuotationDialog() = quotations.dismissSaveQuotationDialog()

    fun onQuotationNameChanged(value: String) = quotations.onNameChanged(value)

    fun onQuotationValidDaysChanged(value: String) = quotations.onValidDaysChanged(value)

    fun onQuotationNotesChanged(value: String) = quotations.onNotesChanged(value)

    fun submitQuotation() = quotations.submitQuotation()

    fun addProduct(product: Product, isSecondary: Boolean = false) {
        cart.tryAddProduct(product, isSecondary)
    }

    /** Kode dari alat pemindai, kamera, atau kolom ketik manual di layar kamera. */
    fun onScanBarcode(barcode: String, context: android.content.Context? = null) {
        val code = cleanBarcode(barcode)
        if (code.isNotEmpty()) findAndAdd(code, context, isTyped = false)
    }

    /** Enter di kolom cari: hanya SKU yang diketik persis yang masuk keranjang; selain itu cukup hasil pencariannya. */
    fun submitSearch(context: android.content.Context? = null) {
        val text = _uiState.value.searchQuery.trim()
        if (text.isNotEmpty() && text.none(Char::isWhitespace)) findAndAdd(text, context, isTyped = true)
    }

    private fun findAndAdd(code: String, context: android.content.Context?, isTyped: Boolean) {
        val generation = cartGeneration
        viewModelScope.launch {
            findAndAddNow(code, generation, scanNumber = ++scanCount, context, isTyped)
        }
    }

    private suspend fun findAndAddNow(
        code: String,
        generation: Int,
        scanNumber: Int,
        context: android.content.Context?,
        isTyped: Boolean,
    ) {
        if (!isTyped) _uiState.update { it.copy(lastScan = ScanOutcome(code)) }
        val match = runSuspendCatching {
            barcodeLookup.find(code, _uiState.value.products, acceptsTwin = !isTyped)
        }.getOrDefault(BarcodeMatch.Failed)
        val problem = when {
            match !is BarcodeMatch.Found -> match.problemMessage(code)
                ?.takeUnless { isTyped && (match is BarcodeMatch.NotFound || match is BarcodeMatch.Failed) }
            generation != cartGeneration ->
                "Barcode \"$code\" belum masuk keranjang karena keranjangnya sudah berganti. Pindai lagi."
            _uiState.value.isLoading ->
                "Barcode \"$code\" belum masuk keranjang karena pembayaran sedang diproses. Pindai lagi."
            else -> return addScanned(match.product, code, scanNumber, context)
        } ?: return
        id.dagara.app.ui.barcode.BarcodeFeedbackHelper.playErrorBeep()
        _uiState.update { it.copy(lastScan = ScanOutcome(code, problem = problem)) }
        setError(UiText.DynamicString(problem))
    }

    private fun addScanned(product: Product, code: String, scanNumber: Int, context: android.content.Context?) {
        // Menghitung ulang keranjang menghapus errorEvent; kegagalan pindaian sebelumnya belum tentu sempat tampil.
        val unseenError = _uiState.value.errorEvent
        if (!cart.tryAddProduct(product)) {
            val reason = (_uiState.value.errorEvent as? UiText.DynamicString)?.value
            _uiState.update { it.copy(lastScan = ScanOutcome(code, product, problem = reason ?: "${product.name} belum masuk keranjang.")) }
            return
        }
        id.dagara.app.ui.barcode.BarcodeFeedbackHelper.playSuccessBeep()
        context?.let { id.dagara.app.ui.barcode.BarcodeFeedbackHelper.vibrate(it) }
        _uiState.update { it.copy(
                scanNotification = "Ditambahkan: ${product.name} (+1)",
                // Jawaban lambat dari pindaian lama tidak menimpa hasil pindaian yang lebih baru di lembar pindai.
                lastScan = if (scanNumber == scanCount) ScanOutcome(code, product) else it.lastScan,
                errorEvent = unseenError,
            ) }
        // Kolom cari dikosongkan supaya pindaian berikutnya tidak menyambung kode ini.
        if (_uiState.value.searchQuery.trim().equals(code, ignoreCase = true)) onSearchChanged("")
    }

    fun clearScanNotification() {
        _uiState.update { it.copy(scanNotification = null) }
    }

    fun updateCartQuantity(cartItemId: String, quantity: BigDecimal) = cart.updateQuantity(cartItemId, quantity)

    fun stepCartQuantity(cartItemId: String, step: Int) = cart.stepQuantity(cartItemId, step)

    fun typeCartQuantity(cartItemId: String, quantity: BigDecimal) = cart.typeQuantity(cartItemId, quantity)

    fun finishTypingCartQuantity(cartItemId: String) = cart.finishTypingQuantity(cartItemId)

    fun toggleCartItemUnit(cartItemId: String, toSecondary: Boolean) = cart.changeUnit(cartItemId, toSecondary)

    /** Diskon yang melewati batas kasir baru terpasang setelah pemilik menyetujui. */
    fun setItemDiscount(cartItemId: String, discount: CheckoutDiscount?) =
        approvals.apply(DiscountChange(DiscountTarget.Item(cartItemId), discount))

    fun setTransactionDiscount(discount: CheckoutDiscount?) = approvals.apply(DiscountChange(DiscountTarget.Nota, discount))

    fun openDiscountSheet(target: DiscountTarget) = approvals.openSheet(target)

    fun dismissDiscountSheet() = approvals.closeSheet()

    fun saveDiscountSheet(discount: CheckoutDiscount?, note: String?) = approvals.saveSheet(discount, note)

    fun changeDiscountInstead(request: DiscountApprovalRequest): Boolean = approvals.changeDiscountInstead(request)

    fun continueToPayment() = approvals.continueToPayment()

    /** Hanya menyimpan persetujuan; transaksi tetap dikirim lewat tombol bayar. */
    fun approveDiscount(request: DiscountApprovalRequest, grant: ManagerApprovalGrant) = approvals.approve(request, grant)

    fun dismissDiscountApproval() = approvals.dismiss()

    fun setItemNote(cartItemId: String, note: String?) = cart.setItemNote(cartItemId, note)

    fun clearErrorEvent() {
        _uiState.update { state ->
            state.copy(errorEvent = null)
        }
    }

    fun openHoldCartDialog() = heldCarts.openHoldCartDialog()

    fun dismissHoldCartDialog() = heldCarts.dismissHoldCartDialog()

    fun holdCurrentCart(note: String) = heldCarts.holdCurrentCart(note)

    fun openHeldCartsSheet() = heldCarts.openHeldCartsSheet()

    fun openUncertainOrders() = heldCarts.openUncertainOrders()

    fun dismissHeldCartsSheet() = heldCarts.dismissHeldCartsSheet()

    fun resumeHeldCart(heldCartId: String) = heldCarts.resumeHeldCart(heldCartId)

    fun deleteHeldCart(heldCartId: String) = heldCarts.deleteHeldCart(heldCartId)

    private fun saveDraftNow() {
        val coordinator = cartDraftCoordinator ?: return
        viewModelScope.launch { coordinator.flushNow { _uiState.value } }
    }

    fun toggleDelivery(enabled: Boolean, fleetOptions: List<String> = emptyList()) = delivery.toggleDelivery(enabled, fleetOptions)

    fun updateDeliveryFee(feeInput: String) = delivery.updateDeliveryFee(feeInput)

    fun updateDeliveryAddress(address: String) = delivery.updateDeliveryAddress(address)

    fun updateDeliveryCourier(courier: String) = delivery.updateDeliveryCourier(courier)

    fun updateDeliveryFleet(fleet: String) = delivery.updateDeliveryFleet(fleet)

    fun updateDeliveryRecipientPhone(phone: String) = delivery.updateDeliveryRecipientPhone(phone)

    fun updateDeliveryVehiclePlate(plate: String) = delivery.updateDeliveryVehiclePlate(plate)

    fun updateDeliverySpecialInstructions(instructions: String) = delivery.updateDeliverySpecialInstructions(instructions)

    fun lockScreen() {
        quickPinLockController.lockScreen()
    }

    fun refreshQuickPinLockout() {
        quickPinLockController.refreshLockout()
    }

    fun updateLockPinInput(pin: String) {
        quickPinLockController.updatePinInput(pin)
    }

    fun unlockScreen() {
        quickPinLockController.unlockScreen()
    }

    override fun onCleared() {
        beforeSessionClearedListener?.let { listener ->
            sessionManager?.removeBeforeSessionClearedListener(listener)
        }
        beforeSessionClearedListener = null
        quickPinLockController.clear()
        cartDraftCoordinator?.stop()
        super.onCleared()
    }

    fun clearQuickFeedback() {
        _uiState.update { it.copy(quickFeedbackMessage = null) }
    }

    fun onStoreQrisChanged(status: StoreQrisStatus) {
        _uiState.update { it.withStoreQris(status) }
    }

    /** Gambar QRIS ikut terunduh bersama pengaturan toko; hasilnya masuk lewat [onStoreQrisChanged]. */
    fun downloadQrisImage() {
        val settings = storeSettingsRepository ?: return
        if (_uiState.value.isQrisImageDownloading) return
        _uiState.update { it.copy(isQrisImageDownloading = true) }
        viewModelScope.launch {
            runSuspendCatching { settings.getStoreSettings() }
            _uiState.update { it.copy(isQrisImageDownloading = false) }
        }
    }

    fun openCameraScanner() {
        _uiState.update { it.copy(isCameraScannerOpen = true, lastScan = null) }
    }

    fun dismissCameraScanner() {
        _uiState.update { it.copy(isCameraScannerOpen = false) }
    }

    fun selectPaymentMethod(paymentMethod: PaymentMethod) = payment.selectPaymentMethod(paymentMethod)

    fun onAmountPaidChanged(value: String) = payment.onAmountPaidChanged(value)

    fun chooseDueDate(date: LocalDate) = payment.chooseDueDate(date)

    fun useExactCash() = payment.useExactCash()

    fun chooseDpMethod(method: PaymentMethod) = payment.chooseDpMethod(method)

    fun chooseTransferAccount(id: String) = payment.chooseTransferAccount(id)

    fun onTransferReferenceChanged(value: String) = payment.onTransferReferenceChanged(value)

    fun onMixedCashChanged(value: String) = payment.onMixedCashChanged(value)

    fun onMixedOtherChanged(value: String) = payment.onMixedOtherChanged(value)

    fun chooseMixedOtherMethod(method: PaymentMethod) = payment.chooseMixedOtherMethod(method)

    fun fillMixedRest() = payment.fillMixedRest()

    fun onTransferAccountsChanged(accounts: List<TransferAccount>) = payment.onTransferAccountsChanged(accounts)

    /** Menutup layar "Pembayaran berhasil"; pesanan lamanya sudah dilepas saat tersimpan. */
    fun startNewSale() {
        _uiState.update { it.copy(completedSale = null, errorEvent = null) }
        viewModelScope.launch { completedSales.clear() }
    }

    fun prepareCheckout() = submitter.pay()

    fun recheckOrder(orderId: String) = submitter.recheck(orderId)

    fun refreshPaymentPreview() = submitter.refreshPreview()

    private fun forgetActiveOrder() {
        onlineSubmitter.forgetAttempt()
        cartGeneration++
    }

    /** Yang membuat server menolak dimuat lagi, supaya layar menampilkan keadaan yang sebenarnya. */
    private fun refreshAfterRefusal(code: String) = when (code) {
        in STALE_CATALOG_CODES -> submitter.refreshPrices()
        CheckoutV1Errors.CREDIT_LIMIT_EXCEEDED -> customerCredit.refresh()
        CheckoutV1Errors.SESSION_NOT_OPEN -> loadCashSessionInternal(showLoading = false)
        else -> Unit
    }

    private fun refreshAfterSale(order: UncertainOrder, sale: CompletedSale) {
        viewModelScope.launch {
            // Kiriman yang lama belum pasti mungkin sudah terhitung di stok server yang diterima sementara itu.
            posCatalog?.let { source -> runSuspendCatching { source.recheckStockSince(order.createdAt) } }
            refreshProducts()
            order.command.customerId?.takeIf { sale.remaining > 0 }?.let { customerRepository.getCustomerById(it) }
        }
    }

    private fun setError(error: UiText) {
        _uiState.update { state ->
            state.copy(errorEvent = error)
        }
    }

    private fun allowCheckoutIntentMutation(): Boolean {
        if (_uiState.value.activeOrderId in uncertainOrders) {
            setError(UiText.DynamicString(UNCERTAIN_ORDER_LOCKED_MESSAGE))
            return false
        }
        if (_uiState.value.isLoading) {
            setError(UiText.DynamicString("Sedang menyimpan, tunggu sebentar."))
            return false
        }
        onlineSubmitter.forgetAttempt()
        return true
    }

    private suspend fun restoreLocalOpenCashSessionIfAvailable(): Boolean {
        val localSession = findExistingOpenSessionForCashier(resolveCashierUserId()) ?: return false

        val activeCashSession = localSession.toActiveCashSessionUi()
        _uiState.update { state ->
            state.copy(
                activeCashSession = activeCashSession,
                hasActiveCashSession = true,
                isCashSessionLoading = false,
                cashSessionError = null,
                errorEvent = UiText.DynamicString(
                    "Sesi kas aktif dari data lokal. Server tidak tersambung; transaksi akan disimpan lokal."
                )
            )
        }
        return true
    }

    companion object {

        fun factory(
            checkoutRepository: CheckoutRepository,
            inventoryRepository: InventoryRepository,
            customerRepository: CustomerRepository,
            cashReconciliationRepository: CashReconciliationRepository,
            cashSessionLocalDataSource: CashSessionLocalDataSource? = null,
            localCheckoutLookupService: LocalCheckoutLookupService? = null,
            localCheckoutService: LocalCheckoutService? = null,
            offlineStatusRepository: OfflineStatusRepository? = null,
            offlineSyncScheduler: OfflineSyncScheduler? = null,
            localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
            storeSettingsRepository: StoreSettingsRepository? = null,
            quotationRepository: id.dagara.app.data.repository.QuotationRepository? = null,
            actorRole: String = "KASIR",
            pinUnlockService: PinUnlockService? = null,
            pendingSubmissionStore: PendingSubmissionStore? = null,
            checkoutDraftStore: CheckoutDraftStore? = null,
            productLocalDataSource: ProductLocalDataSource? = null,
            customerLocalDataSource: CustomerLocalDataSource? = null,
            localCashSessionService: LocalCashSessionService? = null,
            cashierUserId: String? = null,
            cashierNameFallback: String? = null,
            sessionManager: SessionManager? = null,
            terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
            posCatalog: PosCatalogRepository? = null,
            customerCreditReader: CustomerCreditReader,
            atomicLocalWrite: AtomicLocalWrite,
            businessZone: () -> ZoneId,
            onSaleCompleted: (sale: CompletedSale, isActive: Boolean) -> Unit,
            sendNewCustomer: suspend (customerLocalId: Long) -> NewCustomerResult,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                CheckoutViewModel(
                    checkoutRepository = checkoutRepository,
                    inventoryRepository = inventoryRepository,
                    customerRepository = customerRepository,
                    cashReconciliationRepository = cashReconciliationRepository,
                    cashSessionLocalDataSource = cashSessionLocalDataSource,
                    localCheckoutLookupService = localCheckoutLookupService,
                    localCheckoutService = localCheckoutService,
                    offlineStatusRepository = offlineStatusRepository,
                    offlineSyncScheduler = offlineSyncScheduler,
                    localAppSettingsDataSource = localAppSettingsDataSource,
                    storeSettingsRepository = storeSettingsRepository,
                    quotationRepository = quotationRepository,
                    actorRole = actorRole,
                    pinUnlockService = pinUnlockService,
                    elapsedRealtimeMillis = { defaultElapsedRealtimeMillis() },
                    pendingSubmissionStore = pendingSubmissionStore,
                    checkoutDraftStore = checkoutDraftStore,
                    productLocalDataSource = productLocalDataSource,
                    customerLocalDataSource = customerLocalDataSource,
                    localCashSessionService = localCashSessionService,
                    cashierUserId = cashierUserId,
                    cashierNameFallback = cashierNameFallback,
                    sessionManager = sessionManager,
                    terminalReceiptSequenceManager = terminalReceiptSequenceManager,
                    posCatalog = posCatalog,
                    customerCreditReader = customerCreditReader,
                    atomicLocalWrite = atomicLocalWrite,
                    businessZone = businessZone,
                    onSaleCompleted = onSaleCompleted,
                    sendNewCustomer = sendNewCustomer,
                )
            }
        }

        private const val MAX_CASH_INPUT_LENGTH = 12
    }

    private suspend fun CashSession.toResolvedRemoteActiveCashSessionUi(): ActiveCashSessionUi? {
        val mirroredEntity = mirrorCashSessionEntitySafely(this)
        if (mirroredEntity != null &&
            mirroredEntity.hasUnsyncedLocalChanges() &&
            !mirroredEntity.status.equals("OPEN", ignoreCase = true)
        ) {
            return runSuspendCatching {
                cashSessionLocalDataSource?.getLatestOpenSession(resolveCashierUserId())
            }.getOrNull()?.toActiveCashSessionUi()
        }
        return toActiveCashSessionUi(localId = mirroredEntity?.localId)
    }

    private suspend fun CashSession.toMirroredActiveCashSessionUi(): ActiveCashSessionUi {
        val localId = mirrorCashSessionSafely(this)
        return toActiveCashSessionUi(localId = localId)
    }

    private suspend fun mirrorCashSessionSafely(session: CashSession): Long? {
        return mirrorCashSessionEntitySafely(session)?.localId
    }

    private suspend fun mirrorCashSessionEntitySafely(session: CashSession): LocalCashSessionEntity? {
        return runSuspendCatching {
            cashSessionLocalDataSource?.mirrorRemoteSession(session)
        }.getOrNull()
    }

    private suspend fun reconcileNoActiveRemoteSessionSafely() {
        runSuspendCatching {
            cashSessionLocalDataSource?.reconcileNoActiveRemoteSession(
                cashierUserId = resolveCashierUserId()
            )
        }
    }
}

private fun CashSession.toActiveCashSessionUi(localId: Long? = null): ActiveCashSessionUi {
    return ActiveCashSessionUi(
        localId = localId,
        serverId = id,
        cashierUserId = userId,
        openedAt = openedAt,
        startingCash = openingCash,
        status = status,
        sessionNumber = sessionNumber,
    )
}

private fun LocalCashSessionEntity.toActiveCashSessionUi(): ActiveCashSessionUi {
    return ActiveCashSessionUi(
        localId = localId,
        serverId = serverId.orEmpty(),
        cashierUserId = cashierUserId,
        openedAt = openedAt.toOffsetDateTimeString(),
        startingCash = startingCash.toBigDecimal(),
        status = status,
        sessionNumber = displaySessionNumber(),
    )
}

private fun Long.toOffsetDateTimeString(): String {
    return Instant.ofEpochMilli(this)
        .atZone(ZoneId.of("Asia/Jakarta"))
        .toOffsetDateTime()
        .toString()
}
