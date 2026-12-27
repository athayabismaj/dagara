package id.dagara.app.data.local.isolation

import android.content.Context
import androidx.room.withTransaction
import androidx.work.WorkManager
import coil.Coil
import id.dagara.app.data.auth.OfflinePinVerifierRecord
import id.dagara.app.data.auth.OfflinePinVerifierStore
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.retention.LocalTempFileCleaner
import id.dagara.app.data.sync.SyncWorker
import id.dagara.app.data.sync.catalog.CatalogSyncWorker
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
        val currentTenantCode: String? = null,
        val parkedOrders: List<ParkedOrders> = emptyList(),
    ) : TenantIsolationResult {
        val totalBlockingSyncCount: Int
            get() = pendingSyncCount + failedSyncCount + inReviewSyncCount + pendingSubmissionsCount

        /** Tidak ada yang bisa dikirim: hanya kasirnya yang bisa menyelesaikan pesanannya. */
        val isOnlyParkedOrders: Boolean
            get() = parkedOrders.isNotEmpty() && totalBlockingSyncCount == 0 && openCashSessionsCount == 0

        fun toIndonesianMessage(): String {
            val unfinished = listOfNotNull(
                "$totalBlockingSyncCount data belum terkirim".takeIf { totalBlockingSyncCount > 0 },
                "$openCashSessionsCount shift belum ditutup".takeIf { openCashSessionsCount > 0 },
                parkedOrdersText(),
            ).joinToString(" dan ").ifBlank { "data yang belum terkirim" }
            val store = currentTenantName?.takeIf(String::isNotBlank)?.let { "Usaha $it" } ?: "Usaha sebelumnya"
            val nextStep = when {
                parkedOrders.isEmpty() -> "Selesaikan dulu supaya tidak ada transaksi yang hilang."
                else -> "Pesanan itu hanya ada di HP ini. Minta kasirnya masuk lagi ke usaha itu, lalu selesaikan atau hapus pesanannya."
            }
            return "$store masih punya $unfinished di HP ini. $nextStep"
        }

        private fun parkedOrdersText(): String? {
            if (parkedOrders.isEmpty()) return null
            val perCashier = parkedOrders.joinToString { "${it.cashierName ?: "akun lain"} ${it.count}" }
            return "${parkedOrders.sumOf { it.count }} transaksi diparkir ($perCashier)"
        }
    }
}

/**
 * Enforces per-tenant local storage isolation:
 * - Same tenant, different user -> keep master data & sync queues intact.
 * - Different tenant with PENDING/FAILED/IN_REVIEW sync items, pending submissions, OPEN cash sessions, or parked orders -> block.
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
    private val clearDocumentDraftsAction: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()

    constructor(
        context: Context,
        database: TbTerminalDatabase,
        localAppSettingsDataSource: LocalAppSettingsDataSource,
        offlinePinVerifierStore: OfflinePinVerifierStore,
        clearReceiptMediaCacheAction: () -> Unit = {},
        clearDocumentDraftsAction: () -> Unit = {},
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
                wm.cancelUniqueWork(CatalogSyncWorker.PERIODIC_WORK_NAME)
                wm.cancelUniqueWork(CatalogSyncWorker.NOW_WORK_NAME)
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
        clearDocumentDraftsAction = clearDocumentDraftsAction,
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
            val currentTenantCode = localAppSettingsDataSource.getActiveTenantCode()
            val currentTenantName = localAppSettingsDataSource.getActiveTenantName()
                ?: currentTenantCode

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

            val counts = readBlockingCounts()

            if (counts.hasAnyBlockingData) {
                return@withLock TenantIsolationResult.Blocked(
                    currentTenantId = currentTenantId,
                    currentTenantName = currentTenantName,
                    pendingSyncCount = counts.pendingSyncCount,
                    failedSyncCount = counts.failedSyncCount,
                    inReviewSyncCount = counts.inReviewSyncCount,
                    pendingSubmissionsCount = counts.pendingSubmissionsCount,
                    openCashSessionsCount = counts.openCashSessionsCount,
                    currentTenantCode = currentTenantCode,
                    parkedOrders = counts.parkedOrders,
                )
            }

            performTenantDataWipe()

            localAppSettingsDataSource.setActiveTenant(
                tenantId = normalizedTargetId,
                tenantCode = targetTenantCode?.trim().orEmpty(),
                tenantName = targetTenantName?.trim().orEmpty(),
            )

            TenantIsolationResult.ClearedAndAllowed
        }
    }

    suspend fun hasBlockingLocalData(): Boolean = withContext(ioDispatcher) {
        readBlockingCounts().hasAnyBlockingData
    }

    data class TenantBlockingSummary(
        val openCashSessionsCount: Int = 0,
        val unsyncedDataCount: Int = 0,
    )

    /**
     * Pengingat sebelum keluar akun. Kiriman yang belum pasti hanya diingatkan ke pemiliknya ([ownerUserId]);
     * pindah usaha tetap menghitung kiriman semua pengguna. Transaksi diparkir tidak disebut, karena tetap ada setelah keluar.
     */
    suspend fun readBlockingSummary(ownerUserId: String?): TenantBlockingSummary = withContext(ioDispatcher) {
        val owner = ownerUserId?.trim().orEmpty()
        val counts = readBlockingCounts { it.ownerUserId.trim() == owner }
        TenantBlockingSummary(
            openCashSessionsCount = counts.openCashSessionsCount,
            unsyncedDataCount = counts.totalBlockingSyncCount,
        )
    }

    /**
     * Retains recovery PIN verifiers after logout ONLY while the old tenant still has
     * unsynced data or an open cash session; otherwise wipes recovery verifiers immediately.
     */
    suspend fun reconcileRecoveryVerifiersOnSessionCleared(
        outgoingActiveVerifier: OfflinePinVerifierRecord?,
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            if (readBlockingCounts().hasAnyBlockingData) {
                val activeTenantId = localAppSettingsDataSource.getActiveTenantId()
                if (outgoingActiveVerifier != null &&
                    !outgoingActiveVerifier.tenantId.isNullOrBlank() &&
                    (activeTenantId.isNullOrBlank() ||
                        outgoingActiveVerifier.tenantId.equals(activeTenantId, ignoreCase = true))
                ) {
                    offlinePinVerifierStore.saveTenantRecoveryVerifier(outgoingActiveVerifier)
                }
            } else {
                offlinePinVerifierStore.clearTenantRecoveryVerifiers(null)
            }
        }
    }

    /** Automatically clears recovery PIN verifiers once all pending/open local data finishes syncing. */
    suspend fun clearRecoveryVerifiersIfNoBlockingData() = withContext(ioDispatcher) {
        mutex.withLock {
            if (!readBlockingCounts().hasAnyBlockingData) {
                offlinePinVerifierStore.clearTenantRecoveryVerifiers(null)
            }
        }
    }

    /**
     * Penghapusan setelah PIN cocok, salinan data terbukti tersimpan dan terbaca, dan kata HAPUS diketik.
     */
    suspend fun forceClearOldTenantAfterExport(
        expectedTenantId: String?,
        pinVerified: Boolean,
        exportCompleted: Boolean,
        confirmationText: String,
    ) = withContext(ioDispatcher) {
        require(pinVerified) { "PIN usaha lama harus cocok sebelum menghapus data." }
        require(exportCompleted) { "Salinan data harus tersimpan dan terbaca sebelum menghapus data." }
        require(confirmationText == CONFIRM_DELETE_KEYWORD) {
            "Ketik $CONFIRM_DELETE_KEYWORD untuk menghapus data."
        }
        mutex.withLock {
            val activeTenantId = localAppSettingsDataSource.getActiveTenantId()
            if (!expectedTenantId.isNullOrBlank() && !activeTenantId.isNullOrBlank()) {
                require(activeTenantId.equals(expectedTenantId.trim(), ignoreCase = true)) {
                    "Usaha di HP ini sudah berganti. Tutup lalu ulangi."
                }
            }
            performTenantDataWipe()
        }
    }

    private suspend fun performTenantDataWipe() {
        cancelSyncWorkAction()
        clearBusinessDatabaseTables()
        localAppSettingsDataSource.clearTenantScopedSettings()
        offlinePinVerifierStore.clearAllIncludingRecovery()
        clearCachesAndTempFiles()
    }

    private suspend fun readBlockingCounts(
        countsSubmission: (PendingSubmissionEntity) -> Boolean = { true },
    ): BlockingCounts {
        // Semua status `isUnsent` harus terhitung: data yang tidak terhitung ikut terhapus saat pindah usaha.
        val syncQueueDao = database.syncQueueDao()
        return BlockingCounts(
            pendingSyncCount = syncQueueDao.countByStatus(SyncStatus.PENDING) + syncQueueDao.countByStatus(SyncStatus.SYNCING),
            failedSyncCount = syncQueueDao.countByStatus(SyncStatus.FAILED) + syncQueueDao.countByStatus(SyncStatus.CONFLICT),
            inReviewSyncCount = syncQueueDao.countByStatus(SyncStatus.IN_REVIEW),
            pendingSubmissionsCount = database.pendingSubmissionDao().getAll()
                .count { !PendingSubmissionScopes.isScreenState(it.scope) && countsSubmission(it) },
            openCashSessionsCount = database.cashSessionDao().countOpenSessions(),
            parkedOrders = readParkedOrders(database.checkoutDraftDao(), localAppSettingsDataSource.userNames),
        )
    }

    private data class BlockingCounts(
        val pendingSyncCount: Int,
        val failedSyncCount: Int,
        val inReviewSyncCount: Int,
        val pendingSubmissionsCount: Int,
        val openCashSessionsCount: Int,
        val parkedOrders: List<ParkedOrders>,
    ) {
        val totalBlockingSyncCount: Int
            get() = pendingSyncCount + failedSyncCount + inReviewSyncCount + pendingSubmissionsCount

        val hasAnyBlockingData: Boolean
            get() = totalBlockingSyncCount > 0 || openCashSessionsCount > 0 || parkedOrders.isNotEmpty()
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
        clearDocumentDraftsAction()
        filesDirProvider()?.let { filesDir ->
            val receiptMediaDir = File(filesDir, id.dagara.app.data.media.ReceiptMediaLocalCache.DIR_NAME)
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

    companion object {
        const val CONFIRM_DELETE_KEYWORD = "HAPUS"
        private const val IMAGE_CACHE_DIR = "image_cache"
        val TEMP_SUBDIRS = listOf("camera", "pdf", "receipts", "struk", "exports", "temp", "documents")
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
