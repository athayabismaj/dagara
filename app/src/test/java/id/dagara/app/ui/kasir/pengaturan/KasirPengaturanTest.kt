package id.dagara.app.ui.kasir.pengaturan

import id.dagara.app.data.local.database.DevicePreferences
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
    fun `kasir melihat semua halamannya dalam satu daftar`() {
        val baris = KasirPengaturanItem.visibleFor(kasir)

        assertEquals(
            listOf("Pelanggan", "Penawaran (RAB)", "Printer & pemindai", "Profil", "Kunci aplikasi", "Pengiriman data", "Bantuan"),
            baris.map { it.title },
        )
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
    fun `tiap baris menampilkan nilai sekarang`() {
        val printer = DevicePreferences(printerBluetoothAddress = "AA:BB", printerBluetoothName = "RPP02N", autoLockMinutes = 5)
        fun nilai(item: KasirPengaturanItem, signals: KasirSidebarSignals) = item.status(signals, userName = "Rina")
        val siap = KasirSidebarSignals(device = printer)

        assertEquals(KasirRowStatus("RPP02N", KasirRowStatus.Tone.PLAIN), nilai(KasirPengaturanItem.PRINTER, siap))
        assertEquals(KasirRowStatus("5 menit", KasirRowStatus.Tone.PLAIN), nilai(KasirPengaturanItem.KUNCI, siap))
        assertEquals("Rina", nilai(KasirPengaturanItem.PROFIL, siap)?.label)
        assertEquals("Terkirim", nilai(KasirPengaturanItem.SINKRONISASI, siap)?.label)
        assertNull(nilai(KasirPengaturanItem.PELANGGAN, siap))
        assertEquals("Belum diatur", nilai(KasirPengaturanItem.PRINTER, KasirSidebarSignals(device = DevicePreferences()))?.label)
        assertEquals(
            KasirRowStatus("Bermasalah", KasirRowStatus.Tone.WARNING),
            nilai(KasirPengaturanItem.PRINTER, siap.copy(isPrinterFailing = true)),
        )
        assertNull("Belum terbaca, jadi tidak ditebak", nilai(KasirPengaturanItem.PRINTER, KasirSidebarSignals()))
    }

    private fun status(offline: OfflineStatus, snapshot: SyncMonitoringSnapshot) = kasirSyncNotice(offline, snapshot).status
}
