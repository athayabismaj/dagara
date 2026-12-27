package id.dagara.app.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.ui.kasir.jual.rememberExitGuard
import id.dagara.app.ui.kasir.shell.KasirTujuan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tombol kembali HP dan umur keranjang di antara halaman kasir. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KasirNavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    class CartHolder : ViewModel()

    private lateinit var nav: NavHostController
    private val holders = mutableSetOf<CartHolder>()
    private var isExitArmed = false

    private fun openApp(hasCart: Boolean = true) {
        rule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = AppRoute.CashierPos.route) {
                composable(
                    AppRoute.CashierTransactionHistory.routePattern,
                    arguments = listOf(navArgument(AppRoute.CashierTransactionHistory.SHIFT_ARG) { defaultValue = "" }),
                ) { entry ->
                    val shift = entry.arguments?.getString(AppRoute.CashierTransactionHistory.SHIFT_ARG)
                    Text(if (shift == AppRoute.CashierTransactionHistory.THIS_SHIFT) KasirTujuan.RIWAYAT_SHIFT.name else KasirTujuan.RIWAYAT.name)
                }
                (KasirTujuan.entries - KasirTujuan.RIWAYAT - KasirTujuan.RIWAYAT_SHIFT).forEach { tujuan ->
                    composable(tujuan.route) {
                        if (tujuan == KasirTujuan.KASIR) {
                            holders += viewModel<CartHolder>()
                            isExitArmed = rememberExitGuard(hasCart)
                        }
                        Text(tujuan.name)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun open(tujuan: KasirTujuan) {
        rule.runOnIdle { nav.openKasirPage(tujuan) }
        rule.waitForIdle()
        rule.onNodeWithText(tujuan.name).assertIsDisplayed()
    }

    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private val current get() = nav.currentBackStackEntry?.destination?.route

    @Test
    fun backFromAnySidebarPage_returnsToKasirWithTheSameCart() {
        openApp()
        listOf(KasirTujuan.LAPORAN, KasirTujuan.PENGATURAN, KasirTujuan.KAS_SHIFT).forEach { open(it) }
        back()
        assertEquals(KasirTujuan.KASIR.route, current)
        assertEquals("keranjang hidup di entri Kasir yang sama", 1, holders.size)
    }

    @Test
    fun deeperPages_returnToWhereTheyWereOpened() {
        openApp()
        open(KasirTujuan.LAPORAN)
        open(KasirTujuan.RIWAYAT)
        back()
        assertEquals(KasirTujuan.LAPORAN.route, current)
        back()
        assertEquals(KasirTujuan.KASIR.route, current)

        // Menu Kasir dari halaman yang dalam langsung pulang, tanpa membuat keranjang baru.
        open(KasirTujuan.LAPORAN)
        open(KasirTujuan.PIUTANG)
        open(KasirTujuan.KASIR)
        assertEquals(1, holders.size)
    }

    @Test
    fun shiftHistory_opensFilteredAndReturnsToTheShiftPage() {
        openApp()
        open(KasirTujuan.KAS_SHIFT)
        open(KasirTujuan.RIWAYAT_SHIFT)
        back()
        assertEquals(KasirTujuan.KAS_SHIFT.route, current)
        assertEquals(AppCapability.OWN_TRANSACTIONS, AppRouteAccessPolicy.requiredCapability(AppRoute.CashierTransactionHistory.routePattern))
    }

    @Test
    fun openingTheSamePageTwice_doesNotStackIt() {
        openApp()
        open(KasirTujuan.PRINTER)
        open(KasirTujuan.PRINTER)
        back()
        assertEquals(KasirTujuan.KASIR.route, current)
    }

    @Test
    fun backOnKasirWithACart_warnsBeforeLeaving() {
        openApp()
        back()
        assertTrue(isExitArmed)
        assertFalse(rule.activity.isFinishing)
        back()
        assertTrue(rule.activity.isFinishing)
    }

    @Test
    fun exitWarning_expires() {
        openApp()
        back()
        rule.mainClock.advanceTimeBy(2_100)
        rule.waitForIdle()
        assertFalse(isExitArmed)
        back()
        assertFalse("peringatan lama tidak berlaku lagi", rule.activity.isFinishing)
    }

    @Test
    fun backOnKasirWithoutACart_leavesAtOnce() {
        openApp(hasCart = false)
        back()
        assertTrue(rule.activity.isFinishing)
    }

    @Test
    fun openShift_countsOnlyTheCashiersOwnOpenSession() {
        fun session(cashier: String, status: String = "OPEN", deleted: Long? = null) =
            LocalCashSessionEntity(clientGeneratedId = "s", cashierUserId = cashier, status = status, deletedAt = deleted)
        assertTrue(hasOpenShift(listOf(session("k1")), "k1"))
        assertFalse(hasOpenShift(listOf(session("k2"), session("k1", "CLOSED"), session("k1", deleted = 1L)), "k1"))
    }

    @Test
    fun reports_needOneOfItsTwoPermissions() {
        assertTrue(id.dagara.app.ui.kasir.shell.canOpenKasirReports(ServerCapability.KASIR_DEFAULT_SET))
        assertFalse(id.dagara.app.ui.kasir.shell.canOpenKasirReports(emptySet()))
    }
}
