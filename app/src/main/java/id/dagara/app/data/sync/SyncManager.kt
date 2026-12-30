package id.dagara.app.data.sync

import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.v1.SyncItemOutcome
import id.dagara.app.data.sync.v1.V1SyncEngine
import id.dagara.app.data.sync.v1.V1SyncRunResult
import id.dagara.app.data.session.SessionManager
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SyncRunOutcome {
    SUCCESS,
    RETRY,
    AUTH_REQUIRED,
    SKIPPED,
    PAUSED,
    FAILED,
}

data class SyncRunSummary(
    val runId: Long,
    val ownerUserId: String?,
    val includedFailed: Boolean,
    val syncedCount: Int,
    val failedCount: Int,
    val outcome: SyncRunOutcome,
    val reason: String? = null,
    val completedAtMillis: Long,
)

/**
 * Orkestrasi sinkronisasi offline: cek prasyarat (mode data, login, jaringan, backend) lalu serahkan
 * pengiriman antrean ke [V1SyncEngine] (`/api/v1/sync/…`).
 *
 * - Antrean DIJEDA (bukan gagal) saat server menolak karena kondisi global (usaha ditangguhkan,
 *   keanggotaan nonaktif, wajib ganti password, wajib update) → [SyncResult.Paused]; item tetap PENDING.
 * - Worker tidak pernah me-refresh token sendiri: 401 diteruskan sebagai [SyncResult.AuthRequired].
 */
class SyncManager(
    private val database: TbTerminalDatabase,
    private val networkMonitor: NetworkConnectivity,
    private val backendHealthMonitor: BackendHealthMonitor,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val sessionManager: SessionManager,
    private val engine: V1SyncEngine,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val onSyncCompleted: (suspend () -> Unit)? = null,
) {
    private val runCounter = AtomicLong(0L)
    private val _lastRunSummary = MutableStateFlow<SyncRunSummary?>(null)
    val lastRunSummary: StateFlow<SyncRunSummary?> = _lastRunSummary.asStateFlow()

    private val _pausedReason = MutableStateFlow<SyncItemOutcome.Paused?>(null)

    /** Kode jeda global terakhir (null = antrean berjalan normal). */
    val pausedReason: StateFlow<SyncItemOutcome.Paused?> = _pausedReason.asStateFlow()

    suspend fun enqueue(
        entityType: SyncEntityType,
        entityLocalId: Long,
        operation: SyncOperation,
        payloadJson: String
    ): Long {
        require(entityType in SyncEntityType.supported) {
            "Offline sync hanya mendukung ${SyncEntityType.supported.joinToString()}"
        }
        val now = clockMillis()
        return database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = entityType,
                entityLocalId = entityLocalId,
                operation = operation,
                payloadJson = payloadJson,
                ownerUserId = sessionManager.resolveOwnerUserId(),
                eventAt = now,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun runOnce(includeFailed: Boolean = false): SyncResult {
        if (localAppSettingsDataSource.getDataMode() != AppDataMode.SYNC_SERVER) {
            return skipped(sessionManager.resolveOwnerUserId(), includeFailed, SyncRunOutcome.SKIPPED, "Pengiriman data belum aktif di HP ini.") {
                SyncResult.Skipped(it)
            }
        }
        if (!sessionManager.hasAccessToken()) {
            return skipped(null, includeFailed, SyncRunOutcome.AUTH_REQUIRED, LOGIN_AGAIN) { SyncResult.AuthRequired(it) }
        }
        val activeUserId = sessionManager.resolveOwnerUserId()
            ?: return skipped(null, includeFailed, SyncRunOutcome.AUTH_REQUIRED, LOGIN_AGAIN) { SyncResult.AuthRequired(it) }
        if (!networkMonitor.isOnline()) {
            return skipped(activeUserId, includeFailed, SyncRunOutcome.RETRY, UserFacingErrorMapper.NO_INTERNET) { SyncResult.Retry(it) }
        }
        val needsClockCalibration = trustedOfflineClock != null && !trustedOfflineClock.hasValidAnchor()
        val forceHealthRefresh = backendHealthMonitor.status.value == BackendStatus.UNREACHABLE || needsClockCalibration
        if (backendHealthMonitor.refresh(force = forceHealthRefresh) != BackendStatus.CONNECTED) {
            return skipped(activeUserId, includeFailed, SyncRunOutcome.RETRY, UserFacingErrorMapper.TROUBLE) { SyncResult.Retry(it) }
        }

        return runSuspendCatching {
            // Keputusan pemilik lebih dulu: data yang menunggunya bisa ikut terkirim di putaran ini.
            runSuspendCatching { engine.refreshReviews(activeUserId) }
            val run = engine.runOnce(activeUserId, includeFailed)
            toSyncResult(activeUserId, includeFailed, run)
        }.getOrElse { error ->
            recordSummary(activeUserId, includeFailed, 0, 0, SyncRunOutcome.FAILED, FAILED_REASON) { SyncResult.Failed(error) }
        }
    }

    private suspend fun toSyncResult(activeUserId: String, includeFailed: Boolean, run: V1SyncRunResult): SyncResult {
        val now = clockMillis()
        _pausedReason.value = run.paused
        val processed = run.synced + run.inReview + run.failed
        return when {
            run.authRequired ->
                recordSummary(activeUserId, includeFailed, run.synced, run.failed, SyncRunOutcome.AUTH_REQUIRED, SESSION_INVALID) {
                    SyncResult.AuthRequired(SESSION_INVALID)
                }
            run.paused != null ->
                recordSummary(activeUserId, includeFailed, run.synced, run.failed, SyncRunOutcome.PAUSED, run.paused.code) {
                    SyncResult.Paused(code = run.paused.code, message = run.paused.message, successCount = run.synced)
                }
            run.transient != null -> {
                if (run.transient.code == NETWORK_UNAVAILABLE) backendHealthMonitor.markUnreachable()
                val reason = "Internet belum stabil. Data akan dikirim lagi otomatis."
                recordSummary(activeUserId, includeFailed, run.synced, run.failed, SyncRunOutcome.RETRY, reason) {
                    SyncResult.Retry(
                        reason = reason,
                        retryAfterSeconds = run.transient.retryAfterSeconds,
                        successCount = run.synced,
                        failedCount = run.failed,
                    )
                }
            }
            else -> {
                if (run.synced > 0 || database.syncQueueDao().countByStatus(SyncStatus.PENDING) == 0) {
                    localAppSettingsDataSource.setLastSuccessfulSyncAt(activeUserId, now)
                }
                runSuspendCatching { onSyncCompleted?.invoke() }
                val deferredSeconds = run.nextAttemptAtMillis?.let { ((it - now).coerceAtLeast(0L) + 999L) / 1000L }
                recordSummary(activeUserId, includeFailed, run.synced, run.failed, SyncRunOutcome.SUCCESS, null) {
                    SyncResult.Success(
                        processedCount = processed,
                        hasMorePending = false,
                        successCount = run.synced,
                        failedCount = run.failed,
                        deferredRetryAfterSeconds = deferredSeconds,
                    )
                }
            }
        }
    }

    private inline fun <T : SyncResult> skipped(
        ownerUserId: String?,
        includedFailed: Boolean,
        outcome: SyncRunOutcome,
        reason: String,
        buildResult: (String) -> T,
    ): T = recordSummary(ownerUserId, includedFailed, 0, 0, outcome, reason) { buildResult(reason) }

    private inline fun <T : SyncResult> recordSummary(
        ownerUserId: String?,
        includedFailed: Boolean,
        syncedCount: Int,
        failedCount: Int,
        outcome: SyncRunOutcome,
        reason: String?,
        buildResult: () -> T,
    ): T {
        _lastRunSummary.value = SyncRunSummary(
            runId = runCounter.incrementAndGet(),
            ownerUserId = ownerUserId,
            includedFailed = includedFailed,
            syncedCount = syncedCount,
            failedCount = failedCount,
            outcome = outcome,
            reason = reason,
            completedAtMillis = clockMillis(),
        )
        return buildResult()
    }

    private companion object {
        const val FAILED_REASON = "Coba lagi sebentar lagi."
        const val LOGIN_AGAIN = "Masuk lagi supaya data bisa dikirim."
        const val SESSION_INVALID = "Masuk lagi supaya data bisa dikirim."
        const val NETWORK_UNAVAILABLE = "NETWORK_UNAVAILABLE"
    }
}

sealed interface SyncResult {
    data class Success(
        val processedCount: Int,
        val hasMorePending: Boolean = false,
        val successCount: Int = processedCount,
        val failedCount: Int = 0,
        val deferredRetryAfterSeconds: Long? = null,
    ) : SyncResult
    data class Skipped(val reason: String) : SyncResult
    data class Retry(
        val reason: String,
        val retryAfterSeconds: Long? = null,
        val successCount: Int = 0,
        val failedCount: Int = 0,
    ) : SyncResult
    data class AuthRequired(val reason: String) : SyncResult

    /** Antrean dijeda oleh kondisi global (bukan kesalahan item); dilanjutkan otomatis setelah beres. */
    data class Paused(val code: String, val message: String, val successCount: Int = 0) : SyncResult
    data class Failed(val error: Throwable) : SyncResult
}
