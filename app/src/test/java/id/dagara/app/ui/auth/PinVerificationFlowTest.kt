package id.dagara.app.ui.auth

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.AuthMembershipDto
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.AuthUserDto
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import java.net.ConnectException
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class PinVerificationFlowTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun wrongPinStaysOnPinScreenKeepsTokenAndShowsRemainingAttempts() = runTest {
        val nowMillis = 1_795_000_000_000L
        val api = FakeUnlockAuthApi {
            errorResponse(
                httpCode = 422,
                code = "INVALID_PIN",
                error = "PIN salah",
                data = UnlockDataDto(valid = false, attemptsLeft = 4, lockedUntil = null, forceLogout = false)
            )
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo, clockMillis = { nowMillis }, tickIntervalMillis = 100L)

        viewModel.unlock("999999")
        advanceUntilIdle()

        val state = viewModel.unlockState.value as UnlockState.WrongPin
        assertEquals("PIN salah. Sisa 4 kali coba.", state.message)
        assertEquals(4, state.attemptsLeft)
        assertTrue(sessionManager.hasAccessToken())
        assertTrue(sessionManager.requiresPinUnlock())
        assertEquals("android-dev-1", api.lastUnlockRequest?.deviceId)
    }

    @Test
    fun invalidPinWithoutDetailsReturnsFriendlyWrongPinMessage() = runTest {
        val api = FakeUnlockAuthApi {
            Response.error(
                422,
                """{"error":{"code":"INVALID_PIN","message":"PIN salah"}}""".toResponseBody("application/json".toMediaType())
            )
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo)

        viewModel.unlock("999999")
        advanceUntilIdle()

        val state = viewModel.unlockState.value as UnlockState.Error
        assertEquals("PIN salah. Coba lagi.", state.message)
    }

    @Test
    fun http400InvalidRequestSurfacesBackendErrorInsteadOfWrongPin() = runTest {
        val api = FakeUnlockAuthApi {
            Response.error(
                400,
                """{"error":{"code":"INVALID_REQUEST","message":"Format request tidak valid","details":null}}"""
                    .toResponseBody("application/json".toMediaType())
            )
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo)

        viewModel.unlock("123456")
        advanceUntilIdle()

        val state = viewModel.unlockState.value as UnlockState.Error
        assertEquals("Belum berhasil. Periksa isianmu, lalu coba lagi.", state.message)
    }

    @Test
    fun reachingLimitLocksOutWithCountdownAndEscalatingBackoff() = runTest {
        var nowMillis = 1_795_000_000_000L
        var elapsedMillis = 10_000L
        val backoffSchedule = listOf(30L, 60L, 300L, 900L)
        var callIndex = 0
        val api = FakeUnlockAuthApi {
            val seconds = backoffSchedule[callIndex.coerceAtMost(backoffSchedule.lastIndex)]
            callIndex++
            val lockedUntil = Instant.ofEpochMilli(nowMillis + seconds * 1000L).toString()
            errorResponse(
                httpCode = 423,
                code = "PIN_LOCKED",
                error = "PIN salah",
                data = UnlockDataDto(valid = false, attemptsLeft = 0, lockedUntil = lockedUntil, forceLogout = false)
            )
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher, clockMillis = { nowMillis })
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { nowMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        for (expectedSeconds in backoffSchedule) {
            viewModel.unlock("999999")
            testDispatcher.scheduler.runCurrent()

            val locked = viewModel.unlockState.value as UnlockState.LockedOut
            assertEquals(expectedSeconds, locked.remainingSeconds)
            assertTrue(sessionManager.hasAccessToken())

            // Simulate monotonic lock window expiring
            nowMillis += expectedSeconds * 1000L + 10L
            elapsedMillis += expectedSeconds * 1000L + 10L
            advanceTimeBy(150L)
            testDispatcher.scheduler.runCurrent()
            assertEquals(UnlockState.Idle, viewModel.unlockState.value)
        }
    }

    @Test
    fun lockoutCountdown_ignoresWallClockForwardAndBackwardJumps() = runTest {
        var wallMillis = 1_795_000_000_000L
        var elapsedMillis = 50_000L
        val api = FakeUnlockAuthApi {
            val lockedUntil = Instant.ofEpochMilli(wallMillis + 30_000L).toString()
            errorResponse(
                httpCode = 423,
                code = "PIN_LOCKED",
                error = "PIN terkunci",
                data = UnlockDataDto(valid = false, attemptsLeft = 0, lockedUntil = lockedUntil, forceLogout = false)
            )
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher, clockMillis = { wallMillis })
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { wallMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        viewModel.unlock("999999")
        testDispatcher.scheduler.runCurrent()
        val initial = viewModel.unlockState.value as UnlockState.LockedOut
        assertEquals(30L, initial.remainingSeconds)

        // Advance wall clock by +1 hour while monotonic time only moves 1 second -> alert must stay at 29s
        wallMillis += 3_600_000L
        elapsedMillis += 1_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        val afterForwardJump = viewModel.unlockState.value as UnlockState.LockedOut
        assertEquals(29L, afterForwardJump.remainingSeconds)

        // Move wall clock backward by 2 hours (-1h relative to start) while monotonic time moves +1s -> 28s, never +1h
        wallMillis -= 7_200_000L
        elapsedMillis += 1_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        val afterBackwardJump = viewModel.unlockState.value as UnlockState.LockedOut
        assertEquals(28L, afterBackwardJump.remainingSeconds)

        // Expires strictly after remaining 28s of monotonic time pass
        elapsedMillis += 28_001L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)
    }

    @Test
    fun tenthFailureForcesLogoutAndClearsLocalSession() = runTest {
        val api = FakeUnlockAuthApi {
            errorResponse(
                httpCode = 403,
                code = "PIN_MAX_ATTEMPTS_EXCEEDED",
                error = "Batas percobaan PIN terlampaui. Silakan login kembali.",
                data = UnlockDataDto(valid = false, attemptsLeft = 0, lockedUntil = null, forceLogout = true)
            )
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo)

        viewModel.unlock("999999")
        advanceUntilIdle()

        assertTrue(viewModel.unlockState.value is UnlockState.ForceLogout)
        assertFalse(sessionManager.hasAccessToken())
        assertTrue(viewModel.authState.value is AuthState.Error)
    }

    @Test
    fun validPinUnlocksSessionAndClearsLockState() = runTest {
        var failFirst = true
        val api = FakeUnlockAuthApi {
            if (failFirst) {
                failFirst = false
                errorResponse(
                    httpCode = 422,
                    code = "INVALID_PIN",
                    error = "PIN salah",
                    data = UnlockDataDto(valid = false, attemptsLeft = 4, lockedUntil = null, forceLogout = false)
                )
            } else {
                Response.success(
                    ApiEnvelope(
                        data = UnlockDataDto(valid = true, attemptsLeft = 5, lockedUntil = null, forceLogout = false)
                    )
                )
            }
        }
        val sessionManager = seededSessionManager()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo)

        viewModel.unlock("999999")
        advanceUntilIdle()
        assertTrue(viewModel.unlockState.value is UnlockState.WrongPin)

        viewModel.unlock("654321")
        advanceUntilIdle()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertTrue(sessionManager.hasAccessToken())
        assertFalse(sessionManager.requiresPinUnlock())
    }

    @Test
    fun legacy4DigitAndWeakPin123456StillUnlockAndNotifyPinResetSuccessClearsLockout() = runTest {
        val api = FakeUnlockAuthApi {
            Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
        }
        val sessionManager = seededSessionManager(role = "OWNER")
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo)

        // Legacy 4-digit PIN and weak 123456 remain accepted for unlock
        viewModel.unlock("1234")
        advanceUntilIdle()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertEquals("1234", api.lastUnlockRequest?.pin)

        sessionManager.lockForResume()
        viewModel.forceClearUnlockState()
        viewModel.unlock("123456")
        advanceUntilIdle()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertEquals("123456", api.lastUnlockRequest?.pin)

        // notifyPinResetSuccess clears unlock/lockout state and sets pinNotice
        viewModel.notifyPinResetSuccess()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)
        assertEquals(AuthViewModel.PIN_RESET_SUCCESS_MESSAGE, viewModel.pinNotice.value)
        viewModel.clearPinNotice()
        assertNull(viewModel.pinNotice.value)
    }

    @Test
    fun http423PinLockedDisplaysLockedUntilTimestampAndFallsBackToRetryAfter() = runTest(testDispatcher) {
        val nowMillis = 1_795_000_000_000L
        val lockedUntilIso = Instant.ofEpochMilli(nowMillis + 90_000L).toString()
        val apiWithTimestamp = FakeUnlockAuthApi {
            errorResponse(
                httpCode = 423,
                code = "PIN_LOCKED",
                error = "PIN terkunci",
                data = UnlockDataDto(valid = false, attemptsLeft = 0, lockedUntil = lockedUntilIso, forceLogout = false)
            )
        }
        val sessionManager1 = seededSessionManager()
        val repo1 = RemoteAuthRepository(sessionManager1, { apiWithTimestamp }, { "android-dev-1" }, testDispatcher, clockMillis = { nowMillis })
        val vm1 = AuthViewModel(repo1, clockMillis = { nowMillis }, tickIntervalMillis = 100L)

        vm1.unlock("999999")
        testDispatcher.scheduler.runCurrent()

        val locked1 = vm1.unlockState.value as UnlockState.LockedOut
        assertEquals(nowMillis + 90_000L, locked1.lockedUntilEpochMillis)
        assertEquals(90L, locked1.remainingSeconds)
        val expectedTime = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
            .format(Instant.ofEpochMilli(locked1.lockedUntilEpochMillis).atZone(ZoneOffset.UTC).toLocalTime())
        assertEquals(
            "PIN terkunci hingga $expectedTime · 01:30",
            formatPinLockoutMessage(locked1.lockedUntilEpochMillis, locked1.remainingSeconds, ZoneOffset.UTC)
        )
        vm1.forceClearUnlockState()

        val apiWithRetryAfterOnly = FakeUnlockAuthApi {
            val raw = Response.error<ApiEnvelope<UnlockDataDto>>(
                423,
                """{"error":{"code":"PIN_LOCKED","message":"Locked"}}"""
                    .toResponseBody("application/json".toMediaType())
            ).raw().newBuilder()
                .header("Retry-After", "45")
                .build()
            Response.error(
                """{"error":{"code":"PIN_LOCKED","message":"Locked"}}"""
                    .toResponseBody("application/json".toMediaType()),
                raw
            )
        }
        val sessionManager2 = seededSessionManager()
        val repo2 = RemoteAuthRepository(sessionManager2, { apiWithRetryAfterOnly }, { "android-dev-1" }, testDispatcher, clockMillis = { nowMillis })
        val vm2 = AuthViewModel(repo2, clockMillis = { nowMillis }, tickIntervalMillis = 100L)

        vm2.unlock("999999")
        testDispatcher.scheduler.runCurrent()

        val locked2 = vm2.unlockState.value as UnlockState.LockedOut
        assertEquals(nowMillis + 45_000L, locked2.lockedUntilEpochMillis)
        assertEquals(45L, locked2.remainingSeconds)
        vm2.forceClearUnlockState()
    }

    @Test
    fun http401MaxAttemptsOnUnlockRevokesSessionAndEmitsUnauthorized() = runTest(testDispatcher) {
        val api = FakeUnlockAuthApi {
            Response.error(
                401,
                """{"error":{"code":"PIN_MAX_ATTEMPTS_EXCEEDED","message":"Batas percobaan PIN terlampaui"}}"""
                    .toResponseBody("application/json".toMediaType())
            )
        }
        val sessionManager = seededSessionManager()
        val events = mutableListOf<SessionEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            events.add(sessionManager.events.first())
        }
        val repo = RemoteAuthRepository(sessionManager, { api }, { "android-dev-1" }, testDispatcher)
        val viewModel = AuthViewModel(repo)

        viewModel.unlock("999999")
        advanceUntilIdle()
        job.join()

        assertTrue(viewModel.unlockState.value is UnlockState.ForceLogout)
        assertFalse(sessionManager.hasAccessToken())
        assertEquals(
            listOf(SessionEvent.Unauthorized("PIN salah terlalu sering. Masuk lagi dengan kata sandi.")),
            events
        )
    }

    @Test
    fun offlineWrongPinPhoneFlow_locksWithMonotonicCountdown_rejectsCorrectPinWhileLocked_unlocksAfterExpiry_andOnlineClearsLockout() = runTest(testDispatcher) {
        var wallMillis = 1_795_000_000_000L
        var elapsedMillis = 50_000L
        var isOnline = true
        val api = FakeUnlockAuthApi {
            if (!isOnline) {
                throw ConnectException("server dead")
            }
            Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
        }
        val sessionManager = seededSessionManager()
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        val service = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-phone" },
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { api },
            deviceIdProvider = { "android-phone" },
            ioDispatcher = testDispatcher,
            clockMillis = { wallMillis },
            pinUnlockService = service,
        )
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { wallMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        // Seed offline verifier via initial online unlock, then lock app & kill server
        viewModel.unlock("654321")
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        viewModel.forceClearUnlockState()
        sessionManager.lockForResume()
        isOnline = false

        // Wrong PIN 4x -> WrongPin with attemptsLeft 4..1
        for (attempt in 1..4) {
            viewModel.unlock("999999")
            testDispatcher.scheduler.runCurrent()
            val wrong = viewModel.unlockState.value as UnlockState.WrongPin
            assertEquals(5 - attempt, wrong.attemptsLeft)
        }

        // 5th wrong PIN offline -> LockedOut with 30s countdown
        viewModel.unlock("999999")
        testDispatcher.scheduler.runCurrent()
        val locked = viewModel.unlockState.value as UnlockState.LockedOut
        assertEquals(30L, locked.remainingSeconds)

        // Correct PIN blocked by UI guard AND rejected directly by PinUnlockService while locked
        viewModel.unlock("654321")
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.unlockState.value is UnlockState.LockedOut)
        val directCorrectWhileLocked = (service.unlock("654321") as RepositoryResult.Success).data as id.dagara.app.data.repository.PinUnlockResult.Failed
        assertTrue(directCorrectWhileLocked.isLocked)
        assertTrue((directCorrectWhileLocked.remainingLockMillis ?: 0L) > 0L)

        // Advance monotonic time 1s + expire remaining 29s
        elapsedMillis += 1_000L
        wallMillis += 1_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(29L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        elapsedMillis += 29_001L
        wallMillis += 29_001L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)

        // After monotonic lockout expires -> correct PIN unlocks offline
        viewModel.unlock("654321")
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertFalse(sessionManager.requiresPinUnlock())

        // Lock again, trigger offline lockout again, then server comes back online -> online unlock clears offline lockout
        viewModel.forceClearUnlockState()
        sessionManager.lockForResume()
        repeat(5) {
            viewModel.unlock("999999")
            testDispatcher.scheduler.runCurrent()
        }
        assertTrue(viewModel.unlockState.value is UnlockState.LockedOut)

        viewModel.forceClearUnlockState()
        isOnline = true
        viewModel.unlock("654321")
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Success, viewModel.unlockState.value)
        assertEquals(null, verifierStore.readLockout("u1"))

        // Offline again -> stale lockout must NOT reappear
        viewModel.forceClearUnlockState()
        sessionManager.lockForResume()
        isOnline = false
        viewModel.unlock("999999")
        testDispatcher.scheduler.runCurrent()
        val freshWrong = viewModel.unlockState.value as UnlockState.WrongPin
        assertEquals(4, freshWrong.attemptsLeft)
    }

    @Test
    fun lockedResultWithNullOrZeroRemainingMillisStillEntersCountdownLockout() = runTest(testDispatcher) {
        val nowMillis = 1_795_000_000_000L
        var elapsedMillis = 10_000L
        var returnZeroRemaining = false
        val sessionManager = seededSessionManager()
        val fakeRepo = object : id.dagara.app.data.repository.AuthRepository {
            override suspend fun login(username: String, password: String) = error("unused")
            override suspend fun unlock(pin: String): RepositoryResult<id.dagara.app.data.repository.PinUnlockResult> {
                return RepositoryResult.Success(
                    id.dagara.app.data.repository.PinUnlockResult.Failed(
                        message = "PIN terkunci sementara",
                        attemptsLeft = 0,
                        lockedUntilEpochMillis = if (returnZeroRemaining) nowMillis - 5_000L else null,
                        isLocked = true,
                        remainingLockMillis = if (returnZeroRemaining) 0L else null,
                    )
                )
            }
            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String) = error("unused")
            override suspend fun getProfile() = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String) = error("unused")
            override suspend fun changeMyPin(oldPin: String, newPin: String) = error("unused")
        }
        val vm = AuthViewModel(
            authRepository = fakeRepo,
            clockMillis = { nowMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        vm.unlock("999999")
        testDispatcher.scheduler.runCurrent()
        val firstLock = vm.unlockState.value as UnlockState.LockedOut
        assertEquals(30L, firstLock.remainingSeconds)
        vm.forceClearUnlockState()

        returnZeroRemaining = true
        vm.unlock("999999")
        testDispatcher.scheduler.runCurrent()
        val secondLock = vm.unlockState.value as UnlockState.LockedOut
        assertEquals(30L, secondLock.remainingSeconds)
        assertTrue(sessionManager.hasAccessToken())
        vm.forceClearUnlockState()
    }

    @Test
    fun cancellingInFlightUnlockResetsLoadingStateToIdle() = runTest(testDispatcher) {
        val gate = kotlinx.coroutines.CompletableDeferred<PinUnlockResult>()
        val sessionManager = seededSessionManager()
        val fakeRepo = object : id.dagara.app.data.repository.AuthRepository {
            override suspend fun login(username: String, password: String) = error("unused")
            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
                return RepositoryResult.Success(gate.await())
            }
            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String) = error("unused")
            override suspend fun getProfile() = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String) = error("unused")
            override suspend fun changeMyPin(oldPin: String, newPin: String) = error("unused")
        }
        val vm = AuthViewModel(
            authRepository = fakeRepo,
            tickIntervalMillis = 100L,
        )

        vm.unlock("123456")
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Loading, vm.unlockState.value)

        // Simulating interruption / cancellation clears Loading back to Idle via finally + job cancel
        vm.forceClearUnlockState()
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Idle, vm.unlockState.value)

        // Starting another unlock also cancels any prior in-flight job cleanly and succeeds
        gate.complete(PinUnlockResult.Unlocked)
        vm.unlock("123456")
        advanceUntilIdle()
        assertEquals(UnlockState.Success, vm.unlockState.value)
    }

    @Test
    fun wallClockForward1HourAnd1Day_doesNotOpenLockout_orShortenRemainingSeconds() = runTest(testDispatcher) {
        var wallMillis = 1_795_000_000_000L
        var elapsedMillis = 50_000L
        var isOnline = true
        val api = FakeUnlockAuthApi {
            if (!isOnline) throw ConnectException("offline")
            Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
        }
        val sessionManager = seededSessionManager()
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        val service = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-phone" },
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { api },
            deviceIdProvider = { "android-phone" },
            ioDispatcher = testDispatcher,
            clockMillis = { wallMillis },
            pinUnlockService = service,
        )
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { wallMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        // Online unlock seeds verifier, then lock offline with 5 wrong PINs
        viewModel.unlock("654321")
        testDispatcher.scheduler.runCurrent()
        viewModel.forceClearUnlockState()
        sessionManager.lockForResume()
        isOnline = false

        repeat(5) {
            viewModel.unlock("999999")
            testDispatcher.scheduler.runCurrent()
        }
        assertEquals(30L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        // Advance wall clock +1 hour, +1 day, and +4 days (> 72h verifier TTL) while only 5s elapsed monotonically
        wallMillis += 3_600_000L
        elapsedMillis += 2_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(28L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        wallMillis += 86_400_000L
        elapsedMillis += 2_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(26L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        wallMillis += 4L * 86_400_000L
        elapsedMillis += 1_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(25L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        // Direct service attempt (even with correct PIN) remains locked
        val directResult = (service.unlock("654321") as RepositoryResult.Success).data as PinUnlockResult.Failed
        assertTrue(directResult.isLocked)
        assertEquals(25_000L, directResult.remainingLockMillis)

        // Returning to app / refreshing persisted lockout still keeps 25s
        viewModel.refreshPersistedLockout()
        testDispatcher.scheduler.runCurrent()
        assertEquals(25L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)
        viewModel.forceClearUnlockState()
    }

    @Test
    fun wallClockBackward1Hour_doesNotExtendOfflineOrOnlineLockout() = runTest(testDispatcher) {
        var wallMillis = 1_795_000_000_000L
        var elapsedMillis = 50_000L
        var isOnline = true
        val api = FakeUnlockAuthApi {
            if (!isOnline) throw ConnectException("offline")
            val serverNow = 1_795_000_000_000L
            val lockedUntil = Instant.ofEpochMilli(serverNow + 30_000L).toString()
            val payload = """{"error":{"code":"PIN_LOCKED","message":"PIN terkunci","details":{"attemptsLeft":0,"lockedUntil":"$lockedUntil"}}}"""
            Response.error(
                423,
                payload.toResponseBody("application/json".toMediaType()),
            )
        }
        val sessionManager = seededSessionManager()
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        // First seed offline verifier with valid PIN before testing -1h jumps
        verifierStore.saveVerifier(
            userId = "u1",
            pin = "654321",
            verifiedAtMillis = wallMillis,
            verifiedAtElapsedMillis = elapsedMillis,
            verifiedAtBootCount = 1L,
        )
        val service = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-phone" },
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { api },
            deviceIdProvider = { "android-phone" },
            ioDispatcher = testDispatcher,
            clockMillis = { wallMillis },
            pinUnlockService = service,
        )
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { wallMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        // 1. Offline lockout -> rewind wall clock by 1 hour -> remaining stays 20s after 10s monotonic elapsed, never 3620s
        isOnline = false
        repeat(5) {
            viewModel.unlock("999999")
            testDispatcher.scheduler.runCurrent()
        }
        assertEquals(30L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        wallMillis -= 3_600_000L
        elapsedMillis += 10_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(20L, (viewModel.unlockState.value as UnlockState.LockedOut).remainingSeconds)

        // Finish remaining 20s monotonically -> unlocks at 30s elapsed
        elapsedMillis += 20_001L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Idle, viewModel.unlockState.value)

        // 2. Online lockout with Date header while phone clock is -1h skewed -> remaining is capped/computed from Date header (30s)
        val headersApi = FakeUnlockAuthApi {
            val serverNow = 1_795_000_000_000L
            val serverDateHeader = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME
                .withZone(ZoneOffset.UTC)
                .format(Instant.ofEpochMilli(serverNow))
            val lockedUntil = Instant.ofEpochMilli(serverNow + 30_000L).toString()
            val payload = """{"error":{"code":"PIN_LOCKED","message":"PIN terkunci","details":{"attemptsLeft":0,"lockedUntil":"$lockedUntil"}}}"""
            val okHttpResponse = okhttp3.Response.Builder()
                .code(423)
                .message("Locked")
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .request(okhttp3.Request.Builder().url("http://localhost/unlock").build())
                .header("Date", serverDateHeader)
                .body(payload.toResponseBody("application/json".toMediaType()))
                .build()
            Response.error(okHttpResponse.body!!, okHttpResponse)
        }
        val onlineService = DefaultPinUnlockService(
            authApiProvider = { headersApi },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-phone" },
            verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100),
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis }, // still -1h behind server!
        )
        val onlineRes = (onlineService.unlock("999999") as RepositoryResult.Success).data as PinUnlockResult.Failed
        assertTrue(onlineRes.isLocked)
        assertEquals(30_000L, onlineRes.remainingLockMillis)
    }

    @Test
    fun forceCloseInSameBoot_andRebootOpsiB_behaveDeterministicallyAcrossClockJumps() = runTest(testDispatcher) {
        var wallMillis = 1_795_000_000_000L
        var elapsedMillis = 50_000L
        var bootCount = 1L
        val sessionManager = seededSessionManager()
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        verifierStore.saveVerifier("u1", "654321", wallMillis, verifiedAtElapsedMillis = elapsedMillis, verifiedAtBootCount = bootCount)

        val api = FakeUnlockAuthApi { throw ConnectException("offline") }
        fun createService() = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-phone" },
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { bootCount },
            clockMillis = { wallMillis },
        )
        fun createVm(service: DefaultPinUnlockService): AuthViewModel {
            val repo = RemoteAuthRepository(
                sessionManager = sessionManager,
                authApiProvider = { api },
                deviceIdProvider = { "android-phone" },
                ioDispatcher = testDispatcher,
                clockMillis = { wallMillis },
                pinUnlockService = service,
            )
            return AuthViewModel(
                authRepository = repo,
                clockMillis = { wallMillis },
                tickIntervalMillis = 100L,
                elapsedRealtimeMillis = { elapsedMillis },
            )
        }

        // Trigger 30s lockout
        val vm1 = createVm(createService())
        repeat(5) {
            vm1.unlock("999999")
            testDispatcher.scheduler.runCurrent()
        }
        assertEquals(30L, (vm1.unlockState.value as UnlockState.LockedOut).remainingSeconds)
        vm1.forceClearUnlockState()

        // Simulate force close in same boot while 10s elapse AND user advances phone clock +1 hour
        elapsedMillis += 10_000L
        wallMillis += 3_600_000L
        val vmAfterForceClose = createVm(createService())
        vmAfterForceClose.refreshPersistedLockout()
        testDispatcher.scheduler.runCurrent()
        val restored = vmAfterForceClose.unlockState.value as UnlockState.LockedOut
        assertEquals(20L, restored.remainingSeconds)

        // Countdown follows monotonic elapsed time across forward and backward clock jumps
        wallMillis -= 7_200_000L
        elapsedMillis += 10_000L
        advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(10L, (vmAfterForceClose.unlockState.value as UnlockState.LockedOut).remainingSeconds)
        vmAfterForceClose.forceClearUnlockState()

        // Now simulate REBOOT while still locked out -> Opsi B re-arms full 30s lockout
        bootCount = 2L
        elapsedMillis = 2_000L
        val vmAfterReboot = createVm(createService())
        vmAfterReboot.refreshPersistedLockout()
        testDispatcher.scheduler.runCurrent()
        val rearmed = vmAfterReboot.unlockState.value as UnlockState.LockedOut
        assertEquals(30L, rearmed.remainingSeconds)
        vmAfterReboot.forceClearUnlockState()
    }

    @Test
    fun onlineLockout_isPersistedMonotonicallyAndSurvivesForceCloseWithClockJump() = runTest(testDispatcher) {
        var wallMillis = 1_795_000_000_000L
        var elapsedMillis = 50_000L
        val serverNow = 1_795_000_000_000L
        val sessionManager = seededSessionManager()
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        val api = FakeUnlockAuthApi {
            errorResponse(
                httpCode = 423,
                code = "PIN_LOCKED",
                error = "PIN terkunci",
                data = UnlockDataDto(
                    valid = false,
                    attemptsLeft = 0,
                    lockedUntil = Instant.ofEpochMilli(serverNow + 30_000L).toString(),
                    forceLogout = false,
                ),
            )
        }
        val service = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "android-phone" },
            verifierStore = verifierStore,
            ioDispatcher = testDispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )
        fun createVm() = AuthViewModel(
            authRepository = RemoteAuthRepository(
                sessionManager = sessionManager,
                authApiProvider = { api },
                deviceIdProvider = { "android-phone" },
                ioDispatcher = testDispatcher,
                clockMillis = { wallMillis },
                pinUnlockService = service,
            ),
            clockMillis = { wallMillis },
            tickIntervalMillis = 100L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        val vm1 = createVm()
        vm1.unlock("999999")
        testDispatcher.scheduler.runCurrent()
        assertEquals(30L, (vm1.unlockState.value as UnlockState.LockedOut).remainingSeconds)
        vm1.forceClearUnlockState()

        // Force close + reopen in same boot with wall clock +1 day and only 12s elapsed -> 18s remaining!
        wallMillis += 86_400_000L
        elapsedMillis += 12_000L
        val vm2 = createVm()
        vm2.refreshPersistedLockout()
        testDispatcher.scheduler.runCurrent()
        assertEquals(18L, (vm2.unlockState.value as UnlockState.LockedOut).remainingSeconds)
        vm2.forceClearUnlockState()
    }

    @Test
    fun rapidTwentyTapsWithin200ms_triggersExactlyOneUnlockWithoutCancellingOrCrashing() = runTest(testDispatcher) {
        val gate = kotlinx.coroutines.CompletableDeferred<PinUnlockResult>()
        val unlockedPins = mutableListOf<String>()
        var cancelledCalls = 0
        val fakeRepo = object : id.dagara.app.data.repository.AuthRepository {
            override suspend fun login(username: String, password: String) = error("unused")
            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
                unlockedPins += pin
                return try {
                    RepositoryResult.Success(gate.await())
                } catch (e: kotlinx.coroutines.CancellationException) {
                    cancelledCalls++
                    throw e
                }
            }
            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String) = error("unused")
            override suspend fun getProfile() = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String) = error("unused")
            override suspend fun changeMyPin(oldPin: String, newPin: String) = error("unused")
        }
        val vm = AuthViewModel(fakeRepo, tickIntervalMillis = 100L)

        val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        digits.forEach { digit ->
            vm.onDigit(digit)
            advanceTimeBy(10L)
        }
        testDispatcher.scheduler.runCurrent()

        assertEquals(listOf("123456"), unlockedPins)
        assertEquals(0, cancelledCalls)
        assertEquals("123456", vm.pinInput.value)
        assertEquals(UnlockState.Loading, vm.unlockState.value)

        gate.complete(PinUnlockResult.Unlocked)
        advanceUntilIdle()

        assertEquals(listOf("123456"), unlockedPins)
        assertEquals(0, cancelledCalls)
        assertEquals("", vm.pinInput.value)
        assertEquals(UnlockState.Success, vm.unlockState.value)
    }

    @Test
    fun twoTapsInSameFrameAtLength4And5_eachTriggerExactlyOneUnlock() = runTest(testDispatcher) {
        var gate = kotlinx.coroutines.CompletableDeferred<PinUnlockResult>()
        val unlockedPins = mutableListOf<String>()
        val fakeRepo = object : id.dagara.app.data.repository.AuthRepository {
            override suspend fun login(username: String, password: String) = error("unused")
            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
                unlockedPins += pin
                return RepositoryResult.Success(gate.await())
            }
            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String) = error("unused")
            override suspend fun getProfile() = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String) = error("unused")
            override suspend fun changeMyPin(oldPin: String, newPin: String) = error("unused")
        }
        val vm = AuthViewModel(fakeRepo, tickIntervalMillis = 100L)

        // Length 4 -> two taps in the same frame ("5", "6")
        listOf("1", "2", "3", "4").forEach(vm::onDigit)
        assertEquals("1234", vm.pinInput.value)
        vm.onDigit("5")
        vm.onDigit("6")
        testDispatcher.scheduler.runCurrent()

        assertEquals(listOf("123456"), unlockedPins)
        assertEquals("123456", vm.pinInput.value)
        assertEquals(UnlockState.Loading, vm.unlockState.value)

        gate.complete(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 4))
        advanceUntilIdle()
        assertEquals("", vm.pinInput.value)
        assertTrue(vm.unlockState.value is UnlockState.WrongPin)

        // Length 5 -> two taps in the same frame ("1", "9")
        gate = kotlinx.coroutines.CompletableDeferred()
        listOf("6", "5", "4", "3", "2").forEach(vm::onDigit)
        assertEquals("65432", vm.pinInput.value)
        vm.onDigit("1")
        vm.onDigit("9")
        testDispatcher.scheduler.runCurrent()

        assertEquals(listOf("123456", "654321"), unlockedPins)
        assertEquals("654321", vm.pinInput.value)
        assertEquals(UnlockState.Loading, vm.unlockState.value)

        gate.complete(PinUnlockResult.Unlocked)
        advanceUntilIdle()
        assertEquals(UnlockState.Success, vm.unlockState.value)
    }

    @Test
    fun tapsAndUnlockCallsDuringActiveVerification_areIgnoredWithoutCancelling() = runTest(testDispatcher) {
        val gate = kotlinx.coroutines.CompletableDeferred<PinUnlockResult>()
        val unlockedPins = mutableListOf<String>()
        var cancelledCalls = 0
        val fakeRepo = object : id.dagara.app.data.repository.AuthRepository {
            override suspend fun login(username: String, password: String) = error("unused")
            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
                unlockedPins += pin
                return try {
                    RepositoryResult.Success(gate.await())
                } catch (e: kotlinx.coroutines.CancellationException) {
                    cancelledCalls++
                    throw e
                }
            }
            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String) = error("unused")
            override suspend fun getProfile() = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String) = error("unused")
            override suspend fun changeMyPin(oldPin: String, newPin: String) = error("unused")
        }
        val vm = AuthViewModel(fakeRepo, tickIntervalMillis = 100L)

        listOf("1", "2", "3", "4", "5", "6").forEach(vm::onDigit)
        testDispatcher.scheduler.runCurrent()
        assertEquals(UnlockState.Loading, vm.unlockState.value)

        vm.onDigit("7")
        vm.onBackspace()
        vm.unlock("999999")
        testDispatcher.scheduler.runCurrent()

        assertEquals(listOf("123456"), unlockedPins)
        assertEquals(0, cancelledCalls)
        assertEquals("123456", vm.pinInput.value)
        assertEquals(UnlockState.Loading, vm.unlockState.value)

        gate.complete(PinUnlockResult.Unlocked)
        advanceUntilIdle()
        assertEquals(UnlockState.Success, vm.unlockState.value)
    }

    @Test
    fun wrongPinFollowedByRapidReentry_clearsBufferAndUnlocksNormally() = runTest(testDispatcher) {
        var attempt = 0
        val unlockedPins = mutableListOf<String>()
        val fakeRepo = object : id.dagara.app.data.repository.AuthRepository {
            override suspend fun login(username: String, password: String) = error("unused")
            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
                unlockedPins += pin
                attempt++
                return if (attempt == 1) {
                    RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 4))
                } else {
                    RepositoryResult.Success(PinUnlockResult.Unlocked)
                }
            }
            override suspend fun resetPinWithPassword(currentPassword: String, newPin: String) = error("unused")
            override suspend fun getProfile() = error("unused")
            override suspend fun changeMyPassword(oldPassword: String, newPassword: String) = error("unused")
            override suspend fun changeMyPin(oldPin: String, newPin: String) = error("unused")
        }
        val vm = AuthViewModel(fakeRepo, tickIntervalMillis = 100L)

        listOf("9", "9", "9", "9", "9", "9").forEach(vm::onDigit)
        advanceUntilIdle()
        assertTrue(vm.unlockState.value is UnlockState.WrongPin)
        assertEquals("", vm.pinInput.value)

        listOf("1", "2", "3", "4", "5", "6").forEach(vm::onDigit)
        advanceUntilIdle()
        assertEquals(listOf("999999", "123456"), unlockedPins)
        assertEquals(UnlockState.Success, vm.unlockState.value)
        assertEquals("", vm.pinInput.value)
    }

    private fun seededSessionManager(role: String = "KASIR"): SessionManager {
        val store = InMemoryPinTokenStore().apply {
            saveTokens("access-token", "refresh-token")
            saveSessionUser(SessionUser("Kasir Satu", role, true, "2026-09-01", null, userId = "u1"))
        }
        return SessionManager(store).apply { lockForResume() }
    }

    private fun errorResponse(
        httpCode: Int,
        code: String,
        error: String,
        data: UnlockDataDto,
    ): Response<ApiEnvelope<UnlockDataDto>> {
        val detailsParts = buildList {
            add("\"attemptsLeft\":${data.attemptsLeft}")
            if (data.lockedUntil != null) add("\"lockedUntil\":\"${data.lockedUntil}\"")
            if (data.forceLogout) add("\"forceLogout\":true")
        }.joinToString(",")
        val payload = """{"error":{"code":"$code","message":"$error","details":{$detailsParts}}}"""
        return Response.error(httpCode, payload.toResponseBody("application/json".toMediaType()))
    }

    private companion object {
        val testJson = Json { encodeDefaults = true }
    }
}

private class FakeUnlockAuthApi(
    private val unlockResponder: () -> Response<ApiEnvelope<UnlockDataDto>>
) : AuthApi {
    var lastUnlockRequest: UnlockRequestDto? = null
    var lastResetOwnerPinRequest: ResetOwnerPinRequestDto? = null

    override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> {
        return Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "new-access",
                    refreshToken = "new-refresh",
                    user = AuthUserDto(id = "u1", email = request.email, name = "Pemilik Satu", isActive = true),
                    membership = AuthMembershipDto(id = "m1", role = "OWNER", username = "owner"),
                    tenant = AuthTenantDto(id = "t1", code = "demo", name = "Demo"),
                )
            )
        )
    }

    override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> {
        return Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "new-access",
                    refreshToken = "new-refresh",
                    user = AuthUserDto(id = "u1", name = "Kasir Satu", isActive = true),
                    membership = AuthMembershipDto(id = "m1", role = "KASIR", username = request.username),
                    tenant = AuthTenantDto(id = "t1", code = request.tenantCode, name = "Demo"),
                )
            )
        )
    }

    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("not used")
    override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("not used")
    override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("not used")

    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
        lastUnlockRequest = request
        return unlockResponder()
    }

    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("not used")
    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("not used")

    override suspend fun resetOwnerPin(request: ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> {
        lastResetOwnerPinRequest = request
        return Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    }

    override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("not used")
    override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("not used")
    override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("not used")
    override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("not used")
    override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("not used")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("not used")
}

private class InMemoryPinTokenStore : TokenStore {
    private var access: String? = null
    private var refresh: String? = null
    private var user: SessionUser? = null

    override fun readAccessToken(): String? = access
    override fun readRefreshToken(): String? = refresh
    override fun saveAccessToken(token: String) { access = token }
    override fun saveTokens(accessToken: String, refreshToken: String) {
        access = accessToken
        refresh = refreshToken
    }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() {
        access = null
        refresh = null
        user = null
    }
}
