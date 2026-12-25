package id.dagara.app.data.remote

/**
 * Alamat server yang dipakai aplikasi. Versi rilis selalu memakai [FixedServerEndpoint]; pengganti alamat untuk
 * pengujian hanya ada di `src/debug` sehingga tidak ikut terpasang di APK rilis.
 */
interface ServerEndpoint {
    fun resolveBaseUrl(defaultUrl: String): String

    fun deviceIdOverride(): String?
}

object FixedServerEndpoint : ServerEndpoint {
    override fun resolveBaseUrl(defaultUrl: String): String = if (defaultUrl.endsWith("/")) defaultUrl else "$defaultUrl/"

    override fun deviceIdOverride(): String? = null
}
