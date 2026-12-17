package id.dagara.app.ui.statussinkron

import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.local.model.AppDataMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineStripPhaseTest {

    @Test
    fun `offline shorter than two seconds never shows the strip`() = runTest {
        val offline = MutableStateFlow(false)
        val phases = mutableListOf<OfflineStripPhase>()
        val job = launch { offlineStripPhases(offline).collect { phases += it } }
        runCurrent()
        offline.value = true
        runCurrent()
        advanceTimeBy(1_900)
        runCurrent()
        offline.value = false
        runCurrent()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(listOf(OfflineStripPhase.HIDDEN), phases)
        job.cancel()
    }

    @Test
    fun `offline shows after two seconds then online shows for two seconds and hides`() = runTest {
        val offline = MutableStateFlow(false)
        val phases = mutableListOf<OfflineStripPhase>()
        val job = launch { offlineStripPhases(offline).collect { phases += it } }
        runCurrent()
        offline.value = true
        runCurrent()
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(OfflineStripPhase.HIDDEN, phases.last())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(OfflineStripPhase.OFFLINE, phases.last())

        offline.value = false
        runCurrent()
        assertEquals(OfflineStripPhase.ONLINE, phases.last())
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(OfflineStripPhase.ONLINE, phases.last())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(
            listOf(
                OfflineStripPhase.HIDDEN,
                OfflineStripPhase.OFFLINE,
                OfflineStripPhase.ONLINE,
                OfflineStripPhase.HIDDEN,
            ),
            phases,
        )
        job.cancel()
    }

    @Test
    fun `going offline again while online is shown returns to offline at once`() = runTest {
        val offline = MutableStateFlow(true)
        val phases = mutableListOf<OfflineStripPhase>()
        val job = launch { offlineStripPhases(offline).collect { phases += it } }
        runCurrent()
        advanceTimeBy(2_001)
        runCurrent()
        offline.value = false
        runCurrent()
        advanceTimeBy(500)
        offline.value = true
        runCurrent()
        assertEquals(OfflineStripPhase.OFFLINE, phases.last())
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(OfflineStripPhase.OFFLINE, phases.last())
        job.cancel()
    }

    @Test
    fun `strip treats no internet and unreachable server as offline but not local data mode`() {
        assertTrue(OfflineStatus(isInternetOnline = false).isOfflineForStrip())
        assertTrue(OfflineStatus(backendStatus = BackendStatus.UNREACHABLE).isOfflineForStrip())
        assertFalse(OfflineStatus(backendStatus = BackendStatus.CONNECTED).isOfflineForStrip())
        assertFalse(OfflineStatus(backendStatus = BackendStatus.UNKNOWN).isOfflineForStrip())
        assertFalse(
            OfflineStatus(backendStatus = BackendStatus.CONNECTED, appDataMode = AppDataMode.OFFLINE_ONLY)
                .isOfflineForStrip(),
        )
    }
}
