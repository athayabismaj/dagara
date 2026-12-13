package com.tbterminal.app.data.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoSyncTriggerPinDiagnosticTest {
    @Test
    fun pinHold_logsDiagnosticReasonWithoutSensitiveData_andTriggersWhenUnlocked() = runTest {
        val online = MutableStateFlow(true)
        val backend = MutableStateFlow(BackendStatus.CONNECTED)
        val requiresPin = MutableStateFlow(true)
        val secretUserId = "user-uuid-secret-999"
        val userId = MutableStateFlow<String?>(secretUserId)
        val logs = mutableListOf<String>()
        var triggerCount = 0

        val job = launch {
            observeAutoSyncTriggers(
                onlineFlow = online,
                backendStatusFlow = backend,
                pinUnlockRequiredFlow = requiresPin,
                activeUserIdFlow = userId,
                logger = { logs += it },
                onTriggerSyncNow = { triggerCount++ },
            )
        }
        advanceUntilIdle()

        assertEquals(0, triggerCount)
        assertTrue(logs.any { it.contains("reason=PIN_REQUIRED") })
        assertTrue(logs.none { it.contains(secretUserId) })

        requiresPin.value = false
        advanceUntilIdle()

        assertEquals(1, triggerCount)
        assertTrue(logs.any { it.contains("PIN hold released") })
        assertTrue(logs.any { it.contains("scheduling immediate sync") })
        assertFalse(logs.any { it.contains(secretUserId) })

        job.cancel()
    }
}
