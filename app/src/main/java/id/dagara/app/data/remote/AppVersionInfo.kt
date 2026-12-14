package id.dagara.app.data.remote

import id.dagara.app.BuildConfig

/**
 * Single runtime source of truth for application version metadata sent to the backend
 * (`X-App-Version`), checked against `/api/v1/app-config`, and attached to telemetry.
 */
object AppVersionInfo {
    val versionName: String
        get() = BuildConfig.VERSION_NAME

    val versionCode: Int
        get() = BuildConfig.VERSION_CODE
}
