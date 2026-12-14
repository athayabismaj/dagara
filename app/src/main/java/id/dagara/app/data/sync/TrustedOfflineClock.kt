package id.dagara.app.data.sync

import android.util.Log
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TrustedClockAnchor
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class TrustedClockStatus {
    CALIBRATED,
    DEVICE_CLOCK_SKEWED,
    UNCALIBRATED_AFTER_REBOOT,
    NO_ANCHOR,
}

data class TrustedClockReading(
    val millis: Long,
    val isAnchorValid: Boolean,
    val status: TrustedClockStatus,
    val skewMillis: Long? = null,
    val lastCalibratedAtMillis: Long? = null,
)

/**
 * Provides a monotonic server-calibrated clock resistant to manual device wall-clock changes.
 *
 * Calibrated from `/api/readiness` server timestamps using the RTT midpoint on
 * `SystemClock.elapsedRealtime()`. Persists anchor metadata in `app_settings` without
 * requiring Room schema changes.
 */
class TrustedOfflineClock(
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val wallClockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val bootCountProvider: () -> Long? = { null },
    private val maxAcceptedRttMillis: Long = DEFAULT_MAX_ACCEPTED_RTT_MILLIS,
    private val skewWarningThresholdMillis: Long = DEFAULT_SKEW_WARNING_THRESHOLD_MILLIS,
    private val logger: (String) -> Unit = ::defaultTrustedClockDebugLog,
) {
    private val anchorMutex = Mutex()
    private var loadedFromStore = false
    @Volatile
    private var cachedAnchor: TrustedClockAnchor? = null
    @Volatile
    private var lastLoggedStatus: TrustedClockStatus? = null
    private val _anchorUpdates = MutableStateFlow<TrustedClockAnchor?>(null)
    val anchorUpdates: StateFlow<TrustedClockAnchor?> = _anchorUpdates.asStateFlow()
    private val _clockChanges = MutableStateFlow(0L)
    val clockChanges: StateFlow<Long> = _clockChanges.asStateFlow()

    suspend fun ensureLoaded(): TrustedClockAnchor? {
        if (loadedFromStore) return cachedAnchor
        return anchorMutex.withLock {
            if (!loadedFromStore) {
                val loaded = localAppSettingsDataSource.getTrustedClockAnchor()
                cachedAnchor = loaded
                _anchorUpdates.value = loaded
                loadedFromStore = true
            }
            cachedAnchor
        }
    }

    suspend fun recordServerSample(
        serverTimeIso: String?,
        requestElapsedMillis: Long,
        responseElapsedMillis: Long,
    ): Boolean {
        val serverTimeMillis = parseServerTimeMillis(serverTimeIso)
        if (serverTimeMillis == null) {
            logger("Rejected readiness sample: invalid or empty server time")
            return false
        }
        val rtt = responseElapsedMillis - requestElapsedMillis
        if (rtt < 0L || rtt > maxAcceptedRttMillis) {
            logger("Rejected readiness sample: rttMs=$rtt (max=${maxAcceptedRttMillis}ms)")
            return false
        }
        val elapsedMid = requestElapsedMillis + (rtt / 2L)
        return anchorMutex.withLock {
            if (!loadedFromStore) {
                cachedAnchor = localAppSettingsDataSource.getTrustedClockAnchor()
                loadedFromStore = true
            }
            val existing = cachedAnchor
            val newLastTrusted = maxOf(existing?.lastTrustedMillis ?: 0L, serverTimeMillis)
            val anchor = TrustedClockAnchor(
                serverAnchorMillis = serverTimeMillis,
                elapsedAnchorMillis = elapsedMid,
                bootCount = bootCountProvider(),
                lastTrustedMillis = newLastTrusted,
            )
            localAppSettingsDataSource.setTrustedClockAnchor(anchor)
            cachedAnchor = anchor
            _anchorUpdates.value = anchor
            _clockChanges.value += 1L
            val reading = evaluateAnchor(anchor)
            lastLoggedStatus = reading.status
            logger("Calibrated serverAnchor=$serverTimeMillis elapsedMid=$elapsedMid rttMs=$rtt boot=${anchor.bootCount}")
            if (reading.status == TrustedClockStatus.DEVICE_CLOCK_SKEWED) {
                logger("Device clock skew detected: skewMs=${reading.skewMillis}")
            }
            true
        }
    }

    /**
     * Signals observers that device wall clock or timezone may have changed (purely in-memory;
     * safe to invoke from main-thread broadcast receivers without StrictMode disk I/O).
     */
    fun notifySystemTimeChanged() {
        _clockChanges.value += 1L
        val reading = readNowCached()
        if (reading.status == TrustedClockStatus.DEVICE_CLOCK_SKEWED || reading.status != lastLoggedStatus) {
            lastLoggedStatus = reading.status
            logger("Clock re-evaluated: status=${reading.status} skewMs=${reading.skewMillis}")
        }
    }

    /**
     * Ensures the persisted anchor is loaded from Room before re-evaluating device clock skew
     * and signaling observers.
     */
    suspend fun refreshAndNotifyClockCheck(): TrustedClockReading {
        val anchor = ensureLoaded()
        _clockChanges.value += 1L
        val reading = evaluateAnchor(anchor)
        if (reading.status == TrustedClockStatus.DEVICE_CLOCK_SKEWED || reading.status != lastLoggedStatus) {
            lastLoggedStatus = reading.status
            logger("Clock re-evaluated: status=${reading.status} skewMs=${reading.skewMillis}")
        }
        return reading
    }

    suspend fun readNow(): TrustedClockReading {
        val anchor = ensureLoaded()
        return evaluateAnchor(anchor)
    }

    fun readNowCached(): TrustedClockReading {
        return evaluateAnchor(cachedAnchor)
    }

    suspend fun nowMillis(): Long = readNow().millis

    suspend fun nowMillisClamped(floorMillis: Long): Long = maxOf(readNow().millis, floorMillis)

    suspend fun readValidNowMillis(): Long? = readNow().takeIf { it.isAnchorValid }?.millis

    suspend fun hasValidAnchor(): Boolean = readNow().isAnchorValid

    suspend fun advanceLastTrustedFloor(timestampMillis: Long) {
        val reading = readNow()
        if (!reading.isAnchorValid) return
        anchorMutex.withLock {
            val existing = cachedAnchor ?: return@withLock
            if (timestampMillis > existing.lastTrustedMillis) {
                localAppSettingsDataSource.updateLastTrustedClockMillis(timestampMillis)
                val updated = existing.copy(lastTrustedMillis = timestampMillis)
                cachedAnchor = updated
                _anchorUpdates.value = updated
                _clockChanges.value += 1L
            }
        }
    }

    private fun evaluateAnchor(anchor: TrustedClockAnchor?): TrustedClockReading {
        val wallNow = wallClockMillis()
        val elapsedNow = elapsedRealtimeMillis()
        val currentBoot = bootCountProvider()
        if (anchor == null) {
            return TrustedClockReading(
                millis = wallNow,
                isAnchorValid = false,
                status = TrustedClockStatus.NO_ANCHOR,
                skewMillis = null,
                lastCalibratedAtMillis = null,
            )
        }
        val validForCurrentBoot = isSameBootSession(anchor.bootCount, currentBoot) &&
            elapsedNow >= anchor.elapsedAnchorMillis
        if (validForCurrentBoot) {
            val trusted = anchor.serverAnchorMillis + (elapsedNow - anchor.elapsedAnchorMillis)
            val skew = wallNow - trusted
            val status = if (abs(skew) > skewWarningThresholdMillis) {
                TrustedClockStatus.DEVICE_CLOCK_SKEWED
            } else {
                TrustedClockStatus.CALIBRATED
            }
            return TrustedClockReading(
                millis = trusted,
                isAnchorValid = true,
                status = status,
                skewMillis = skew,
                lastCalibratedAtMillis = anchor.serverAnchorMillis,
            )
        }
        val clampedFallback = maxOf(wallNow, anchor.lastTrustedMillis)
        return TrustedClockReading(
            millis = clampedFallback,
            isAnchorValid = false,
            status = TrustedClockStatus.UNCALIBRATED_AFTER_REBOOT,
            skewMillis = null,
            lastCalibratedAtMillis = anchor.serverAnchorMillis,
        )
    }

    companion object {
        const val LOG_TAG = "TrustedClock"
        const val DEFAULT_MAX_ACCEPTED_RTT_MILLIS = 10_000L
        const val DEFAULT_SKEW_WARNING_THRESHOLD_MILLIS = 2L * 60_000L
        private val COMPACT_OFFSET_REGEX = Regex("([+-]\\d{2})(\\d{2})$")

        internal fun parseServerTimeMillis(raw: String?): Long? {
            val trimmed = raw?.trim()?.takeIf(String::isNotBlank) ?: return null
            val normalized = COMPACT_OFFSET_REGEX.replace(trimmed, "$1:$2")
            return runCatching { OffsetDateTime.parse(normalized).toInstant().toEpochMilli() }.getOrNull()
                ?: runCatching { Instant.parse(normalized).toEpochMilli() }.getOrNull()
                ?: runCatching {
                    LocalDateTime.parse(normalized)
                        .atZone(ZoneId.of("Asia/Jakarta"))
                        .toInstant()
                        .toEpochMilli()
                }.getOrNull()
        }
    }
}

private fun defaultTrustedClockDebugLog(message: String) {
    if (BuildConfig.DEBUG) {
        runCatching { Log.d(TrustedOfflineClock.LOG_TAG, message) }
    }
}
