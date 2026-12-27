package id.dagara.app.data.session

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.database.AutoLockPolicy
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.IdleActivitySnapshot
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.entity.AppSettingEntity
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleLockTrackerTest {
    @Test
    fun shortAppSwitchDoesNotLock_andIdleExpiryLocksOnResume() = runBlocking {
        val dao = FakeIdleAppSettingDao()
        val dataSource = LocalAppSettingsDataSource(dao)
        dataSource.setDevicePreferences(DevicePreferences(autoLockMinutes = 5))

        var nowElapsed = 10_000L
        val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "idle-io-test")
        }
        val ioDispatcher = ioExecutor.asCoroutineDispatcher()
        try {
            val tracker = IdleLockTracker(
                localAppSettingsDataSource = dataSource,
                elapsedRealtimeMillis = { nowElapsed },
                bootCountProvider = { 42L },
                ioDispatcher = ioDispatcher,
                persistThrottleMillis = 15_000L,
            )

            tracker.markSessionActiveNow()

            // Short app switch (4m 59s < 5m) -> must stay unlocked
            nowElapsed += (5L * 60_000L) - 1_000L
            assertFalse(
                tracker.evaluateStartupOrResumeLock(
                    hasActiveSession = true,
                    role = "KASIR",
                    isCurrentlyLocked = false,
                )
            )
            assertEquals(1_000L, tracker.remainingMillisBeforeLock(5))

            // Cross 5m boundary -> must lock on resume and have 0ms remaining
            nowElapsed += 1_000L
            assertEquals(0L, tracker.remainingMillisBeforeLock(5))
            assertTrue(
                tracker.evaluateStartupOrResumeLock(
                    hasActiveSession = true,
                    role = "KASIR",
                    isCurrentlyLocked = false,
                )
            )
        } finally {
            ioDispatcher.close()
            ioExecutor.shutdownNow()
        }
    }

    @Test
    fun `pemeriksaan cepat hanya mengunci bila batasnya pasti lewat`() = runBlocking {
        var nowElapsed = 10_000L
        val settings = LocalAppSettingsDataSource(FakeIdleAppSettingDao())
        val tracker = IdleLockTracker(settings, { nowElapsed }, { 1L }, kotlinx.coroutines.Dispatchers.Unconfined)
        assertFalse("Belum ada catatan", tracker.hasExpiredInMemory())

        tracker.markSessionActiveNow()
        tracker.onTimeoutChanged(5)
        nowElapsed += 5L * 60_000L - 1L
        assertFalse(tracker.hasExpiredInMemory())
        nowElapsed += 1L
        assertTrue(tracker.hasExpiredInMemory())

        tracker.onTimeoutChanged(0)
        assertFalse("Kunci otomatis mati", tracker.hasExpiredInMemory())
    }

    @Test
    fun wallClockManipulationPlusOrMinusDoesNotBypassOrPrematurelyLock() {
        val snapshot = IdleActivitySnapshot(elapsedMillis = 100_000L, bootCount = 3L)

        // Wall-clock changes (+1h or -1d) do not affect monotonic elapsedMillis evaluation
        val twoMinutesLaterElapsed = 100_000L + 2L * 60_000L
        assertFalse(
            IdleLockTracker.shouldLockOnEvaluate(
                timeoutMinutes = 5,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = snapshot,
                nowElapsedMillis = twoMinutesLaterElapsed,
                currentBootCount = 3L,
            )
        )
        assertEquals(
            3L * 60_000L,
            IdleLockTracker.remainingMillisBeforeLock(
                timeoutMinutes = 5,
                snapshot = snapshot,
                nowElapsedMillis = twoMinutesLaterElapsed,
                currentBootCount = 3L,
            )
        )

        val fiveMinutesLaterElapsed = 100_000L + 5L * 60_000L
        assertTrue(
            IdleLockTracker.shouldLockOnEvaluate(
                timeoutMinutes = 5,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = snapshot,
                nowElapsedMillis = fiveMinutesLaterElapsed,
                currentBootCount = 3L,
            )
        )
    }

    @Test
    fun rebootMissingSnapshotAndBackwardClockFailClosedWhenActive_butStayUnlockedWhenMati() {
        // Reboot (bootCount changed)
        assertTrue(
            IdleLockTracker.shouldLockOnEvaluate(
                timeoutMinutes = 5,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = IdleActivitySnapshot(elapsedMillis = 50_000L, bootCount = 1L),
                nowElapsedMillis = 55_000L,
                currentBootCount = 2L,
            )
        )
        // Missing snapshot
        assertTrue(
            IdleLockTracker.shouldLockOnEvaluate(
                timeoutMinutes = 5,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = null,
                nowElapsedMillis = 55_000L,
                currentBootCount = 2L,
            )
        )
        // Backward monotonic clock anomaly
        assertTrue(
            IdleLockTracker.shouldLockOnEvaluate(
                timeoutMinutes = 5,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = IdleActivitySnapshot(elapsedMillis = 50_000L, bootCount = 2L),
                nowElapsedMillis = 49_000L,
                currentBootCount = 2L,
            )
        )

        // When Mati (0 minutes), none of those lock
        assertFalse(
            IdleLockTracker.shouldLockOnEvaluate(
                timeoutMinutes = 0,
                hasActiveSession = true,
                isAlreadyLocked = false,
                snapshot = null,
                nowElapsedMillis = 1_000L,
                currentBootCount = 2L,
            )
        )
        assertNull(
            IdleLockTracker.remainingMillisBeforeLock(
                timeoutMinutes = 0,
                snapshot = null,
                nowElapsedMillis = 1_000L,
                currentBootCount = 2L,
            )
        )
    }

    @Test
    fun recordActivityThrottlesWritesRunsOffMainThread_andFlushDoesNotResetTimestamp() = runBlocking {
        val dao = FakeIdleAppSettingDao()
        val dataSource = LocalAppSettingsDataSource(dao)
        var nowElapsed = 50_000L

        val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "idle-worker-thread")
        }
        val ioDispatcher = ioExecutor.asCoroutineDispatcher()
        try {
            val tracker = IdleLockTracker(
                localAppSettingsDataSource = dataSource,
                elapsedRealtimeMillis = { nowElapsed },
                bootCountProvider = { 9L },
                ioDispatcher = ioDispatcher,
                persistThrottleMillis = 15_000L,
            )

            // Record initial activity on current thread; persistence must happen on idle-worker-thread
            tracker.recordActivity()
            withContext(ioDispatcher) { }
            assertEquals(1, dao.batchWrites)
            assertTrue(dao.lastWriteThreadName?.startsWith("idle-worker-thread") == true)
            assertEquals(50_000L, dataSource.getIdleActivitySnapshot()?.elapsedMillis)

            // Within throttle window (+5s): should update in-memory only, no extra Room write yet
            nowElapsed = 55_000L
            tracker.recordActivity()
            withContext(ioDispatcher) { }
            assertEquals(1, dao.batchWrites)
            assertEquals(50_000L, dataSource.getIdleActivitySnapshot()?.elapsedMillis)

            // Flush at 70_000L must persist 55_000L (last real activity), NOT 70_000L
            nowElapsed = 70_000L
            tracker.flushActivitySnapshot()
            assertEquals(2, dao.batchWrites)
            val flushed = dataSource.getIdleActivitySnapshot()
            assertNotNull(flushed)
            assertEquals(55_000L, flushed?.elapsedMillis)
            assertEquals(9L, flushed?.bootCount)
        } finally {
            ioDispatcher.close()
            ioExecutor.shutdownNow()
        }
    }

    @Test
    fun roleDefaultsMatchKasir5AndOwner0() = runBlocking {
        val dao = FakeIdleAppSettingDao()
        val dataSource = LocalAppSettingsDataSource(dao)

        assertEquals(5, AutoLockPolicy.defaultAutoLockMinutesForRole("KASIR"))
        assertEquals(0, AutoLockPolicy.defaultAutoLockMinutesForRole("OWNER"))
        assertEquals(5, dataSource.getEffectiveAutoLockMinutes("KASIR"))
        assertEquals(0, dataSource.getEffectiveAutoLockMinutes("OWNER"))

        val tracker = IdleLockTracker(
            localAppSettingsDataSource = dataSource,
            elapsedRealtimeMillis = { 10_000L },
            bootCountProvider = { 1L },
        )
        // Owner with no stored setting defaults to Mati (0), so missing snapshot does not lock
        assertFalse(
            tracker.evaluateStartupOrResumeLock(
                hasActiveSession = true,
                role = "OWNER",
                isCurrentlyLocked = false,
            )
        )
        // Cashier with no stored setting defaults to 5 minutes, so missing snapshot fails closed
        assertTrue(
            tracker.evaluateStartupOrResumeLock(
                hasActiveSession = true,
                role = "KASIR",
                isCurrentlyLocked = false,
            )
        )
    }
}

internal class FakeIdleAppSettingDao : AppSettingDao {
    private val values = linkedMapOf<String, AppSettingEntity>()
    private val flow = MutableStateFlow<List<AppSettingEntity>>(emptyList())
    var batchWrites: Int = 0
    var lastWriteThreadName: String? = null

    override fun observeSettings(): Flow<List<AppSettingEntity>> = flow
    override suspend fun get(key: String): AppSettingEntity? = values[key]
    override suspend fun getValue(key: String): String? = values[key]?.value
    override suspend fun upsert(setting: AppSettingEntity) {
        lastWriteThreadName = Thread.currentThread().name
        values[setting.key] = setting
        flow.value = values.values.toList()
    }
    override suspend fun upsertAll(settings: List<AppSettingEntity>) {
        lastWriteThreadName = Thread.currentThread().name
        batchWrites += 1
        settings.forEach { values[it.key] = it }
        flow.value = values.values.toList()
    }
    override suspend fun deleteByKeys(keys: List<String>): Int {
        var removed = 0
        keys.forEach { if (values.remove(it) != null) removed += 1 }
        flow.value = values.values.toList()
        return removed
    }
    override suspend fun deleteByKeyPrefix(prefix: String): Int {
        val matching = values.keys.filter { it.startsWith(prefix) }
        matching.forEach { values.remove(it) }
        flow.value = values.values.toList()
        return matching.size
    }
}
