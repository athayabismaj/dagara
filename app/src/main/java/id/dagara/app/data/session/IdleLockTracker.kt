package id.dagara.app.data.session

import android.util.Log
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.database.IdleActivitySnapshot
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.sync.isSameBootSession
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Tracks monotonic user idle time via `elapsedRealtime()` and boot count so
 * wall-clock manipulation or short app switches never weaken screen-lock policy.
 */
class IdleLockTracker(
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val bootCountProvider: () -> Long? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val persistThrottleMillis: Long = DEFAULT_PERSIST_THROTTLE_MILLIS,
) {
    private val backgroundScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val persistMutex = Mutex()
    private val stateLock = Any()

    @Volatile
    private var lastActivityElapsedMillis: Long? = null

    @Volatile
    private var lastActivityBootCount: Long? = null

    @Volatile
    private var lastTimeoutMinutes: Int = 0

    private var lastPersistAttemptElapsedMillis: Long = Long.MIN_VALUE / 2
    private var lastPersistedElapsedMillis: Long = Long.MIN_VALUE / 2

    private val activitySeq = AtomicLong(0L)
    private val _activityVersionFlow = MutableStateFlow(0L)
    val activityVersionFlow: StateFlow<Long> = _activityVersionFlow.asStateFlow()

    /**
     * Records user interaction in memory immediately and throttles Room persistence
     * onto [ioDispatcher] so main-thread touch dispatch never triggers disk I/O.
     */
    fun recordActivity(scope: CoroutineScope = backgroundScope) {
        val nowElapsed = elapsedRealtimeMillis()
        val shouldPersist: Boolean
        synchronized(stateLock) {
            lastActivityElapsedMillis = nowElapsed
            shouldPersist = (nowElapsed - lastPersistAttemptElapsedMillis) >= persistThrottleMillis
            if (shouldPersist) {
                lastPersistAttemptElapsedMillis = nowElapsed
            }
        }
        _activityVersionFlow.value = activitySeq.incrementAndGet()
        if (shouldPersist) {
            scope.launch(ioDispatcher) {
                persistSnapshot(nowElapsed)
            }
        }
    }

    suspend fun markSessionActiveNow() {
        val nowElapsed = elapsedRealtimeMillis()
        val bootNow = withContext(ioDispatcher) {
            val resolvedBoot = bootCountProvider()
            synchronized(stateLock) {
                lastActivityElapsedMillis = nowElapsed
                lastActivityBootCount = resolvedBoot
                lastPersistAttemptElapsedMillis = nowElapsed
                lastPersistedElapsedMillis = nowElapsed
            }
            persistMutex.withLock {
                localAppSettingsDataSource.setIdleActivitySnapshot(
                    IdleActivitySnapshot(
                        elapsedMillis = nowElapsed,
                        bootCount = resolvedBoot,
                    )
                )
            }
            resolvedBoot
        }
        lastActivityBootCount = bootNow
        _activityVersionFlow.value = activitySeq.incrementAndGet()
    }

    /**
     * Pemeriksaan cepat dari memori, tanpa membaca penyimpanan: `true` bila batas waktunya pasti sudah lewat.
     * `false` belum tentu aman; [evaluateStartupOrResumeLock] tetap yang memutuskan.
     */
    fun hasExpiredInMemory(): Boolean {
        val timeoutMinutes = lastTimeoutMinutes
        val lastActivity = synchronized(stateLock) { lastActivityElapsedMillis } ?: return false
        return timeoutMinutes > 0 && elapsedRealtimeMillis() - lastActivity >= timeoutMinutes * 60_000L
    }

    suspend fun flushActivitySnapshot() {
        val snapshotElapsed: Long?
        synchronized(stateLock) {
            snapshotElapsed = lastActivityElapsedMillis
        }
        if (snapshotElapsed == null) return
        withContext(ioDispatcher) {
            persistSnapshot(snapshotElapsed)
        }
    }

    fun clearAsync() {
        clearInMemory()
        backgroundScope.launch {
            persistMutex.withLock {
                runCatching { localAppSettingsDataSource.clearIdleActivitySnapshot() }
            }
        }
    }

    suspend fun clear() {
        clearInMemory()
        withContext(ioDispatcher) {
            persistMutex.withLock {
                localAppSettingsDataSource.clearIdleActivitySnapshot()
            }
        }
    }

    private fun clearInMemory() {
        synchronized(stateLock) {
            lastActivityElapsedMillis = null
            lastActivityBootCount = null
            lastPersistAttemptElapsedMillis = Long.MIN_VALUE / 2
            lastPersistedElapsedMillis = Long.MIN_VALUE / 2
        }
        _activityVersionFlow.update { activitySeq.incrementAndGet() }
    }

    suspend fun evaluateStartupOrResumeLock(
        hasActiveSession: Boolean,
        role: String?,
        isCurrentlyLocked: Boolean,
    ): Boolean {
        if (!hasActiveSession) return false
        if (isCurrentlyLocked) return true
        return withContext(ioDispatcher) {
            val timeoutMinutes = localAppSettingsDataSource.getEffectiveAutoLockMinutes(role)
            lastTimeoutMinutes = timeoutMinutes
            if (timeoutMinutes <= 0) return@withContext false

            val nowElapsed = elapsedRealtimeMillis()
            val currentBoot = bootCountProvider()
            val snapshot = resolveBestSnapshotLocked(currentBoot)
            val reason = evaluateLockReason(
                timeoutMinutes = timeoutMinutes,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = snapshot,
                nowElapsedMillis = nowElapsed,
                currentBootCount = currentBoot,
            )
            val shouldLock = reason != IdleLockReason.NONE
            if (shouldLock) {
                if (BuildConfig.DEBUG) {
                    val idleElapsedSec = snapshot?.let { ((nowElapsed - it.elapsedMillis) / 1000L).coerceAtLeast(0L) }
                    runCatching {
                        Log.i(
                            "IdleLockTracker",
                            "Lock required reason=$reason timeoutMin=$timeoutMinutes idleElapsedSec=${idleElapsedSec ?: -1L}"
                        )
                    }
                }
            }
            if (!shouldLock && snapshot != null) {
                synchronized(stateLock) {
                    if (lastActivityElapsedMillis == null) {
                        lastActivityElapsedMillis = snapshot.elapsedMillis
                        lastActivityBootCount = snapshot.bootCount
                    }
                }
            }
            shouldLock
        }
    }

    /** Batas waktu yang sedang berlaku; 0 = kunci otomatis mati. */
    fun onTimeoutChanged(timeoutMinutes: Int) {
        lastTimeoutMinutes = timeoutMinutes
    }

    suspend fun remainingMillisBeforeLock(timeoutMinutes: Int): Long? {
        if (timeoutMinutes <= 0) return null
        return withContext(ioDispatcher) {
            val nowElapsed = elapsedRealtimeMillis()
            val currentBoot = bootCountProvider()
            val snapshot = resolveBestSnapshotLocked(currentBoot)
            remainingMillisBeforeLock(
                timeoutMinutes = timeoutMinutes,
                snapshot = snapshot,
                nowElapsedMillis = nowElapsed,
                currentBootCount = currentBoot,
            )
        }
    }

    private suspend fun resolveBestSnapshotLocked(currentBoot: Long?): IdleActivitySnapshot? {
        val persisted = localAppSettingsDataSource.getIdleActivitySnapshot()
        val memElapsed: Long?
        val memBoot: Long?
        synchronized(stateLock) {
            memElapsed = lastActivityElapsedMillis
            memBoot = lastActivityBootCount
        }
        if (memElapsed == null) return persisted
        val memSnapshot = IdleActivitySnapshot(
            elapsedMillis = memElapsed,
            bootCount = memBoot ?: currentBoot,
        )
        if (persisted == null) return memSnapshot
        if (isSameBootSession(persisted.bootCount, currentBoot) &&
            isSameBootSession(memSnapshot.bootCount, currentBoot)
        ) {
            return if (memSnapshot.elapsedMillis >= persisted.elapsedMillis) memSnapshot else persisted
        }
        return persisted
    }

    private suspend fun persistSnapshot(elapsedMillis: Long) {
        persistMutex.withLock {
            val bootNow = bootCountProvider()
            val shouldWrite: Boolean
            synchronized(stateLock) {
                shouldWrite = elapsedMillis > lastPersistedElapsedMillis ||
                    lastActivityBootCount != bootNow
                if (shouldWrite) {
                    lastPersistedElapsedMillis = elapsedMillis
                    lastActivityBootCount = bootNow
                }
            }
            if (shouldWrite) {
                localAppSettingsDataSource.setIdleActivitySnapshot(
                    IdleActivitySnapshot(
                        elapsedMillis = elapsedMillis,
                        bootCount = bootNow,
                    )
                )
            }
        }
    }

    companion object {
        const val DEFAULT_PERSIST_THROTTLE_MILLIS = 15_000L

        enum class IdleLockReason {
            NONE,
            NO_ACTIVE_SESSION,
            ALREADY_LOCKED,
            TIMEOUT_DISABLED,
            NO_SNAPSHOT,
            BOOT_CHANGED,
            CLOCK_RESET,
            IDLE_EXPIRED,
        }

        fun evaluateLockReason(
            timeoutMinutes: Int,
            hasActiveSession: Boolean,
            isAlreadyLocked: Boolean,
            snapshot: IdleActivitySnapshot?,
            nowElapsedMillis: Long,
            currentBootCount: Long?,
        ): IdleLockReason {
            if (!hasActiveSession) return IdleLockReason.NONE
            if (isAlreadyLocked) return IdleLockReason.ALREADY_LOCKED
            if (timeoutMinutes <= 0) return IdleLockReason.NONE
            if (snapshot == null) return IdleLockReason.NO_SNAPSHOT
            if (!isSameBootSession(snapshot.bootCount, currentBootCount)) return IdleLockReason.BOOT_CHANGED
            if (nowElapsedMillis < snapshot.elapsedMillis) return IdleLockReason.CLOCK_RESET
            val timeoutMillis = timeoutMinutes.toLong() * 60_000L
            return if ((nowElapsedMillis - snapshot.elapsedMillis) >= timeoutMillis) {
                IdleLockReason.IDLE_EXPIRED
            } else {
                IdleLockReason.NONE
            }
        }

        fun shouldLockOnEvaluate(
            timeoutMinutes: Int,
            hasActiveSession: Boolean,
            isAlreadyLocked: Boolean,
            snapshot: IdleActivitySnapshot?,
            nowElapsedMillis: Long,
            currentBootCount: Long?,
        ): Boolean = evaluateLockReason(
            timeoutMinutes = timeoutMinutes,
            hasActiveSession = hasActiveSession,
            isAlreadyLocked = isAlreadyLocked,
            snapshot = snapshot,
            nowElapsedMillis = nowElapsedMillis,
            currentBootCount = currentBootCount,
        ) != IdleLockReason.NONE

        fun remainingMillisBeforeLock(
            timeoutMinutes: Int,
            snapshot: IdleActivitySnapshot?,
            nowElapsedMillis: Long,
            currentBootCount: Long?,
        ): Long? {
            if (timeoutMinutes <= 0) return null
            if (snapshot == null) return 0L
            if (!isSameBootSession(snapshot.bootCount, currentBootCount)) return 0L
            if (nowElapsedMillis < snapshot.elapsedMillis) return 0L
            val timeoutMillis = timeoutMinutes.toLong() * 60_000L
            val elapsed = nowElapsedMillis - snapshot.elapsedMillis
            return (timeoutMillis - elapsed).coerceAtLeast(0L)
        }
    }
}
