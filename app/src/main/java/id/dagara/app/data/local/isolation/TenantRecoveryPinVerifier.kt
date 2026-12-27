package id.dagara.app.data.local.isolation

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.OfflinePinLockoutRecord
import id.dagara.app.data.auth.OfflinePinVerifierRecord
import id.dagara.app.data.auth.OfflinePinVerifierStore
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.sync.isSameBootSession
import id.dagara.app.data.validation.CredentialValidator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class TenantRecoveryVerifierMode {
    OWNER_REQUIRED,
    ANY_TENANT_USER,
    NO_VERIFIER_AVAILABLE,
}

data class TenantRecoveryVerifierAvailability(
    val mode: TenantRecoveryVerifierMode,
    val candidateCount: Int,
    val activeLockout: TenantRecoveryPinResult.Locked? = null,
)

sealed interface TenantRecoveryPinResult {
    data class Verified(
        val userId: String,
        val role: String?,
        val displayName: String?,
    ) : TenantRecoveryPinResult

    data class InvalidFormat(val message: String) : TenantRecoveryPinResult

    data class InvalidPin(
        val message: String,
        val attemptsLeft: Int,
    ) : TenantRecoveryPinResult

    data class Locked(
        val message: String,
        val remainingLockMillis: Long,
        val lockedUntilEpochMillis: Long,
    ) : TenantRecoveryPinResult

    data class RevokedMaxAttempts(val message: String) : TenantRecoveryPinResult

    data class NoVerifierAvailable(val message: String) : TenantRecoveryPinResult
}

/**
 * Verifies offline PIN of the stuck/previous tenant before allowing local emergency export or wipe:
 * - Prefers an OWNER verifier of [oldTenantId] when present on this device.
 * - Falls back to any user verifier belonging to [oldTenantId] when no OWNER verifier exists.
 * - Rejects PINs from other tenants and never bypasses when no verifier exists.
 * - Enforces the same role-based monotonic lockout & max-attempt rules as [DefaultPinUnlockService].
 */
class TenantRecoveryPinVerifier(
    private val verifierStore: OfflinePinVerifierStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val bootCountProvider: () -> Long? = { 1L },
    /** `false`: percobaan yang habis hanya memperpanjang tunggu, karena verifier yang dicabut membuka jalan tanpa PIN. */
    private val revokesAtMaxAttempts: Boolean = true,
) {
    private val mutex = Mutex()

    suspend fun inspectAvailability(oldTenantId: String?): TenantRecoveryVerifierAvailability =
        withContext(ioDispatcher) {
            mutex.withLock {
                val plan = resolvePlanLocked(oldTenantId)
                val lockout = if (plan.mode != TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE) {
                    evaluateLockoutLocked(plan.lockoutKey, plan.policy)
                } else {
                    null
                }
                TenantRecoveryVerifierAvailability(
                    mode = plan.mode,
                    candidateCount = plan.candidates.size,
                    activeLockout = lockout,
                )
            }
        }

    suspend fun verifyPin(oldTenantId: String?, pin: String): TenantRecoveryPinResult =
        withContext(ioDispatcher) {
            mutex.withLock {
                val plan = resolvePlanLocked(oldTenantId)
                if (plan.mode == TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE || plan.candidates.isEmpty()) {
                    return@withLock TenantRecoveryPinResult.NoVerifierAvailable(NO_VERIFIER_MESSAGE)
                }

                evaluateLockoutLocked(plan.lockoutKey, plan.policy)?.let { locked ->
                    return@withLock locked
                }

                if (!CredentialValidator.isValidPin(pin)) {
                    return@withLock TenantRecoveryPinResult.InvalidFormat(
                        "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka"
                    )
                }

                val matched = withContext(cryptoDispatcher) {
                    plan.candidates.firstOrNull { candidate -> verifierStore.verifyPin(candidate, pin) }
                }

                if (matched != null) {
                    verifierStore.clearRecoveryLockout(plan.lockoutKey)
                    return@withLock TenantRecoveryPinResult.Verified(
                        userId = matched.userId,
                        role = matched.role,
                        displayName = matched.displayName,
                    )
                }

                val wallNow = clockMillis()
                val elapsedNow = elapsedRealtimeMillis()
                val bootNow = bootCountProvider()
                val existingLockout = verifierStore.readRecoveryLockout(plan.lockoutKey)
                val nextFailures = (existingLockout?.failedAttempts ?: 0) + 1

                if (revokesAtMaxAttempts && nextFailures >= DefaultPinUnlockService.OFFLINE_MAX_FAILED_ATTEMPTS) {
                    verifierStore.clearTenantRecoveryVerifiers(oldTenantId)
                    return@withLock TenantRecoveryPinResult.RevokedMaxAttempts(
                        "Batas percobaan PIN terlampaui. Verifier PIN usaha lama telah dicabut."
                    )
                }

                if (nextFailures >= plan.policy.threshold) {
                    val durationMillis = durationMillisForFailures(plan.policy, nextFailures)
                        .coerceAtLeast(MIN_LOCKOUT_MILLIS)
                    val durationSeconds = (durationMillis + 999L) / 1000L
                    val lockedUntilWall = wallNow + durationMillis
                    val lockedUntilElapsed = elapsedNow + durationMillis
                    verifierStore.saveRecoveryLockout(
                        OfflinePinLockoutRecord(
                            userId = plan.lockoutKey,
                            failedAttempts = nextFailures,
                            lockedUntilEpochMillis = lockedUntilWall,
                            lockedUntilElapsedMillis = lockedUntilElapsed,
                            lockDurationMillis = durationMillis,
                            lockBootCount = bootNow,
                        )
                    )
                    return@withLock TenantRecoveryPinResult.Locked(
                        message = UserFacingErrorMapper.message(
                            httpStatus = 423,
                            code = "PIN_LOCKED",
                            retryAfterSeconds = durationSeconds,
                        ),
                        remainingLockMillis = durationMillis,
                        lockedUntilEpochMillis = lockedUntilWall,
                    )
                }

                verifierStore.saveRecoveryLockout(
                    OfflinePinLockoutRecord(
                        userId = plan.lockoutKey,
                        failedAttempts = nextFailures,
                        lockedUntilEpochMillis = null,
                        lockedUntilElapsedMillis = null,
                        lockDurationMillis = null,
                        lockBootCount = null,
                    )
                )
                return@withLock TenantRecoveryPinResult.InvalidPin(
                    message = if (plan.mode == TenantRecoveryVerifierMode.OWNER_REQUIRED) {
                        "PIN pemilik usaha lama salah."
                    } else {
                        "PIN pengguna usaha lama salah."
                    },
                    attemptsLeft = (plan.policy.threshold - nextFailures).coerceAtLeast(0),
                )
            }
        }

    private fun resolvePlanLocked(oldTenantId: String?): VerificationPlan {
        val normalizedTenant = oldTenantId?.trim()?.takeIf(String::isNotBlank)
            ?: return VerificationPlan(
                mode = TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE,
                candidates = emptyList(),
                policy = CASHIER_POLICY,
                lockoutKey = "",
            )

        val recoveryCandidates = verifierStore.readTenantRecoveryVerifiers(normalizedTenant)
        val activeCandidate = verifierStore.readActiveVerifierRaw()
            ?.takeIf { it.tenantId?.trim().equals(normalizedTenant, ignoreCase = true) }
        val merged = buildList {
            addAll(recoveryCandidates)
            if (activeCandidate != null && none { it.userId == activeCandidate.userId }) {
                add(activeCandidate)
            }
        }.filter { it.iterations > 0 }

        if (merged.isEmpty()) {
            return VerificationPlan(
                mode = TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE,
                candidates = emptyList(),
                policy = CASHIER_POLICY,
                lockoutKey = "",
            )
        }

        val owners = merged.filter { it.role?.trim().equals("OWNER", ignoreCase = true) }
        return if (owners.isNotEmpty()) {
            VerificationPlan(
                mode = TenantRecoveryVerifierMode.OWNER_REQUIRED,
                candidates = owners,
                policy = OWNER_POLICY,
                lockoutKey = "$normalizedTenant:OWNER_REQUIRED",
            )
        } else {
            VerificationPlan(
                mode = TenantRecoveryVerifierMode.ANY_TENANT_USER,
                candidates = merged,
                policy = CASHIER_POLICY,
                lockoutKey = "$normalizedTenant:ANY_TENANT_USER",
            )
        }
    }

    private fun evaluateLockoutLocked(
        lockoutKey: String,
        policy: LockoutPolicy,
    ): TenantRecoveryPinResult.Locked? {
        if (lockoutKey.isBlank()) return null
        val existingLockout = verifierStore.readRecoveryLockout(lockoutKey) ?: return null
        val hasPersistedLock = existingLockout.lockedUntilElapsedMillis != null ||
            existingLockout.lockedUntilEpochMillis != null
        if (!hasPersistedLock) return null

        val wallNow = clockMillis()
        val elapsedNow = elapsedRealtimeMillis()
        val bootNow = bootCountProvider()
        val lockedUntilElapsed = existingLockout.lockedUntilElapsedMillis
        val lockDuration = existingLockout.lockDurationMillis?.takeIf { it > 0L }
        val fallbackDurationMillis = (lockDuration
            ?: durationMillisForFailures(policy, existingLockout.failedAttempts))
            .coerceAtLeast(MIN_LOCKOUT_MILLIS)

        val sameBootLock = lockedUntilElapsed != null &&
            lockDuration != null &&
            isSameBootSession(existingLockout.lockBootCount, bootNow) &&
            elapsedNow >= (lockedUntilElapsed - lockDuration)

        if (sameBootLock) {
            val remainingMillis = lockedUntilElapsed!! - elapsedNow
            if (remainingMillis > 0L) {
                val remainingSeconds = (remainingMillis + 999L) / 1000L
                return TenantRecoveryPinResult.Locked(
                    message = UserFacingErrorMapper.message(
                        httpStatus = 423,
                        code = "PIN_LOCKED",
                        retryAfterSeconds = remainingSeconds,
                    ),
                    remainingLockMillis = remainingMillis,
                    lockedUntilEpochMillis = wallNow + remainingMillis,
                )
            }
            verifierStore.saveRecoveryLockout(
                existingLockout.copy(
                    lockedUntilEpochMillis = null,
                    lockedUntilElapsedMillis = null,
                    lockDurationMillis = null,
                    lockBootCount = null,
                )
            )
            return null
        }

        val rearmedUntilElapsed = elapsedNow + fallbackDurationMillis
        val rearmedUntilWall = wallNow + fallbackDurationMillis
        val rearmedSeconds = (fallbackDurationMillis + 999L) / 1000L
        verifierStore.saveRecoveryLockout(
            existingLockout.copy(
                lockedUntilEpochMillis = rearmedUntilWall,
                lockedUntilElapsedMillis = rearmedUntilElapsed,
                lockDurationMillis = fallbackDurationMillis,
                lockBootCount = bootNow,
            )
        )
        return TenantRecoveryPinResult.Locked(
            message = UserFacingErrorMapper.message(
                httpStatus = 423,
                code = "PIN_LOCKED",
                retryAfterSeconds = rearmedSeconds,
            ),
            remainingLockMillis = fallbackDurationMillis,
            lockedUntilEpochMillis = rearmedUntilWall,
        )
    }

    private fun durationMillisForFailures(policy: LockoutPolicy, failedAttempts: Int): Long {
        val lockIndex = (failedAttempts - policy.threshold)
            .coerceAtLeast(0)
            .coerceAtMost(policy.lockoutSeconds.lastIndex)
        return policy.lockoutSeconds[lockIndex] * 1000L
    }

    private data class LockoutPolicy(
        val threshold: Int,
        val lockoutSeconds: LongArray,
    )

    private data class VerificationPlan(
        val mode: TenantRecoveryVerifierMode,
        val candidates: List<OfflinePinVerifierRecord>,
        val policy: LockoutPolicy,
        val lockoutKey: String,
    )

    companion object {
        const val NO_VERIFIER_MESSAGE =
            "Tidak ada verifier PIN usaha lama yang tersedia di perangkat ini."
        private const val MIN_LOCKOUT_MILLIS = 1_000L

        private val CASHIER_POLICY = LockoutPolicy(
            threshold = 5,
            lockoutSeconds = longArrayOf(30L, 60L, 300L, 900L),
        )
        private val OWNER_POLICY = LockoutPolicy(
            threshold = 3,
            lockoutSeconds = longArrayOf(60L, 300L, 900L, 1800L),
        )
    }
}
