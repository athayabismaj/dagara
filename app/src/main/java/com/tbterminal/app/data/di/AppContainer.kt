package com.tbterminal.app.data.di

import android.content.Context
import android.os.SystemClock
import com.tbterminal.app.data.auth.DefaultPinUnlockService
import com.tbterminal.app.data.auth.EncryptedOfflinePinVerifierStore
import com.tbterminal.app.data.auth.OfflinePinVerifierStore
import com.tbterminal.app.data.auth.PinUnlockService
import com.tbterminal.app.data.auth.resolvePinVerifierUserId
import com.tbterminal.app.data.local.cashexpense.LocalCashExpenseService
import com.tbterminal.app.data.local.cashsession.LocalCashSessionService
import com.tbterminal.app.data.local.checkout.LocalCheckoutLookupService
import com.tbterminal.app.data.local.checkout.LocalCheckoutService
import com.tbterminal.app.data.local.database.CashSessionLocalDataSource
import com.tbterminal.app.data.local.database.CategoryLocalDataSource
import com.tbterminal.app.data.local.database.CheckoutDraftStore
import com.tbterminal.app.data.local.database.CustomerLocalDataSource
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.OfflineTransactionHistoryLoader
import com.tbterminal.app.data.local.database.PendingSubmissionStore
import com.tbterminal.app.data.local.database.ProductLocalDataSource
import com.tbterminal.app.data.local.database.RoomCheckoutDraftStore
import com.tbterminal.app.data.local.database.RoomPendingSubmissionStore
import com.tbterminal.app.data.local.database.RoomTransactionHistoryCacheStore
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.local.database.TransactionHistoryCacheStore
import com.tbterminal.app.data.local.database.UnitLocalDataSource
import com.tbterminal.app.data.local.model.AppDataMode
import com.tbterminal.app.data.local.id.DeviceIdProvider
import com.tbterminal.app.data.local.receipt.TerminalReceiptSequenceManager
import com.tbterminal.app.data.local.retention.LocalDataRetentionManager
import com.tbterminal.app.data.local.retention.LocalTempFileCleaner
import com.tbterminal.app.data.numbering.DailyDocumentNumberGenerator
import com.tbterminal.app.data.numbering.DocumentNumberGenerator
import com.tbterminal.app.data.remote.NetworkModule
import com.tbterminal.app.data.repository.AuthRepository
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.CheckoutRepository
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.ManagerApprovalRepository
import com.tbterminal.app.data.repository.OfflineDashboardRepository
import com.tbterminal.app.data.repository.OfflineReportRepository
import com.tbterminal.app.data.repository.RemoteAuthRepository
import com.tbterminal.app.data.repository.SyncMonitoringRepository
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.ReceivableRepository
import com.tbterminal.app.data.repository.UserRepository
import com.tbterminal.app.data.repository.v1.V1MemberRepository
import com.tbterminal.app.data.repository.CashierSyncRepository
import com.tbterminal.app.data.session.IdleLockTracker
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.sync.BackendHealthMonitor
import com.tbterminal.app.data.sync.BackendStatus
import com.tbterminal.app.data.sync.NetworkMonitor
import com.tbterminal.app.data.local.customer.LocalCustomerService
import com.tbterminal.app.data.sync.v1.OfflineSyncActions
import com.tbterminal.app.data.sync.v1.V1SyncEngine
import com.tbterminal.app.data.sync.OfflineSyncScheduler
import com.tbterminal.app.data.sync.OfflineStatusRepository
import com.tbterminal.app.data.sync.SyncManager
import com.tbterminal.app.data.sync.TransactionHistoryDetailPrefetcher
import com.tbterminal.app.data.sync.TrustedOfflineClock
import com.tbterminal.app.data.sync.readDeviceBootCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface AppContainer {
    val devServerConfigStore: com.tbterminal.app.data.remote.DevServerConfigStore
    val deviceIdProvider: DeviceIdProvider
    val appConfigChecker: com.tbterminal.app.data.remote.AppConfigChecker
    val tenantLocalIsolationManager: com.tbterminal.app.data.local.isolation.TenantLocalIsolationManager
    val sessionManager: SessionManager
    val idleLockTracker: IdleLockTracker
    val localDatabase: TbTerminalDatabase
    val pendingSubmissionStore: PendingSubmissionStore
    val checkoutDraftStore: CheckoutDraftStore
    val transactionHistoryCacheStore: TransactionHistoryCacheStore
    val localDataRetentionManager: LocalDataRetentionManager
    val offlineTransactionHistoryLoader: OfflineTransactionHistoryLoader
    val transactionHistoryDetailPrefetcher: TransactionHistoryDetailPrefetcher
    val localAppSettingsDataSource: LocalAppSettingsDataSource
    val productLocalDataSource: ProductLocalDataSource
    val categoryLocalDataSource: CategoryLocalDataSource
    val unitLocalDataSource: UnitLocalDataSource
    val customerLocalDataSource: CustomerLocalDataSource
    val cashSessionLocalDataSource: CashSessionLocalDataSource
    val localCashExpenseService: LocalCashExpenseService
    val localCashSessionService: LocalCashSessionService
    val localCheckoutLookupService: LocalCheckoutLookupService
    val localCheckoutService: LocalCheckoutService
    val terminalReceiptSequenceManager: TerminalReceiptSequenceManager
    val v1SyncEngine: V1SyncEngine
    val offlineSyncActions: OfflineSyncActions
    val localCustomerService: LocalCustomerService
    val networkMonitor: NetworkMonitor
    val backendHealthMonitor: BackendHealthMonitor
    val trustedOfflineClock: TrustedOfflineClock
    val offlineStatusRepository: OfflineStatusRepository
    val cashierSyncRepository: CashierSyncRepository
    val syncMonitoringRepository: SyncMonitoringRepository
    val offlineDashboardRepository: OfflineDashboardRepository
    val offlineReportRepository: OfflineReportRepository
    val syncManager: SyncManager
    val offlineSyncScheduler: OfflineSyncScheduler
    val catalogSyncRepository: com.tbterminal.app.data.sync.catalog.CatalogSyncRepository
    val catalogSyncScheduler: com.tbterminal.app.data.sync.catalog.CatalogSyncScheduler
    val pinUnlockService: PinUnlockService
    val authRepository: AuthRepository
    val cashReconciliationRepository: CashReconciliationRepository
    val quotationRepository: com.tbterminal.app.data.repository.QuotationRepository
    val checkoutRepository: CheckoutRepository
    val userRepository: UserRepository
    val inventoryRepository: InventoryRepository
    val importRepository: com.tbterminal.app.data.repository.v1.ImportRepository
    val purchasingRepository: PurchasingRepository
    val ownerSyncReviewRepository: com.tbterminal.app.data.repository.v1.OwnerSyncReviewRepository
    val customerRepository: CustomerRepository
    val receivableRepository: ReceivableRepository
    val documentNumberGenerator: DocumentNumberGenerator
    val reportsRepository: com.tbterminal.app.data.repository.v1.ReportsRepository
    val exportRepository: com.tbterminal.app.data.repository.v1.ExportRepository
    val managerApprovalRepository: ManagerApprovalRepository
    val terminalRepository: com.tbterminal.app.data.repository.v1.TerminalRepository
    val storeSettingsRepository: com.tbterminal.app.data.repository.v1.StoreSettingsRepository
    val bankAccountRepository: com.tbterminal.app.data.repository.v1.BankAccountRepository
    val onboardingRepository: com.tbterminal.app.data.repository.v1.OnboardingRepository
    val receiptMediaLocalCache: com.tbterminal.app.data.media.ReceiptMediaLocalCache
    val auditLogRepository: com.tbterminal.app.data.repository.v1.AuditLogRepository
    val thermalPrinterManager: com.tbterminal.app.data.printer.ThermalPrinterManager
    val posReorderBridge: com.tbterminal.app.ui.checkout.PosReorderBridge
    val activeServerBaseUrlProvider: () -> String
    val mediaAccessTokenProvider: () -> String?
    suspend fun isCurrentUserPinConfirmed(): Boolean
    suspend fun markCurrentUserPinConfirmed()
}

class DefaultAppContainer(
    context: Context
) : AppContainer {
    private val appContext = context.applicationContext

    override val devServerConfigStore: com.tbterminal.app.data.remote.DevServerConfigStore by lazy {
        com.tbterminal.app.data.remote.DevServerConfigStore(appContext)
    }

    override val deviceIdProvider: DeviceIdProvider by lazy {
        DeviceIdProvider(appContext, devServerConfigStore)
    }

    private val networkModule = NetworkModule(
        context = appContext,
        devServerConfigStore = devServerConfigStore,
        deviceIdProvider = { deviceIdProvider.deviceId },
    )

    override val sessionManager: SessionManager = networkModule.sessionManager

    override val appConfigChecker: com.tbterminal.app.data.remote.AppConfigChecker by lazy {
        com.tbterminal.app.data.remote.AppConfigChecker(
            appConfigApiProvider = { networkModule.appConfigApi },
            sessionManager = sessionManager,
            trustedOfflineClock = trustedOfflineClock,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
        )
    }

    private val offlinePinVerifierStore: OfflinePinVerifierStore by lazy {
        EncryptedOfflinePinVerifierStore(appContext)
    }

    init {
        sessionManager.addSessionClearedListener {
            offlinePinVerifierStore.clearAll()
            posReorderBridge.clear()
            idleLockTracker.clearAsync()
            runCatching { catalogSyncScheduler.cancelAll() }
        }
    }

    override val localDatabase: TbTerminalDatabase by lazy {
        TbTerminalDatabase.getInstance(appContext)
    }

    override val pendingSubmissionStore: PendingSubmissionStore by lazy {
        RoomPendingSubmissionStore(
            dao = localDatabase.pendingSubmissionDao(),
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId().orEmpty() },
            skipWhenOwnerBlank = true,
            monotonicClockMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val checkoutDraftStore: CheckoutDraftStore by lazy {
        RoomCheckoutDraftStore(
            dao = localDatabase.checkoutDraftDao(),
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId().orEmpty() },
            skipWhenOwnerBlank = true,
        )
    }

    override val transactionHistoryCacheStore: TransactionHistoryCacheStore by lazy {
        RoomTransactionHistoryCacheStore(
            database = localDatabase,
            localAppSettingsDataSource = localAppSettingsDataSource,
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
            skipWhenOwnerBlank = true,
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val localDataRetentionManager: LocalDataRetentionManager by lazy {
        LocalDataRetentionManager(
            database = localDatabase,
            localAppSettingsDataSource = localAppSettingsDataSource,
            tempFileCleaner = LocalTempFileCleaner(appContext),
            trustedOfflineClock = trustedOfflineClock,
            monotonicClockMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val offlineTransactionHistoryLoader: OfflineTransactionHistoryLoader by lazy {
        OfflineTransactionHistoryLoader(
            database = localDatabase,
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
            ownerNameProvider = { sessionManager.readSessionUser()?.name },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val transactionHistoryDetailPrefetcher: TransactionHistoryDetailPrefetcher by lazy {
        TransactionHistoryDetailPrefetcher(
            cashReconciliationRepository = cashReconciliationRepository,
            cacheStore = transactionHistoryCacheStore,
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
            isConnectedProvider = {
                networkMonitor.isOnline() &&
                    backendHealthMonitor.status.value == BackendStatus.CONNECTED &&
                    localAppSettingsDataSource.getDataMode() != AppDataMode.OFFLINE_ONLY
            },
            ioDispatcher = Dispatchers.IO,
        )
    }

    private fun resolveActiveOwnerUserId(): String {
        return sessionManager.resolveOwnerUserId() ?: RoomPendingSubmissionStore.DEFAULT_OWNER_USER_ID
    }

    override val localAppSettingsDataSource: LocalAppSettingsDataSource by lazy {
        LocalAppSettingsDataSource(localDatabase.appSettingDao())
    }

    override val receiptMediaLocalCache: com.tbterminal.app.data.media.ReceiptMediaLocalCache by lazy {
        com.tbterminal.app.data.media.ReceiptMediaLocalCache(
            java.io.File(appContext.filesDir, com.tbterminal.app.data.media.ReceiptMediaLocalCache.DIR_NAME)
        )
    }

    override val thermalPrinterManager: com.tbterminal.app.data.printer.ThermalPrinterManager by lazy {
        com.tbterminal.app.data.printer.ThermalPrinterManager(
            localAppSettingsDataSource = localAppSettingsDataSource,
            receiptMediaLocalCache = receiptMediaLocalCache,
            tenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
        )
    }

    override val productLocalDataSource: ProductLocalDataSource by lazy {
        ProductLocalDataSource(localDatabase.productDao())
    }

    override val categoryLocalDataSource: CategoryLocalDataSource by lazy {
        CategoryLocalDataSource(localDatabase.categoryDao())
    }

    override val unitLocalDataSource: UnitLocalDataSource by lazy {
        UnitLocalDataSource(localDatabase.unitDao())
    }

    override val customerLocalDataSource: CustomerLocalDataSource by lazy {
        CustomerLocalDataSource(localDatabase.customerDao())
    }

    override val cashSessionLocalDataSource: CashSessionLocalDataSource by lazy {
        CashSessionLocalDataSource(
            cashSessionDao = localDatabase.cashSessionDao(),
            transactionDao = localDatabase.transactionDao(),
            cashExpenseDao = localDatabase.cashExpenseDao(),
            syncQueueDao = localDatabase.syncQueueDao(),
        )
    }

    override val catalogSyncRepository: com.tbterminal.app.data.sync.catalog.CatalogSyncRepository by lazy {
        com.tbterminal.app.data.sync.catalog.CatalogSyncRepository(
            database = localDatabase,
            catalogApiProvider = { networkModule.catalogV1Api },
            settingsApiProvider = { networkModule.settingsV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
            trustedOfflineClock = trustedOfflineClock,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            outletApiProvider = { networkModule.outletV1Api },
            receiptMediaLocalCache = receiptMediaLocalCache,
        )
    }

    override val catalogSyncScheduler: com.tbterminal.app.data.sync.catalog.CatalogSyncScheduler by lazy {
        com.tbterminal.app.data.sync.catalog.CatalogSyncScheduler(appContext)
    }

    override val trustedOfflineClock: TrustedOfflineClock by lazy {
        TrustedOfflineClock(
            localAppSettingsDataSource = localAppSettingsDataSource,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
        )
    }

    override val localCashExpenseService: LocalCashExpenseService by lazy {
        LocalCashExpenseService(
            database = localDatabase,
            deviceId = deviceIdProvider.deviceId,
            trustedOfflineClock = trustedOfflineClock,
        )
    }

    override val localCashSessionService: LocalCashSessionService by lazy {
        LocalCashSessionService(
            database = localDatabase,
            deviceId = deviceIdProvider.deviceId,
            roleProvider = { sessionManager.readSessionUser()?.role },
            trustedOfflineClock = trustedOfflineClock,
        )
    }

    override val localCheckoutLookupService: LocalCheckoutLookupService by lazy {
        LocalCheckoutLookupService(
            productLocalDataSource = productLocalDataSource,
            customerLocalDataSource = customerLocalDataSource,
            cashSessionDao = localDatabase.cashSessionDao()
        )
    }

    // deviceIdProvider moved earlier to inject into NetworkModule

    override val terminalReceiptSequenceManager: TerminalReceiptSequenceManager by lazy {
        TerminalReceiptSequenceManager(
            database = localDatabase,
            localAppSettingsDataSource = localAppSettingsDataSource,
            deviceIdProvider = { deviceIdProvider.deviceId },
            trustedOfflineClock = trustedOfflineClock,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            terminalApiProvider = { networkModule.terminalV1Api },
            checkoutApiProvider = { networkModule.checkoutV1Api },
            businessZoneProvider = { businessZone() },
        )
    }

    /** Zona waktu usaha dari sesi login (fallback WIB) untuk tanggal bisnis nota/sesi. */
    private fun businessZone(): java.time.ZoneId = runCatching {
        java.time.ZoneId.of(sessionManager.readSessionUser()?.tenantTimezone ?: "Asia/Jakarta")
    }.getOrDefault(com.tbterminal.app.data.local.receipt.ReceiptNumberFormatter.WIB_ZONE)

    override val localCheckoutService: LocalCheckoutService by lazy {
        LocalCheckoutService(
            database = localDatabase,
            deviceId = deviceIdProvider.deviceId,
            trustedOfflineClock = trustedOfflineClock,
            receiptSequenceManager = terminalReceiptSequenceManager,
        )
    }

    override val v1SyncEngine: V1SyncEngine by lazy {
        V1SyncEngine(
            database = localDatabase,
            apiProvider = { networkModule.syncV1Api },
            deviceId = deviceIdProvider.deviceId,
        )
    }

    override val offlineSyncActions: OfflineSyncActions by lazy {
        OfflineSyncActions(
            database = localDatabase,
            engine = v1SyncEngine,
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
        )
    }

    override val localCustomerService: LocalCustomerService by lazy {
        LocalCustomerService(
            database = localDatabase,
            deviceId = deviceIdProvider.deviceId,
        )
    }

    override val networkMonitor: NetworkMonitor by lazy {
        NetworkMonitor(appContext)
    }

    override val backendHealthMonitor: BackendHealthMonitor by lazy {
        BackendHealthMonitor(
            healthApi = networkModule.healthApi,
            networkMonitor = networkMonitor,
            clockMillis = { SystemClock.elapsedRealtime() },
            ioDispatcher = Dispatchers.IO,
            trustedOfflineClock = trustedOfflineClock,
        )
    }

    override val offlineStatusRepository: OfflineStatusRepository by lazy {
        OfflineStatusRepository(
            networkMonitor = networkMonitor,
            backendHealthMonitor = backendHealthMonitor,
            localAppSettingsDataSource = localAppSettingsDataSource,
            syncQueueDao = localDatabase.syncQueueDao(),
            cashSessionDao = localDatabase.cashSessionDao(),
            transactionDao = localDatabase.transactionDao(),
            cashExpenseDao = localDatabase.cashExpenseDao(),
            activeUserIdFlow = sessionManager.activeUserIdFlow,
            pendingSubmissionDao = localDatabase.pendingSubmissionDao(),
            monotonicClockMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
        )
    }

    override val cashierSyncRepository: CashierSyncRepository by lazy {
        CashierSyncRepository(
            offlineStatusRepository = offlineStatusRepository,
            syncQueueDao = localDatabase.syncQueueDao(),
            cashSessionDao = localDatabase.cashSessionDao(),
            transactionDao = localDatabase.transactionDao(),
            cashExpenseDao = localDatabase.cashExpenseDao(),
            pendingSubmissionDao = localDatabase.pendingSubmissionDao(),
            localAppSettingsDataSource = localAppSettingsDataSource,
            activeUserIdFlow = sessionManager.activeUserIdFlow,
            activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
            monotonicClockMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            trustedOfflineClock = trustedOfflineClock,
        )
    }

    override val syncMonitoringRepository: SyncMonitoringRepository by lazy {
        SyncMonitoringRepository(
            syncQueueDao = localDatabase.syncQueueDao(),
            offlineSyncActions = offlineSyncActions,
            cashSessionDao = localDatabase.cashSessionDao(),
            transactionDao = localDatabase.transactionDao(),
            cashExpenseDao = localDatabase.cashExpenseDao(),
            activeUserIdFlow = sessionManager.activeUserIdFlow,
            activeUserIdProvider = { sessionManager.resolveOwnerUserId() },
        )
    }

    override val offlineDashboardRepository: OfflineDashboardRepository by lazy {
        OfflineDashboardRepository(
            offlineDashboardDao = localDatabase.offlineDashboardDao()
        )
    }

    override val offlineReportRepository: OfflineReportRepository by lazy {
        OfflineReportRepository(
            salesReportDao = localDatabase.offlineSalesReportDao(),
            cashReportDao = localDatabase.offlineCashReportDao(),
            receivableReportDao = localDatabase.offlineReceivableReportDao(),
            expenseReportDao = localDatabase.offlineExpenseReportDao()
        )
    }

    override val syncManager: SyncManager by lazy {
        SyncManager(
            database = localDatabase,
            networkMonitor = networkMonitor,
            backendHealthMonitor = backendHealthMonitor,
            localAppSettingsDataSource = localAppSettingsDataSource,
            sessionManager = sessionManager,
            engine = v1SyncEngine,
            trustedOfflineClock = trustedOfflineClock,
        )
    }

    override val offlineSyncScheduler: OfflineSyncScheduler by lazy {
        OfflineSyncScheduler(
            context = appContext,
            localAppSettingsDataSource = localAppSettingsDataSource,
            networkMonitor = networkMonitor,
            backendHealthMonitor = backendHealthMonitor,
        )
    }

    override val documentNumberGenerator: DocumentNumberGenerator by lazy {
        DailyDocumentNumberGenerator()
    }

    override val idleLockTracker: IdleLockTracker by lazy {
        IdleLockTracker(
            localAppSettingsDataSource = localAppSettingsDataSource,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val tenantLocalIsolationManager: com.tbterminal.app.data.local.isolation.TenantLocalIsolationManager by lazy {
        com.tbterminal.app.data.local.isolation.TenantLocalIsolationManager(
            context = appContext,
            database = localDatabase,
            localAppSettingsDataSource = localAppSettingsDataSource,
            offlinePinVerifierStore = offlinePinVerifierStore,
            clearReceiptMediaCacheAction = { receiptMediaLocalCache.clearAll() },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val pinUnlockService: PinUnlockService by lazy {
        DefaultPinUnlockService(
            authApiProvider = { networkModule.authApi },
            sessionManager = networkModule.sessionManager,
            deviceIdProvider = { deviceIdProvider.deviceId },
            verifierStore = offlinePinVerifierStore,
            ioDispatcher = Dispatchers.IO,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            trustedOfflineClock = trustedOfflineClock,
            cryptoDispatcher = Dispatchers.Default,
            onPinConfirmed = { userKey ->
                localAppSettingsDataSource.markPinConfirmed(userKey)
            },
            onBeforeSessionUnlocked = {
                idleLockTracker.markSessionActiveNow()
            },
            offlinePinValidDaysProvider = {
                localAppSettingsDataSource.getOfflinePinValidDays()
            },
        )
    }

    override val authRepository: AuthRepository by lazy {
        RemoteAuthRepository(
            sessionManager = networkModule.sessionManager,
            authApiProvider = { networkModule.authApi },
            deviceIdProvider = { deviceIdProvider.deviceId },
            membersV1ApiProvider = { networkModule.membersV1Api },
            settingsV1ApiProvider = { networkModule.settingsV1Api },
            tenantLocalIsolationManager = tenantLocalIsolationManager,
            localAppSettingsDataSource = localAppSettingsDataSource,
            pinUnlockService = pinUnlockService,
            onLoginSuccess = { terminalReceiptSequenceManager.syncFromServer() },
            onBeforeSessionActivated = { idleLockTracker.markSessionActiveNow() },
        )
    }

    override suspend fun isCurrentUserPinConfirmed(): Boolean {
        val userKey = resolvePinVerifierUserId(sessionManager.readSessionUser()) ?: return false
        return withContext(Dispatchers.IO) {
            offlinePinVerifierStore.readVerifier(userKey) != null ||
                localAppSettingsDataSource.isPinConfirmed(userKey)
        }
    }

    override suspend fun markCurrentUserPinConfirmed() {
        val userKey = resolvePinVerifierUserId(sessionManager.readSessionUser()) ?: return
        withContext(Dispatchers.IO) {
            localAppSettingsDataSource.markPinConfirmed(userKey)
        }
    }

    override val checkoutRepository: CheckoutRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1CheckoutRepository(
            apiProvider = { networkModule.checkoutV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
            previewApiProvider = { networkModule.checkoutV1PreviewApi },
            productNameLookup = { serverId -> localDatabase.productDao().getByServerId(serverId)?.name },
            backendHealthMonitor = backendHealthMonitor,
            onOnlineCheckoutSuccess = { transactionId ->
                transactionHistoryDetailPrefetcher.prefetchSingleAsync(transactionId)
            },
        )
    }

    override val cashReconciliationRepository: CashReconciliationRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1CashReconciliationRepository(
            apiProvider = { networkModule.cashSessionV1Api },
            keyLedger = com.tbterminal.app.data.repository.v1.IdempotencyKeyLedger(pendingSubmissionStore),
            deviceIdProvider = { deviceIdProvider.deviceId },
            currentUserIdProvider = { sessionManager.resolveOwnerUserId() },
            localTerminalCodeProvider = { terminalReceiptSequenceManager.getCachedTerminalConfig().terminalCode },
            backendHealthMonitor = backendHealthMonitor,
            transactionApiProvider = { networkModule.transactionV1Api },
            transactionHistoryCacheStore = transactionHistoryCacheStore,
            receivableApiProvider = { networkModule.receivableV1Api },
        )
    }

    override val quotationRepository: com.tbterminal.app.data.repository.QuotationRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1QuotationRepository(
            apiProvider = { networkModule.quotationV1Api },
        )
    }

    override val userRepository: UserRepository by lazy {
        V1MemberRepository(
            membersApiProvider = { networkModule.membersV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            sessionManager = sessionManager,
        )
    }

    override val inventoryRepository: InventoryRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1InventoryRepository(
            inventoryApiProvider = { networkModule.inventoryV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            importApiProvider = { networkModule.importV1Api },
            productDao = localDatabase.productDao(),
            categoryDao = localDatabase.categoryDao(),
            unitDao = localDatabase.unitDao(),
        )
    }

    override val importRepository: com.tbterminal.app.data.repository.v1.ImportRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1ImportRepository(
            importApiProvider = { networkModule.importV1Api },
        )
    }

    override val activeServerBaseUrlProvider: () -> String
        get() = { networkModule.activeBaseUrl() }

    override val mediaAccessTokenProvider: () -> String?
        get() = { networkModule.tokenStore.readAccessToken() }

    override val purchasingRepository: PurchasingRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1PurchasingRepository(
            purchasingApiProvider = { networkModule.purchasingV1Api },
        )
    }

    override val ownerSyncReviewRepository: com.tbterminal.app.data.repository.v1.OwnerSyncReviewRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1OwnerSyncReviewRepository(
            syncApiProvider = { networkModule.syncV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
            zoneIdProvider = {
                val tz = sessionManager.readSessionUser()?.tenantTimezone?.trim().orEmpty()
                runCatching {
                    if (tz.isEmpty()) java.time.ZoneId.of("Asia/Jakarta") else java.time.ZoneId.of(tz)
                }.getOrElse { java.time.ZoneId.of("Asia/Jakarta") }
            },
        )
    }

    override val customerRepository: CustomerRepository by lazy {
        com.tbterminal.app.data.repository.v1.OfflineCapableCustomerRepository(
            online = com.tbterminal.app.data.repository.v1.V1CustomerRepository(
                catalogApiProvider = { networkModule.catalogV1Api },
                customerDao = localDatabase.customerDao(),
                deviceIdProvider = { deviceIdProvider.deviceId },
            ),
            localCustomerService = localCustomerService,
            customerLocalDataSource = customerLocalDataSource,
            isOffline = { offlineStatusRepository.isEffectivelyOffline() },
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
        )
    }

    override val receivableRepository: ReceivableRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1ReceivableRepository(
            apiProvider = { networkModule.receivableV1Api },
        )
    }

    override val reportsRepository: com.tbterminal.app.data.repository.v1.ReportsRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1ReportsRepository(
            reportsApiProvider = { networkModule.reportsV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            membersApiProvider = { networkModule.membersV1Api },
            terminalApiProvider = { networkModule.terminalV1Api },
        )
    }

    override val exportRepository: com.tbterminal.app.data.repository.v1.ExportRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1ExportRepository(
            exportsApiProvider = { networkModule.exportsV1Api },
        )
    }

    override val managerApprovalRepository: ManagerApprovalRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1ManagerApprovalRepository(
            apiProvider = { networkModule.checkoutV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
        )
    }

    override val terminalRepository: com.tbterminal.app.data.repository.v1.TerminalRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1TerminalRepository(
            terminalApiProvider = { networkModule.terminalV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
        )
    }

    override val storeSettingsRepository: com.tbterminal.app.data.repository.v1.StoreSettingsRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1StoreSettingsRepository(
            settingsApiProvider = { networkModule.settingsV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
            sessionManager = sessionManager,
            receiptMediaLocalCache = receiptMediaLocalCache,
        )
    }

    override val bankAccountRepository: com.tbterminal.app.data.repository.v1.BankAccountRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1BankAccountRepository(
            apiProvider = { networkModule.bankAccountV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
        )
    }

    override val onboardingRepository: com.tbterminal.app.data.repository.v1.OnboardingRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1OnboardingRepository(
            onboardingApiProvider = { networkModule.onboardingV1Api },
        )
    }

    override val auditLogRepository: com.tbterminal.app.data.repository.v1.AuditLogRepository by lazy {
        com.tbterminal.app.data.repository.v1.V1AuditLogRepository(
            auditApiProvider = { networkModule.auditV1Api },
        )
    }

    override val posReorderBridge: com.tbterminal.app.ui.checkout.PosReorderBridge by lazy {
        com.tbterminal.app.ui.checkout.PosReorderBridge()
    }
}
