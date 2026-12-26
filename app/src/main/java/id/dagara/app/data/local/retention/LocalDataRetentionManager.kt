package id.dagara.app.data.local.retention

import android.util.Log
import androidx.room.withTransaction
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.sync.OfflineSyncCoordinator
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.sync.isPendingSubmissionActive
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class LocalRetentionReport(
    val executedAtMillis: Long,
    val deletedTransactions: Int = 0,
    val deletedTransactionItems: Int = 0,
    val deletedPayments: Int = 0,
    val deletedReceivables: Int = 0,
    val deletedCashExpenses: Int = 0,
    val deletedCashSessions: Int = 0,
    val deletedSyncQueueItems: Int = 0,
    val deletedPendingSubmissions: Int = 0,
    val deletedAuditLogs: Int = 0,
    val deletedReceiptCounters: Int = 0,
    val deletedTempFiles: Int = 0,
    val reclaimedTempBytes: Long = 0L,
    val staleParkedCartsOver7Days: Int = 0,
    val staleDraftRowsOver7Days: Int = 0,
    val freelistCount: Long = 0L,
    val pageSizeBytes: Long = 0L,
    val reclaimableDbBytes: Long = 0L,
    val walCheckpointTruncated: Boolean = false,
)

sealed interface LocalRetentionRunResult {
    data class Executed(val report: LocalRetentionReport) : LocalRetentionRunResult
    data class Throttled(val lastRunAtMillis: Long) : LocalRetentionRunResult
}

@Serializable
private data class RetentionHeldCartsWrapper(
    val carts: List<RetentionHeldCartEntry> = emptyList(),
)

@Serializable
private data class RetentionHeldCartEntry(
    val createdAt: Long = 0L,
)

/**
 * Performs throttled, sync-safe retention cleanup of synced and expired local Room records
 * and temporary cache files without touching any unsynced data or active session chains.
 */
class LocalDataRetentionManager(
    private val database: TbTerminalDatabase,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val tempFileCleaner: LocalTempFileCleaner,
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicClockMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val bootCountProvider: () -> Long? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val isDebugBuild: Boolean = BuildConfig.DEBUG,
    private val logger: (String) -> Unit = ::defaultRetentionLogger,
) {
    suspend fun runThrottledRetentionIfDue(nowMillis: Long? = null): LocalRetentionRunResult =
        withContext(ioDispatcher) {
            val effectiveNow = resolveNowMillis(nowMillis)
            val lastRun = runSuspendCatching {
                localAppSettingsDataSource.getLocalDataLastRetentionAt()
            }.getOrNull()
            if (lastRun != null &&
                effectiveNow >= lastRun &&
                (effectiveNow - lastRun) < LocalRetentionPolicy.THROTTLE_MILLIS
            ) {
                return@withContext LocalRetentionRunResult.Throttled(lastRun)
            }

            val report = runRetentionUnlockedAndLocked(effectiveNow)
            runSuspendCatching {
                localAppSettingsDataSource.setLocalDataLastRetentionAt(effectiveNow)
            }
            LocalRetentionRunResult.Executed(report)
        }

    suspend fun runRetentionNow(nowMillis: Long? = null): LocalRetentionReport =
        withContext(ioDispatcher) {
            val effectiveNow = resolveNowMillis(nowMillis)
            runRetentionUnlockedAndLocked(effectiveNow)
        }

    private suspend fun resolveNowMillis(override: Long?): Long {
        if (override != null) return override
        return trustedOfflineClock?.readValidNowMillis() ?: clockMillis()
    }

    private suspend fun runRetentionUnlockedAndLocked(effectiveNow: Long): LocalRetentionReport {
        val dbResult = OfflineSyncCoordinator.withMaintenanceLock {
            val counts = database.withTransaction {
                executeDatabaseRetentionInTransaction(effectiveNow)
            }
            val walStats = runSuspendCatching {
                checkpointWalAndReadFreelist()
            }.getOrDefault(WalCheckpointStats())
            counts to walStats
        }

        val tempResult = runSuspendCatching {
            tempFileCleaner.cleanExpiredTempFiles(effectiveNow)
        }.getOrDefault(TempFileCleanupResult())

        val (counts, walStats) = dbResult
        val report = LocalRetentionReport(
            executedAtMillis = effectiveNow,
            deletedTransactions = counts.deletedTransactions,
            deletedTransactionItems = counts.deletedTransactionItems,
            deletedPayments = counts.deletedPayments,
            deletedReceivables = counts.deletedReceivables,
            deletedCashExpenses = counts.deletedCashExpenses,
            deletedCashSessions = counts.deletedCashSessions,
            deletedSyncQueueItems = counts.deletedSyncQueueItems,
            deletedPendingSubmissions = counts.deletedPendingSubmissions,
            deletedAuditLogs = counts.deletedAuditLogs,
            deletedReceiptCounters = counts.deletedReceiptCounters,
            deletedTempFiles = tempResult.deletedFileCount,
            reclaimedTempBytes = tempResult.reclaimedBytes,
            staleParkedCartsOver7Days = counts.staleParkedCartsOver7Days,
            staleDraftRowsOver7Days = counts.staleDraftRowsOver7Days,
            freelistCount = walStats.freelistCount,
            pageSizeBytes = walStats.pageSizeBytes,
            reclaimableDbBytes = walStats.freelistCount * walStats.pageSizeBytes,
            walCheckpointTruncated = walStats.walCheckpointTruncated,
        )
        logReport(report)
        return report
    }

    private suspend fun executeDatabaseRetentionInTransaction(effectiveNow: Long): DbRetentionCounts {
        val txCutoff = effectiveNow - LocalRetentionPolicy.TRANSACTION_RETENTION_MILLIS
        val sessionCutoff = effectiveNow - LocalRetentionPolicy.CASH_SESSION_RETENTION_MILLIS
        val syncQueueCutoff = effectiveNow - LocalRetentionPolicy.SYNC_QUEUE_RETENTION_MILLIS
        val auditLogCutoff = effectiveNow - LocalRetentionPolicy.AUDIT_LOG_RETENTION_MILLIS
        val draftStaleCutoff = effectiveNow - LocalRetentionPolicy.STALE_DRAFT_REPORT_AGE_MILLIS

        val cashSessionDao = database.cashSessionDao()
        val transactionDao = database.transactionDao()
        val transactionItemDao = database.transactionItemDao()
        val paymentDao = database.paymentDao()
        val receivableDao = database.receivableDao()
        val cashExpenseDao = database.cashExpenseDao()
        val syncQueueDao = database.syncQueueDao()
        val pendingSubmissionDao = database.pendingSubmissionDao()
        val receiptCounterDao = database.receiptCounterDao()
        val checkoutDraftDao = database.checkoutDraftDao()

        val protectedSessionIds = cashSessionDao.getProtectedSessionIds().toSet()

        val eligibleTxIds = transactionDao
            .getSyncedRetentionCandidatesOlderThan(txCutoff)
            .asSequence()
            .filter { candidate ->
                candidate.cashSessionLocalId == null || candidate.cashSessionLocalId !in protectedSessionIds
            }
            .map { it.localId }
            .distinct()
            .toList()

        var deletedItems = 0
        var deletedPayments = 0
        var deletedReceivables = 0
        var deletedTransactions = 0
        for (chunk in eligibleTxIds.chunked(LocalRetentionPolicy.SQLITE_BIND_CHUNK_SIZE)) {
            deletedItems += transactionItemDao.deleteByTransactionLocalIds(chunk)
            deletedPayments += paymentDao.deleteByTransactionLocalIds(chunk)
            deletedReceivables += receivableDao.deleteSettledByTransactionLocalIds(chunk)
            deletedTransactions += transactionDao.deleteByLocalIds(chunk)
        }
        deletedItems += transactionItemDao.deleteOrphanedSyncedOlderThan(txCutoff)
        deletedPayments += paymentDao.deleteOrphanedSyncedOlderThan(txCutoff)
        deletedReceivables += receivableDao.deleteOrphanedSettledSyncedOlderThan(txCutoff)

        val eligibleExpenseIds = cashExpenseDao
            .getSyncedRetentionCandidatesOlderThan(sessionCutoff)
            .asSequence()
            .filter { candidate ->
                candidate.cashSessionLocalId == null || candidate.cashSessionLocalId !in protectedSessionIds
            }
            .map { it.localId }
            .distinct()
            .toList()

        var deletedExpenses = 0
        for (chunk in eligibleExpenseIds.chunked(LocalRetentionPolicy.SQLITE_BIND_CHUNK_SIZE)) {
            deletedExpenses += cashExpenseDao.deleteByLocalIds(chunk)
        }

        val eligibleSessionIds = cashSessionDao
            .getSyncedClosedSessionCandidatesOlderThan(sessionCutoff)
            .filterNot { it in protectedSessionIds }

        var deletedSessions = 0
        for (chunk in eligibleSessionIds.chunked(LocalRetentionPolicy.SQLITE_BIND_CHUNK_SIZE)) {
            deletedSessions += cashSessionDao.deleteByLocalIds(chunk)
        }

        val protectedTxIds = buildProtectedTransactionIds(
            protectedSessionIds = protectedSessionIds,
            transactionDao = transactionDao,
        )
        val protectedExpenseIds = buildProtectedExpenseIds(
            protectedSessionIds = protectedSessionIds,
            cashExpenseDao = cashExpenseDao,
        )

        val eligibleQueueIds = syncQueueDao
            .getSyncedOlderThan(syncQueueCutoff)
            .asSequence()
            .filter { queue ->
                when (queue.entityType) {
                    SyncEntityType.CASH_SESSION -> queue.entityLocalId !in protectedSessionIds
                    SyncEntityType.TRANSACTION -> queue.entityLocalId !in protectedTxIds
                    SyncEntityType.CASH_EXPENSE, SyncEntityType.CASH_IN -> queue.entityLocalId !in protectedExpenseIds
                    SyncEntityType.CUSTOMER -> true
                }
            }
            .map { it.id }
            .distinct()
            .toList()

        var deletedQueueItems = 0
        for (chunk in eligibleQueueIds.chunked(LocalRetentionPolicy.SQLITE_BIND_CHUNK_SIZE)) {
            deletedQueueItems += syncQueueDao.deleteByIds(chunk)
        }

        val elapsedNow = monotonicClockMillis()
        val bootNow = bootCountProvider()
        var deletedPendingSubmissions = 0
        for (submission in pendingSubmissionDao.getAll()) {
            val active = isPendingSubmissionActive(
                entity = submission,
                wallNow = effectiveNow,
                elapsedNow = elapsedNow,
                bootNow = bootNow,
                ttlMillis = LocalRetentionPolicy.PENDING_SUBMISSION_TTL_MILLIS,
            )
            if (!active) {
                pendingSubmissionDao.delete(submission.ownerUserId, submission.scope)
                deletedPendingSubmissions += 1
            }
        }

        val yesterdayWibIso = ReceiptNumberFormatter.isoDateWib(
            ReceiptNumberFormatter.dateWibFromMillis(effectiveNow).minusDays(1)
        )
        val deletedReceiptCounters = receiptCounterDao.deleteBeforeDateWib(yesterdayWibIso)

        val draftStats = inspectStaleCheckoutDrafts(
            drafts = checkoutDraftDao.getAll(),
            cutoffMillis = draftStaleCutoff,
        )

        return DbRetentionCounts(
            deletedTransactions = deletedTransactions,
            deletedTransactionItems = deletedItems,
            deletedPayments = deletedPayments,
            deletedReceivables = deletedReceivables,
            deletedCashExpenses = deletedExpenses,
            deletedCashSessions = deletedSessions,
            deletedSyncQueueItems = deletedQueueItems,
            deletedPendingSubmissions = deletedPendingSubmissions,
            deletedAuditLogs = 0,
            deletedReceiptCounters = deletedReceiptCounters,
            staleParkedCartsOver7Days = draftStats.staleParkedCartsOver7Days,
            staleDraftRowsOver7Days = draftStats.staleDraftRowsOver7Days,
        )
    }

    private suspend fun buildProtectedTransactionIds(
        protectedSessionIds: Set<Long>,
        transactionDao: id.dagara.app.data.local.dao.TransactionDao,
    ): Set<Long> {
        val protectedIds = transactionDao.getUnsyncedLocalIds().toMutableSet()
        if (protectedSessionIds.isNotEmpty()) {
            for (chunk in protectedSessionIds.chunked(LocalRetentionPolicy.SQLITE_BIND_CHUNK_SIZE)) {
                protectedIds += transactionDao.getLocalIdsInSessions(chunk)
            }
        }
        return protectedIds
    }

    private suspend fun buildProtectedExpenseIds(
        protectedSessionIds: Set<Long>,
        cashExpenseDao: id.dagara.app.data.local.dao.CashExpenseDao,
    ): Set<Long> {
        val protectedIds = cashExpenseDao.getUnsyncedLocalIds().toMutableSet()
        if (protectedSessionIds.isNotEmpty()) {
            for (chunk in protectedSessionIds.chunked(LocalRetentionPolicy.SQLITE_BIND_CHUNK_SIZE)) {
                protectedIds += cashExpenseDao.getLocalIdsInSessions(chunk)
            }
        }
        return protectedIds
    }

    private fun inspectStaleCheckoutDrafts(
        drafts: List<CheckoutDraftEntity>,
        cutoffMillis: Long,
    ): StaleDraftStats {
        var staleParkedCarts = 0
        var staleDraftRows = 0
        for (draft in drafts) {
            val hasAnyContent = !draft.activeCartJson.isNullOrBlank() || !draft.heldCartsJson.isNullOrBlank()
            if (hasAnyContent && draft.updatedAt < cutoffMillis) {
                staleDraftRows += 1
            }
            val rawHeld = draft.heldCartsJson?.takeIf(String::isNotBlank) ?: continue
            val decoded = runCatching {
                DraftInspectJson.decodeFromString<RetentionHeldCartsWrapper>(rawHeld)
            }.getOrNull()
            if (decoded != null) {
                for (cart in decoded.carts) {
                    val createdAt = if (cart.createdAt > 0L) cart.createdAt else draft.updatedAt
                    if (createdAt < cutoffMillis) {
                        staleParkedCarts += 1
                    }
                }
            } else if (draft.updatedAt < cutoffMillis) {
                staleParkedCarts += 1
            }
        }
        return StaleDraftStats(
            staleParkedCartsOver7Days = staleParkedCarts,
            staleDraftRowsOver7Days = staleDraftRows,
        )
    }

    private fun checkpointWalAndReadFreelist(): WalCheckpointStats {
        val writableDb = database.openHelper.writableDatabase
        val truncated = writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 0
        }
        val freelistCount = writableDb.query("PRAGMA freelist_count").use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
        val pageSizeBytes = writableDb.query("PRAGMA page_size").use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
        return WalCheckpointStats(
            walCheckpointTruncated = truncated,
            freelistCount = freelistCount,
            pageSizeBytes = pageSizeBytes,
        )
    }

    private fun logReport(report: LocalRetentionReport) {
        val summary = "LocalRetention: tx=${report.deletedTransactions}, " +
            "items=${report.deletedTransactionItems}, pay=${report.deletedPayments}, " +
            "rec=${report.deletedReceivables}, exp=${report.deletedCashExpenses}, " +
            "sess=${report.deletedCashSessions}, queue=${report.deletedSyncQueueItems}, " +
            "pendingSub=${report.deletedPendingSubmissions}, audit=${report.deletedAuditLogs}, " +
            "counters=${report.deletedReceiptCounters}, tempFiles=${report.deletedTempFiles} " +
            "(${report.reclaimedTempBytes}B), staleParkedCarts7d=${report.staleParkedCartsOver7Days}, " +
            "staleDraftRows7d=${report.staleDraftRowsOver7Days}, walTruncated=${report.walCheckpointTruncated}"
        logger(summary)
        if (isDebugBuild) {
            logger(
                "LocalRetention[debug]: freelist=${report.freelistCount}, " +
                    "pageSize=${report.pageSizeBytes}B, " +
                    "reclaimableDbBytes=${report.reclaimableDbBytes}B " +
                    "(freelist_count * page_size)"
            )
        }
    }

    private data class DbRetentionCounts(
        val deletedTransactions: Int = 0,
        val deletedTransactionItems: Int = 0,
        val deletedPayments: Int = 0,
        val deletedReceivables: Int = 0,
        val deletedCashExpenses: Int = 0,
        val deletedCashSessions: Int = 0,
        val deletedSyncQueueItems: Int = 0,
        val deletedPendingSubmissions: Int = 0,
        val deletedAuditLogs: Int = 0,
        val deletedReceiptCounters: Int = 0,
        val staleParkedCartsOver7Days: Int = 0,
        val staleDraftRowsOver7Days: Int = 0,
    )

    private data class StaleDraftStats(
        val staleParkedCartsOver7Days: Int = 0,
        val staleDraftRowsOver7Days: Int = 0,
    )

    private data class WalCheckpointStats(
        val walCheckpointTruncated: Boolean = false,
        val freelistCount: Long = 0L,
        val pageSizeBytes: Long = 0L,
    )

    private companion object {
        const val TAG = "LocalRetention"
        val DraftInspectJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }
}

private fun defaultRetentionLogger(message: String) {
    if (BuildConfig.DEBUG) {
        runCatching { Log.i("LocalRetention", message) }
    }
}
