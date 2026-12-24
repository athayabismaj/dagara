package id.dagara.app.data.sync

import id.dagara.app.data.local.dao.CashExpenseDao
import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.dao.SyncQueueDao
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

enum class OfflineConnectionStatus {
    ONLINE,
    OFFLINE,
    SYNCING,
    SYNC_FAILED
}

data class OfflineStatus(
    val connectionStatus: OfflineConnectionStatus = OfflineConnectionStatus.ONLINE,
    val isOnline: Boolean = true,
    val isInternetOnline: Boolean = true,
    val isServerReachable: Boolean = false,
    val internetStatus: InternetStatus = InternetStatus.ONLINE,
    val backendStatus: BackendStatus = BackendStatus.UNKNOWN,
    val dataSourceStatus: DataSourceStatus = DataSourceStatus.SERVER,
    val syncStatusView: SyncStatusView = SyncStatusView.IDLE,
    val appDataMode: AppDataMode = AppDataMode.SYNC_SERVER,
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
    val otherUsersPendingSyncCount: Int = 0,
    val pendingSubmissionCount: Int = 0,
) {
    val totalSyncBadgeCount: Int
        get() = pendingSyncCount + pendingSubmissionCount
}

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineStatusRepository(
    private val networkMonitor: NetworkConnectivity,
    private val backendHealthMonitor: BackendHealthMonitor,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    syncQueueDao: SyncQueueDao,
    private val cashSessionDao: CashSessionDao? = null,
    private val transactionDao: TransactionDao? = null,
    private val cashExpenseDao: CashExpenseDao? = null,
    activeUserIdFlow: Flow<String?>? = null,
    private val pendingSubmissionDao: PendingSubmissionDao? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicClockMillis: () -> Long = clockMillis,
    private val bootCountProvider: () -> Long? = { 1L },
    private val activeTenantIdProvider: () -> String? = { null },
) {
    private val connectivityStatus: Flow<ConnectivityStatus> = combine(
        networkMonitor.observeOnline(),
        backendHealthMonitor.status,
        localAppSettingsDataSource.observeDataMode()
    ) { isOnline, backendStatus, dataMode ->
        ConnectivityStatus(isOnline, backendStatus, dataMode)
    }

    private val syncQueueStatus: Flow<SyncQueueStatus> = if (activeUserIdFlow == null) {
        combine(
            syncQueueDao.observePendingCount(SyncStatus.SYNCED),
            syncQueueDao.observeCountByStatus(SyncStatus.FAILED),
            syncQueueDao.observeCountByStatus(SyncStatus.SYNCING)
        ) { pendingCount, failedCount, syncingCount ->
            SyncQueueStatus(pendingCount, failedCount, syncingCount, otherUsersPendingSyncCount = 0)
        }
    } else {
        combine(
            syncQueueDao.observeQueue(),
            cashSessionDao?.observeSessions() ?: flowOf(emptyList()),
            activeUserIdFlow,
        ) { queue, sessions, activeUserId ->
            val partitioned = partitionSyncQueueByUser(
                queue = queue,
                activeUserId = activeUserId,
                sessions = sessions,
                cashSessionDao = cashSessionDao,
                transactionDao = transactionDao,
                cashExpenseDao = cashExpenseDao,
                applyIsolationFilter = true,
            )
            SyncQueueStatus(
                pendingCount = partitioned.ownItems.count { it.status != SyncStatus.SYNCED },
                failedCount = partitioned.ownItems.count { it.status == SyncStatus.FAILED },
                syncingCount = partitioned.ownItems.count { it.status == SyncStatus.SYNCING },
                otherUsersPendingSyncCount = partitioned.otherUsersPendingSyncCount,
            )
        }
    }

    private val pendingSubmissionCountFlow: Flow<Int> =
        if (activeUserIdFlow == null || pendingSubmissionDao == null) {
            flowOf(0)
        } else {
            activeUserIdFlow
                .distinctUntilChanged()
                .flatMapLatest { activeUserId ->
                    val normalizedOwner = activeUserId?.trim()?.takeIf(String::isNotBlank)
                    if (normalizedOwner == null) {
                        flowOf(0)
                    } else {
                        pendingSubmissionDao.observeForOwner(normalizedOwner).map { entities ->
                            val wallNow = clockMillis()
                            val elapsedNow = monotonicClockMillis()
                            val bootNow = bootCountProvider()
                            entities.count { entity ->
                                isUserPendingSubmissionScope(entity.scope, activeTenantIdProvider()) &&
                                    isPendingSubmissionActive(
                                        entity = entity,
                                        wallNow = wallNow,
                                        elapsedNow = elapsedNow,
                                        bootNow = bootNow,
                                    )
                            }
                        }
                    }
                }
        }

    val status: Flow<OfflineStatus> = combine(
        connectivityStatus,
        syncQueueStatus,
        pendingSubmissionCountFlow,
    ) { connectivity, syncQueue, pendingSubmissionCount ->
        val isOnline = connectivity.isOnline
        val backendStatus = connectivity.backendStatus
        val dataMode = connectivity.dataMode
        val pendingCount = syncQueue.pendingCount
        val failedCount = syncQueue.failedCount
        val syncingCount = syncQueue.syncingCount
        val otherUsersPendingCount = syncQueue.otherUsersPendingSyncCount
        val connectionStatus = when {
            syncingCount > 0 -> OfflineConnectionStatus.SYNCING
            failedCount > 0 -> OfflineConnectionStatus.SYNC_FAILED
            isOnline -> OfflineConnectionStatus.ONLINE
            else -> OfflineConnectionStatus.OFFLINE
        }
        val internetStatus = if (isOnline) InternetStatus.ONLINE else InternetStatus.OFFLINE
        val syncStatusView = when {
            syncingCount > 0 -> SyncStatusView.SYNCING
            failedCount > 0 -> SyncStatusView.FAILED
            else -> SyncStatusView.IDLE
        }
        val dataSourceStatus = when {
            dataMode == AppDataMode.OFFLINE_ONLY -> DataSourceStatus.LOCAL_ONLY
            backendStatus == BackendStatus.CONNECTED -> DataSourceStatus.SERVER
            else -> DataSourceStatus.CACHE
        }

        OfflineStatus(
            connectionStatus = connectionStatus,
            isOnline = isOnline,
            isInternetOnline = isOnline,
            isServerReachable = backendStatus == BackendStatus.CONNECTED,
            internetStatus = internetStatus,
            backendStatus = backendStatus,
            dataSourceStatus = dataSourceStatus,
            syncStatusView = syncStatusView,
            appDataMode = dataMode,
            pendingSyncCount = pendingCount,
            failedSyncCount = failedCount,
            otherUsersPendingSyncCount = otherUsersPendingCount,
            pendingSubmissionCount = pendingSubmissionCount,
        )
    }.distinctUntilChanged()

    fun isOnline(): Boolean = networkMonitor.isOnline()

    fun currentBackendStatus(): BackendStatus = backendHealthMonitor.status.value

    fun isKnownOfflineOrUnreachable(): Boolean {
        return !isOnline() || currentBackendStatus() == BackendStatus.UNREACHABLE
    }

    suspend fun isEffectivelyOffline(): Boolean {
        return isKnownOfflineOrUnreachable() ||
            localAppSettingsDataSource.getDataMode() == AppDataMode.OFFLINE_ONLY
    }

    suspend fun refreshBackendHealth(force: Boolean = false): BackendStatus {
        return backendHealthMonitor.refresh(force = force)
    }

    fun refreshBackendHealthAsync(force: Boolean = false) {
        backendHealthMonitor.refreshAsync(force = force)
    }

    fun markBackendConnected() {
        backendHealthMonitor.markConnected()
    }

    fun markBackendUnreachable() {
        backendHealthMonitor.markUnreachable()
    }

    fun isBackendHealthStale(): Boolean {
        return backendHealthMonitor.isStale()
    }
}

private data class ConnectivityStatus(
    val isOnline: Boolean,
    val backendStatus: BackendStatus,
    val dataMode: AppDataMode
)

private data class SyncQueueStatus(
    val pendingCount: Int,
    val failedCount: Int,
    val syncingCount: Int,
    val otherUsersPendingSyncCount: Int = 0,
)

/** Offline efektif untuk UI kasir: tanpa internet, server tak terjangkau, atau mode data lokal. */
fun OfflineStatus.isEffectivelyOffline(): Boolean =
    !isInternetOnline ||
        internetStatus == InternetStatus.OFFLINE ||
        backendStatus == BackendStatus.UNREACHABLE ||
        appDataMode == AppDataMode.OFFLINE_ONLY
