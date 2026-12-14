package com.tbterminal.app.data.sync

import android.app.Application
import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.repeatOnLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.local.model.AppDataMode
import com.tbterminal.app.data.remote.v1.HealthApi
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.ReadinessDataDto
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashierSyncSchedulerAndWorkerTest {
    private lateinit var context: Context
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var workManager: WorkManager

    companion object {
        @Volatile
        private var workerReleaseGate: CompletableDeferred<Unit> = CompletableDeferred(Unit)
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())
        runBlocking { settings.setDataMode(AppDataMode.SYNC_SERVER) }
        workerReleaseGate = CompletableDeferred()

        if (!WorkManager.isInitialized()) {
            val executor = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "wm-test").apply { isDaemon = true }
            }
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setExecutor(executor)
                    .setWorkerFactory(
                        object : WorkerFactory() {
                            override fun createWorker(
                                appContext: Context,
                                workerClassName: String,
                                workerParameters: WorkerParameters,
                            ): ListenableWorker? {
                                if (workerClassName != SyncWorker::class.java.name) return null
                                return object : CoroutineWorker(appContext, workerParameters) {
                                    override suspend fun doWork(): Result {
                                        workerReleaseGate.await()
                                        return Result.success()
                                    }
                                }
                            }
                        }
                    )
                    .build(),
            )
        }
        workManager = WorkManager.getInstance(context)
        workManager.cancelAllWork().result.get()
    }

    @After
    fun tearDown() {
        workerReleaseGate.complete(Unit)
        workManager.cancelAllWork().result.get()
        database.close()
    }

    @Test
    fun syncNowUsesSeparateKeepWorkWithoutNetworkConstraintAndNeverCancelsOtherWorks() {
        val onlineFlow = MutableStateFlow(true)
        val healthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> =
                    Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
            },
            networkMonitor = object : NetworkConnectivity {
                override fun isOnline(): Boolean = onlineFlow.value
                override fun observeOnline(): Flow<Boolean> = onlineFlow
            },
            throttleMillis = 0L,
            timeoutMillis = 1_000L,
        )
        healthMonitor.markConnected()

        val scheduler = OfflineSyncScheduler(
            context = context,
            localAppSettingsDataSource = settings,
            networkMonitor = object : NetworkConnectivity {
                override fun isOnline(): Boolean = onlineFlow.value
                override fun observeOnline(): Flow<Boolean> = onlineFlow
            },
            backendHealthMonitor = healthMonitor,
        )

        scheduler.schedule()
        scheduler.scheduleDelayed(120L)
        val primaryBefore = workManager.getWorkInfosForUniqueWork(SyncWorker.WORK_NAME).get().single()
        val delayedBefore = workManager.getWorkInfosForUniqueWork(SyncWorker.DELAYED_WORK_NAME).get().single()

        val scheduleResult = runBlocking { scheduler.scheduleSyncNowIfConnected(includeFailed = true) }
        assertEquals(SyncNowScheduleResult.ENQUEUED, scheduleResult)

        val syncNowInfos = workManager.getWorkInfosForUniqueWork(SyncWorker.SYNC_NOW_WORK_NAME).get()
        assertEquals(1, syncNowInfos.size)
        val firstSyncNow = syncNowInfos.single()
        assertTrue(
            firstSyncNow.state == WorkInfo.State.ENQUEUED ||
                firstSyncNow.state == WorkInfo.State.RUNNING
        )
        assertNotEquals(WorkInfo.State.CANCELLED, firstSyncNow.state)
        assertNotEquals(WorkInfo.State.FAILED, firstSyncNow.state)
        assertEquals(NetworkType.NOT_REQUIRED, firstSyncNow.constraints.requiredNetworkType)

        // Second enqueue uses KEEP so the first sync_now work is neither cancelled nor duplicated
        scheduler.scheduleSyncNow(includeFailed = false)
        val syncNowAfterKeep = workManager.getWorkInfosForUniqueWork(SyncWorker.SYNC_NOW_WORK_NAME).get()
        assertEquals(1, syncNowAfterKeep.size)
        assertEquals(firstSyncNow.id, syncNowAfterKeep.single().id)
        assertNotEquals(WorkInfo.State.CANCELLED, syncNowAfterKeep.single().state)

        // Existing WORK_NAME and DELAYED_WORK_NAME are NEVER cancelled
        val primaryAfter = workManager.getWorkInfosForUniqueWork(SyncWorker.WORK_NAME).get().single()
        val delayedAfter = workManager.getWorkInfosForUniqueWork(SyncWorker.DELAYED_WORK_NAME).get().single()
        assertEquals(primaryBefore.id, primaryAfter.id)
        assertEquals(delayedBefore.id, delayedAfter.id)
        assertNotEquals(WorkInfo.State.CANCELLED, primaryAfter.state)
        assertNotEquals(WorkInfo.State.CANCELLED, delayedAfter.state)
    }

    @Test
    fun syncNowIsNotEnqueuedWhenServerOfflineOrUnreachable() = runBlocking {
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : NetworkConnectivity {
            override fun isOnline(): Boolean = onlineFlow.value
            override fun observeOnline(): Flow<Boolean> = onlineFlow
        }
        val healthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> = Response.error(
                    503,
                    okhttp3.ResponseBody.create(null, ""),
                )
            },
            networkMonitor = connectivity,
            throttleMillis = 0L,
            timeoutMillis = 1_000L,
        )
        healthMonitor.markUnreachable()

        val scheduler = OfflineSyncScheduler(
            context = context,
            localAppSettingsDataSource = settings,
            networkMonitor = connectivity,
            backendHealthMonitor = healthMonitor,
        )

        val unreachableResult = scheduler.scheduleSyncNowIfConnected(includeFailed = true)
        assertEquals(SyncNowScheduleResult.SKIPPED_OFFLINE_OR_DISCONNECTED, unreachableResult)
        assertTrue(workManager.getWorkInfosForUniqueWork(SyncWorker.SYNC_NOW_WORK_NAME).get().isEmpty())

        healthMonitor.markConnected()
        onlineFlow.value = false
        val offlineResult = scheduler.scheduleSyncNowIfConnected(includeFailed = true)
        assertEquals(SyncNowScheduleResult.SKIPPED_OFFLINE_OR_DISCONNECTED, offlineResult)
        assertTrue(workManager.getWorkInfosForUniqueWork(SyncWorker.SYNC_NOW_WORK_NAME).get().isEmpty())
    }

    @Test
    fun syncNowWorkerNeverReturnsRetryOnTransientOrUnexpectedErrors() = runBlocking {
        var delayedCalled = false
        val retryWithoutDelayResult = SyncWorker.executeSyncWork(
            runOnce = {
                SyncResult.Retry(
                    reason = "Server belum tersambung.",
                    retryAfterSeconds = null,
                    successCount = 1,
                    failedCount = 0,
                )
            },
            scheduleDelayed = { delayedCalled = true },
            scheduleContinuation = {},
            runAttemptCount = 0,
            isSyncNow = true,
            includeFailed = true,
        )

        assertTrue(retryWithoutDelayResult is ListenableWorker.Result.Success)
        assertFalse(delayedCalled)
        val retryOutput = (retryWithoutDelayResult as ListenableWorker.Result.Success).outputData
        assertEquals(SyncRunOutcome.RETRY.name, retryOutput.getString(SyncWorker.KEY_OUTCOME))
        assertEquals(1, retryOutput.getInt(SyncWorker.KEY_SYNCED_COUNT, -1))
        assertEquals(true, retryOutput.getBoolean(SyncWorker.KEY_INCLUDED_FAILED, false))

        val retryWith429Result = SyncWorker.executeSyncWork(
            runOnce = {
                SyncResult.Retry(
                    reason = "Rate limited",
                    retryAfterSeconds = 45L,
                    successCount = 0,
                    failedCount = 1,
                )
            },
            scheduleDelayed = { delayedCalled = true },
            scheduleContinuation = {},
            runAttemptCount = 0,
            isSyncNow = true,
            includeFailed = true,
        )
        assertTrue(retryWith429Result is ListenableWorker.Result.Success)
        assertFalse(delayedCalled)

        val failedResult = SyncWorker.executeSyncWork(
            runOnce = { SyncResult.Failed(IOException("Socket reset")) },
            scheduleDelayed = { delayedCalled = true },
            scheduleContinuation = {},
            runAttemptCount = 0,
            isSyncNow = true,
            includeFailed = false,
        )
        assertTrue(failedResult is ListenableWorker.Result.Success)
        val failedOutput = (failedResult as ListenableWorker.Result.Success).outputData
        assertEquals(SyncRunOutcome.FAILED.name, failedOutput.getString(SyncWorker.KEY_OUTCOME))
        assertEquals("Socket reset", failedOutput.getString(SyncWorker.KEY_REASON))
    }

    @Test
    fun pausedQueue_backgroundWorkerReschedulesRecheck_andSyncNowReportsCode() = runBlocking {
        var delayedSeconds: Long? = null
        val background = SyncWorker.executeSyncWork(
            runOnce = { SyncResult.Paused(code = "TENANT_SUSPENDED", message = "x") },
            scheduleDelayed = { delayedSeconds = it },
            scheduleContinuation = {},
            runAttemptCount = 0,
        )
        assertTrue(background is ListenableWorker.Result.Success)
        assertEquals(SyncWorker.PAUSED_RECHECK_SECONDS, delayedSeconds)

        delayedSeconds = null
        val now = SyncWorker.executeSyncWork(
            runOnce = { SyncResult.Paused(code = "APP_UPDATE_REQUIRED", message = "x") },
            scheduleDelayed = { delayedSeconds = it },
            scheduleContinuation = {},
            runAttemptCount = 0,
            isSyncNow = true,
        )
        val output = (now as ListenableWorker.Result.Success).outputData
        assertEquals(SyncRunOutcome.PAUSED.name, output.getString(SyncWorker.KEY_OUTCOME))
        assertEquals("APP_UPDATE_REQUIRED", output.getString(SyncWorker.KEY_REASON))
        assertEquals(null, delayedSeconds)
    }

    @Test
    fun autoSyncTriggerFiresOnLoginWhenAlreadyConnected_notWhileLoggedOut() = runBlocking {
        val onlineFlow = MutableStateFlow(true)
        val backendStatusFlow = MutableStateFlow(BackendStatus.CONNECTED)
        val pinRequiredFlow = MutableStateFlow(false)
        // clearSession setelah unlock gagal: PIN tidak lagi diminta, tetapi belum ada user.
        val activeUserIdFlow = MutableStateFlow<String?>(null)
        val triggers = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED)

        val job = launch {
            observeAutoSyncTriggers(
                onlineFlow = onlineFlow,
                backendStatusFlow = backendStatusFlow,
                pinUnlockRequiredFlow = pinRequiredFlow,
                activeUserIdFlow = activeUserIdFlow,
                logger = {},
                onTriggerSyncNow = { triggers.send(Unit) },
            )
        }
        kotlinx.coroutines.delay(50)
        assertTrue(triggers.tryReceive().isFailure)

        activeUserIdFlow.value = "kasir-1"
        kotlinx.coroutines.withTimeout(2_000) { triggers.receive() }

        // Ganti user saat tetap tersambung juga memicu sync antrean user baru.
        activeUserIdFlow.value = "kasir-2"
        kotlinx.coroutines.withTimeout(2_000) { triggers.receive() }
        job.cancel()
    }

    @Test
    fun autoSyncTriggerFiresAfterPinUnlockedAndWhenBackendRecovers() = runBlocking {
        val onlineFlow = MutableStateFlow(true)
        val backendStatusFlow = MutableStateFlow(BackendStatus.CONNECTED)
        val pinRequiredFlow = MutableStateFlow(true)
        var triggerCount = 0
        val unlockedTriggered = CompletableDeferred<Unit>()
        val recoveredTriggered = CompletableDeferred<Unit>()

        val job = launch {
            observeAutoSyncTriggers(
                onlineFlow = onlineFlow,
                backendStatusFlow = backendStatusFlow,
                pinUnlockRequiredFlow = pinRequiredFlow,
                onTriggerSyncNow = {
                    triggerCount += 1
                    if (triggerCount == 1) unlockedTriggered.complete(Unit)
                    if (triggerCount == 2) recoveredTriggered.complete(Unit)
                },
            )
        }

        // Still locked by PIN -> must NOT trigger
        kotlinx.coroutines.delay(50L)
        assertEquals(0, triggerCount)

        // Kasir unlocks PIN -> triggers immediately
        pinRequiredFlow.value = false
        withTimeout(2_000L) { unlockedTriggered.await() }
        assertEquals(1, triggerCount)

        // Backend goes unreachable then recovers -> triggers again
        backendStatusFlow.value = BackendStatus.UNREACHABLE
        kotlinx.coroutines.delay(30L)
        backendStatusFlow.value = BackendStatus.CONNECTED
        withTimeout(2_000L) { recoveredTriggered.await() }
        assertEquals(2, triggerCount)

        job.cancel()
    }

    @Test
    fun pollingRecoveryTriggersAutoSyncExactlyOnceWithoutNetworkChange() = runBlocking {
        val onlineFlow = MutableStateFlow(true)
        var backendAlive = false
        lateinit var healthMonitor: BackendHealthMonitor
        healthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
                    return if (backendAlive) {
                        Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
                    } else {
                        Response.error(503, okhttp3.ResponseBody.create(null, ""))
                    }
                }
            },
            networkMonitor = object : NetworkConnectivity {
                override fun isOnline(): Boolean = onlineFlow.value
                override fun observeOnline(): Flow<Boolean> = onlineFlow
            },
            throttleMillis = 0L,
            timeoutMillis = 1_000L,
        )
        healthMonitor.markUnreachable()
        assertEquals(BackendStatus.UNREACHABLE, healthMonitor.status.value)

        val pinRequiredFlow = MutableStateFlow(false)
        var triggerCount = 0
        val synced = CompletableDeferred<Unit>()
        val pollCount = java.util.concurrent.atomic.AtomicInteger(0)

        val triggerJob = launch {
            observeAutoSyncTriggers(
                onlineFlow = onlineFlow,
                backendStatusFlow = healthMonitor.status,
                pinUnlockRequiredFlow = pinRequiredFlow,
                onTriggerSyncNow = {
                    triggerCount += 1
                    synced.complete(Unit)
                },
            )
        }
        val pollJob = launch {
            observeBackendRecoveryPolling(
                onlineFlow = onlineFlow,
                backendStatusFlow = healthMonitor.status,
                pollIntervalMillis = 20L,
                onRefreshHealth = {
                    if (pollCount.incrementAndGet() >= 2) {
                        backendAlive = true
                    }
                    healthMonitor.refresh(force = true)
                },
            )
        }

        withTimeout(3_000L) { synced.await() }
        kotlinx.coroutines.delay(80L)
        assertEquals(BackendStatus.CONNECTED, healthMonitor.status.value)
        assertEquals(1, triggerCount)

        triggerJob.cancel()
        pollJob.cancel()
    }

    @Test
    fun periodicRecalibrationDoesNotInterfereWithUnreachablePolling() = runBlocking {
        val onlineFlow = MutableStateFlow(true)
        var backendAlive = true
        val healthMonitor = BackendHealthMonitor(
            healthApi = object : HealthApi {
                override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
                    return if (backendAlive) {
                        Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up")))
                    } else {
                        Response.error(503, okhttp3.ResponseBody.create(null, ""))
                    }
                }
            },
            networkMonitor = object : NetworkConnectivity {
                override fun isOnline(): Boolean = onlineFlow.value
                override fun observeOnline(): Flow<Boolean> = onlineFlow
            },
            throttleMillis = 0L,
            timeoutMillis = 1_000L,
        )
        healthMonitor.markConnected()

        val pinRequiredFlow = MutableStateFlow(false)
        var triggerCount = 0
        val firstConnected = CompletableDeferred<Unit>()
        val recoveredAfterDrop = CompletableDeferred<Unit>()

        val triggerJob = launch {
            observeAutoSyncTriggers(
                onlineFlow = onlineFlow,
                backendStatusFlow = healthMonitor.status,
                pinUnlockRequiredFlow = pinRequiredFlow,
                onTriggerSyncNow = {
                    triggerCount += 1
                    if (triggerCount == 1) firstConnected.complete(Unit)
                    if (triggerCount == 2) recoveredAfterDrop.complete(Unit)
                },
            )
        }
        val pollJob = launch {
            observeBackendRecoveryPolling(
                onlineFlow = onlineFlow,
                backendStatusFlow = healthMonitor.status,
                pollIntervalMillis = 20L,
                onRefreshHealth = { healthMonitor.refresh(force = true) },
            )
        }
        val recalJob = launch {
            observeConnectedClockRecalibration(
                onlineFlow = onlineFlow,
                backendStatusFlow = healthMonitor.status,
                intervalMillis = 40L,
                onRefreshHealth = { healthMonitor.refresh(force = true) },
            )
        }

        withTimeout(2_000L) { firstConnected.await() }
        assertEquals(1, triggerCount)

        // Backend drops while Wi-Fi stays online -> recalibration detects or markUnreachable triggers polling
        backendAlive = false
        healthMonitor.markUnreachable()
        kotlinx.coroutines.delay(50L)

        // Backend comes back while Wi-Fi stays online -> polling recovers CONNECTED and triggers once
        backendAlive = true
        withTimeout(3_000L) { recoveredAfterDrop.await() }
        kotlinx.coroutines.delay(80L)
        assertEquals(2, triggerCount)

        triggerJob.cancel()
        pollJob.cancel()
        recalJob.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun pollingAndRecalibrationOnlyRunWhileLifecycleIsStarted() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            withTimeout(5_000L) {
                val owner = object : LifecycleOwner {
                    val registry = LifecycleRegistry.createUnsafe(this)
                    override val lifecycle: Lifecycle get() = registry
                }
                owner.registry.currentState = Lifecycle.State.CREATED

                val onlineFlow = MutableStateFlow(true)
                val backendStatusFlow = MutableStateFlow(BackendStatus.UNREACHABLE)
                val pollCalls = java.util.concurrent.atomic.AtomicInteger(0)
                val recalCalls = java.util.concurrent.atomic.AtomicInteger(0)
                val firstPoll = CompletableDeferred<Unit>()
                val firstRecal = CompletableDeferred<Unit>()

                val job = launch {
                    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        launch {
                            observeBackendRecoveryPolling(
                                onlineFlow = onlineFlow,
                                backendStatusFlow = backendStatusFlow,
                                pollIntervalMillis = 20L,
                                onRefreshHealth = {
                                    pollCalls.incrementAndGet()
                                    firstPoll.complete(Unit)
                                },
                            )
                        }
                        launch {
                            observeConnectedClockRecalibration(
                                onlineFlow = onlineFlow,
                                backendStatusFlow = backendStatusFlow,
                                intervalMillis = 20L,
                                onRefreshHealth = {
                                    recalCalls.incrementAndGet()
                                    firstRecal.complete(Unit)
                                },
                            )
                        }
                    }
                }

                // Background (CREATED) -> must NOT poll or recalibrate
                kotlinx.coroutines.delay(70L)
                assertEquals(0, pollCalls.get())
                assertEquals(0, recalCalls.get())

                // Foreground (STARTED) with UNREACHABLE -> polling runs
                owner.registry.currentState = Lifecycle.State.STARTED
                firstPoll.await()
                assertEquals(0, recalCalls.get())

                // Switch to CONNECTED in foreground -> recalibration runs
                backendStatusFlow.value = BackendStatus.CONNECTED
                firstRecal.await()

                // Move back to background (CREATED / ON_STOP) -> both stop completely
                owner.registry.currentState = Lifecycle.State.CREATED
                val pollsAtStop = pollCalls.get()
                val recalsAtStop = recalCalls.get()
                kotlinx.coroutines.delay(80L)
                assertEquals(pollsAtStop, pollCalls.get())
                assertEquals(recalsAtStop, recalCalls.get())

                owner.registry.currentState = Lifecycle.State.DESTROYED
                job.join()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
