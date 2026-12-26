package id.dagara.app.data.cash

import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Mengambil ulang angka shift setelah uang laci berubah langsung di server: penjualan online, cicilan, pembatalan, refund. Tanpa ini
 * perkiraan saat offline terlalu kecil dan kas keluar yang sebenarnya cukup bisa ditolak.
 */
class ShiftCopyRefresher(
    private val scope: CoroutineScope,
    private val repository: CashReconciliationRepository,
    private val sessions: CashSessionLocalDataSource,
    private val isCashier: () -> Boolean,
    private val matcher: ShiftMatcher? = null,
) {
    private var job: Job? = null

    fun refresh() {
        if (!isCashier()) return
        job?.cancel()
        job = scope.launch {
            runSuspendCatching {
                val askedAt = sessions.now()
                val shift = (repository.getActiveSession() as? RepositoryResult.Success)?.data ?: return@runSuspendCatching
                // Shift yang belum dikenal HP ini menunggu Kas shift atau Kasir, supaya tidak tersalin sebagai baris kedua.
                if (sessions.getCachedCashSessionByServerId(shift.id) != null) {
                    val saved = sessions.mirrorRemoteSession(shift, askedAt)
                    matcher?.settle(saved.localId)
                }
            }
        }
    }
}
