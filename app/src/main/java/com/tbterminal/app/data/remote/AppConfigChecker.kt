package com.tbterminal.app.data.remote

import com.tbterminal.app.BuildConfig
import com.tbterminal.app.data.remote.dto.AppConfigDataDto
import com.tbterminal.app.data.remote.dto.AppVersionInfoDto
import com.tbterminal.app.data.remote.v1.AppConfigApi
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.sync.TrustedOfflineClock
import com.tbterminal.app.data.sync.defaultElapsedRealtimeMillis
import java.util.Locale
import kotlinx.coroutines.CancellationException

sealed interface AppConfigCheckOutcome {
    data object Ok : AppConfigCheckOutcome
    data class UpdateRequired(
        val minSupportedVersion: String,
        val latestVersion: String?,
        val message: String,
    ) : AppConfigCheckOutcome
    data object Unavailable : AppConfigCheckOutcome
}

/**
 * Fetches `GET /api/v1/app-config` on app startup, calibrates [TrustedOfflineClock],
 * and checks minimum supported app version (`dagara` object first, falling back to `kasir`
 * before login and role-specific `owner`/`kasir` after login).
 */
class AppConfigChecker(
    private val appConfigApiProvider: () -> AppConfigApi,
    private val sessionManager: SessionManager,
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
) {
    suspend fun checkOnStart(): AppConfigCheckOutcome {
        val requestElapsed = elapsedRealtimeMillis()
        val response = try {
            appConfigApiProvider().getAppConfig()
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            return AppConfigCheckOutcome.Unavailable
        }
        val responseElapsed = elapsedRealtimeMillis()
        if (!response.isSuccessful) {
            return AppConfigCheckOutcome.Unavailable
        }

        val config = response.body()?.data ?: return AppConfigCheckOutcome.Unavailable
        config.serverTime?.takeIf(String::isNotBlank)?.let { serverIso ->
            trustedOfflineClock?.recordServerSample(
                serverTimeIso = serverIso,
                requestElapsedMillis = requestElapsed,
                responseElapsedMillis = responseElapsed,
            )
        }

        val role = sessionManager.readSessionUser()?.role
        val versionInfo = resolveAppVersionInfo(config, role)
        val minSupported = versionInfo?.minSupportedVersion?.trim()?.takeIf(String::isNotBlank)
        val currentVersion = currentVersionProvider()
        if (minSupported != null && !isVersionAtLeast(currentVersion, minSupported)) {
            val msg = "Versi aplikasi ($currentVersion) sudah tidak didukung. Perbarui minimal ke versi $minSupported."
            sessionManager.handleAppUpdateRequired(
                message = msg,
                minVersion = minSupported,
                latestVersion = versionInfo.latestVersion,
            )
            return AppConfigCheckOutcome.UpdateRequired(
                minSupportedVersion = minSupported,
                latestVersion = versionInfo.latestVersion,
                message = msg,
            )
        }
        return AppConfigCheckOutcome.Ok
    }

    companion object {
        fun resolveAppVersionInfo(config: AppConfigDataDto, role: String?): AppVersionInfoDto? {
            if (config.dagara != null) {
                return config.dagara
            }
            val normalizedRole = role?.trim()?.uppercase(Locale.ROOT)
            return when (normalizedRole) {
                "OWNER" -> config.owner ?: config.kasir
                "KASIR" -> config.kasir ?: config.owner
                else -> config.kasir ?: config.owner
            }
        }

        fun isVersionAtLeast(current: String, minimum: String): Boolean {
            val curParts = parseSemverTriplet(current)
            val minParts = parseSemverTriplet(minimum) ?: return true
            if (curParts == null) return false
            for (i in 0 until 3) {
                if (curParts[i] < minParts[i]) return false
                if (curParts[i] > minParts[i]) return true
            }
            return true
        }

        private fun parseSemverTriplet(raw: String): IntArray? {
            var cleaned = raw.trim().removePrefix("v").removePrefix("V")
            val suffixIdx = cleaned.indexOfAny(charArrayOf('-', '+'))
            if (suffixIdx >= 0) {
                cleaned = cleaned.substring(0, suffixIdx)
            }
            val parts = cleaned.split('.')
            if (parts.size != 3) return null
            val out = IntArray(3)
            for (i in 0 until 3) {
                val parsed = parts[i].toIntOrNull() ?: return null
                if (parsed < 0) return null
                out[i] = parsed
            }
            return out
        }
    }
}
