package com.tbterminal.app.ui.security

import com.tbterminal.app.data.model.AuthenticatedSession
import com.tbterminal.app.data.model.UserProfile
import com.tbterminal.app.data.remote.dto.DeviceSessionDto
import com.tbterminal.app.data.repository.AuthRepository
import com.tbterminal.app.data.repository.PinUnlockResult
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveSessionsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadRevokeAndLogoutAll_updateStateAndEmitEvent() = runTest {
        val repo = FakeSessionAuthRepo(
            initialSessions = listOf(
                DeviceSessionDto(
                    familyId = "fam-current",
                    deviceId = "dev-1",
                    clientType = "android",
                    createdAt = "2026-12-10T00:00:00Z",
                    lastUsedAt = "2026-12-13T10:00:00Z",
                    expiresAt = "2026-12-20T00:00:00Z",
                    current = true,
                ),
                DeviceSessionDto(
                    familyId = "fam-other",
                    deviceId = "dev-2",
                    clientType = "android",
                    createdAt = "2026-12-11T00:00:00Z",
                    lastUsedAt = "2026-12-12T08:00:00Z",
                    expiresAt = "2026-12-21T00:00:00Z",
                    current = false,
                ),
            )
        )
        val vm = ActiveSessionsViewModel(repo)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(2, vm.uiState.value.sessions.size)

        vm.revokeSession("fam-other")
        advanceUntilIdle()
        assertEquals(listOf("fam-other"), repo.revokedFamilies)
        assertEquals(listOf("fam-current"), vm.uiState.value.sessions.map { it.familyId })

        val events = mutableListOf<ActiveSessionsEvent>()
        val job = launch { events.add(vm.events.first()) }
        vm.logoutAllDevices()
        advanceUntilIdle()
        job.join()
        assertEquals(1, repo.logoutAllCalls)
        assertEquals(listOf<ActiveSessionsEvent>(ActiveSessionsEvent.LoggedOutAll), events)
    }

    private class FakeSessionAuthRepo(
        initialSessions: List<DeviceSessionDto>,
    ) : AuthRepository {
        private val sessions = initialSessions.toMutableList()
        val revokedFamilies = mutableListOf<String>()
        var logoutAllCalls = 0

        override suspend fun getActiveSessions(): RepositoryResult<List<DeviceSessionDto>> =
            RepositoryResult.Success(sessions.toList())

        override suspend fun revokeSession(familyId: String): RepositoryResult<Unit> {
            revokedFamilies += familyId
            sessions.removeAll { it.familyId == familyId }
            return RepositoryResult.Success(Unit)
        }

        override suspend fun logoutAllDevices(): RepositoryResult<Unit> {
            logoutAllCalls++
            return RepositoryResult.Success(Unit)
        }

        override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> = error("unused")
        override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = error("unused")
        override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> = error("unused")
        override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
        override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> = error("unused")
        override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
    }
}
