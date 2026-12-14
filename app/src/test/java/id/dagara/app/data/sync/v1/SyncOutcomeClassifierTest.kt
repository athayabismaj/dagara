package id.dagara.app.data.sync.v1

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncOutcomeClassifierTest {
    private fun error(status: Int, code: String, retryable: Boolean? = null, retryAfter: Long? = null) =
        SyncHttpResult.Error(
            httpStatus = status,
            code = code,
            message = "pesan server apa pun",
            details = retryable?.let { buildJsonObject { put("retryable", JsonPrimitive(it)) } },
            retryAfterSeconds = retryAfter,
        )

    @Test
    fun created201_andDuplicate200_areSynced() {
        val created = SyncOutcomeClassifier.classify(SyncHttpResult.Ok(201, "CREATED", serverId = "s1", documentNumber = "TRX-1"))
        assertEquals(SyncItemOutcome.Synced("s1", "TRX-1", emptyList(), duplicate = false), created)
        val dup = SyncOutcomeClassifier.classify(SyncHttpResult.Ok(200, "DUPLICATE", serverId = "s1"))
        assertTrue(dup is SyncItemOutcome.Synced && dup.duplicate)
    }

    @Test
    fun inReview202_stopsAutomaticRetry() {
        val outcome = SyncOutcomeClassifier.classify(SyncHttpResult.Ok(202, "IN_REVIEW", reviewId = "r1", reasonCode = "OFFLINE_STOCK_CONFLICT"))
        assertEquals(SyncItemOutcome.InReview("r1", "OFFLINE_STOCK_CONFLICT"), outcome)
    }

    @Test
    fun retryableConflicts_retryItemWithBackoff() {
        assertTrue(SyncOutcomeClassifier.classify(error(409, "OFFLINE_DEPENDENCY_MISSING")) is SyncItemOutcome.RetryItem)
        assertTrue(SyncOutcomeClassifier.classify(error(409, "ACTIVE_CASH_SESSION_EXISTS")) is SyncItemOutcome.RetryItem)
        assertTrue(SyncOutcomeClassifier.classify(error(409, "SOMETHING_NEW", retryable = true)) is SyncItemOutcome.RetryItem)
    }

    @Test
    fun nonRetryableConflictAndValidation_areFailed() {
        assertTrue(SyncOutcomeClassifier.classify(error(409, "OFFLINE_PRICE_CONFLICT")) is SyncItemOutcome.Failed)
        assertTrue(SyncOutcomeClassifier.classify(error(400, "VALIDATION_ERROR")) is SyncItemOutcome.Failed)
        assertTrue(SyncOutcomeClassifier.classify(error(422, "OFFLINE_TIME_IN_FUTURE")) is SyncItemOutcome.Failed)
        assertTrue(SyncOutcomeClassifier.classify(error(403, "TERMINAL_NOT_REGISTERED")) is SyncItemOutcome.Failed)
    }

    @Test
    fun globalConditions_pauseQueueInsteadOfFailingItem() {
        listOf(
            error(403, "TENANT_SUSPENDED"),
            error(403, "MEMBERSHIP_DISABLED"),
            error(403, "PASSWORD_CHANGE_REQUIRED"),
            error(426, "APP_UPDATE_REQUIRED"),
            error(426, ""),
        ).forEach { result ->
            assertTrue("$result", SyncOutcomeClassifier.classify(result) is SyncItemOutcome.Paused)
        }
    }

    @Test
    fun auth401_isAuthRequired_andTransientCodesStopTheRun() {
        assertTrue(SyncOutcomeClassifier.classify(error(401, "UNAUTHORIZED")) is SyncItemOutcome.AuthRequired)
        val limited = SyncOutcomeClassifier.classify(error(429, "RATE_LIMITED", retryAfter = 30))
        assertEquals(30L, (limited as SyncItemOutcome.Transient).retryAfterSeconds)
        assertTrue(SyncOutcomeClassifier.classify(error(503, "SERVICE_UNAVAILABLE")) is SyncItemOutcome.Transient)
        assertTrue(SyncOutcomeClassifier.classify(SyncHttpResult.Network("timeout")) is SyncItemOutcome.Transient)
    }

    @Test
    fun unknownSuccessStatus_isTransientNotFailed() {
        assertTrue(SyncOutcomeClassifier.classify(SyncHttpResult.Ok(200, "WHATEVER")) is SyncItemOutcome.Transient)
    }

    @Test
    fun retryDelay_isExponentialAndCapped() {
        assertEquals(30_000L, SyncOutcomeClassifier.retryDelayMillis(0))
        assertEquals(60_000L, SyncOutcomeClassifier.retryDelayMillis(1))
        assertEquals(15 * 60_000L, SyncOutcomeClassifier.retryDelayMillis(10))
    }
}
