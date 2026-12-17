package id.dagara.app.ui.statussinkron

import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.repository.SyncQueueUiModel
import id.dagara.app.data.sync.SyncErrorCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncIndicatorReducerTest {

    @Test
    fun `nothing unsent keeps the button hidden`() {
        val state = SyncIndicatorReducer().reduce(SyncQueueSignal())
        assertEquals(SyncButtonMode.HIDDEN, state.mode)
    }

    @Test
    fun `fresh pending changes after reconnect show syncing from zero percent`() {
        val state = SyncIndicatorReducer().reduce(SyncQueueSignal(freshPending = 3))
        assertEquals(SyncButtonMode.SYNCING, state.mode)
        assertEquals(3, state.total)
        assertEquals(0, state.sent)
        assertEquals(0, state.percent)
    }

    @Test
    fun `percent follows sent over total and never decreases when new changes arrive`() {
        val reducer = SyncIndicatorReducer()
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 3))
        val oneSent = reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 2))
        assertEquals(33, oneSent.percent)
        val twoSent = reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 1))
        assertEquals(67, twoSent.percent)
        assertEquals("2 dari 3", "${twoSent.sent} dari ${twoSent.total}")

        // Kasir menambah 3 transaksi baru di tengah pengiriman: total naik, persen tidak turun.
        val grown = reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 4))
        assertEquals(67, grown.percent)
        val after = reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 3))
        assertTrue(after.progress >= grown.progress)
    }

    @Test
    fun `everything sent turns syncing into done then hidden`() {
        val reducer = SyncIndicatorReducer()
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 2))
        val done = reducer.reduce(SyncQueueSignal(isRunning = true))
        assertEquals(SyncButtonMode.DONE, done.mode)
        assertEquals(100, done.percent)
        assertEquals(SyncButtonMode.HIDDEN, reducer.acknowledgeDone(SyncQueueSignal()).mode)
    }

    @Test
    fun `retryable failure after run stops shows failed with remaining count`() {
        val reducer = SyncIndicatorReducer()
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 3))
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 2))
        val failed = reducer.reduce(SyncQueueSignal(isRunning = false, retryingPending = 2))
        assertEquals(SyncButtonMode.FAILED, failed.mode)
        assertEquals(2, failed.unsent)
        assertTrue(failed.autoRetrying)
        assertTrue(failed.canRetry)
        assertEquals(33, failed.percent)
    }

    @Test
    fun `retry continues from last percent and finishes`() {
        val reducer = SyncIndicatorReducer()
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 3))
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 2))
        reducer.reduce(SyncQueueSignal(failed = 2))

        val retrying = reducer.reduce(SyncQueueSignal(isRunning = true, failed = 2))
        assertEquals(SyncButtonMode.SYNCING, retrying.mode)
        assertEquals(33, retrying.percent)
        val oneMore = reducer.reduce(SyncQueueSignal(isRunning = true, failed = 1))
        assertEquals(67, oneMore.percent)
        assertEquals(SyncButtonMode.DONE, reducer.reduce(SyncQueueSignal(isRunning = true)).mode)
    }

    @Test
    fun `failed items are not described as retried automatically`() {
        val state = SyncIndicatorReducer().reduce(SyncQueueSignal(failed = 2))
        assertEquals(SyncButtonMode.FAILED, state.mode)
        assertFalse(state.autoRetrying)
        assertTrue(state.canRetry)
    }

    @Test
    fun `conflicts are counted but retry is not offered when nothing else can be resent`() {
        val state = SyncIndicatorReducer().reduce(SyncQueueSignal(conflict = 2))
        assertEquals(SyncButtonMode.FAILED, state.mode)
        assertEquals(2, state.unsent)
        assertEquals(2, state.conflict)
        assertFalse(state.canRetry)

        val mixed = SyncIndicatorReducer().reduce(SyncQueueSignal(failed = 1, conflict = 1))
        assertEquals(2, mixed.unsent)
        assertTrue(mixed.canRetry)
        assertEquals(1, mixed.conflict)
    }

    @Test
    fun `offline hides the button and keeps progress for when it comes back`() {
        val reducer = SyncIndicatorReducer()
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 4))
        reducer.reduce(SyncQueueSignal(isRunning = true, freshPending = 2))
        val offline = reducer.reduce(SyncQueueSignal(isOffline = true, freshPending = 2))
        assertEquals(SyncButtonMode.HIDDEN, offline.mode)
        val back = reducer.reduce(SyncQueueSignal(freshPending = 2))
        assertEquals(SyncButtonMode.SYNCING, back.mode)
        assertEquals(50, back.percent)
    }

    @Test
    fun `snapshot maps statuses and leaves synced and in review out`() {
        val snapshot = SyncMonitoringSnapshot(
            queueItems = listOf(
                item(1, SyncStatus.PENDING, retryCount = 0),
                item(2, SyncStatus.PENDING, retryCount = 2),
                item(3, SyncStatus.SYNCING, retryCount = 0),
                item(4, SyncStatus.FAILED),
                item(5, SyncStatus.CONFLICT),
                item(6, SyncStatus.IN_REVIEW),
                item(7, SyncStatus.SYNCED),
            ),
        )
        val signal = snapshot.toSyncQueueSignal(isOffline = false, isRunning = true)
        assertEquals(SyncQueueSignal(false, true, freshPending = 2, retryingPending = 1, failed = 1, conflict = 1), signal)
        assertEquals(5, signal.unsent)
    }

    @Test
    fun `announcements and labels follow the design wording`() {
        val syncing = SyncIndicatorState(SyncButtonMode.SYNCING, total = 3, unsent = 3, progress = 0.67f)
        assertEquals("Menyinkronkan 3 perubahan", syncAnnouncement(SyncButtonMode.HIDDEN, syncing))
        assertNull(syncAnnouncement(SyncButtonMode.SYNCING, syncing.copy(progress = 0.9f)))
        assertEquals("Menyinkronkan, 67 persen", syncButtonLabel(syncing))
        val failed = SyncIndicatorState(SyncButtonMode.FAILED, total = 3, unsent = 2)
        assertEquals("Gagal sinkron. 2 perubahan belum terkirim", syncAnnouncement(SyncButtonMode.SYNCING, failed))
        assertEquals("Gagal sinkron, 2 perubahan belum terkirim", syncButtonLabel(failed))
        val done = SyncIndicatorState(SyncButtonMode.DONE, total = 3, unsent = 0, progress = 1f)
        assertEquals("Semua perubahan terkirim", syncAnnouncement(SyncButtonMode.SYNCING, done))
    }

    @Test
    fun `done state hides after nine hundred milliseconds`() = runTest {
        val signals = MutableStateFlow(SyncQueueSignal(isRunning = true, freshPending = 1))
        val states = mutableListOf<SyncIndicatorState>()
        val job = launch { syncIndicatorStates(signals).collect { states += it } }
        runCurrent()
        signals.value = SyncQueueSignal(isRunning = true)
        runCurrent()
        assertEquals(SyncButtonMode.DONE, states.last().mode)
        advanceTimeBy(899)
        runCurrent()
        assertEquals(SyncButtonMode.DONE, states.last().mode)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(SyncButtonMode.HIDDEN, states.last().mode)
        job.cancel()
    }

    private fun item(id: Long, status: SyncStatus, retryCount: Int = 0) = SyncQueueUiModel(
        localId = id,
        entityType = SyncEntityType.TRANSACTION,
        entityId = id,
        syncStatus = status,
        retryCount = retryCount,
        lastError = null,
        errorCategory = SyncErrorCategory.UNKNOWN,
        recommendation = "",
        createdAt = 0L,
        updatedAt = 0L,
    )
}
