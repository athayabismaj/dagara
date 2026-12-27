package id.dagara.app.ui.kasir.pengaturan

import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.ui.kasir.shell.KasirRowStatus
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncStatus
import id.dagara.app.ui.kasir.shell.kasirSyncNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KasirPengaturanTest {
    private val kasir = SessionUser(userId = "k-1", name = "Rina", role = "KASIR", isActive = true)
    private val online = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED)

    @Test
    fun `kasir melihat semua halamannya dalam tiga kelompok`() {
        val baris = KasirPengaturanItem.visibleFor(kasir)

        assertEquals(KasirPengaturanItem.entries.toList(), baris)
        assertEquals(listOf("Operasional", "Akun", "Aplikasi"), baris.map { it.group }.distinct())
    }

    @Test
    fun `baris tampil hanya bila halamannya boleh dibuka`() {
        val terbatas = kasir.copy(capabilities = setOf("sales.create", "account"))

        val baris = KasirPengaturanItem.visibleFor(terbatas)

        assertEquals(KasirPengaturanItem.entries.filter { AppRouteAccessPolicy.isAllowed(it.route.route, terbatas) }, baris)
        assertEquals(false, KasirPengaturanItem.PENAWARAN in baris)
    }

    @Test
    fun `status sinkron mengikuti keadaan yang paling perlu dilihat`() {
        assertEquals(KasirSyncStatus.TERKIRIM, status(online, SyncMonitoringSnapshot()))
        assertEquals(KasirSyncStatus.BELUM_TERKIRIM, status(online, SyncMonitoringSnapshot(totalPending = 2)))
        assertEquals(KasirSyncStatus.MENGIRIM, status(online, SyncMonitoringSnapshot(totalPending = 2, totalSyncing = 1)))
        assertEquals(KasirSyncStatus.OFFLINE, status(online.copy(isInternetOnline = false), SyncMonitoringSnapshot(totalPending = 2)))
        assertEquals(KasirSyncStatus.GAGAL, status(online.copy(isInternetOnline = false), SyncMonitoringSnapshot(totalFailed = 1)))
        assertEquals(KasirSyncStatus.GAGAL, status(online, SyncMonitoringSnapshot(totalConflict = 1)))
    }

    @Test
    fun `printer hanya ditandai bila perlu ditindak`() {
        fun tanda(diatur: Boolean?, gagal: Boolean) =
            KasirPengaturanItem.PRINTER.status(KasirSidebarSignals(isPrinterConfigured = diatur, isPrinterFailing = gagal))

        assertEquals("Atur", tanda(diatur = false, gagal = false)?.label)
        assertEquals(KasirRowStatus("Bermasalah", KasirRowStatus.Tone.WARNING), tanda(diatur = true, gagal = true))
        assertNull(tanda(diatur = true, gagal = false))
        assertNull("Belum diketahui, jadi tidak ditandai", tanda(diatur = null, gagal = false))
    }

    private fun status(offline: OfflineStatus, snapshot: SyncMonitoringSnapshot) = kasirSyncNotice(offline, snapshot).status
}
