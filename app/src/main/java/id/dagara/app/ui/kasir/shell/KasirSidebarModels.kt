package id.dagara.app.ui.kasir.shell

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.statussinkron.isOfflineForStrip

/** Menu di sidebar kasir, urut dari atas. */
internal enum class KasirMenu(val label: String) {
    KASIR("Kasir"),
    NOTIFIKASI("Notifikasi"),
    LAPORAN("Laporan"),
    PENGATURAN("Pengaturan"),
    KAS_SHIFT("Kas shift"),
    KUNCI_LAYAR("Kunci layar"),
}

/** Halaman yang bisa dibuka dari kerangka kasir. */
internal enum class KasirTujuan {
    KASIR,
    NOTIFIKASI,
    KALKULATOR,
    LAPORAN,
    RIWAYAT,

    /** Riwayat penjualan yang langsung disaring ke shift ini. */
    RIWAYAT_SHIFT,
    PIUTANG,
    PENGATURAN,
    KAS_SHIFT,
    PROFIL,
    PRINTER,
    SINKRON,
    PENAWARAN,
}

/** Pembuka halaman kasir; `null` di luar aplikasi yang berjalan (pratinjau dan test layar). */
internal val LocalKasirNavigator = staticCompositionLocalOf<((KasirTujuan) -> Unit)?> { null }

/** Keadaan yang ditandai di sidebar. Nilai `null` = belum diketahui, jadi tidak ditandai. */
@Immutable
internal data class KasirSidebarSignals(
    val outletName: String? = null,
    val isPrinterConfigured: Boolean? = null,
    /** Printer yang sudah diatur gagal saat terakhir dipakai. */
    val isPrinterFailing: Boolean = false,
    /** Pengaturan printer dan kunci di HP ini, untuk nilai di baris Pengaturan. */
    val device: DevicePreferences? = null,
    val isShiftOpen: Boolean? = null,
    /** Ada barang yang stoknya habis atau di bawah minimum, menurut data di HP. */
    val hasLowStock: Boolean = false,
    val unsentCount: Int = 0,
    /** Data kasir lain di HP ini yang belum terkirim. */
    val otherUsersUnsentCount: Int = 0,
    val sync: KasirSyncNotice = KasirSyncNotice(),
)

internal val LocalKasirSidebarSignals = staticCompositionLocalOf { KasirSidebarSignals() }

/** Status sinkron HP ini untuk baris Pengiriman data di Pengaturan. */
@Immutable
internal data class KasirSyncNotice(
    val message: String = "",
    val status: KasirSyncStatus = KasirSyncStatus.TERKIRIM,
)

internal enum class KasirSyncStatus { TERKIRIM, BELUM_TERKIRIM, MENGIRIM, OFFLINE, GAGAL }

@Immutable
internal data class KasirSidebarItem(
    val menu: KasirMenu,
    val hasDot: Boolean = false,
    val badgeCount: Int = 0,
)

/** Kelompok menu yang boleh dilihat kasir; antarkelompok dipisah garis. Kelompok kosong tidak ikut. */
internal fun buildKasirSidebar(
    capabilities: Set<String>,
    signals: KasirSidebarSignals,
): List<List<KasirSidebarItem>> {
    fun can(capability: AppCapability) = AppAccessPolicy.can(capabilities, capability)
    return listOf(
        listOfNotNull(
            KasirSidebarItem(KasirMenu.KASIR).takeIf { can(AppCapability.POS) },
            KasirSidebarItem(KasirMenu.NOTIFIKASI, hasDot = signals.hasLowStock).takeIf { can(AppCapability.POS) },
        ),
        listOfNotNull(
            KasirSidebarItem(KasirMenu.LAPORAN).takeIf { canOpenKasirReports(capabilities) },
            KasirSidebarItem(
                menu = KasirMenu.PENGATURAN,
                hasDot = (signals.isPrinterConfigured == false || signals.isPrinterFailing) && can(AppCapability.DEVICE_SETTINGS),
                badgeCount = signals.unsentCount,
            ).takeIf { can(AppCapability.ACCOUNT) },
        ),
        listOfNotNull(
            KasirSidebarItem(KasirMenu.KAS_SHIFT, hasDot = signals.isShiftOpen == false)
                .takeIf { can(AppCapability.CASHIER_SHIFT) },
            KasirSidebarItem(KasirMenu.KUNCI_LAYAR),
        ),
    ).filter { it.isNotEmpty() }
}

internal fun canOpenKasirReports(capabilities: Set<String>): Boolean =
    AppAccessPolicy.can(capabilities, AppCapability.OWN_TRANSACTIONS) ||
        AppAccessPolicy.can(capabilities, AppCapability.RECEIVABLES)

/** Titik kuning di tombol menu HP: ada tanda di salah satu menu. */
internal fun List<List<KasirSidebarItem>>.hasAnyMark(): Boolean =
    any { group -> group.any { it.hasDot || it.badgeCount > 0 } }

/** Baris kecil di bawah nama toko, mis. "Pusat · Kasir 04". */
internal fun kasirStoreCaption(outletName: String?, terminalLabel: String?): String =
    listOfNotNull(outletName, terminalLabel)
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .joinToString(" · ")
        .ifEmpty { "Kasir" }

internal fun kasirSyncNotice(offlineStatus: OfflineStatus, snapshot: SyncMonitoringSnapshot): KasirSyncNotice {
    val isSynced = isKasirSynced(offlineStatus, snapshot)
    return KasirSyncNotice(
        message = syncSubtitle(offlineStatus, snapshot, isSynced),
        status = kasirSyncStatus(offlineStatus, snapshot),
    )
}

internal fun kasirSyncStatus(offlineStatus: OfflineStatus, snapshot: SyncMonitoringSnapshot): KasirSyncStatus = when {
    snapshot.totalSyncing > 0 -> KasirSyncStatus.MENGIRIM
    offlineStatus.failedSyncCount > 0 || snapshot.totalFailed > 0 || snapshot.totalConflict > 0 -> KasirSyncStatus.GAGAL
    offlineStatus.isOfflineForStrip() -> KasirSyncStatus.OFFLINE
    offlineStatus.totalSyncBadgeCount > 0 || snapshot.totalPending > 0 -> KasirSyncStatus.BELUM_TERKIRIM
    else -> KasirSyncStatus.TERKIRIM
}

internal fun isKasirSynced(offlineStatus: OfflineStatus, snapshot: SyncMonitoringSnapshot): Boolean =
    offlineStatus.isInternetOnline &&
        offlineStatus.backendStatus != BackendStatus.UNREACHABLE &&
        offlineStatus.failedSyncCount == 0 &&
        snapshot.totalFailed == 0 &&
        snapshot.totalConflict == 0

private fun syncSubtitle(
    offlineStatus: OfflineStatus,
    syncSnapshot: SyncMonitoringSnapshot,
    synced: Boolean,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (syncSnapshot.totalSyncing > 0) {
        return "Sedang mengirim data…"
    }
    val failed = maxOf(syncSnapshot.totalFailed, offlineStatus.failedSyncCount)
    if (failed > 0) {
        return "$failed data gagal terkirim"
    }
    val pending = maxOf(syncSnapshot.totalPending, offlineStatus.pendingSyncCount)
    if (pending > 0) {
        return "Belum terkirim ($pending)"
    }
    val latestSyncedAt = syncSnapshot.queueItems
        .asSequence()
        .filter { it.syncStatus == SyncStatus.SYNCED }
        .maxOfOrNull { it.updatedAt }
    if (latestSyncedAt != null && latestSyncedAt > 0L) {
        val elapsedMinutes = ((nowMillis - latestSyncedAt) / 60_000L).coerceAtLeast(0L)
        return when {
            elapsedMinutes < 1L -> "Terakhir baru saja"
            elapsedMinutes < 60L -> "Terakhir $elapsedMinutes menit lalu"
            elapsedMinutes < 24L * 60L -> "Terakhir ${elapsedMinutes / 60L} jam lalu"
            else -> "Terakhir ${elapsedMinutes / (24L * 60L)} hari lalu"
        }
    }
    return when {
        synced -> "Semua data terkirim"
        !offlineStatus.isInternetOnline -> "Menunggu internet"
        else -> "Pengiriman data aktif"
    }
}
