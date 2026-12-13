package com.tbterminal.app.ui.common

import com.tbterminal.app.data.remote.ApiErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubmissionIdempotencyTrackerTest {
    @Test
    fun idempotencyKeyReusedErrorCodeResetsKeyWithoutCheckingMessageText() {
        var counter = 0
        val tracker = SubmissionIdempotencyTracker<String>(
            prefix = "test",
            keyGenerator = { "k-${++counter}" },
        )
        val firstKey = tracker.resolveKey("intent-1")
        assertEquals("test-k-1", firstKey)

        tracker.onError(ApiErrorCodes.NETWORK_TIMEOUT, null)
        assertTrue(tracker.isOutcomeAmbiguous)
        assertEquals(firstKey, tracker.resolveKey("intent-1"))

        tracker.onError(ApiErrorCodes.IDEMPOTENCY_KEY_REUSED, "Pesan bebas dari server")
        assertFalse(tracker.isOutcomeAmbiguous)
        val regenerated = tracker.resolveKey("intent-1")
        assertNotEquals(firstKey, regenerated)
    }
}
