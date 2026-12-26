package id.dagara.app.ui.checkout.submit

import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.InternetStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.sync.OfflineStatusRepository

/** Memutuskan apakah penjualan atau kas dicatat di HP atau langsung ke server. */
internal class CheckoutConnection(private val repository: OfflineStatusRepository?) {
    private var latest: OfflineStatus = OfflineStatus()

    fun onStatusChanged(status: OfflineStatus) {
        latest = status
    }

    suspend fun isOffline(): Boolean {
        val repository = repository ?: return false
        if (!repository.isOnline() || latest.isKnownOffline()) return true
        return when (repository.currentBackendStatus()) {
            BackendStatus.CONNECTED -> if (repository.isBackendHealthStale()) probe(repository, force = false) else false
            BackendStatus.UNREACHABLE -> true
            BackendStatus.UNKNOWN -> probe(repository, force = true)
        }
    }

    /**
     * Untuk mutasi kas: `UNREACHABLE` yang masih segar dipercaya, selain itu server diperiksa sebentar dulu supaya jalur yang
     * terputus langsung beralih ke penyimpanan lokal sebelum permintaannya dikirim.
     */
    suspend fun isOfflineForCash(forceProbe: Boolean = false): Boolean {
        val repository = repository ?: return false
        if (!repository.isOnline() || latest.isKnownOffline()) return true
        if (!forceProbe && repository.currentBackendStatus() == BackendStatus.UNREACHABLE && !repository.isBackendHealthStale()) return true
        return probe(repository, force = true)
    }

    fun markServerUnreachable() {
        repository?.markBackendUnreachable()
        latest = latest.copy(
            backendStatus = if (latest.isInternetOnline) BackendStatus.UNREACHABLE else BackendStatus.UNKNOWN,
            isServerReachable = false,
        )
    }

    /** `true` bila server tidak terjangkau. */
    private suspend fun probe(repository: OfflineStatusRepository, force: Boolean): Boolean {
        val status = latest
        val refreshed = repository.refreshBackendHealth(force = force)
        val isConnected = refreshed == BackendStatus.CONNECTED
        latest = status.copy(backendStatus = refreshed, isServerReachable = isConnected)
        return !isConnected
    }

    private fun OfflineStatus.isKnownOffline(): Boolean =
        appDataMode == AppDataMode.OFFLINE_ONLY || !isOnline || !isInternetOnline || internetStatus == InternetStatus.OFFLINE
}
