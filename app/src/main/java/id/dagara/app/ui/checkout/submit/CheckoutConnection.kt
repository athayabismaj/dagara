package id.dagara.app.ui.checkout.submit

import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.InternetStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.sync.OfflineStatusRepository

/** Memutuskan apakah penjualan dan catatan kas ditulis di HP dulu atau langsung ke server. */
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

    /** Sebelum mengirim, server ditanya dulu supaya kiriman tidak hilang di jalan. */
    suspend fun isOfflineBeforeSending(): Boolean {
        val repository = repository ?: return false
        if (!repository.isOnline() || latest.isKnownOffline()) return true
        if (repository.currentBackendStatus() == BackendStatus.UNREACHABLE && !repository.isBackendHealthStale()) return true
        return probe(repository, force = true)
    }

    /** Kasir menekan Coba lagi: server ditanya sekarang, juga bila baru saja tidak terjangkau. */
    suspend fun checkNow() {
        val repository = repository ?: return
        if (repository.isOnline() && !latest.isKnownOffline()) probe(repository, force = true)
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
