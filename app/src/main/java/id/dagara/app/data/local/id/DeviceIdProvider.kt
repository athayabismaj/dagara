package id.dagara.app.data.local.id

import android.content.Context
import android.provider.Settings
import id.dagara.app.data.remote.ServerEndpoint

class DeviceIdProvider(
    context: Context,
    private val serverEndpoint: ServerEndpoint? = null,
) {
    private val appContext = context.applicationContext

    private val hardwareDeviceId: String by lazy {
        val androidId = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ANDROID_ID
        )
        "android-${androidId?.takeIf { it.isNotBlank() } ?: "unknown"}"
    }

    val deviceId: String
        get() = serverEndpoint?.deviceIdOverride() ?: hardwareDeviceId
}
