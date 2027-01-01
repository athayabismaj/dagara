package id.dagara.app.ui.kasir.pengaturan

import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.adminRouteOrNull
import id.dagara.app.ui.dashboard.owner.OwnerSettingsItemId
import id.dagara.app.ui.kasir.shell.KasirRowStatus
import id.dagara.app.ui.kasir.shell.KasirSidebarSignals
import id.dagara.app.ui.kasir.shell.KasirSyncNotice
import id.dagara.app.ui.kasir.shell.KasirSyncStatus
import id.dagara.app.ui.kasir.shell.kasirSyncNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class KasirPengaturanTest {
    private val kasir = SessionUser(userId = "k-1", name = "Rina", role = "KASIR", isActive = true)
    private val online = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED)

    @Test
    fun `kasir melihat semua halamannya dalam tiga kelompok`() {
        val baris = KasirPengaturanItem.visibleFor(kasir)

        assertEquals(
            listOf(
                "Operasional" to listOf("Pelanggan", "Penawaran (RAB)", "Printer & pemindai"),
                "Akun" to listOf("Profil", "Kunci aplikasi"),
                "Aplikasi" to listOf("Sinkronisasi", "Bantuan & info", "Keluar"),
            ),
            baris.groupBy { it.kelompok.title }.mapValues { (_, isi) -> isi.map { it.title } }.toList(),
        )
    }

    @Test
    fun `tiap baris membuka halamannya dan hanya Keluar yang tidak`() {
        assertEquals(
            listOf(
                AppRoute.Customers, AppRoute.Quotations, AppRoute.CashierSettings, AppRoute.CashierProfile, AppRoute.AppLock,
                AppRoute.CashierSync, AppRoute.Help, null,
            ),
            KasirPengaturanItem.entries.map { it.route },
        )
    }

    @Test
    fun `kasir tidak bisa membuka halaman pengaturan toko`() {
        val milikPemilik = OwnerSettingsItemId.entries.filter {
            it !in setOf(OwnerSettingsItemId.HELP, OwnerSettingsItemId.APP_LOCK, OwnerSettingsItemId.LOGOUT)
        }

        milikPemilik.forEach { baris ->
            val halaman = baris.destination?.adminRouteOrNull("OWNER")
            assertFalse("$baris terbuka untuk kasir", AppRouteAccessPolicy.isAllowed(halaman, kasir))
        }
    }

    @Test
    fun `baris tampil hanya bila halamannya boleh dibuka`() {
        val terbatas = kasir.copy(capabilities = setOf("sales.create", "account"))

        val baris = KasirPengaturanItem.visibleFor(terbatas)

        assertEquals(KasirPengaturanItem.entries.filter { it.route == null || AppRouteAccessPolicy.isAllowed(it.route!!.route, terbatas) }, baris)
        assertEquals(false, KasirPengaturanItem.PENAWARAN in baris)
        assertEquals("Keluar selalu bisa", true, KasirPengaturanItem.KELUAR in baris)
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

    @Test
    fun `belum terkirim dan offline tidak ditandai kuning, gagal tetap merah`() {
        fun nada(sync: KasirSyncStatus) = KasirPengaturanItem.SINKRONISASI
            .status(KasirSidebarSignals(sync = KasirSyncNotice("", sync), unsentCount = 3), userName = "Rina")?.tone

        assertEquals(KasirRowStatus.Tone.PLAIN, nada(KasirSyncStatus.BELUM_TERKIRIM))
        assertEquals(KasirRowStatus.Tone.PLAIN, nada(KasirSyncStatus.OFFLINE))
        assertEquals(KasirRowStatus.Tone.DANGER, nada(KasirSyncStatus.GAGAL))
    }

    private fun status(offline: OfflineStatus, snapshot: SyncMonitoringSnapshot) = kasirSyncNotice(offline, snapshot).status
}
