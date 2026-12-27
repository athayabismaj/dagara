package id.dagara.app.data.sync

import id.dagara.app.data.remote.v1.HealthApi
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class BackendHealthMonitorTest {
    /** Semua kerja latar memakai jam test, sehingga tidak ada yang selesai di antara dua pemeriksaan. */
    private fun TestScope.monitor(
        api: HealthApi,
        connectivity: NetworkConnectivity,
        throttleMillis: Long,
        clockMillis: () -> Long = { testScheduler.currentTime },
    ) = BackendHealthMonitor(
        healthApi = api,
        networkMonitor = connectivity,
        throttleMillis = throttleMillis,
        timeoutMillis = 1_000L,
        clockMillis = clockMillis,
        ioDispatcher = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun readinessSuccessMarksBackendConnected() = runTest {
        val api = FakeHealthApi(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))))
        val monitor = monitor(api, FakeConnectivity(true), throttleMillis = 0)

        assertEquals(BackendStatus.CONNECTED, monitor.refresh(force = true))
        assertTrue(api.calls.get() >= 1)
    }

    @Test
    fun readinessServiceUnavailableDoesNotFallBackToLiveness() = runTest {
        val api = FakeHealthApi(Response.error(503, "database down".toResponseBody()))
        val monitor = monitor(api, FakeConnectivity(true), throttleMillis = 0)

        assertEquals(BackendStatus.UNREACHABLE, monitor.refresh(force = true))
    }

    @Test
    fun noNetworkSkipsReadinessAndReturnsUnknown() = runTest {
        val api = FakeHealthApi(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))))
        val monitor = monitor(api, FakeConnectivity(false), throttleMillis = 0)

        assertEquals(BackendStatus.UNKNOWN, monitor.refresh(force = true))
        assertEquals(0, api.calls.get())
    }

    @Test
    fun markUnreachableTransitionsConnectedToUnreachableWhenOnlineAndUnknownWhenOffline() = runTest {
        val connectivity = FakeConnectivity(true)
        val api = FakeHealthApi(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))))
        val monitor = monitor(api, connectivity, throttleMillis = 30_000L)
        advanceUntilIdle() // Pemeriksaan pertama saat dibuka selesai dulu.

        monitor.markConnected()
        assertEquals(BackendStatus.CONNECTED, monitor.status.value)

        monitor.markUnreachable()
        assertEquals(BackendStatus.UNREACHABLE, monitor.status.value)

        connectivity.setOnline(false)
        monitor.markUnreachable()
        assertEquals(BackendStatus.UNKNOWN, monitor.status.value)
    }

    @Test
    fun isStaleRespectsThrottleAndResetsOnMarkMethodsAndRecoveryRefresh() = runTest {
        var nowMillis = 10_000L
        val api = FakeHealthApi(Response.error(503, "down".toResponseBody()))
        val monitor = monitor(api, FakeConnectivity(true), throttleMillis = 30_000L, clockMillis = { nowMillis })

        assertTrue(monitor.isStale())
        advanceUntilIdle()

        monitor.markConnected()
        assertFalse(monitor.isStale())

        nowMillis += 29_999L
        assertFalse(monitor.isStale())

        nowMillis += 1L
        assertTrue(monitor.isStale())

        monitor.markUnreachable()
        assertEquals(BackendStatus.UNREACHABLE, monitor.status.value)
        assertFalse(monitor.isStale())

        api.setResponse(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))))
        assertEquals(BackendStatus.CONNECTED, monitor.refresh(force = true))
        assertEquals(BackendStatus.CONNECTED, monitor.status.value)
    }

    @Test
    fun monotonicThrottle_ignoresNegativeOrBackwardJumpAndCachesWithin30Seconds() = runTest {
        var monotonicMillis = 50_000L
        val api = FakeHealthApi(Response.success(ApiEnvelope(data = ReadinessDataDto(status = "ready", database = "up"))))
        val monitor = monitor(api, FakeConnectivity(true), throttleMillis = 30_000L, clockMillis = { monotonicMillis })

        advanceUntilIdle()
        assertEquals(BackendStatus.CONNECTED, monitor.refresh())
        val callsAfterFirst = api.calls.get()
        assertEquals(1, callsAfterFirst)

        // Within 30s on monotonic clock -> throttled (no extra API call)
        monotonicMillis += 29_999L
        assertEquals(BackendStatus.CONNECTED, monitor.refresh())
        assertEquals(callsAfterFirst, api.calls.get())

        // Past 30s -> refreshes again
        monotonicMillis += 1L
        assertEquals(BackendStatus.CONNECTED, monitor.refresh())
        assertEquals(callsAfterFirst + 1, api.calls.get())

        // If clock delta ever went negative -> treated as stale and refreshed
        monotonicMillis -= 5_000L
        assertTrue(monitor.isStale())
        assertEquals(BackendStatus.CONNECTED, monitor.refresh())
        assertEquals(callsAfterFirst + 2, api.calls.get())
    }
}

private class FakeHealthApi(initialResponse: Response<ApiEnvelope<ReadinessDataDto>>) : HealthApi {
    private val responseRef = AtomicReference(initialResponse)
    val calls = AtomicInteger(0)

    fun setResponse(response: Response<ApiEnvelope<ReadinessDataDto>>) {
        responseRef.set(response)
    }

    override suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>> {
        calls.incrementAndGet()
        return responseRef.get()
    }
}

private class FakeConnectivity(initial: Boolean) : NetworkConnectivity {
    private val online = MutableStateFlow(initial)
    fun setOnline(value: Boolean) {
        online.value = value
    }

    override fun isOnline(): Boolean = online.value
    override fun observeOnline(): Flow<Boolean> = online
}
