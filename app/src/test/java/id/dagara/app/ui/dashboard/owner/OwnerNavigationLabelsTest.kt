package id.dagara.app.ui.dashboard.owner

import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerNavigationLabelsTest {

    @Test
    fun `bottom tabs use Produk label while keeping stock destination, icon, and tag`() {
        assertEquals(
            listOf("Beranda", "Transaksi", "Keuangan", "Produk"),
            ownerNavEntries.map { it.label },
        )
        val produk = ownerNavEntries.last()
        assertEquals(DashboardNavDestination.STOK, produk.destination)
        assertEquals(OwnerIcons.Box, produk.icon)
        assertEquals("nav-STOCK", produk.backofficeTag)
    }
}
