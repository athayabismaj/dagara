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
                "Toko" to listOf(
                    "Identitas toko", "Pajak", "Pembayaran", "Tampilan struk", "Faktur & surat jalan", "Diskon kasir",
                    "Pembulatan tunai", "Jam buka toko",
                ),
                "Karyawan & perangkat" to listOf("Pengguna & akses", "Perangkat kasir", "Printer & pemindai", "Riwayat aktivitas"),
                "Data" to listOf("Pengiriman data", "Perlu ditinjau", "Impor data", "Ekspor data"),
                "Akun" to listOf("Profil", "Kunci aplikasi", "Sesi login aktif"),
                "Bantuan" to listOf("Bantuan & dukungan", "Panduan memulai", "Tentang Dagara"),
                "Tindakan berbahaya" to listOf("Keluar semua perangkat"),
            ).toList(),
            menu.toList(),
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
        val titles = sections(ServerCapability.KASIR_DEFAULT_SET).map { it.title }

        assertFalse(titles.contains("Toko"))
        assertFalse(titles.contains("Tindakan berbahaya"))
        assertTrue(sections(emptySet()).isEmpty())
    }

    @Test
    fun removedTermsAreGone() {
        val text = sections(ServerCapability.OWNER_DEFAULT_SET).flatMap { it.items }.joinToString { "${it.title} ${it.subtitle}" }

        listOf("TTL", "Entitas", "Spooler", "Device", "Server Dev", "Pelanggan &").forEach { assertFalse(it, text.contains(it)) }
    }
}
