package id.dagara.app.data.di

import id.dagara.app.ui.kasir.berhasil.UnprintedReceipts
import android.content.Context
import android.os.SystemClock
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.EncryptedOfflinePinVerifierStore
import id.dagara.app.data.auth.OfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.auth.resolvePinVerifierUserId
import id.dagara.app.data.cash.ActiveShiftFinder
import id.dagara.app.data.cash.CashEntryRecorder
import id.dagara.app.data.cash.CashEntrySubmitter
import id.dagara.app.data.cash.CashierShiftReader
import id.dagara.app.data.cash.LastShiftReader
import id.dagara.app.data.cash.OnlineShiftOpenings
import id.dagara.app.data.cash.QueuedShiftSender
import id.dagara.app.data.cash.ShiftActivityReader
import id.dagara.app.data.cash.ShiftMatcher
import id.dagara.app.data.cash.ShiftSender
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.database.CategoryLocalDataSource
import id.dagara.app.data.local.database.CheckoutDraftStore
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.DatabaseFiles
import id.dagara.app.data.local.database.DatabaseGate
import id.dagara.app.data.local.database.DatabaseRescueCopy
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.PurchasePriceGuard
import id.dagara.app.data.local.database.RoomCheckoutDraftStore
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.RoomTransactionHistoryCacheStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.database.TransactionHistoryCacheStore
import id.dagara.app.data.local.database.UnitLocalDataSource
import id.dagara.app.data.local.id.DeviceIdProvider
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.local.retention.LocalDataRetentionManager
import id.dagara.app.data.local.retention.LocalTempFileCleaner
import id.dagara.app.data.printer.label.labelOwner
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CashierSyncRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.OfflineDashboardRepository
import id.dagara.app.data.repository.OfflineReportRepository
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.SyncMonitoringRepository
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.V1MemberRepository
import id.dagara.app.data.session.IdleLockTracker
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.canSeeStockValue
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.NetworkMonitor
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.OfflineSyncScheduler
import id.dagara.app.data.sync.SyncManager
import id.dagara.app.data.sync.TransactionHistoryDetailPrefetcher
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.readDeviceBootCount
import id.dagara.app.data.sync.v1.NewCustomerSender
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.data.sync.v1.V1SyncEngine
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.kasir.berhasil.loadSaleReceipt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface AppContainer {
    /** Zona waktu usaha dari sesi login (fallback WIB) untuk tanggal bisnis nota, sesi, dan jatuh tempo. */
    fun businessZone(): java.time.ZoneId
    val serverEndpoint: id.dagara.app.data.remote.ServerEndpoint
    val deviceIdProvider: DeviceIdProvider
    val appConfigChecker: id.dagara.app.data.remote.AppConfigChecker
    val tenantLocalIsolationManager: id.dagara.app.data.local.isolation.TenantLocalIsolationManager
    val tenantRecoveryPinVerifier: id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
    val localTenantEmergencyExporter: id.dagara.app.data.local.isolation.LocalTenantEmergencyExporter
    val sessionManager: SessionManager
    val notifCenter: NotifCenter
    val unprintedReceipts: UnprintedReceipts
    val idleLockTracker: IdleLockTracker
    val localDatabase: TbTerminalDatabase
    val databaseGate: DatabaseGate
    val databaseRescueCopy: DatabaseRescueCopy
    val databaseRescuePinVerifier: id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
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
    val newCustomerSender: NewCustomerSender
    val shiftSender: ShiftSender
    val shiftMatcher: ShiftMatcher
    val cashEntryRecorder: CashEntryRecorder
    val shiftActivities: ShiftActivityReader
    val lastShift: LastShiftReader

    /** Ikon mata di Kas shift; diingat selama aplikasi terbuka. */
    val areShiftAmountsHidden: kotlinx.coroutines.flow.MutableStateFlow<Boolean>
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
    val catalogSyncRepository: id.dagara.app.data.sync.catalog.CatalogSyncRepository
    val posCatalogRepository: PosCatalogRepository
    val purchasePriceGuard: PurchasePriceGuard
    val catalogSyncScheduler: id.dagara.app.data.sync.catalog.CatalogSyncScheduler
    val pinUnlockService: PinUnlockService
    val authRepository: AuthRepository
    val cashReconciliationRepository: CashReconciliationRepository
    val quotationRepository: id.dagara.app.data.repository.QuotationRepository
    val checkoutRepository: CheckoutRepository
    val userRepository: UserRepository
    val inventoryRepository: InventoryRepository
    val productCatalogRepository: id.dagara.app.data.repository.ProductCatalogRepository
    val stockCatalogRepository: id.dagara.app.data.repository.StockCatalogRepository
    val stockAdjustmentRepository: id.dagara.app.data.repository.StockAdjustmentRepository
    val unsentSalesRepository: id.dagara.app.data.repository.UnsentSalesRepository
    val productPricingRepository: id.dagara.app.data.repository.ProductPricingRepository
    val productWriteRepository: id.dagara.app.data.repository.ProductWriteRepository
    val importRepository: id.dagara.app.data.repository.v1.ImportRepository
    val purchasingRepository: PurchasingRepository
    val ownerSyncReviewRepository: id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
    val customerRepository: CustomerRepository
    val customerCreditReader: id.dagara.app.data.local.customer.CustomerCreditReader
    val receivableRepository: ReceivableRepository
    val reportsRepository: id.dagara.app.data.repository.v1.ReportsRepository
    val exportRepository: id.dagara.app.data.repository.v1.ExportRepository
    val managerApprovalRepository: ManagerApprovalRepository
    val terminalRepository: id.dagara.app.data.repository.v1.TerminalRepository
    val storeSettingsRepository: id.dagara.app.data.repository.v1.StoreSettingsRepository
    val documentSettingsRepository: id.dagara.app.data.repository.v1.DocumentSettingsRepository
    val businessHoursStore: id.dagara.app.data.hours.BusinessHoursStore
    val shopHours: id.dagara.app.data.hours.ShopHours
    val onlineShiftOpenings: OnlineShiftOpenings
    val businessHoursRepository: id.dagara.app.data.hours.BusinessHoursRepository
    val bankAccountRepository: id.dagara.app.data.repository.v1.BankAccountRepository
    val onboardingRepository: id.dagara.app.data.repository.v1.OnboardingRepository
    val receiptMediaLocalCache: id.dagara.app.data.media.ReceiptMediaLocalCache
    val auditLogRepository: id.dagara.app.data.repository.v1.AuditLogRepository
    val thermalPrinterManager: id.dagara.app.data.printer.ThermalPrinterManager
    val labelPrinter: id.dagara.app.data.printer.label.LabelPrinter
    val labelQueueStore: id.dagara.app.data.printer.label.LabelQueueStore
    val labelPrintJob: id.dagara.app.data.printer.label.LabelPrintJob
    val cashDrawer: id.dagara.app.data.printer.CashDrawer
    val shiftCopyRefresher: id.dagara.app.data.cash.ShiftCopyRefresher
    val receiptPrinter: id.dagara.app.data.printer.ReceiptPrinter
    val paymentProofPrinter: id.dagara.app.data.printer.PaymentProofPrinter
    val salePrinter: id.dagara.app.ui.kasir.berhasil.SalePrinter
    val posReorderBridge: id.dagara.app.ui.checkout.PosReorderBridge
    val activeServerBaseUrlProvider: () -> String
    val mediaAccessTokenProvider: () -> String?
    suspend fun isCurrentUserPinConfirmed(): Boolean
    suspend fun markCurrentUserPinConfirmed()
}

/** Uang laci berubah lewat jawaban server: lacinya dibuka dan angka shift di HP diperbarui. */
fun AppContainer.onServerCashMoved() {
    cashDrawer.open()
    shiftCopyRefresher.refresh()
}

/** Satu cara mencari shift kasir yang terbuka, untuk Kas shift dan Detail struk. */
fun AppContainer.activeShiftFinder(user: SessionUser) = ActiveShiftFinder(
    repository = cashReconciliationRepository,
    sessions = cashSessionLocalDataSource,
    sendOpening = shiftSender::sendOpening,
    localTerminalCode = { terminalReceiptSequenceManager.getCachedTerminalConfig()?.terminalCode },
    cashierName = user.name,
)

/** Tanggal hari ini di zona waktu usaha. */
fun AppContainer.businessToday(): java.time.LocalDate = java.time.LocalDate.now(businessZone())

/** Toko akun yang sedang masuk; `null` bila HP belum pernah menerima pengaturan toko. */
suspend fun AppContainer.currentOutletId(): String? {
    val user = sessionManager.readSessionUser() ?: return null
    return user.outletId ?: localAppSettingsDataSource.getReceiptIdentityExtras(user.tenantId).outletId
}

fun AppContainer.cashierShiftReader(user: SessionUser) =
    CashierShiftReader(activeShiftFinder(user), localCashSessionService, cashierId = user.userId ?: user.name)

class DefaultAppContainer(
    context: Context
) : AppContainer {
    private val appContext = context.applicationContext

    override val serverEndpoint: id.dagara.app.data.remote.ServerEndpoint by lazy {
        id.dagara.app.data.remote.createServerEndpoint(appContext)
    }

    override val deviceIdProvider: DeviceIdProvider by lazy {
        DeviceIdProvider(appContext, serverEndpoint)
    }

    private val networkModule = NetworkModule(
        context = appContext,
        serverEndpoint = serverEndpoint,
        deviceIdProvider = { deviceIdProvider.deviceId },
    )

    override val sessionManager: SessionManager = networkModule.sessionManager

    override val appConfigChecker: id.dagara.app.data.remote.AppConfigChecker by lazy {
        id.dagara.app.data.remote.AppConfigChecker(
            appConfigApiProvider = { networkModule.appConfigApi },
            sessionManager = sessionManager,
            trustedOfflineClock = trustedOfflineClock,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
        )
    }

    private val containerIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Antrean pop up notif; hidup selama aplikasi supaya tidak hilang saat pindah halaman atau HP diputar. */
    override val unprintedReceipts by lazy { UnprintedReceipts() }

    override val notifCenter by lazy { NotifCenter(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }

    private val offlinePinVerifierStore: OfflinePinVerifierStore by lazy {
        EncryptedOfflinePinVerifierStore(appContext)
    }

    init {
        sessionManager.addSessionClearedListener {
            val outgoing = offlinePinVerifierStore.readActiveVerifierRaw()
            offlinePinVerifierStore.clearActiveSessionOnly()
            posReorderBridge.clear()
            idleLockTracker.clearAsync()
            runCatching { catalogSyncScheduler.cancelAll() }
            runCatching { labelPrintJob.onSignedOut() }
            runCatching { salePrinter.onSignedOut() }
            containerIoScope.launch {
                PendingSubmissionScopes.SCREEN_STATE_PREFIXES.forEach { prefix ->
                    runCatching { localDatabase.pendingSubmissionDao().deleteByScopePrefix(prefix) }
                }
                runCatching {
                    tenantLocalIsolationManager.reconcileRecoveryVerifiersOnSessionCleared(outgoing)
                }
            }
        }
    }

    override val localDatabase: TbTerminalDatabase by lazy {
        TbTerminalDatabase.getInstance(appContext)
    }

    private val databaseFiles by lazy { DatabaseFiles(appContext) }

    override val databaseGate: DatabaseGate by lazy {
        DatabaseGate(databaseFiles) { localDatabase }.also { gate -> TbTerminalDatabase.onDamaged = gate::onDamaged }
    }

    override val databaseRescueCopy: DatabaseRescueCopy by lazy {
        DatabaseRescueCopy(databaseFiles, workDirectory = java.io.File(appContext.noBackupFilesDir, "data-stop"))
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
            businessZoneProvider = { businessZone() },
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

    private suspend fun onOfflineSyncCompleted() {
        if (id.dagara.app.data.local.stock.StockRecheck(localDatabase.appSettingDao()).since() != null) catalogSyncScheduler.syncNow()
        tenantLocalIsolationManager.clearRecoveryVerifiersIfNoBlockingData()
    }

    private fun resolveActiveOwnerUserId(): String {
        return sessionManager.resolveOwnerUserId() ?: RoomPendingSubmissionStore.DEFAULT_OWNER_USER_ID
    }

    override val localAppSettingsDataSource: LocalAppSettingsDataSource by lazy {
        LocalAppSettingsDataSource(localDatabase.appSettingDao())
    }

    override val receiptMediaLocalCache: id.dagara.app.data.media.ReceiptMediaLocalCache by lazy {
        id.dagara.app.data.media.ReceiptMediaLocalCache(
            java.io.File(appContext.filesDir, id.dagara.app.data.media.ReceiptMediaLocalCache.DIR_NAME)
        )
    }

    override val thermalPrinterManager: id.dagara.app.data.printer.ThermalPrinterManager by lazy {
        id.dagara.app.data.printer.ThermalPrinterManager(
            localAppSettingsDataSource = localAppSettingsDataSource,
            receiptMediaLocalCache = receiptMediaLocalCache,
            tenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
        )
    }

    override val cashDrawer: id.dagara.app.data.printer.CashDrawer by lazy {
        id.dagara.app.data.printer.CashDrawer(containerIoScope) { thermalPrinterManager.openCashDrawer(appContext) }
    }

    override val shiftCopyRefresher: id.dagara.app.data.cash.ShiftCopyRefresher by lazy {
        id.dagara.app.data.cash.ShiftCopyRefresher(
            scope = containerIoScope,
            repository = cashReconciliationRepository,
            sessions = cashSessionLocalDataSource,
            isCashier = { sessionManager.readSessionUser()?.role.equals("KASIR", ignoreCase = true) },
            matcher = shiftMatcher,
        )
    }

    private val printedReceiptLog: id.dagara.app.data.printer.PrintedReceiptLog by lazy {
        id.dagara.app.data.printer.PrintedReceiptLog(appContext) { sessionManager.readSessionUser()?.tenantId }
    }

    override val receiptPrinter: id.dagara.app.data.printer.ReceiptPrinter by lazy {
        id.dagara.app.data.printer.ReceiptPrinter(
            context = appContext,
            manager = thermalPrinterManager,
            log = printedReceiptLog,
            isCashier = { sessionManager.readSessionUser()?.role.equals("KASIR", ignoreCase = true) },
        )
    }

    override val paymentProofPrinter: id.dagara.app.data.printer.PaymentProofPrinter by lazy {
        id.dagara.app.data.printer.PaymentProofPrinter(appContext, thermalPrinterManager, printedReceiptLog, ::businessZone)
    }

    override val salePrinter: id.dagara.app.ui.kasir.berhasil.SalePrinter by lazy {
        id.dagara.app.ui.kasir.berhasil.SalePrinter(
            context = appContext,
            manager = thermalPrinterManager,
            receipts = receiptPrinter,
            log = printedReceiptLog,
            scope = containerIoScope,
            loadReceipt = { receiptId -> loadSaleReceipt(receiptId)?.detail },
        )
    }

    override val labelPrinter: id.dagara.app.data.printer.label.LabelPrinter by lazy {
        id.dagara.app.data.printer.label.ThermalLabelPrinter(appContext, thermalPrinterManager)
    }

    override val labelQueueStore: id.dagara.app.data.printer.label.LabelQueueStore by lazy {
        id.dagara.app.data.printer.label.PreferencesLabelQueueStore(appContext)
    }

    override val labelPrintJob: id.dagara.app.data.printer.label.LabelPrintJob by lazy {
        id.dagara.app.data.printer.label.LabelPrintJob(labelPrinter, labelQueueStore, containerIoScope).also { job ->
            containerIoScope.launch {
                sessionManager.activeSessionFlow.collect { user -> job.onOwnerChanged(user?.labelOwner()) }
            }
        }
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
            shiftCopies = id.dagara.app.data.cash.ShiftCopyStore(localDatabase.pendingSubmissionDao()),
        )
    }

    override val catalogSyncRepository: id.dagara.app.data.sync.catalog.CatalogSyncRepository by lazy {
        id.dagara.app.data.sync.catalog.CatalogSyncRepository(
            database = localDatabase,
            catalogApiProvider = { networkModule.catalogV1Api },
            settingsApiProvider = { networkModule.settingsV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
            trustedOfflineClock = trustedOfflineClock,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            outletApiProvider = { networkModule.outletV1Api },
            receiptMediaLocalCache = receiptMediaLocalCache,
            storesCost = { sessionManager.readSessionUser()?.canSeeStockValue() == true },
            refreshBusinessHours = { outletId -> businessHoursRepository.load(outletId) },
        )
    }

    override val purchasePriceGuard: PurchasePriceGuard by lazy {
        PurchasePriceGuard(localDatabase.productDao(), localAppSettingsDataSource)
    }

    override val posCatalogRepository: PosCatalogRepository by lazy {
        PosCatalogRepository(
            productDao = localDatabase.productDao(),
            appSettingDao = localDatabase.appSettingDao(),
            syncCatalog = { catalogSyncRepository.syncAll() },
        )
    }

    override val catalogSyncScheduler: id.dagara.app.data.sync.catalog.CatalogSyncScheduler by lazy {
        id.dagara.app.data.sync.catalog.CatalogSyncScheduler(appContext)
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
            zone = ::businessZone,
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

    override fun businessZone(): java.time.ZoneId = runCatching {
        java.time.ZoneId.of(sessionManager.readSessionUser()?.tenantTimezone ?: "Asia/Jakarta")
    }.getOrDefault(id.dagara.app.data.local.receipt.ReceiptNumberFormatter.WIB_ZONE)

    override val localCheckoutService: LocalCheckoutService by lazy {
        LocalCheckoutService(
            database = localDatabase,
            deviceId = deviceIdProvider.deviceId,
            trustedOfflineClock = trustedOfflineClock,
            receiptSequenceManager = terminalReceiptSequenceManager,
            businessZoneProvider = { businessZone() },
        )
    }

    override val v1SyncEngine: V1SyncEngine by lazy {
        V1SyncEngine(
            database = localDatabase,
            apiProvider = { networkModule.syncV1Api },
            deviceId = deviceIdProvider.deviceId,
            onlineOpenings = onlineShiftOpenings,
        )
    }

    override val onlineShiftOpenings: OnlineShiftOpenings by lazy {
        OnlineShiftOpenings(
            dao = localDatabase.appSettingDao(),
            apiProvider = { networkModule.cashSessionV1Api },
            deviceId = deviceIdProvider.deviceId,
        )
    }

    override val shopHours: id.dagara.app.data.hours.ShopHours by lazy {
        id.dagara.app.data.hours.ShopHours(
            outletId = { currentOutletId() },
            repository = businessHoursRepository,
            store = businessHoursStore,
            clockMillis = trustedOfflineClock::nowMillis,
        )
    }

    override val offlineSyncActions: OfflineSyncActions by lazy {
        OfflineSyncActions(
            database = localDatabase,
            engine = v1SyncEngine,
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
            onSyncCompleted = ::onOfflineSyncCompleted,
        )
    }

    override val newCustomerSender: NewCustomerSender by lazy {
        NewCustomerSender(localDatabase, v1SyncEngine, ownerUserIdProvider = { sessionManager.resolveOwnerUserId() })
    }

    private val cashEntryRepository: id.dagara.app.data.repository.CashEntryRepository by lazy {
        id.dagara.app.data.repository.v1.V1CashEntryRepository({ networkModule.cashSessionV1Api }, { deviceIdProvider.deviceId }, backendHealthMonitor)
    }

    override val cashEntryRecorder: CashEntryRecorder by lazy {
        CashEntryRecorder(CashEntrySubmitter(pendingSubmissionStore, cashEntryRepository), localCashExpenseService, localCashSessionService)
    }

    override val shiftActivities: ShiftActivityReader by lazy { ShiftActivityReader(localDatabase, cashEntryRepository) }

    override val areShiftAmountsHidden = kotlinx.coroutines.flow.MutableStateFlow(false)

    override val lastShift: LastShiftReader by lazy {
        LastShiftReader(localDatabase, cashReconciliationRepository, cashSessionLocalDataSource)
    }

    override val shiftMatcher: ShiftMatcher by lazy {
        ShiftMatcher(localDatabase, cashReconciliationRepository, cashSessionLocalDataSource, v1SyncEngine, { sessionManager.resolveOwnerUserId() })
    }

    override val shiftSender: ShiftSender by lazy {
        QueuedShiftSender(localDatabase, v1SyncEngine, ownerUserIdProvider = { sessionManager.resolveOwnerUserId() })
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
            activeTenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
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
            activeTenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
            monotonicClockMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            trustedOfflineClock = trustedOfflineClock,
        )
    }

    override val syncMonitoringRepository: SyncMonitoringRepository by lazy {
        SyncMonitoringRepository(
            syncQueueDao = localDatabase.syncQueueDao(),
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
            onSyncCompleted = ::onOfflineSyncCompleted,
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

    override val idleLockTracker: IdleLockTracker by lazy {
        IdleLockTracker(
            localAppSettingsDataSource = localAppSettingsDataSource,
            elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
            bootCountProvider = { readDeviceBootCount(appContext) },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val tenantLocalIsolationManager: id.dagara.app.data.local.isolation.TenantLocalIsolationManager by lazy {
        id.dagara.app.data.local.isolation.TenantLocalIsolationManager(
            context = appContext,
            database = localDatabase,
            localAppSettingsDataSource = localAppSettingsDataSource,
            offlinePinVerifierStore = offlinePinVerifierStore,
            clearReceiptMediaCacheAction = { receiptMediaLocalCache.clearAll() },
            clearDocumentDraftsAction = {
                id.dagara.app.data.local.document.DocumentSessionStore.clearAllDrafts()
                id.dagara.app.data.local.document.DocumentSessionStore.clearTempDocumentFiles(appContext.cacheDir)
            },
            ioDispatcher = Dispatchers.IO,
        )
    }

    override val tenantRecoveryPinVerifier: id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier by lazy {
        recoveryPinVerifier(revokesAtMaxAttempts = true)
    }

    override val databaseRescuePinVerifier: id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier by lazy {
        recoveryPinVerifier(revokesAtMaxAttempts = false)
    }

    private fun recoveryPinVerifier(revokesAtMaxAttempts: Boolean) = id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier(
        verifierStore = offlinePinVerifierStore,
        ioDispatcher = Dispatchers.IO,
        cryptoDispatcher = Dispatchers.Default,
        elapsedRealtimeMillis = { SystemClock.elapsedRealtime() },
        bootCountProvider = { readDeviceBootCount(appContext) },
        revokesAtMaxAttempts = revokesAtMaxAttempts,
    )

    override val localTenantEmergencyExporter: id.dagara.app.data.local.isolation.LocalTenantEmergencyExporter by lazy {
        id.dagara.app.data.local.isolation.LocalTenantEmergencyExporter(
            database = localDatabase,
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
        id.dagara.app.data.repository.v1.V1CheckoutRepository(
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
        id.dagara.app.data.repository.v1.V1CashReconciliationRepository(
            apiProvider = { networkModule.cashSessionV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
            currentUserIdProvider = { sessionManager.resolveOwnerUserId() },
            backendHealthMonitor = backendHealthMonitor,
            transactionApiProvider = { networkModule.transactionV1Api },
            transactionHistoryCacheStore = transactionHistoryCacheStore,
            zone = ::businessZone,
        )
    }

    override val quotationRepository: id.dagara.app.data.repository.QuotationRepository by lazy {
        id.dagara.app.data.repository.v1.V1QuotationRepository(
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
        id.dagara.app.data.repository.v1.V1InventoryRepository(
            inventoryApiProvider = { networkModule.inventoryV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            productDao = localDatabase.productDao(),
            categoryDao = localDatabase.categoryDao(),
            unitDao = localDatabase.unitDao(),
            unsentStock = id.dagara.app.data.local.stock.UnsentStockReader({ localDatabase.transactionItemDao() }),
        )
    }

    override val stockCatalogRepository: id.dagara.app.data.repository.StockCatalogRepository by lazy {
        id.dagara.app.data.repository.v1.V1StockCatalogRepository({ networkModule.inventoryV1Api })
    }

    override val stockAdjustmentRepository: id.dagara.app.data.repository.StockAdjustmentRepository by lazy {
        id.dagara.app.data.repository.v1.V1StockAdjustmentRepository({ networkModule.inventoryV1Api })
    }

    override val unsentSalesRepository: id.dagara.app.data.repository.UnsentSalesRepository by lazy {
        id.dagara.app.data.repository.LocalUnsentSalesRepository(
            itemDao = { localDatabase.transactionItemDao() },
            activeUserId = { sessionManager.resolveOwnerUserId() },
        )
    }

    override val productCatalogRepository: id.dagara.app.data.repository.ProductCatalogRepository by lazy {
        id.dagara.app.data.repository.v1.V1ProductCatalogRepository(
            inventoryApiProvider = { networkModule.inventoryV1Api },
            productDao = localDatabase.productDao(),
            lastStockSyncProvider = {
                localAppSettingsDataSource.getDeltaCursor(
                    id.dagara.app.data.sync.catalog.CatalogSyncRepository.RESOURCE_STOCK,
                )
            },
        )
    }

    override val productPricingRepository: id.dagara.app.data.repository.ProductPricingRepository by lazy {
        id.dagara.app.data.repository.v1.V1ProductPricingRepository(
            inventoryApiProvider = { networkModule.inventoryV1Api },
            productDao = localDatabase.productDao(),
        )
    }

    override val productWriteRepository: id.dagara.app.data.repository.ProductWriteRepository by lazy {
        id.dagara.app.data.repository.v1.V1ProductWriteRepository(
            inventoryApiProvider = { networkModule.inventoryV1Api },
            productDao = localDatabase.productDao(),
            unsentStock = id.dagara.app.data.local.stock.UnsentStockReader({ localDatabase.transactionItemDao() }),
        )
    }

    override val importRepository: id.dagara.app.data.repository.v1.ImportRepository by lazy {
        id.dagara.app.data.repository.v1.V1ImportRepository(
            importApiProvider = { networkModule.importV1Api },
        )
    }

    override val activeServerBaseUrlProvider: () -> String
        get() = { networkModule.activeBaseUrl() }

    override val mediaAccessTokenProvider: () -> String?
        get() = { networkModule.tokenStore.readAccessToken() }

    override val purchasingRepository: PurchasingRepository by lazy {
        id.dagara.app.data.repository.v1.V1PurchasingRepository(
            purchasingApiProvider = { networkModule.purchasingV1Api },
        )
    }

    override val ownerSyncReviewRepository: id.dagara.app.data.repository.v1.OwnerSyncReviewRepository by lazy {
        id.dagara.app.data.repository.v1.V1OwnerSyncReviewRepository(
            syncApiProvider = { networkModule.syncV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
            zoneIdProvider = {
                val tz = sessionManager.readSessionUser()?.tenantTimezone?.trim().orEmpty()
                runCatching {
                    if (tz.isEmpty()) java.time.ZoneId.of("Asia/Jakarta") else java.time.ZoneId.of(tz)
                }.getOrElse { java.time.ZoneId.of("Asia/Jakarta") }
            },
            productLoader = { id -> networkModule.inventoryV1Api.getProduct(id).body()?.data },
        )
    }

    override val customerCreditReader by lazy {
        id.dagara.app.data.local.customer.CustomerCreditReader(customerLocalDataSource) { localDatabase.receivableDao() }
    }

    override val customerRepository: CustomerRepository by lazy {
        id.dagara.app.data.repository.v1.OfflineCapableCustomerRepository(
            online = id.dagara.app.data.repository.v1.V1CustomerRepository(
                catalogApiProvider = { networkModule.catalogV1Api },
                customerDao = localDatabase.customerDao(),
                deviceIdProvider = { deviceIdProvider.deviceId },
            ),
            localCustomerService = localCustomerService,
            customerLocalDataSource = customerLocalDataSource,
            isOffline = { offlineStatusRepository.isEffectivelyOffline() },
            ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
            newCustomerKeys = id.dagara.app.data.local.customer.NewCustomerKeys(pendingSubmissionStore),
        )
    }

    override val receivableRepository: ReceivableRepository by lazy {
        id.dagara.app.data.repository.v1.V1ReceivableRepository(
            apiProvider = { networkModule.receivableV1Api },
        )
    }

    override val reportsRepository: id.dagara.app.data.repository.v1.ReportsRepository by lazy {
        id.dagara.app.data.repository.v1.V1ReportsRepository(
            reportsApiProvider = { networkModule.reportsV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            membersApiProvider = { networkModule.membersV1Api },
            terminalApiProvider = { networkModule.terminalV1Api },
        )
    }

    override val exportRepository: id.dagara.app.data.repository.v1.ExportRepository by lazy {
        id.dagara.app.data.repository.v1.V1ExportRepository(
            exportsApiProvider = { networkModule.exportsV1Api },
        )
    }

    override val managerApprovalRepository: ManagerApprovalRepository by lazy {
        id.dagara.app.data.repository.v1.V1ManagerApprovalRepository(
            apiProvider = { networkModule.checkoutV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
        )
    }

    override val terminalRepository: id.dagara.app.data.repository.v1.TerminalRepository by lazy {
        id.dagara.app.data.repository.v1.V1TerminalRepository(
            terminalApiProvider = { networkModule.terminalV1Api },
            deviceIdProvider = { deviceIdProvider.deviceId },
        )
    }

    override val storeSettingsRepository: id.dagara.app.data.repository.v1.StoreSettingsRepository by lazy {
        id.dagara.app.data.repository.v1.V1StoreSettingsRepository(
            settingsApiProvider = { networkModule.settingsV1Api },
            outletApiProvider = { networkModule.outletV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
            sessionManager = sessionManager,
            receiptMediaLocalCache = receiptMediaLocalCache,
        )
    }

    override val documentSettingsRepository: id.dagara.app.data.repository.v1.DocumentSettingsRepository by lazy {
        id.dagara.app.data.repository.v1.V1DocumentSettingsRepository(
            settingsApiProvider = { networkModule.settingsV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
            sessionManager = sessionManager,
        )
    }

    override val businessHoursStore: id.dagara.app.data.hours.BusinessHoursStore by lazy {
        id.dagara.app.data.hours.BusinessHoursStore(localDatabase.appSettingDao())
    }

    override val businessHoursRepository: id.dagara.app.data.hours.BusinessHoursRepository by lazy {
        id.dagara.app.data.hours.V1BusinessHoursRepository(
            apiProvider = { networkModule.businessHoursV1Api },
            store = businessHoursStore,
        )
    }

    override val bankAccountRepository: id.dagara.app.data.repository.v1.BankAccountRepository by lazy {
        id.dagara.app.data.repository.v1.V1BankAccountRepository(
            apiProvider = { networkModule.bankAccountV1Api },
            localAppSettingsDataSource = localAppSettingsDataSource,
        )
    }

    override val onboardingRepository: id.dagara.app.data.repository.v1.OnboardingRepository by lazy {
        id.dagara.app.data.repository.v1.V1OnboardingRepository(
            onboardingApiProvider = { networkModule.onboardingV1Api },
        )
    }

    override val auditLogRepository: id.dagara.app.data.repository.v1.AuditLogRepository by lazy {
        id.dagara.app.data.repository.v1.V1AuditLogRepository(
            auditApiProvider = { networkModule.auditV1Api },
        )
    }

    override val posReorderBridge: id.dagara.app.ui.checkout.PosReorderBridge by lazy {
        id.dagara.app.ui.checkout.PosReorderBridge()
    }
}
