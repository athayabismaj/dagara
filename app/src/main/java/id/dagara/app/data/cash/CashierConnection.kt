package id.dagara.app.data.cash

import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatusRepository
import kotlinx.coroutines.flow.first

/** Apakah pekerjaan kas dilakukan di HP dulu atau langsung ke server. */
class CashierConnection(private val status: OfflineStatusRepository) {
    /** Untuk membaca: status server yang masih baru dipercaya apa adanya. */
    suspend fun isOffline(): Boolean {
        if (isLocalOnly()) return true
        return when (status.currentBackendStatus()) {
            BackendStatus.CONNECTED -> status.isBackendHealthStale() && status.refreshBackendHealth(force = false) != BackendStatus.CONNECTED
            BackendStatus.UNREACHABLE -> true
            BackendStatus.UNKNOWN -> status.refreshBackendHealth(force = true) != BackendStatus.CONNECTED
        }
    }

    /** Sebelum mengirim, server ditanya dulu supaya kiriman tidak hilang di jalan. */
    suspend fun isOfflineForSending(): Boolean {
        if (isLocalOnly()) return true
        if (status.currentBackendStatus() == BackendStatus.UNREACHABLE && !status.isBackendHealthStale()) return true
        return status.refreshBackendHealth(force = true) != BackendStatus.CONNECTED
    }

    fun markUnreachable() = status.markBackendUnreachable()

    private suspend fun isLocalOnly(): Boolean = !status.isOnline() || status.status.first().appDataMode == AppDataMode.OFFLINE_ONLY
}
