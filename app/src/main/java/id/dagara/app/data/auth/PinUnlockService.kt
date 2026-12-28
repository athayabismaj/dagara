package id.dagara.app.data.auth

import id.dagara.app.BuildConfig
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ApiErrorParser
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.isSameBootSession
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.validation.CredentialValidator
import java.io.IOException
import java.net.ProtocolException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response

interface PinUnlockService {
    suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult>
    suspend fun verifyPinLocally(pin: String): RepositoryResult<PinUnlockResult> = unlock(pin)
    suspend fun recordOnlineVerifiedPin(pin: String)
    suspend fun readActiveLockout(): PinUnlockResult.Failed? = null
    fun clearOfflineState()

    /** Dipanggil saat layar dikunci, sebelum papan PIN tampil. */
    fun onScreenLocked() {}
}

class DefaultPinUnlockService(
    private val authApiProvider: () -> AuthApi,
    private val sessionManager: SessionManager,
    private val deviceIdProvider: () -> String = { "android-unknown" },
    private val verifierStore: OfflinePinVerifierStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val elapsedRealtimeMillis: (() -> Long)? = null,
    private val bootCountProvider: () -> Long? = { 1L },
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val cryptoDispatcher: CoroutineDispatcher = if (ioDispatcher === Dispatchers.IO) {
        Dispatchers.Default
    } else {
        ioDispatcher
    },
    private val onPinConfirmed: (suspend (String) -> Unit)? = null,
    private val onBeforeSessionUnlocked: (suspend () -> Unit)? = null,
    private val offlinePinValidDaysProvider: suspend () -> Int = { DEFAULT_OFFLINE_PIN_VALID_DAYS },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : PinUnlockService {
    private val resolvedElapsedRealtimeMillis: () -> Long = elapsedRealtimeMillis ?: clockMillis

    private val authApi: AuthApi by lazy(authApiProvider)
    private val offlineMutex = Mutex()

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> {
        if (!CredentialValidator.isValidPin(pin)) {
            return RepositoryResult.Error(
                "VALIDATION_ERROR",
                "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka",
            )
        }

        // Kegagalan tak terduga menjadi pesan di layar PIN, bukan menutup aplikasi yang lalu meminta PIN dari awal.
        return runSuspendCatching { verifyAndUnlock(pin) }.getOrElse { RepositoryResult.Exception(it) }
    }

    private suspend fun verifyAndUnlock(pin: String): RepositoryResult<PinUnlockResult> {
        return withContext(ioDispatcher) {
            val unlockStartElapsed = resolvedElapsedRealtimeMillis()
            val apiStartElapsed = unlockStartElapsed
            val response = try {
                authApi.unlock(UnlockRequestDto(pin = pin, deviceId = deviceIdProvider()))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (io: IOException) {
                val apiFailureMs = (resolvedElapsedRealtimeMillis() - apiStartElapsed).coerceAtLeast(0L)
                if (isOfflinePreResponseFailure(io)) {
                    return@withContext unlockOffline(pin, unlockStartElapsed = unlockStartElapsed, onlineApiMs = apiFailureMs)
                }
                logPinTiming("path=online outcome=connection_interrupted apiMs=$apiFailureMs totalMs=$apiFailureMs")
                return@withContext RepositoryResult.Error(
                    "CONNECTION_INTERRUPTED",
                    UserFacingErrorMapper.message(code = "CONNECTION_INTERRUPTED"),
                )
            } catch (exception: Exception) {
                return@withContext RepositoryResult.Exception(exception)
            }

            val onlineApiMs = (resolvedElapsedRealtimeMillis() - apiStartElapsed).coerceAtLeast(0L)
            handleOnlineResponse(response, pin, unlockStartElapsed = unlockStartElapsed, onlineApiMs = onlineApiMs)
        }
    }

    override suspend fun verifyPinLocally(pin: String): RepositoryResult<PinUnlockResult> {
        if (!CredentialValidator.isValidPin(pin)) {
            return RepositoryResult.Error(
                "VALIDATION_ERROR",
                "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka",
            )
        }
        return unlockOffline(
            pin = pin,
            unlockStartElapsed = resolvedElapsedRealtimeMillis(),
            markSessionUnlocked = false,
        )
    }

    /**
     * Menyimpan PIN yang sudah diterima server untuk dipakai tanpa internet. Penyimpanan aman di sebagian HP bisa gagal; itu tidak
     * boleh menahan PIN yang benar. PIN offline lama dibuang supaya tidak tetap berlaku.
     */
    override suspend fun recordOnlineVerifiedPin(pin: String) {
        if (!CredentialValidator.isValidPin(pin)) return
        val sessionUser = withContext(ioDispatcher) { sessionManager.readSessionUser() }
        val userKey = resolvePinVerifierUserId(sessionUser) ?: return
        runSuspendCatching { saveVerifiedPin(pin, sessionUser, userKey) }.onFailure {
            withContext(ioDispatcher) { runCatching { verifierStore.clearVerifierOnly() } }
        }
        runSuspendCatching { onPinConfirmed?.invoke(userKey) }
    }

    private suspend fun saveVerifiedPin(pin: String, sessionUser: SessionUser?, userKey: String) {
        val startElapsed = resolvedElapsedRealtimeMillis()
        offlineMutex.withLock {
            val verifiedAtMillis = clockMillis()
            val verifiedAtElapsedMillis = resolvedElapsedRealtimeMillis()
            val verifiedAtBootCount = withContext(ioDispatcher) { bootCountProvider() }
            val derivedRecord = withContext(cryptoDispatcher) {
                verifierStore.deriveVerifierRecord(
                    userId = userKey,
                    pin = pin,
                    verifiedAtMillis = verifiedAtMillis,
                    verifiedAtElapsedMillis = verifiedAtElapsedMillis,
                    verifiedAtBootCount = verifiedAtBootCount,
                )?.copy(
                    tenantId = sessionUser?.tenantId?.trim()?.takeIf(String::isNotBlank),
                    role = sessionUser?.role?.trim()?.takeIf(String::isNotBlank),
                    displayName = sessionUser?.name?.trim()?.takeIf(String::isNotBlank),
                )
            }
            if (derivedRecord != null) {
                withContext(ioDispatcher) {
                    try {
                        verifierStore.updateVerifierRecord(derivedRecord)
                        if (!derivedRecord.tenantId.isNullOrBlank()) {
                            verifierStore.saveTenantRecoveryVerifier(derivedRecord)
                        }
                    } finally {
                        verifierStore.clearLockout(userKey)
                    }
                }
            } else {
                try {
                    withContext(cryptoDispatcher) {
                        verifierStore.saveVerifier(
                            userId = userKey,
                            pin = pin,
                            verifiedAtMillis = verifiedAtMillis,
                            verifiedAtElapsedMillis = verifiedAtElapsedMillis,
                            verifiedAtBootCount = verifiedAtBootCount,
                        )
                    }
                } finally {
                    withContext(ioDispatcher) {
                        verifierStore.clearLockout(userKey)
                    }
                }
            }
        }
        val elapsedMs = (resolvedElapsedRealtimeMillis() - startElapsed).coerceAtLeast(0L)
        logPinTiming("recordOnlineVerifiedPin pbkdf2AndSaveMs=$elapsedMs")
    }

    private suspend fun clearOfflineLockoutForCurrentUser() {
        val userKey = withContext(ioDispatcher) {
            resolvePinVerifierUserId(sessionManager.readSessionUser())
        } ?: return
        offlineMutex.withLock {
            withContext(ioDispatcher) {
                verifierStore.clearLockout(userKey)
            }
        }
    }

    override suspend fun readActiveLockout(): PinUnlockResult.Failed? {
        return withContext(ioDispatcher) {
            val sessionUser = sessionManager.readSessionUser()
            val userKey = resolvePinVerifierUserId(sessionUser) ?: return@withContext null
            offlineMutex.withLock {
                evaluateAndEnforcePersistedLockoutLocked(userKey, sessionUser?.role)
            }
        }
    }

    override fun clearOfflineState() {
        verifierStore.clearAll()
    }

    override fun onScreenLocked() {
        sessionManager.rememberScreenLock()
    }

    private suspend fun handleOnlineResponse(
        response: Response<ApiEnvelope<UnlockDataDto>>,
        submittedPin: String,
        unlockStartElapsed: Long,
        onlineApiMs: Long,
    ): RepositoryResult<PinUnlockResult> {
        val serverDateMillis = parseHttpDateMillis(response.headers()["Date"])
        if (response.isSuccessful) {
            val status = response.body()?.data
            if (status == null || status.valid) {
                val recordStartElapsed = resolvedElapsedRealtimeMillis()
                recordOnlineVerifiedPin(submittedPin)
                val recordVerifierMs = (resolvedElapsedRealtimeMillis() - recordStartElapsed).coerceAtLeast(0L)
                runSuspendCatching { onBeforeSessionUnlocked?.invoke() }
                sessionManager.markPinUnlocked()
                val totalMs = (resolvedElapsedRealtimeMillis() - unlockStartElapsed).coerceAtLeast(0L)
                logPinTiming("path=online outcome=unlocked apiMs=$onlineApiMs recordVerifierMs=$recordVerifierMs totalMs=$totalMs")
                return RepositoryResult.Success(PinUnlockResult.Unlocked)
            }
            val totalMs = (resolvedElapsedRealtimeMillis() - unlockStartElapsed).coerceAtLeast(0L)
            logPinTiming("path=online outcome=rejected apiMs=$onlineApiMs totalMs=$totalMs")
            return mapUnlockStatus(
                code = null,
                data = status,
                serverDateMillis = serverDateMillis,
                validPin = null,
            )
        }

        if (ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(response.code())) {
            return unlockOffline(submittedPin, unlockStartElapsed = unlockStartElapsed, onlineApiMs = onlineApiMs)
        }

        val rawError = try {
            response.errorBody()?.string().orEmpty()
        } catch (_: IOException) {
            ""
        }
        val retryAfterReferenceClock: () -> Long = {
            serverDateMillis
                ?: trustedOfflineClock?.readNowCached()?.takeIf { it.isAnchorValid }?.millis
                ?: clockMillis()
        }
        val parsed = ApiErrorParser.parse(
            httpStatus = response.code(),
            rawBody = rawError,
            retryAfterHeader = response.headers()["Retry-After"],
            clockMillis = retryAfterReferenceClock,
        )

        val totalMs = (resolvedElapsedRealtimeMillis() - unlockStartElapsed).coerceAtLeast(0L)
        return when {
            parsed.code == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED || parsed.forceLogout -> {
                logPinTiming("path=online outcome=max_attempts_http_${response.code()} code=${parsed.code} apiMs=$onlineApiMs totalMs=$totalMs")
                mapUnlockStatus(
                    code = parsed.code,
                    data = UnlockDataDto(
                        valid = false,
                        attemptsLeft = 0,
                        lockedUntil = parsed.lockedUntil,
                        forceLogout = true,
                    ),
                    retryAfterSeconds = parsed.retryAfterSeconds,
                    serverDateMillis = serverDateMillis,
                    validPin = submittedPin,
                )
            }
            parsed.code == ApiErrorCodes.PIN_LOCKED || response.code() == 423 -> {
                logPinTiming("path=online outcome=locked_http_${response.code()} code=${parsed.code} apiMs=$onlineApiMs totalMs=$totalMs")
                mapUnlockStatus(
                    code = ApiErrorCodes.PIN_LOCKED,
                    data = UnlockDataDto(
                        valid = false,
                        attemptsLeft = parsed.attemptsLeft ?: 0,
                        lockedUntil = parsed.lockedUntil,
                        forceLogout = false,
                    ),
                    retryAfterSeconds = parsed.retryAfterSeconds,
                    serverDateMillis = serverDateMillis,
                    validPin = submittedPin,
                )
            }
            parsed.code == ApiErrorCodes.INVALID_PIN -> {
                logPinTiming("path=online outcome=invalid_pin_http_${response.code()} apiMs=$onlineApiMs totalMs=$totalMs")
                val attemptsLeft = parsed.attemptsLeft
                if (attemptsLeft != null) {
                    RepositoryResult.Success(
                        PinUnlockResult.Failed(
                            message = UserFacingErrorMapper.message(
                                httpStatus = response.code(),
                                code = parsed.code,
                                backendMessage = parsed.message,
                                parsedError = parsed,
                            ),
                            attemptsLeft = attemptsLeft.coerceAtLeast(0),
                            isLocked = false,
                        )
                    )
                } else {
                    RepositoryResult.Error(
                        code = parsed.code,
                        message = UserFacingErrorMapper.message(
                            httpStatus = response.code(),
                            code = parsed.code,
                            backendMessage = parsed.message,
                            parsedError = parsed,
                        ),
                    )
                }
            }
            else -> {
                logPinTiming("path=online outcome=error_http_${response.code()} code=${parsed.code} apiMs=$onlineApiMs totalMs=$totalMs")
                RepositoryResult.Error(
                    code = parsed.code,
                    message = UserFacingErrorMapper.message(
                        httpStatus = response.code(),
                        code = parsed.code,
                        backendMessage = parsed.message,
                        retryAfterSeconds = parsed.retryAfterSeconds,
                        parsedError = parsed,
                    ),
                    retryAfterSeconds = parsed.retryAfterSeconds,
                )
            }
        }
    }

    private suspend fun mapUnlockStatus(
        code: String?,
        data: UnlockDataDto,
        retryAfterSeconds: Long? = null,
        serverDateMillis: Long? = null,
        validPin: String? = null,
    ): RepositoryResult<PinUnlockResult> {
        if (data.forceLogout || code == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED) {
            val message = UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED)
            withContext(ioDispatcher) {
                verifierStore.clearAll()
                sessionManager.handleUnauthorized(message)
            }
            return RepositoryResult.Success(PinUnlockResult.ForceLogout(message))
        }
        if (data.valid) {
            if (validPin != null) {
                recordOnlineVerifiedPin(validPin)
            } else {
                clearOfflineLockoutForCurrentUser()
            }
            runSuspendCatching { onBeforeSessionUnlocked?.invoke() }
            sessionManager.markPinUnlocked()
            return RepositoryResult.Success(PinUnlockResult.Unlocked)
        }
        val nowWall = clockMillis()
        val trustedNow = serverDateMillis ?: trustedOfflineClock?.readValidNowMillis()
        val policy = offlineLockoutPolicyForRole(sessionManager.readSessionUser()?.role)
        val fallbackLockoutMillis = policy.lockoutSeconds.first() * 1000L
        val maxPolicyLockoutMillis = policy.lockoutSeconds.last() * 1000L
        val referenceNowMillis = trustedNow ?: nowWall
        val parsedLockedUntil = data.lockedUntil?.let(::parseIsoEpochMillis)
        val computedRemainingMillis = retryAfterSeconds?.takeIf { it > 0L }?.times(1000L)
            ?: parsedLockedUntil?.let { lockedAt ->
                val rawDiff = (lockedAt - referenceNowMillis).takeIf { diff -> diff > 0L } ?: return@let null
                if (trustedNow != null) rawDiff else rawDiff.coerceAtMost(maxPolicyLockoutMillis)
            }
        val isLocked = parsedLockedUntil != null ||
            (computedRemainingMillis != null && computedRemainingMillis > 0L) ||
            code == ApiErrorCodes.PIN_LOCKED
        val effectiveRemainingLockMillis: Long?
        val effectiveTotalLockMillis: Long?
        val lockedMillis: Long?
        val effectiveRetryAfterSeconds: Long?
        if (isLocked) {
            val resolvedRemaining = (computedRemainingMillis ?: fallbackLockoutMillis)
                .coerceAtLeast(MIN_LOCKOUT_MILLIS)
            effectiveRemainingLockMillis = resolvedRemaining
            lockedMillis = parsedLockedUntil?.takeIf { it > referenceNowMillis } ?: (referenceNowMillis + resolvedRemaining)
            effectiveRetryAfterSeconds = retryAfterSeconds?.takeIf { it > 0L }
                ?: ((resolvedRemaining + 999L) / 1000L)

            val userKey = resolvePinVerifierUserId(sessionManager.readSessionUser())
            var existingLockDuration: Long? = null
            if (userKey != null) {
                val elapsedNow = resolvedElapsedRealtimeMillis()
                val bootNow = bootCountProvider()
                offlineMutex.withLock {
                    withContext(ioDispatcher) {
                        val existing = verifierStore.readLockout(userKey)
                        existingLockDuration = existing?.lockDurationMillis?.takeIf { it >= resolvedRemaining }
                        verifierStore.saveLockout(
                            OfflinePinLockoutRecord(
                                userId = userKey,
                                failedAttempts = maxOf(existing?.failedAttempts ?: 0, policy.threshold),
                                lockedUntilEpochMillis = lockedMillis,
                                lockedUntilElapsedMillis = elapsedNow + resolvedRemaining,
                                lockDurationMillis = existingLockDuration ?: resolvedRemaining,
                                lockBootCount = bootNow,
                            )
                        )
                    }
                }
            }
            effectiveTotalLockMillis = existingLockDuration ?: resolvedRemaining
        } else {
            effectiveRemainingLockMillis = null
            effectiveTotalLockMillis = null
            lockedMillis = null
            effectiveRetryAfterSeconds = null
        }
        val message = if (isLocked) {
            UserFacingErrorMapper.message(
                httpStatus = 423,
                code = ApiErrorCodes.PIN_LOCKED,
                retryAfterSeconds = effectiveRetryAfterSeconds,
            )
        } else {
            UserFacingErrorMapper.message(code = ApiErrorCodes.INVALID_PIN)
        }
        return RepositoryResult.Success(
            PinUnlockResult.Failed(
                message = message,
                attemptsLeft = data.attemptsLeft.coerceAtLeast(0),
                lockedUntilEpochMillis = lockedMillis,
                isLocked = isLocked,
                remainingLockMillis = effectiveRemainingLockMillis,
                totalLockMillis = effectiveTotalLockMillis,
            )
        )
    }

    private suspend fun unlockOffline(
        pin: String,
        unlockStartElapsed: Long = resolvedElapsedRealtimeMillis(),
        onlineApiMs: Long = 0L,
        markSessionUnlocked: Boolean = true,
    ): RepositoryResult<PinUnlockResult> {
        val offlineStartElapsed = resolvedElapsedRealtimeMillis()
        return offlineMutex.withLock {
            withContext(ioDispatcher) {
                val sessionUser = sessionManager.readSessionUser()
                val userKey = resolvePinVerifierUserId(sessionUser)
                    ?: return@withContext RepositoryResult.Error(
                        code = OFFLINE_VERIFIER_UNAVAILABLE_CODE,
                        message = OFFLINE_VERIFIER_REQUIRED_MESSAGE,
                    )

                // Always enforce persisted monotonic lockout BEFORE checking verifier expiry/clock jumps
                // so changing the device wall clock can never bypass or clear an active lockout.
                evaluateAndEnforcePersistedLockoutLocked(userKey, sessionUser?.role)?.let { locked ->
                    return@withContext RepositoryResult.Success(locked)
                }

                val verifier = verifierStore.readVerifier(userKey)
                    ?: return@withContext RepositoryResult.Error(
                        code = OFFLINE_VERIFIER_UNAVAILABLE_CODE,
                        message = OFFLINE_VERIFIER_REQUIRED_MESSAGE,
                    )

                val verifiedAtElapsed = verifier.verifiedAtElapsedMillis
                val lastHighWaterWall = verifier.highWaterWallClockMillis
                if (verifiedAtElapsed == null || lastHighWaterWall == null) {
                    return@withContext RepositoryResult.Error(
                        code = OFFLINE_VERIFIER_EXPIRED_CODE,
                        message = OFFLINE_VERIFIER_REQUIRED_MESSAGE,
                    )
                }

                val wallNow = clockMillis()
                val elapsedNow = resolvedElapsedRealtimeMillis()
                val bootNow = bootCountProvider()
                val sameBootAsVerified = isSameBootSession(verifier.verifiedAtBootCount, bootNow) &&
                    elapsedNow >= verifiedAtElapsed
                val highWaterElapsed = verifier.highWaterElapsedMillis
                val sameBootAsHighWater = highWaterElapsed != null &&
                    isSameBootSession(verifier.highWaterBootCount, bootNow) &&
                    elapsedNow >= highWaterElapsed

                val wallAge = wallNow - verifier.lastOnlineVerifiedAtMillis
                val monotonicAgeFromVerified = if (sameBootAsVerified) elapsedNow - verifiedAtElapsed else null
                val highWaterWallDelta = wallNow - lastHighWaterWall
                val highWaterMonotonicDelta = if (sameBootAsHighWater) elapsedNow - highWaterElapsed!! else null

                val backwardTampered =
                    wallNow < verifier.lastOnlineVerifiedAtMillis - CLOCK_BACKWARD_TOLERANCE_MILLIS ||
                    wallNow < lastHighWaterWall - CLOCK_BACKWARD_TOLERANCE_MILLIS ||
                    (monotonicAgeFromVerified != null &&
                        wallAge + CLOCK_BACKWARD_TOLERANCE_MILLIS < monotonicAgeFromVerified) ||
                    (highWaterMonotonicDelta != null &&
                        highWaterWallDelta + CLOCK_BACKWARD_TOLERANCE_MILLIS < highWaterMonotonicDelta)

                if (backwardTampered) {
                    verifierStore.clearVerifierOnly()
                    return@withContext RepositoryResult.Error(
                        code = OFFLINE_VERIFIER_EXPIRED_CODE,
                        message = OFFLINE_VERIFIER_REQUIRED_MESSAGE,
                    )
                }

                val offlineValidDays = offlinePinValidDaysProvider()
                    .coerceIn(MIN_OFFLINE_PIN_VALID_DAYS, MAX_OFFLINE_PIN_VALID_DAYS)
                val verifierTtlMillis = offlineValidDays * MILLIS_PER_DAY
                val segmentElapsed = if (sameBootAsHighWater) {
                    highWaterMonotonicDelta!!
                } else {
                    elapsedNow.coerceAtLeast(0L)
                }
                val effectiveElapsedAge = verifier.accumulatedOfflineElapsedMillis + segmentElapsed
                val expired = wallAge > verifierTtlMillis ||
                    (monotonicAgeFromVerified != null && monotonicAgeFromVerified > verifierTtlMillis) ||
                    effectiveElapsedAge > verifierTtlMillis
                if (expired) {
                    return@withContext RepositoryResult.Error(
                        code = OFFLINE_VERIFIER_EXPIRED_CODE,
                        message = OFFLINE_VERIFIER_REQUIRED_MESSAGE,
                    )
                }

                verifierStore.updateVerifierRecord(
                    verifier.copy(
                        highWaterWallClockMillis = maxOf(lastHighWaterWall, wallNow),
                        highWaterElapsedMillis = elapsedNow,
                        highWaterBootCount = bootNow,
                        accumulatedOfflineElapsedMillis = effectiveElapsedAge,
                    )
                )

                val policy = offlineLockoutPolicyForRole(sessionUser?.role)
                val existingLockout = verifierStore.readLockout(userKey)

                val verifyStartElapsed = resolvedElapsedRealtimeMillis()
                val verified = withContext(cryptoDispatcher) {
                    verifierStore.verifyPin(verifier, pin)
                }
                val offlineVerifyMs = (resolvedElapsedRealtimeMillis() - verifyStartElapsed).coerceAtLeast(0L)
                val offlineTotalMs = (resolvedElapsedRealtimeMillis() - offlineStartElapsed).coerceAtLeast(0L)
                val totalMs = (resolvedElapsedRealtimeMillis() - unlockStartElapsed).coerceAtLeast(0L)
                logPinTiming(
                    "path=offline verified=$verified apiAttemptMs=$onlineApiMs pbkdf2VerifyMs=$offlineVerifyMs offlineTotalMs=$offlineTotalMs totalMs=$totalMs"
                )
                if (verified) {
                    verifierStore.clearLockout(userKey)
                    if (markSessionUnlocked) {
                        runSuspendCatching { onBeforeSessionUnlocked?.invoke() }
                        sessionManager.markPinUnlocked()
                    }
                    return@withContext RepositoryResult.Success(PinUnlockResult.Unlocked)
                }

                val nextFailures = (existingLockout?.failedAttempts ?: 0) + 1
                if (nextFailures >= OFFLINE_MAX_FAILED_ATTEMPTS) {
                    verifierStore.clearAll()
                    return@withContext RepositoryResult.Error(
                        code = OFFLINE_MAX_ATTEMPTS_CODE,
                        message = OFFLINE_VERIFIER_REQUIRED_MESSAGE,
                    )
                }

                if (nextFailures >= policy.threshold) {
                    val durationMillis = policyDurationMillisForFailures(policy, nextFailures)
                        .coerceAtLeast(MIN_LOCKOUT_MILLIS)
                    val durationSeconds = durationMillis / 1000L
                    val lockedUntilWall = wallNow + durationMillis
                    val lockedUntilElapsed = elapsedNow + durationMillis
                    verifierStore.saveLockout(
                        OfflinePinLockoutRecord(
                            userId = userKey,
                            failedAttempts = nextFailures,
                            lockedUntilEpochMillis = lockedUntilWall,
                            lockedUntilElapsedMillis = lockedUntilElapsed,
                            lockDurationMillis = durationMillis,
                            lockBootCount = bootNow,
                        )
                    )
                    return@withContext RepositoryResult.Success(
                        PinUnlockResult.Failed(
                            message = UserFacingErrorMapper.message(
                                httpStatus = 423,
                                code = "PIN_LOCKED",
                                retryAfterSeconds = durationSeconds,
                            ),
                            attemptsLeft = 0,
                            lockedUntilEpochMillis = lockedUntilWall,
                            isLocked = true,
                            remainingLockMillis = durationMillis,
                            totalLockMillis = durationMillis,
                        )
                    )
                }

                verifierStore.saveLockout(
                    OfflinePinLockoutRecord(
                        userId = userKey,
                        failedAttempts = nextFailures,
                        lockedUntilEpochMillis = null,
                        lockedUntilElapsedMillis = null,
                        lockDurationMillis = null,
                        lockBootCount = null,
                    )
                )
                return@withContext RepositoryResult.Success(
                    PinUnlockResult.Failed(
                        message = "PIN salah",
                        attemptsLeft = (policy.threshold - nextFailures).coerceAtLeast(0),
                        lockedUntilEpochMillis = null,
                        isLocked = false,
                    )
                )
            }
        }
    }

    private fun isOfflinePreResponseFailure(error: IOException): Boolean {
        return error !is SSLException && error !is ProtocolException
    }

    private fun offlineLockoutPolicyForRole(role: String?): OfflineRoleLockoutPolicy {
        return when (role?.trim()?.uppercase()) {
            "OWNER" -> OWNER_LOCKOUT_POLICY
            else -> CASHIER_LOCKOUT_POLICY
        }
    }

    private fun policyDurationMillisForFailures(
        policy: OfflineRoleLockoutPolicy,
        failedAttempts: Int,
    ): Long {
        val lockIndex = (failedAttempts - policy.threshold)
            .coerceAtLeast(0)
            .coerceAtMost(policy.lockoutSeconds.lastIndex)
        return policy.lockoutSeconds[lockIndex] * 1000L
    }

    private fun evaluateAndEnforcePersistedLockoutLocked(
        userKey: String,
        role: String?,
    ): PinUnlockResult.Failed? {
        val policy = offlineLockoutPolicyForRole(role)
        val existingLockout = verifierStore.readLockout(userKey) ?: return null
        val hasPersistedLock = existingLockout.lockedUntilElapsedMillis != null ||
            existingLockout.lockedUntilEpochMillis != null
        if (!hasPersistedLock) return null

        val wallNow = clockMillis()
        val elapsedNow = resolvedElapsedRealtimeMillis()
        val bootNow = bootCountProvider()
        val lockedUntilElapsed = existingLockout.lockedUntilElapsedMillis
        val lockDuration = existingLockout.lockDurationMillis?.takeIf { it > 0L }
        val fallbackDurationMillis = (lockDuration
            ?: policyDurationMillisForFailures(policy, existingLockout.failedAttempts))
            .coerceAtLeast(MIN_LOCKOUT_MILLIS)
        val sameBootLock = lockedUntilElapsed != null &&
            lockDuration != null &&
            isSameBootSession(existingLockout.lockBootCount, bootNow) &&
            elapsedNow >= (lockedUntilElapsed - lockDuration)

        if (sameBootLock) {
            val remainingMillis = lockedUntilElapsed!! - elapsedNow
            if (remainingMillis > 0L) {
                val remainingSeconds = (remainingMillis + 999L) / 1000L
                val displayLockedUntilWall = wallNow + remainingMillis
                return PinUnlockResult.Failed(
                    message = UserFacingErrorMapper.message(
                        httpStatus = 423,
                        code = "PIN_LOCKED",
                        retryAfterSeconds = remainingSeconds,
                    ),
                    attemptsLeft = 0,
                    lockedUntilEpochMillis = displayLockedUntilWall,
                    isLocked = true,
                    remainingLockMillis = remainingMillis,
                    totalLockMillis = fallbackDurationMillis,
                )
            }
            verifierStore.saveLockout(
                existingLockout.copy(
                    lockedUntilEpochMillis = null,
                    lockedUntilElapsedMillis = null,
                    lockDurationMillis = null,
                    lockBootCount = null,
                )
            )
            return null
        }

        // Opsi B: reboot during active lockout or legacy lockout without monotonic anchor -> re-arm full duration on current boot.
        val rearmedUntilElapsed = elapsedNow + fallbackDurationMillis
        val rearmedUntilWall = wallNow + fallbackDurationMillis
        val rearmedSeconds = (fallbackDurationMillis + 999L) / 1000L
        verifierStore.saveLockout(
            existingLockout.copy(
                lockedUntilEpochMillis = rearmedUntilWall,
                lockedUntilElapsedMillis = rearmedUntilElapsed,
                lockDurationMillis = fallbackDurationMillis,
                lockBootCount = bootNow,
            )
        )
        return PinUnlockResult.Failed(
            message = UserFacingErrorMapper.message(
                httpStatus = 423,
                code = "PIN_LOCKED",
                retryAfterSeconds = rearmedSeconds,
            ),
            attemptsLeft = 0,
            lockedUntilEpochMillis = rearmedUntilWall,
            isLocked = true,
            remainingLockMillis = fallbackDurationMillis,
            totalLockMillis = fallbackDurationMillis,
        )
    }

    private fun parseIsoEpochMillis(rawTimestamp: String): Long? {
        return runCatching { OffsetDateTime.parse(rawTimestamp).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(rawTimestamp).toEpochMilli() }.getOrNull()
    }

    private fun parseHttpDateMillis(headerValue: String?): Long? {
        val trimmed = headerValue?.trim()?.takeIf(String::isNotBlank) ?: return null
        return runCatching {
            ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    private fun logPinTiming(message: String) {
        if (!BuildConfig.DEBUG) return
        runCatching { android.util.Log.d("PinUnlock", message) }
    }

    private data class OfflineRoleLockoutPolicy(
        val threshold: Int,
        val lockoutSeconds: LongArray,
    )

    companion object {
        const val OFFLINE_VERIFIER_REQUIRED_MESSAGE = "Butuh koneksi untuk membuka kunci"
        const val OFFLINE_MAX_FAILED_ATTEMPTS = 10
        const val CLOCK_BACKWARD_TOLERANCE_MILLIS = 5L * 60L * 1000L
        private const val MIN_LOCKOUT_MILLIS = 1_000L
        private const val OFFLINE_VERIFIER_UNAVAILABLE_CODE = "OFFLINE_VERIFIER_UNAVAILABLE"
        private const val OFFLINE_VERIFIER_EXPIRED_CODE = "OFFLINE_VERIFIER_EXPIRED"
        private const val OFFLINE_MAX_ATTEMPTS_CODE = "OFFLINE_MAX_ATTEMPTS"

        const val DEFAULT_OFFLINE_PIN_VALID_DAYS = 7
        const val MIN_OFFLINE_PIN_VALID_DAYS = 1
        const val MAX_OFFLINE_PIN_VALID_DAYS = 30
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

        private val CASHIER_LOCKOUT_POLICY = OfflineRoleLockoutPolicy(
            threshold = 5,
            lockoutSeconds = longArrayOf(30L, 60L, 300L, 900L),
        )
        private val OWNER_LOCKOUT_POLICY = OfflineRoleLockoutPolicy(
            threshold = 3,
            lockoutSeconds = longArrayOf(60L, 300L, 900L, 1800L),
        )
    }
}

internal fun resolvePinVerifierUserId(user: SessionUser?): String? {
    if (user == null) return null
    val userPart = user.userId?.takeIf(String::isNotBlank)
        ?: user.username?.takeIf(String::isNotBlank)
        ?: return null
    val tenantPart = user.tenantId?.trim()?.takeIf(String::isNotBlank)
    return if (tenantPart != null) "$tenantPart:$userPart" else userPart
}
