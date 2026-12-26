package id.dagara.app.data.sync

import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.model.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSessionAgeWarningTest {
    @Test
    fun policyBoundaries_triggerWarningAt48HoursAndCriticalAt66Hours() {
        val openedAt = 1_700_000_000_000L
        val hourMs = OfflineSessionAgePolicy.MILLIS_PER_HOUR

        assertNull(
            OfflineSessionAgePolicy.evaluateOpenedAt(
                openedAtMillis = openedAt,
                nowMillis = openedAt + (48 * hourMs) - 1L
            )
        )

        val at48h = OfflineSessionAgePolicy.evaluateOpenedAt(
            openedAtMillis = openedAt,
            nowMillis = openedAt + (48 * hourMs)
        )
        assertNotNull(at48h)
        at48h!!
        assertEquals(OfflineSessionAgeSeverity.WARNING, at48h.severity)
        assertEquals(48L, at48h.ageHours)
        assertEquals(24L, at48h.remainingHours)
        assertFalse(at48h.isExpired)
        assertTrue(at48h.message.contains("Segera sambungkan internet supaya transaksinya terkirim"))

        val at65h59m = OfflineSessionAgePolicy.evaluateOpenedAt(
            openedAtMillis = openedAt,
            nowMillis = openedAt + (66 * hourMs) - 1L
        )!!
        assertEquals(OfflineSessionAgeSeverity.WARNING, at65h59m.severity)

        val at66h = OfflineSessionAgePolicy.evaluateOpenedAt(
            openedAtMillis = openedAt,
            nowMillis = openedAt + (66 * hourMs)
        )!!
        assertEquals(OfflineSessionAgeSeverity.CRITICAL, at66h.severity)
        assertEquals(66L, at66h.ageHours)
        assertEquals(6L, at66h.remainingHours)
        assertFalse(at66h.isExpired)
        assertTrue(at66h.message.contains("Segera sambungkan internet supaya transaksinya terkirim"))

        val at72h = OfflineSessionAgePolicy.evaluateOpenedAt(
            openedAtMillis = openedAt,
            nowMillis = openedAt + (72 * hourMs)
        )!!
        assertEquals(OfflineSessionAgeSeverity.CRITICAL, at72h.severity)
        assertTrue(at72h.isExpired)
        assertTrue(at72h.message.contains("Segera sambungkan internet supaya transaksinya terkirim"))
    }

    @Test
    fun policyEvaluateUnsyncedSessions_ignoresSyncedSessionsAndUsesOldestUnsynced() {
        val baseTime = 1_700_000_000_000L
        val hourMs = OfflineSessionAgePolicy.MILLIS_PER_HOUR
        val now = baseTime + (70 * hourMs)

        val sessions = listOf(
            // Synced / server-backed session (80h old) must be ignored
            LocalCashSessionEntity(
                localId = 1L,
                serverId = "srv-sess-old",
                clientGeneratedId = "sess-1",
                cashierUserId = "kasir-1",
                status = "OPEN",
                openedAt = baseTime - (10 * hourMs),
                syncStatus = SyncStatus.SYNCED
            ),
            // Unsynced session 50h old
            LocalCashSessionEntity(
                localId = 2L,
                serverId = null,
                clientGeneratedId = "sess-2",
                cashierUserId = "kasir-1",
                status = "CLOSED",
                openedAt = baseTime + (20 * hourMs),
                syncStatus = SyncStatus.PENDING
            ),
            // Oldest unsynced session 67h old
            LocalCashSessionEntity(
                localId = 3L,
                serverId = null,
                clientGeneratedId = "sess-3",
                cashierUserId = "kasir-1",
                status = "OPEN",
                openedAt = baseTime + (3 * hourMs),
                syncStatus = SyncStatus.FAILED
            )
        )

        val alert = OfflineSessionAgePolicy.evaluateUnsyncedSessions(sessions, nowMillis = now)
        assertNotNull(alert)
        alert!!
        assertEquals(OfflineSessionAgeSeverity.CRITICAL, alert.severity)
        assertEquals(67L, alert.ageHours)
        assertEquals(2, alert.affectedSessionCount)
    }
}
