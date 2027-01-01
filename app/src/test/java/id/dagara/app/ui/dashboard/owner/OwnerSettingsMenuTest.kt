package id.dagara.app.ui.dashboard.owner

import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.navigation.adminRouteOrNull
import id.dagara.app.ui.settings.SettingsRowValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerSettingsMenuTest {
    private fun sections(capabilities: Set<String>) =
        buildOwnerSettingsSections(sampleOwnerSettingsUiState().copy(capabilities = capabilities))

    @Test
    fun ownerMenuFollowsTheApprovedOrder() {
        val menu = sections(ServerCapability.OWNER_DEFAULT_SET).associate { section -> section.title to section.items.map { it.title } }

        assertEquals(
            linkedMapOf(
                "Toko" to listOf("Identitas toko", "Jam buka toko"),
                "Pembayaran" to listOf("Cara bayar", "Diskon kasir", "Pembulatan tunai", "Pajak"),
                "Struk & printer" to listOf("Tampilan struk", "Faktur & surat jalan", "Printer & pemindai"),
                "Karyawan" to listOf("Daftar karyawan", "HP kasir", "Riwayat aktivitas"),
                "Akun" to listOf("Profil", "Kunci aplikasi"),
                "Aplikasi" to listOf("Sinkronisasi", "Impor & ekspor data", "Bantuan & info", "Keluar"),
            ).toList(),
            menu.toList(),
        )
    }

    @Test
    fun everyRowOpensItsOwnPageAndOnlyKeluarOpensNone() {
        val routes = sections(ServerCapability.OWNER_DEFAULT_SET).flatMap { it.items }
            .associate { it.title to it.id.destination?.adminRouteOrNull("OWNER") }

        assertEquals(
            mapOf(
                "Jam buka toko" to AppRoute.AdminBusinessHours,
                "Cara bayar" to AppRoute.AdminPaymentSettings,
                "Diskon kasir" to AppRoute.AdminCashierDiscount,
                "Pembulatan tunai" to AppRoute.AdminCashRounding,
                "Pajak" to AppRoute.AdminTaxSettings,
                "Tampilan struk" to AppRoute.AdminReceiptSettings,
                "Faktur & surat jalan" to AppRoute.AdminDocumentSettings,
                "Printer & pemindai" to AppRoute.AdminDeviceSettings,
                "HP kasir" to AppRoute.AdminCashierDevices,
                "Profil" to AppRoute.AdminProfile,
                "Identitas toko" to AppRoute.AdminStoreSettings,
                "Daftar karyawan" to AppRoute.UserManagement,
                "Riwayat aktivitas" to AppRoute.OperationalAudit,
                "Kunci aplikasi" to AppRoute.AppLock,
                "Sinkronisasi" to AppRoute.SyncCenter,
                "Impor & ekspor data" to AppRoute.AdminDataTransfer,
                "Bantuan & info" to AppRoute.Help,
                "Keluar" to null,
            ).mapValues { it.value?.route },
            routes,
        )
    }

    @Test
    fun everyVisibleRowOpensAPageThatTheSamePermissionsAllow() {
        val all = ServerCapability.OWNER_DEFAULT_SET
        // Server bisa mencabut satu izin; baris yang tersisa tidak boleh menuju halaman yang ditolak.
        (listOf(all) + all.map { all - it }).forEach { capabilities ->
            sections(capabilities).flatMap { it.items }.mapNotNull { it.id.destination }.forEach { destination ->
                val route = destination.adminRouteOrNull("OWNER")
                assertTrue("$destination tidak punya halaman", route != null)
                assertTrue(
                    "$destination tampil padahal halamannya ditolak tanpa ${all - capabilities}",
                    AppRouteAccessPolicy.isAllowed(route, capabilities),
                )
            }
        }
    }

    @Test
    fun cashierPermissionsNeverShowStoreOrEmployeeSettings() {
        val rows = sections(ServerCapability.KASIR_DEFAULT_SET).flatMap { it.items }.map { it.title }

        listOf("Identitas toko", "Jam buka toko", "Pajak", "Daftar karyawan", "HP kasir").forEach { assertFalse(it, it in rows) }
        assertTrue(sections(emptySet()).isEmpty())
    }

    @Test
    fun removedTermsAreGone() {
        val text = sections(ServerCapability.OWNER_DEFAULT_SET).flatMap { it.items }.joinToString { "${it.title} ${it.subtitle}" }

        listOf("TTL", "Entitas", "Spooler", "Device", "Server Dev", "Pelanggan &", "Sesi login", "Keluar semua", "Pengiriman data", "Pengguna & akses").forEach { assertFalse(it, text.contains(it)) }
    }

    @Test
    fun everyRowShowsItsCurrentValue() {
        val rows = buildOwnerSettingsSections(sampleOwnerSettingsUiState().copy(unsentCount = 3)).flatMap { it.items }
            .associate { it.title to it.value?.text }

        assertEquals("Toko Bahan Maju", rows["Identitas toko"])
        assertEquals("08.00–21.00", rows["Jam buka toko"])
        assertEquals("QRIS, 2 rekening", rows["Cara bayar"])
        assertEquals("Maks. 10%", rows["Diskon kasir"])
        assertEquals("Ke Rp 500", rows["Pembulatan tunai"])
        assertEquals("PPN 11%", rows["Pajak"])
        assertEquals("Dengan logo", rows["Tampilan struk"])
        assertEquals("Sudah diatur", rows["Faktur & surat jalan"])
        assertEquals("Belum diatur", rows["Printer & pemindai"])
        assertEquals("4 orang", rows["Daftar karyawan"])
        assertEquals("2 HP", rows["HP kasir"])
        assertEquals("Hendra Wijaya", rows["Profil"])
        assertEquals("5 menit, sidik jari", rows["Kunci aplikasi"])
        assertEquals("3 belum terkirim", rows["Sinkronisasi"])
        assertEquals(setOf("Riwayat aktivitas", "Impor & ekspor data", "Keluar"), rows.filterValues { it == null }.keys)
    }

    @Test
    fun onlyThingsThatNeedSettingUpOrADecisionAreMarked() {
        fun warnings(state: OwnerSettingsUiState) = buildOwnerSettingsSections(state).flatMap { it.items }
            .filter { it.value?.tone == SettingsRowValue.Tone.WARNING }.map { it.title }
        val sample = sampleOwnerSettingsUiState()

        assertEquals(listOf("Printer & pemindai"), warnings(sample.copy(unsentCount = 3)))
        assertEquals(listOf("Printer & pemindai", "Sinkronisasi"), warnings(sample.copy(unsentCount = 3, failedCount = 1)))
    }

    @Test
    fun reviewsComeFirstAndTheUnsentCountStaysVisible() {
        val state = sampleOwnerSettingsUiState().let { it.copy(unsentCount = 3, values = it.values.copy(reviewCount = 2)) }
        val row = buildOwnerSettingsSections(state).flatMap { it.items }.single { it.id == OwnerSettingsItemId.SYNC }

        assertEquals("2 perlu ditinjau", row.value?.text)
        assertEquals("3 data HP ini belum terkirim", row.subtitle)
    }

    @Test
    fun unknownValuesShowOnlyTheExplanation() {
        val rows = buildOwnerSettingsSections(OwnerSettingsUiState()).flatMap { it.items }.filter { it.value != null }.map { it.title }

        assertEquals(listOf("Profil", "Sinkronisasi", "Bantuan & info"), rows)
    }
}
