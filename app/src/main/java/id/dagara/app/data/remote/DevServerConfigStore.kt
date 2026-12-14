package id.dagara.app.data.remote

import android.content.Context
import android.os.Build
import id.dagara.app.BuildConfig

/**
 * Stores debug-only server overrides (Base URL & optional deviceId for local demo testing).
 * On physical devices in debug mode, automatically falls back from emulator-only 10.0.2.2
 * to [BuildConfig.DEV_LAN_BASE_URL] when detected at build time.
 * In release builds, all overrides are disabled and [resolveBaseUrl] always returns [BuildConfig.BASE_URL].
 */
class DevServerConfigStore(
    context: Context,
    private val isPhysicalDeviceProvider: () -> Boolean = ::isPhysicalAndroidDevice,
    private val devLanBaseUrl: String = BuildConfig.DEV_LAN_BASE_URL,
    private val isDebugBuild: Boolean = BuildConfig.DEBUG,
) {
    val isRuntimeOverrideEnabled: Boolean
        get() = isDebugBuild

    private val preferences = if (isDebugBuild) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    } else {
        null
    }

    fun getBaseUrlOverride(): String? {
        if (!isDebugBuild) return null
        return preferences?.getString(KEY_BASE_URL, null)
            ?.let(::normalizeHttpUrlOrNull)
    }

    fun setBaseUrlOverride(rawUrl: String?) {
        if (!isDebugBuild) return
        val normalized = rawUrl?.let(::normalizeHttpUrlOrNull)
        preferences?.edit()?.apply {
            if (normalized == null) remove(KEY_BASE_URL) else putString(KEY_BASE_URL, normalized)
        }?.commit()
    }

    fun getDebugDeviceIdOverride(): String? {
        if (!isDebugBuild) return null
        return preferences?.getString(KEY_DEVICE_ID, null)?.trim()?.takeIf(String::isNotBlank)
    }

    fun setDebugDeviceIdOverride(deviceId: String?) {
        if (!isDebugBuild) return
        val cleaned = deviceId?.trim()?.takeIf(String::isNotBlank)
        preferences?.edit()?.apply {
            if (cleaned == null) remove(KEY_DEVICE_ID) else putString(KEY_DEVICE_ID, cleaned)
        }?.commit()
    }

    fun resolveDefaultDebugBaseUrl(defaultUrl: String = BuildConfig.BASE_URL): String {
        val defaultNormalized = ensureTrailingSlash(defaultUrl)
        if (!isDebugBuild) {
            return defaultNormalized
        }
        val parsedHost = runCatching { java.net.URI(defaultNormalized).host?.lowercase() }.getOrNull()
        if (parsedHost == EMULATOR_HOST && isPhysicalDeviceProvider()) {
            val lanCandidate = normalizeHttpUrlOrNull(devLanBaseUrl)
            if (lanCandidate != null) {
                return lanCandidate
            }
        }
        return defaultNormalized
    }

    fun resolveBaseUrl(defaultUrl: String = BuildConfig.BASE_URL): String {
        if (!isDebugBuild) {
            return ensureTrailingSlash(defaultUrl)
        }
        return getBaseUrlOverride() ?: resolveDefaultDebugBaseUrl(defaultUrl)
    }

    companion object {
        private const val PREFS_NAME = "dagara_dev_server_config"
        private const val KEY_BASE_URL = "dev_base_url"
        private const val KEY_DEVICE_ID = "dev_device_id"
        private const val EMULATOR_HOST = "10.0.2.2"

        internal fun isPhysicalAndroidDevice(): Boolean = isPhysicalAndroidDevice(
            fingerprint = Build.FINGERPRINT,
            model = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            device = Build.DEVICE,
            product = Build.PRODUCT,
            hardware = Build.HARDWARE,
        )

        internal fun isPhysicalAndroidDevice(
            fingerprint: String?,
            model: String?,
            manufacturer: String?,
            brand: String?,
            device: String?,
            product: String?,
            hardware: String?,
        ): Boolean {
            if (fingerprint.isNullOrBlank()) return false
            if (fingerprint.equals("robolectric", ignoreCase = true)) return false
            val fp = fingerprint.lowercase()
            val mdl = model.orEmpty().lowercase()
            val mfg = manufacturer.orEmpty().lowercase()
            val brd = brand.orEmpty().lowercase()
            val dev = device.orEmpty().lowercase()
            val prd = product.orEmpty().lowercase()
            val hwd = hardware.orEmpty().lowercase()

            val isEmulator = fp.startsWith("generic") ||
                fp.startsWith("unknown") ||
                fp.contains("emulator") ||
                mdl.contains("google_sdk") ||
                mdl.contains("emulator") ||
                mdl.contains("android sdk built for x86") ||
                mfg.contains("genymotion") ||
                (brd.startsWith("generic") && dev.startsWith("generic")) ||
                prd == "google_sdk" ||
                prd.contains("sdk_gphone") ||
                prd.contains("emulator") ||
                prd.contains("simulator") ||
                prd == "vbox86p" ||
                dev.contains("emulator") ||
                hwd == "goldfish" ||
                hwd == "ranchu" ||
                hwd.contains("vbox86")
            return !isEmulator
        }

        internal fun normalizeHttpUrlOrNull(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
            val parsed = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return null
            val scheme = parsed.scheme?.lowercase() ?: return null
            val host = parsed.host?.takeIf(String::isNotBlank) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val portSuffix = if (parsed.port != -1) ":${parsed.port}" else ""
            return "$scheme://$host$portSuffix/"
        }

        private fun ensureTrailingSlash(url: String): String =
            if (url.endsWith("/")) url else "$url/"
    }
}
