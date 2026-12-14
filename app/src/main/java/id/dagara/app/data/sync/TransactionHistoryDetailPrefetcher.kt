package id.dagara.app.data.sync

import id.dagara.app.data.local.database.TransactionHistoryCacheStore
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

private val PREFETCH_WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

data class TransactionHistoryPrefetchResult(
    val attempted: Int = 0,
    val succeeded: Int = 0,
    val stoppedOffline: Boolean = false,
    val skippedBecauseRunning: Boolean = false,
)

class TransactionHistoryDetailPrefetcher(
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val cacheStore: TransactionHistoryCacheStore,
    private val ownerUserIdProvider: () -> String?,
    private val isConnectedProvider: suspend () -> Boolean,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val maxItemsPerRun: Int = DEFAULT_MAX_ITEMS_PER_RUN,
    private val delayBetweenRequestsMillis: Long = DEFAULT_DELAY_BETWEEN_REQUESTS_MS,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val prefetchMutex = Mutex()
    private val backgroundScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    fun prefetchSingleAsync(transactionId: String) {
        val cleanId = transactionId.trim()
        if (cleanId.isBlank()) return
        backgroundScope.launch {
            runSuspendCatching {
                prefetchSingle(cleanId)
            }
        }
    }

    suspend fun prefetchSingle(transactionId: String): Boolean = withContext(ioDispatcher) {
        val cleanId = transactionId.trim()
        if (cleanId.isBlank()) return@withContext false
        if (!isConnectedProvider()) return@withContext false
        ownerUserIdProvider()?.trim()?.takeIf(String::isNotBlank) ?: return@withContext false
        cashReconciliationRepository.getTransactionById(cleanId) is RepositoryResult.Success
    }

    suspend fun prefetchRecentMissingDetails(): TransactionHistoryPrefetchResult = withContext(ioDispatcher) {
        if (!prefetchMutex.tryLock()) {
            return@withContext TransactionHistoryPrefetchResult(skippedBecauseRunning = true)
        }
        try {
            if (!isConnectedProvider()) {
                return@withContext TransactionHistoryPrefetchResult(stoppedOffline = true)
            }
            val ownerUserId = ownerUserIdProvider()?.trim()?.takeIf(String::isNotBlank)
                ?: return@withContext TransactionHistoryPrefetchResult()

            val activeSessionId = when (val sessionResult = cashReconciliationRepository.getActiveSession()) {
                is RepositoryResult.Success -> sessionResult.data?.id?.takeIf(String::isNotBlank)
                else -> {
                    if (ServerUnavailabilityClassifier.isServerUnavailable(sessionResult)) {
                        return@withContext TransactionHistoryPrefetchResult(stoppedOffline = true)
                    }
                    null
                }
            }

            if (!isConnectedProvider()) {
                return@withContext TransactionHistoryPrefetchResult(stoppedOffline = true)
            }

            if (activeSessionId != null) {
                val activeResult = cashReconciliationRepository.getTransactions(
                    page = 1,
                    limit = maxItemsPerRun,
                    sessionId = activeSessionId,
                )
                if (ServerUnavailabilityClassifier.isServerUnavailable(activeResult)) {
                    return@withContext TransactionHistoryPrefetchResult(stoppedOffline = true)
                }
            }

            if (!isConnectedProvider()) {
                return@withContext TransactionHistoryPrefetchResult(stoppedOffline = true)
            }

            val nowMillis = clockMillis()
            val todayWib = Instant.ofEpochMilli(nowMillis).atZone(PREFETCH_WIB_ZONE).toLocalDate()
            val yesterdayWib = todayWib.minusDays(1)
            val recentResult = cashReconciliationRepository.getTransactions(
                page = 1,
                limit = maxItemsPerRun,
                sessionId = null,
                startDate = yesterdayWib.toString(),
                endDate = todayWib.toString(),
            )
            if (ServerUnavailabilityClassifier.isServerUnavailable(recentResult)) {
                return@withContext TransactionHistoryPrefetchResult(stoppedOffline = true)
            }

            val sinceEpochMillis = nowMillis - RECENT_WINDOW_MILLIS
            val candidates = cacheStore.getCandidatesNeedingDetailPrefetch(
                activeSessionId = activeSessionId,
                sinceEpochMillis = sinceEpochMillis,
                limit = maxItemsPerRun,
                ownerUserIdOverride = ownerUserId,
            ).take(maxItemsPerRun)

            var attempted = 0
            var succeeded = 0
            for ((index, candidate) in candidates.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (!isConnectedProvider()) {
                    return@withContext TransactionHistoryPrefetchResult(
                        attempted = attempted,
                        succeeded = succeeded,
                        stoppedOffline = true,
                    )
                }

                attempted += 1
                when (val result = cashReconciliationRepository.getTransactionById(candidate.serverId)) {
                    is RepositoryResult.Success -> succeeded += 1
                    else -> {
                        if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                            return@withContext TransactionHistoryPrefetchResult(
                                attempted = attempted,
                                succeeded = succeeded,
                                stoppedOffline = true,
                            )
                        }
                        if (result is RepositoryResult.Error && ServerUnavailabilityClassifier.isAuthError(result)) {
                            break
                        }
                    }
                }

                if (index < candidates.lastIndex && delayBetweenRequestsMillis > 0L) {
                    if (!isConnectedProvider()) {
                        return@withContext TransactionHistoryPrefetchResult(
                            attempted = attempted,
                            succeeded = succeeded,
                            stoppedOffline = true,
                        )
                    }
                    delayFn(delayBetweenRequestsMillis)
                }
            }

            TransactionHistoryPrefetchResult(
                attempted = attempted,
                succeeded = succeeded,
                stoppedOffline = false,
            )
        } finally {
            prefetchMutex.unlock()
        }
    }

    companion object {
        const val DEFAULT_MAX_ITEMS_PER_RUN: Int = 100
        const val DEFAULT_DELAY_BETWEEN_REQUESTS_MS: Long = 150L
        const val RECENT_WINDOW_MILLIS: Long = 24L * 60L * 60L * 1000L
    }
}
