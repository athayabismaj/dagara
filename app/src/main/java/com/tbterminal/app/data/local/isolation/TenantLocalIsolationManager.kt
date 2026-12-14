package com.tbterminal.app.data.local.isolation

import android.content.Context
import androidx.room.withTransaction
import androidx.work.WorkManager
import coil.Coil
import com.tbterminal.app.data.auth.OfflinePinVerifierStore
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.local.model.SyncStatus
import com.tbterminal.app.data.local.retention.LocalTempFileCleaner
import com.tbterminal.app.data.sync.SyncWorker
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface TenantIsolationResult {
    data object Allowed : TenantIsolationResult
    data object ClearedAndAllowed : TenantIsolationResult
    data class Blocked(
        val currentTenantId: String?,
        val currentTenantName: String?,
        val pendingSyncCount: Int,
        val failedSyncCount: Int,
        val inReviewSyncCount: Int,
        val pendingSubmissionsCount: Int,
        val openCashSessionsCount: Int,
    ) : TenantIsolationResult {
        val totalBlockingSyncCount: Int
            get() = pendingSyncCount + failedSyncCount + inReviewSyncCount + pendingSubmissionsCount

        fun toIndonesianMessage(): String {
            val parts = mutableListOf<String>()
            if (totalBlockingSyncCount > 0) {
                parts += "$totalBlockingSyncCount transaksi/data menunggu sinkronisasi"
            }
            if (openCashSessionsCount > 0) {
                parts += "$openCashSessionsCount sesi kas masih terbuka"
            }
            val summary = parts.joinToString(" dan ").ifBlank { "data lokal belum selesai disinkronkan" }
            val storeLabel = currentTenantName?.takeIf(String::isNotBlank)?.let { " di usaha \"$it\"" }.orEmpty()
            return "Tidak dapat berpindah usaha karena masih ada $summary$storeLabel. Sinkronkan atau tutup sesi terlebih dahulu."
        }
    }
}

/**
 * Enforces per-tenant local storage isolation:
 * - Same tenant, different user -> keep master data & sync queues intact.
 * - Different tenant with PENDING/FAILED/IN_REVIEW sync items, pending submissions, or OPEN cash sessions -> block.
 * - Different tenant & clean -> cancel sync WorkManager jobs, clear all business Room tables, image/temp caches,
 *   tenant-scoped settings (including terminal config), and offline PIN verifiers before switching tenant.
 */
class TenantLocalIsolationManager(
    private val database: TbTerminalDatabase,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val offlinePinVerifierStore: OfflinePinVerifierStore,
    private val cacheDirectoriesProvider: () -> List<File> = { emptyList() },
    private val filesDirProvider: () -> File? = { null },
    private val cancelSyncWorkAction: () -> Unit = {},
    private val clearCoilMemoryCacheAction: () -> Unit = {},
    private val clearReceiptMediaCacheAction: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()

    constructor(
        context: Context,
        database: TbTerminalDatabase,
        localAppSettingsDataSource: LocalAppSettingsDataSource,
        offlinePinVerifierStore: OfflinePinVerifierStore,
        clearReceiptMediaCacheAction: () -> Unit = {},
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        database = database,
        localAppSettingsDataSource = localAppSettingsDataSource,
        offlinePinVerifierStore = offlinePinVerifierStore,
        cacheDirectoriesProvider = {
            listOfNotNull(context.applicationContext.cacheDir, context.applicationContext.externalCacheDir)
                .distinctBy { it.absolutePath }
        },
        filesDirProvider = { context.applicationContext.filesDir },
        cancelSyncWorkAction = {
            kotlin.runCatching {
                val wm = WorkManager.getInstance(context.applicationContext)
                wm.cancelUniqueWork(SyncWorker.WORK_NAME)
                wm.cancelUniqueWork(SyncWorker.DELAYED_WORK_NAME)
                wm.cancelUniqueWork(SyncWorker.SYNC_NOW_WORK_NAME)
            }
            Unit
        },
        clearCoilMemoryCacheAction = {
            kotlin.runCatching {
                val loader = Coil.imageLoader(context.applicationContext)
                loader.memoryCache?.clear()
            }
            Unit
        },
        clearReceiptMediaCacheAction = clearReceiptMediaCacheAction,
        ioDispatcher = ioDispatcher,
    )

    suspend fun prepareForTenant(
        targetTenantId: String,
        targetTenantCode: String? = null,
        targetTenantName: String? = null,
    ): TenantIsolationResult = withContext(ioDispatcher) {
        val normalizedTargetId = targetTenantId.trim()
        if (normalizedTargetId.isEmpty()) {
            return@withContext TenantIsolationResult.Allowed
        }

        mutex.withLock {
            val currentTenantId = localAppSettingsDataSource.getActiveTenantId()
            val currentTenantName = localAppSettingsDataSource.getActiveTenantName()
                ?: localAppSettingsDataSource.getActiveTenantCode()

            if (!currentTenantId.isNullOrBlank() && currentTenantId.equals(normalizedTargetId, ignoreCase = true)) {
                localAppSettingsDataSource.setActiveTenant(
                    tenantId = normalizedTargetId,
                    tenantCode = targetTenantCode?.trim().orEmpty(),
                    tenantName = targetTenantName?.trim().orEmpty(),
                )
                return@withLock TenantIsolationResult.Allowed
            }

            if (currentTenantId.isNullOrBlank()) {
                localAppSettingsDataSource.setActiveTenant(
                    tenantId = normalizedTargetId,
                    tenantCode = targetTenantCode?.trim().orEmpty(),
                    tenantName = targetTenantName?.trim().orEmpty(),
                )
                return@withLock TenantIsolationResult.Allowed
            }

            val syncQueueDao = database.syncQueueDao()
            val pendingSyncCount = syncQueueDao.countByStatus(SyncStatus.PENDING)
            val failedSyncCount = syncQueueDao.countByStatus(SyncStatus.FAILED)
            val inReviewSyncCount = syncQueueDao.countByStatus(SyncStatus.IN_REVIEW)
            val pendingSubmissionsCount = database.pendingSubmissionDao().getAll().size
            val openCashSessionsCount = database.cashSessionDao().countOpenSessions()

            if (pendingSyncCount > 0 ||
                failedSyncCount > 0 ||
                inReviewSyncCount > 0 ||
                pendingSubmissionsCount > 0 ||
                openCashSessionsCount > 0
            ) {
                return@withLock TenantIsolationResult.Blocked(
                    currentTenantId = currentTenantId,
                    currentTenantName = currentTenantName,
                    pendingSyncCount = pendingSyncCount,
                    failedSyncCount = failedSyncCount,
                    inReviewSyncCount = inReviewSyncCount,
                    pendingSubmissionsCount = pendingSubmissionsCount,
                    openCashSessionsCount = openCashSessionsCount,
                )
            }

            cancelSyncWorkAction()
            clearBusinessDatabaseTables()
            localAppSettingsDataSource.clearTenantScopedSettings()
            offlinePinVerifierStore.clearAll()
            clearCachesAndTempFiles()

            localAppSettingsDataSource.setActiveTenant(
                tenantId = normalizedTargetId,
                tenantCode = targetTenantCode?.trim().orEmpty(),
                tenantName = targetTenantName?.trim().orEmpty(),
            )

            TenantIsolationResult.ClearedAndAllowed
        }
    }

    private suspend fun clearBusinessDatabaseTables() {
        database.withTransaction {
            val sqlDb = database.openHelper.writableDatabase
            BUSINESS_TABLES.forEach { table ->
                sqlDb.execSQL("DELETE FROM $table")
            }
        }
    }

    private fun clearCachesAndTempFiles() {
        clearCoilMemoryCacheAction()
        clearReceiptMediaCacheAction()
        filesDirProvider()?.let { filesDir ->
            val receiptMediaDir = File(filesDir, com.tbterminal.app.data.media.ReceiptMediaLocalCache.DIR_NAME)
            if (receiptMediaDir.exists()) {
                runCatching { receiptMediaDir.deleteRecursively() }
            }
        }
        cacheDirectoriesProvider().forEach { root ->
            if (!root.exists() || !root.isDirectory) return@forEach
            val imageCacheDir = File(root, IMAGE_CACHE_DIR)
            if (imageCacheDir.exists()) {
                runCatching { imageCacheDir.deleteRecursively() }
            }
            TEMP_SUBDIRS.forEach { subdir ->
                val dir = File(root, subdir)
                if (dir.exists()) {
                    runCatching { dir.deleteRecursively() }
                }
            }
        }
        LocalTempFileCleaner.cleanLegacyBackupArtifacts(
            filesDir = filesDirProvider(),
            cacheDir = cacheDirectoriesProvider().firstOrNull(),
        )
    }

    private companion object {
        const val IMAGE_CACHE_DIR = "image_cache"
        val TEMP_SUBDIRS = listOf("camera", "pdf", "receipts", "struk", "exports", "temp")
        val BUSINESS_TABLES = listOf(
            "local_transaction_items",
            "local_payments",
            "local_transactions",
            "local_receivables",
            "local_cash_expenses",
            "local_cash_sessions",
            "sync_queue",
            "pending_submissions",
            "checkout_drafts",
            "cached_server_transactions",
            "local_receipt_counters",
            "local_products",
            "local_categories",
            "local_units",
            "local_customers",
        )
    }
}
