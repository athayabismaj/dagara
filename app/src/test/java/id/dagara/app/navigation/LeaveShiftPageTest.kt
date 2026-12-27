package id.dagara.app.navigation

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LeaveShiftPageTest {
    @get:Rule val composeRule = createComposeRule()
    private lateinit var nav: NavHostController

    private fun routeAfterLeavingShiftFrom(vararg pages: String): String? {
        composeRule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = AppRoute.CashierPos.route) {
                listOf(AppRoute.CashierPos.route, AppRoute.Receivables.route, AppRoute.ReceivablePaymentForm.route, AppRoute.CashierCashSession.route)
                    .forEach { composable(it) { } }
            }
        }
        composeRule.runOnIdle { pages.forEach { nav.navigate(it) }; nav.navigate(AppRoute.CashierCashSession.route) }
        composeRule.runOnIdle { nav.leaveShiftPage() }
        return composeRule.runOnIdle { nav.currentDestination?.route }
    }

    @Test fun `dari Bayar piutang kembali ke isiannya`() =
        assertEquals(AppRoute.ReceivablePaymentForm.route, routeAfterLeavingShiftFrom(AppRoute.ReceivablePaymentForm.createRoute("cust-1")))

    @Test fun `selain itu kembali ke Kasir`() = assertEquals(AppRoute.CashierPos.route, routeAfterLeavingShiftFrom())
}
