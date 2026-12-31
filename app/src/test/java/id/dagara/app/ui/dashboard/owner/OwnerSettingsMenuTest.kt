package id.dagara.app.ui.dashboard.owner

import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.navigation.adminRouteOrNull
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
                "Penjualan" to listOf("Cara bayar", "Diskon kasir", "Pembulatan tunai", "Pajak"),
                "Struk & printer" to listOf("Tampilan struk", "Faktur & surat jalan", "Printer & pemindai"),
                "Karyawan" to listOf("Pengguna & akses", "HP kasir", "Riwayat aktivitas"),
                "Akun & keamanan" to listOf("Profil", "Kunci aplikasi"),
                "Data & bantuan" to listOf("Pengiriman data", "Impor & ekspor data", "Bantuan"),
            ).toList(),
            menu.toList(),
        )
    }

    @Test
    fun everyVisibleRowOpensAPageThatTheSamePermissionsAllow() {
        val all = ServerCapability.OWNER_DEFAULT_SET
        // Server bisa mencabut satu izin; baris yang tersisa tidak boleh menuju halaman yang ditolak.
        (listOf(all) + all.map { all - it }).forEach { capabilities ->
            sections(capabilities).flatMap { it.items }.map { it.id.destination }.forEach { destination ->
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
        val titles = sections(ServerCapability.KASIR_DEFAULT_SET).map { it.title }

        assertFalse(titles.contains("Toko"))
        assertTrue(sections(emptySet()).isEmpty())
    }

    @Test
    fun removedTermsAreGone() {
        val text = sections(ServerCapability.OWNER_DEFAULT_SET).flatMap { it.items }.joinToString { "${it.title} ${it.subtitle}" }

        listOf("TTL", "Entitas", "Spooler", "Device", "Server Dev", "Pelanggan &", "Sesi login", "Keluar semua").forEach { assertFalse(it, text.contains(it)) }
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
        assertEquals("4 orang", rows["Pengguna & akses"])
        assertEquals("2 HP", rows["HP kasir"])
        assertEquals("Hendra Wijaya", rows["Profil"])
        assertEquals("5 menit, sidik jari", rows["Kunci aplikasi"])
        assertEquals("3 belum terkirim", rows["Pengiriman data"])
        assertEquals(setOf("Riwayat aktivitas", "Impor & ekspor data"), rows.filterValues { it == null }.keys)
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

        assertEquals(listOf("Profil", "Pengiriman data", "Bantuan"), rows)
    }
}
