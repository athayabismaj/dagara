package id.dagara.app.data.session

import id.dagara.app.data.local.database.IdleActivitySnapshot
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.sync.isSameBootSession
import id.dagara.app.data.sync.runSuspendCatching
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

    /** Hitungan diam mulai dari nol, misalnya setelah PIN diterima. Berlaku dari memori, juga bila gagal disimpan. */
    suspend fun markSessionActiveNow() {
        val nowElapsed = elapsedRealtimeMillis()
        withContext(ioDispatcher) {
            val bootNow = bootCountProvider()
            synchronized(stateLock) {
                lastActivityElapsedMillis = nowElapsed
                lastActivityBootCount = bootNow
                lastPersistAttemptElapsedMillis = nowElapsed
            }
            persistMutex.withLock { writeSnapshot(nowElapsed, bootNow) }
        }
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

    /** Sebab sesi yang terbuka harus dikunci, atau `null` bila belum melewati batas diamnya. */
    suspend fun findLockReason(role: String?): LockReason? = withContext(ioDispatcher) {
        val timeoutMinutes = localAppSettingsDataSource.getEffectiveAutoLockMinutes(role)
        lastTimeoutMinutes = timeoutMinutes
        val currentBoot = bootCountProvider()
        val snapshot = resolveSnapshot(currentBoot)
        val reason = evaluateLockReason(
            timeoutMinutes = timeoutMinutes,
            hasActiveSession = true,
            isAlreadyLocked = false,
            snapshot = snapshot,
            nowElapsedMillis = elapsedRealtimeMillis(),
            currentBootCount = currentBoot,
        )
        if (reason == IdleLockReason.NONE && timeoutMinutes > 0 && snapshot != null) {
            synchronized(stateLock) {
                if (lastActivityElapsedMillis == null) {
                    lastActivityElapsedMillis = snapshot.elapsedMillis
                    lastActivityBootCount = snapshot.bootCount
                }
            }
        }
        when (reason) {
            IdleLockReason.NONE -> null
            IdleLockReason.NO_SNAPSHOT -> LockReason.NO_ACTIVITY_RECORD
            IdleLockReason.BOOT_CHANGED, IdleLockReason.CLOCK_RESET -> LockReason.OLD_ACTIVITY_RECORD
            else -> LockReason.IDLE
        }
    }

    /** Sebab untuk log saat hitungan diam habis selagi aplikasi terbuka. */
    fun expiredReason(): LockReason =
        if (lastActivityElapsedMillis == null) LockReason.NO_ACTIVITY_RECORD else LockReason.IDLE

    /** Batas waktu yang sedang berlaku; 0 = kunci otomatis mati. */
    fun onTimeoutChanged(timeoutMinutes: Int) {
        lastTimeoutMinutes = timeoutMinutes
    }

    suspend fun remainingMillisBeforeLock(timeoutMinutes: Int): Long? {
        if (timeoutMinutes <= 0) return null
        return withContext(ioDispatcher) {
            val nowElapsed = elapsedRealtimeMillis()
            val currentBoot = bootCountProvider()
            val snapshot = resolveSnapshot(currentBoot)
            remainingMillisBeforeLock(
                timeoutMinutes = timeoutMinutes,
                snapshot = snapshot,
                nowElapsedMillis = nowElapsed,
                currentBootCount = currentBoot,
            )
        }
    }

    /**
     * Selama aplikasi hidup, waktu di memori yang berlaku: aplikasi baru selalu meminta PIN, dan PIN yang diterima memulainya lagi.
     * Catatan tersimpan hanya untuk aplikasi yang dipulihkan Android. Yang tidak ada atau tidak terbaca berarti terkunci.
     */
    private suspend fun resolveSnapshot(currentBoot: Long?): IdleActivitySnapshot? {
        synchronized(stateLock) {
            lastActivityElapsedMillis?.let { return IdleActivitySnapshot(it, bootCount = lastActivityBootCount ?: currentBoot) }
        }
        return runSuspendCatching { localAppSettingsDataSource.getIdleActivitySnapshot() }.getOrElse {
            LockLog.failure("Membaca catatan aktivitas", it)
            null
        }
    }

    private suspend fun persistSnapshot(elapsedMillis: Long) {
        persistMutex.withLock {
            val bootNow = bootCountProvider()
            val shouldWrite = synchronized(stateLock) {
                val isNew = elapsedMillis > lastPersistedElapsedMillis || lastActivityBootCount != bootNow
                if (isNew) lastActivityBootCount = bootNow
                isNew
            }
            if (shouldWrite) writeSnapshot(elapsedMillis, bootNow)
        }
    }

    /** Gagal menyimpan hanya dicatat: aplikasi yang masih hidup memakai memori, dan yang dipulihkan akan meminta PIN. */
    private suspend fun writeSnapshot(elapsedMillis: Long, bootCount: Long?) {
        runSuspendCatching {
            localAppSettingsDataSource.setIdleActivitySnapshot(IdleActivitySnapshot(elapsedMillis, bootCount))
        }.onSuccess {
            synchronized(stateLock) { lastPersistedElapsedMillis = elapsedMillis }
        }.onFailure { LockLog.failure("Menyimpan catatan aktivitas", it) }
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
