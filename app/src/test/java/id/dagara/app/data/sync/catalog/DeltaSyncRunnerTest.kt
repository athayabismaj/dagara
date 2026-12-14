package id.dagara.app.data.sync.catalog

import id.dagara.app.data.remote.NetworkResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeltaSyncRunnerTest {
    private data class Row(val id: String, val updatedAt: String, val isActive: Boolean = true)

    private class MemoryCursorStore(initial: Map<String, String> = emptyMap()) : DeltaCursorStore {
        val values = initial.toMutableMap()
        override suspend fun get(resource: String): String? = values[resource]
        override suspend fun set(resource: String, serverTime: String) {
            values[resource] = serverTime
        }
    }

    private data class Call(val page: Int, val limit: Int, val updatedSince: String?)

    @Test
    fun updatedSince_isServerTimeMinusFiveMinutes_inUtc() {
        assertEquals("2026-12-09T02:55:00Z", DeltaSyncPolicy.updatedSinceFor("2026-12-09T10:00:00+07:00"))
        assertEquals("2026-12-09T02:55:12Z", DeltaSyncPolicy.updatedSinceFor("2026-12-09T03:00:12.987654Z"))
        assertNull(DeltaSyncPolicy.updatedSinceFor(null))
        assertNull(DeltaSyncPolicy.updatedSinceFor("bukan-waktu"))
    }

    @Test
    fun firstSync_isFullPaginated_andStoresFirstPageServerTime() = runBlocking {
        val store = MemoryCursorStore()
        val runner = DeltaSyncRunner(store, pageSize = 2)
        val calls = mutableListOf<Call>()
        val pages = mapOf(
            1 to DeltaPage(listOf(Row("a", "2026-12-09T01:00:00Z"), Row("b", "2026-12-09T01:00:00Z")), 1, 2, "2026-12-09T03:00:00Z"),
            2 to DeltaPage(listOf(Row("c", "2026-12-09T01:00:00Z")), 2, 2, "2026-12-09T03:00:05Z"),
        )
        var applied: List<Row> = emptyList()
        val outcome = runner.run(
            resource = "products",
            fetch = { p, l, since -> calls += Call(p, l, since); NetworkResult.Success(pages.getValue(p)) },
            idOf = Row::id,
            updatedAtOf = Row::updatedAt,
            apply = { applied = it; it.size },
        )
        assertEquals(listOf(Call(1, 2, null), Call(2, 2, null)), calls)
        assertEquals(listOf("a", "b", "c"), applied.map(Row::id))
        val synced = outcome as DeltaSyncOutcome.Synced
        assertTrue(synced.fullSync)
        assertEquals(3, synced.received)
        assertEquals("2026-12-09T03:00:00Z", store.values["products"])
    }

    @Test
    fun deltaSync_sendsOverlap_andIncludesInactiveRowsWithoutDropping() = runBlocking {
        val store = MemoryCursorStore(mapOf("customers" to "2026-12-09T03:00:00Z"))
        val runner = DeltaSyncRunner(store)
        var since: String? = "unset"
        var applied: List<Row> = emptyList()
        val outcome = runner.run(
            resource = "customers",
            fetch = { _, _, s ->
                since = s
                NetworkResult.Success(DeltaPage(listOf(Row("x", "2026-12-09T03:01:00Z", isActive = false)), 1, 1, "2026-12-09T04:00:00Z"))
            },
            idOf = Row::id,
            updatedAtOf = Row::updatedAt,
            apply = { applied = it; it.size },
        )
        assertEquals("2026-12-09T02:55:00Z", since)
        assertEquals(listOf(Row("x", "2026-12-09T03:01:00Z", isActive = false)), applied)
        assertFalse((outcome as DeltaSyncOutcome.Synced).fullSync)
        assertEquals("2026-12-09T04:00:00Z", store.values["customers"])
    }

    @Test
    fun dedupe_keepsLatestUpdatedAtPerId() {
        val rows = listOf(
            Row("A", "2026-12-09T01:00:00Z"),
            Row("b", "2026-12-09T01:00:00Z"),
            Row("a", "2026-12-09T02:00:00Z", isActive = false),
            Row("A", "2026-12-09T00:30:00Z"),
        )
        val result = DeltaSyncPolicy.dedupeLatest(rows, Row::id, Row::updatedAt)
        assertEquals(listOf(Row("a", "2026-12-09T02:00:00Z", isActive = false), Row("b", "2026-12-09T01:00:00Z")), result)
    }

    @Test
    fun newerOrSame_acceptsReplayAndRejectsOlder() {
        assertTrue(DeltaSyncPolicy.isNewerOrSame("2026-12-09T03:00:00Z", "2026-12-09T10:00:00+07:00"))
        assertTrue(DeltaSyncPolicy.isNewerOrSame("2026-12-09T03:00:01Z", "2026-12-09T03:00:00Z"))
        assertFalse(DeltaSyncPolicy.isNewerOrSame("2026-12-09T02:59:59Z", "2026-12-09T03:00:00Z"))
        assertTrue(DeltaSyncPolicy.isNewerOrSame("2026-12-09T02:59:59Z", null))
    }

    @Test
    fun failureOnLaterPage_doesNotApplyOrAdvanceCursor() = runBlocking {
        val store = MemoryCursorStore(mapOf("products" to "2026-12-09T03:00:00Z"))
        val runner = DeltaSyncRunner(store, pageSize = 1)
        var applyCalled = false
        val outcome = runner.run(
            resource = "products",
            fetch = { p, _, _ ->
                if (p == 1) NetworkResult.Success(DeltaPage(listOf(Row("a", "2026-12-09T03:01:00Z")), 1, 3, "2026-12-09T04:00:00Z"))
                else NetworkResult.Error("NETWORK_TIMEOUT", "timeout")
            },
            idOf = Row::id,
            updatedAtOf = Row::updatedAt,
            apply = { applyCalled = true; it.size },
        )
        assertEquals(DeltaSyncOutcome.Failed("products", "NETWORK_TIMEOUT", "timeout"), outcome)
        assertFalse(applyCalled)
        assertEquals("2026-12-09T03:00:00Z", store.values["products"])
    }

    @Test
    fun localApplyFailure_doesNotAdvanceCursor() = runBlocking {
        val store = MemoryCursorStore()
        val runner = DeltaSyncRunner(store)
        val outcome = runner.run(
            resource = "units",
            fetch = { _, _, _ -> NetworkResult.Success(DeltaPage(listOf(Row("u", "2026-12-09T03:01:00Z")), 1, 1, "2026-12-09T04:00:00Z")) },
            idOf = Row::id,
            updatedAtOf = Row::updatedAt,
            apply = { error("disk penuh") },
        )
        assertEquals("LOCAL_APPLY_FAILED", (outcome as DeltaSyncOutcome.Failed).code)
        assertNull(store.values["units"])
    }

    @Test
    fun workResult_retriesTransientOnly() {
        val ok = CatalogSyncReport(listOf(DeltaSyncOutcome.Synced("p", true, 0, 0, null)), settingsSynced = true)
        val transient = CatalogSyncReport(listOf(DeltaSyncOutcome.Failed("p", "NETWORK_TIMEOUT", "x")), settingsSynced = true)
        val forbidden = CatalogSyncReport(listOf(DeltaSyncOutcome.Failed("p", "FORBIDDEN", "x")), settingsSynced = true)
        assertEquals(androidx.work.ListenableWorker.Result.success(), decideCatalogWorkResult(ok, 0))
        assertEquals(androidx.work.ListenableWorker.Result.retry(), decideCatalogWorkResult(transient, 0))
        assertEquals(androidx.work.ListenableWorker.Result.success(), decideCatalogWorkResult(transient, CatalogSyncWorker.MAX_ATTEMPTS))
        assertEquals(androidx.work.ListenableWorker.Result.success(), decideCatalogWorkResult(forbidden, 0))
    }
}
