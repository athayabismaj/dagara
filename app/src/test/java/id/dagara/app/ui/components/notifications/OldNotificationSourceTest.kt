package id.dagara.app.ui.components.notifications

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pemberitahuan hanya lewat pop up notif (`NotifCenter`), kotak menetap (`FailureBox`, `WarningBox`, `InlineAlert`), atau
 * tulisan tombol. Toast, snackbar, dan notifikasi akar lama tidak boleh muncul lagi.
 */
class OldNotificationSourceTest {
    @Test
    fun `tidak ada toast, snackbar, atau notifikasi lama`() {
        val sumber = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val lama = Regex(
            """android\.widget\.Toast\b|\bSnackbar(Host|HostState)?\b|\b(AppSnackbar|AppNotifier|ToastHost|ToastCard|""" +
                """TopFloatingCapsule|StatusBannerHost|KeuanganToast|ProfileToastBanner|ProdukToast|OwnerDockedInlineAlert|""" +
                """SupplierMessage)\b""",
        )
        val pelanggar = sumber.walkTopDown()
            .filter { it.extension == "kt" }
            .flatMap { berkas -> berkas.readLines().filter { lama.containsMatchIn(it) }.map { "${berkas.name}: ${it.trim()}" } }
            .toList()
        assertEquals(emptyList<String>(), pelanggar)
    }
}
