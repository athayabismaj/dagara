package id.dagara.app.ui.kasir.shell

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KasirShellTest {
    @get:Rule
    val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val visited = mutableListOf<KasirTujuan>()
    private var logouts = 0

    private fun show(signals: KasirSidebarSignals = KasirSidebarSignals()) = rule.setContent {
        DagaraTheme {
            val drawer = rememberKasirDrawerState()
            CompositionLocalProvider(LocalKasirNavigator provides { visited += it }) {
                KasirShell(
                    userName = "Andi",
                    role = "KASIR",
                    activeMenu = KasirMenu.KASIR,
                    lockKey = "uji",
                    onLogout = { logouts++ },
                    drawer = drawer,
                    signals = signals,
                ) {
                    Text("isi", Modifier.fillMaxSize().clickable { drawer.open() }.testTag("isi"))
                }
            }
        }
    }

    private fun openMenu(menu: KasirMenu) {
        rule.onNodeWithTag("isi").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("kasir-sidebar-${menu.name}").performClick()
        rule.waitForIdle()
    }

    @Test
    fun phoneDrawer_opensEveryPageAndClosesItself() {
        show()
        rule.onNodeWithTag("kasir-sidebar-drawer").assertDoesNotExist()
        listOf(KasirMenu.LAPORAN, KasirMenu.PENGATURAN, KasirMenu.KAS_SHIFT, KasirMenu.KASIR).forEach(::openMenu)
        assertEquals(listOf(KasirTujuan.LAPORAN, KasirTujuan.PENGATURAN, KasirTujuan.KAS_SHIFT, KasirTujuan.KASIR), visited)
        rule.onNodeWithTag("kasir-sidebar-drawer").assertDoesNotExist()
    }

    @Test
    fun systemBack_closesTheDrawerFirst() {
        show()
        rule.onNodeWithTag("isi").performClick()
        rule.waitForIdle()
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("kasir-sidebar-drawer").assertDoesNotExist()
        assertFalse(rule.activity.isFinishing)
    }

    @Test
    fun notification_showsUnsyncedDataAndLeadsToSync() {
        show(KasirSidebarSignals(sync = KasirSyncNotice(needsAttention = true, message = "2 data gagal terkirim")))
        openMenu(KasirMenu.NOTIFIKASI)
        rule.onNodeWithText("2 data gagal terkirim").assertIsDisplayed()
        rule.onNodeWithText("Lihat").performClick()
        rule.waitForIdle()
        assertEquals(listOf(KasirTujuan.SINKRON), visited)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun landscapeTablet_showsTheWholeSidebarBesideTheContent() {
        show()
        rule.onNodeWithTag("kasir-sidebar-full").assertIsDisplayed()
        rule.onNodeWithTag("kasir-sidebar-LAPORAN").performClick()
        assertEquals(listOf(KasirTujuan.LAPORAN), visited)
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun portraitTablet_showsTheRail() {
        show()
        rule.onNodeWithTag("kasir-sidebar-rail").assertIsDisplayed()
        rule.onNodeWithTag("kasir-sidebar-KAS_SHIFT").performClick()
        assertEquals(listOf(KasirTujuan.KAS_SHIFT), visited)
    }

    @Test
    fun reportsPage_leadsToHistoryAndReceivables() {
        val opened = mutableListOf<String>()
        rule.setContent {
            DagaraTheme {
                KasirLaporanScreen(true, true, { opened += "kembali" }, { opened += "riwayat" }, { opened += "piutang" })
            }
        }
        listOf("kasir-laporan-riwayat", "kasir-laporan-piutang", "kasir-page-back").forEach { rule.onNodeWithTag(it).performClick() }
        assertEquals(listOf("riwayat", "piutang", "kembali"), opened)
    }

    // ---------- Isi menu ----------

    private fun menus(capabilities: Set<String>, signals: KasirSidebarSignals = KasirSidebarSignals()) =
        buildKasirSidebar(capabilities, signals).flatten()

    @Test
    fun defaultCashier_seesAllSixMenusUnmarked() {
        val items = menus(ServerCapability.KASIR_DEFAULT_SET)
        assertEquals(KasirMenu.entries.toList(), items.map { it.menu })
        assertTrue("keadaan yang belum diketahui tidak ditandai", items.none { it.hasDot || it.badgeCount > 0 })
    }

    @Test
    fun menusFollowThePermissionsFromTheServer() {
        val shown = menus(emptySet()).map { it.menu }
        assertFalse(KasirMenu.KASIR in shown || KasirMenu.LAPORAN in shown || KasirMenu.KAS_SHIFT in shown)
        assertTrue("layar selalu bisa dikunci", KasirMenu.KUNCI_LAYAR in shown)
    }

    @Test
    fun printerThatFailedLastTimeIsMarkedOnSettings() {
        fun mark(isFailing: Boolean) = menus(
            ServerCapability.KASIR_DEFAULT_SET,
            KasirSidebarSignals(isPrinterConfigured = true, isPrinterFailing = isFailing),
        ).first { it.menu == KasirMenu.PENGATURAN }.hasDot
        assertTrue(mark(isFailing = true))
        assertFalse(mark(isFailing = false))
    }

    @Test
    fun marks_pointToTheMenuThatSolvesThem() {
        val items = menus(
            ServerCapability.KASIR_DEFAULT_SET,
            KasirSidebarSignals(isPrinterConfigured = false, isShiftOpen = false, unsentCount = 3, sync = KasirSyncNotice(needsAttention = true)),
        ).associateBy { it.menu }
        assertTrue(items.getValue(KasirMenu.NOTIFIKASI).hasDot)
        assertTrue(items.getValue(KasirMenu.KAS_SHIFT).hasDot)
        assertTrue(items.getValue(KasirMenu.PENGATURAN).hasDot)
        assertEquals(3, items.getValue(KasirMenu.PENGATURAN).badgeCount)
        assertFalse(items.getValue(KasirMenu.KASIR).hasDot)
    }

    @Test
    fun storeCaption_skipsMissingAndRepeatedParts() {
        assertEquals("Pusat · Kasir 04", kasirStoreCaption("Pusat", "Kasir 04"))
        assertEquals("Kasir 04", kasirStoreCaption(null, " Kasir 04 "))
        assertEquals("Kasir", kasirStoreCaption("", null))
    }
}
