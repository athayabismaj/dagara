package id.dagara.app.data.telemetry

import android.content.Context
import id.dagara.app.BuildConfig
import id.dagara.app.data.remote.AppVersionInfo
import io.sentry.Sentry
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid

/**
 * Release-only Sentry initialization with zero-PII defaults, ANR detection,
 * and automatic scrubbing of tokens, credentials, customer PII, and transaction payloads.
 */
object SentryCrashReporter {
    const val TAG_APP_VERSION = "app_version"
    const val TAG_TERMINAL_CODE = "terminal_code"
    const val TAG_ENVIRONMENT = "environment"
    const val UNASSIGNED_TERMINAL = "unassigned"
    private const val ANR_TIMEOUT_INTERVAL_MILLIS = 5_000L

    @Volatile
    private var initialized = false

    fun isTelemetryActive(
        isDebug: Boolean = BuildConfig.DEBUG,
        dsn: String = BuildConfig.SENTRY_DSN,
    ): Boolean = !isDebug && dsn.isNotBlank()

    fun initIfEnabled(
        context: Context,
        isDebug: Boolean = BuildConfig.DEBUG,
        dsn: String = BuildConfig.SENTRY_DSN,
        environment: String = BuildConfig.SENTRY_ENV,
        appVersion: String = AppVersionInfo.versionName,
        appVersionCode: Int = AppVersionInfo.versionCode,
        applicationId: String = BuildConfig.APPLICATION_ID,
    ): Boolean {
        val trimmedDsn = dsn.trim()
        if (!isTelemetryActive(isDebug = isDebug, dsn = trimmedDsn)) {
            return false
        }
        val effectiveEnv = environment.trim().ifEmpty { "production" }
        runCatching {
            SentryAndroid.init(context.applicationContext) { options ->
                options.dsn = trimmedDsn
                options.environment = effectiveEnv
                options.release = "$applicationId@$appVersion+$appVersionCode"
                options.isSendDefaultPii = false
                options.isAttachScreenshot = false
                options.isAttachViewHierarchy = false
                options.tracesSampleRate = 0.0
                options.isAnrEnabled = true
                options.anrTimeoutIntervalMillis = ANR_TIMEOUT_INTERVAL_MILLIS
                options.beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
                    SentryEventScrubber.scrubEvent(event)
                }
                options.beforeBreadcrumb = SentryOptions.BeforeBreadcrumbCallback { breadcrumb, _ ->
                    SentryEventScrubber.scrubBreadcrumb(breadcrumb)
                }
            }
            Sentry.configureScope { scope ->
                scope.setTag(TAG_APP_VERSION, appVersion)
                scope.setTag(TAG_TERMINAL_CODE, UNASSIGNED_TERMINAL)
                scope.setTag(TAG_ENVIRONMENT, effectiveEnv)
            }
            initialized = true
        }
        return initialized
    }

    fun updateTerminalCode(terminalCode: String?) {
        if (!initialized && !Sentry.isEnabled()) return
        val normalized = terminalCode?.trim()?.takeIf(String::isNotBlank) ?: UNASSIGNED_TERMINAL
        runCatching {
            Sentry.configureScope { scope ->
                scope.setTag(TAG_TERMINAL_CODE, normalized)
            }
        }
    }
}
