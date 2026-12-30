package id.dagara.app.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StockAdjustmentNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var nav: NavHostController

    private fun setHost() {
        composeRule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = AppRoute.Dashboard.route) {
                composable(AppRoute.Dashboard.route) { Text("beranda") }
                listOf(
                    AppRoute.StockOpname.route, AppRoute.StockReport.routePattern, AppRoute.ProductStockCard.route,
                    AppRoute.ProductDetail.route, AppRoute.Products.routePattern, AppRoute.PurchaseDetail.route,
                ).forEach { route ->
                    composable(route) { Text("asal") }
                }
                composable(AppRoute.OwnerSyncReviews.route) { entry ->
                    val adjusted by entry.savedStateHandle.getStateFlow(STOCK_ADJUSTED_KEY, false).collectAsState()
                    Text("disesuaikan:$adjusted")
                }
                composable(
                    AppRoute.StockOpnameForm.route,
                    arguments = listOf("productId", "outletId").map { name ->
                        navArgument(name) {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    },
                ) { entry -> Text("form:${entry.arguments?.getString("productId")}@${entry.arguments?.getString("outletId")}") }
            }
        }
    }

    private fun go(route: String) {
        composeRule.runOnIdle { nav.navigate(route) }
        composeRule.waitForIdle()
    }

    private fun finish() {
        composeRule.runOnIdle { nav.finishStockAdjustment() }
        composeRule.waitForIdle()
    }

    /** Detail, Mutasi, tab Opname, dan hasil batal pembelian: produk dan outletnya terbawa, lalu kembali ke sana. */
    @Test
    fun savingReturnsToEveryCaller() {
        setHost()
        listOf(
            AppRoute.StockOpname.route to AppRoute.StockOpname.route,
            AppRoute.StockReport.route to AppRoute.StockReport.routePattern,
            AppRoute.ProductStockCard.createRoute("p1", "o2") to AppRoute.ProductStockCard.route,
            AppRoute.ProductDetail.createRoute("p1") to AppRoute.ProductDetail.route,
            AppRoute.Products.route to AppRoute.Products.routePattern,
            AppRoute.PurchaseDetail.createRoute("n1") to AppRoute.PurchaseDetail.route,
        ).forEach { (caller, pattern) ->
            go(caller)
            go(AppRoute.StockOpnameForm.createRoute("p1", "o2"))
            composeRule.onNodeWithText("form:p1@o2").assertIsDisplayed()
            finish()
            assertEquals(pattern, nav.currentDestination?.route)
            composeRule.onNodeWithText("asal").assertIsDisplayed()
        }
    }

    /** Tombol + di Beranda: hasilnya ditunjukkan di daftar Opname. */
    @Test
    fun dashboardEntryEndsOnTheOpnameList() {
        setHost()
        go(AppRoute.StockOpnameForm.createRoute())
        composeRule.onNodeWithText("form:null@null").assertIsDisplayed()
        finish()
        assertEquals(AppRoute.StockOpname.route, nav.currentDestination?.route)
        composeRule.onNodeWithText("asal").assertIsDisplayed()
        composeRule.runOnIdle { nav.popBackStack() }
        composeRule.onNodeWithText("beranda").assertIsDisplayed()
    }

    @Test
    fun syncReviewIsToldTheStockWasAdjusted() {
        setHost()
        go(AppRoute.OwnerSyncReviews.route)
        composeRule.onNodeWithText("disesuaikan:false").assertIsDisplayed()
        go(AppRoute.StockOpnameForm.createRoute("p1", "o2"))
        finish()
        composeRule.onNodeWithText("disesuaikan:true").assertIsDisplayed()
    }

    @Test
    fun onlyBackofficeRolesMayOpenTheForm() {
        val route = AppRoute.StockOpnameForm.createRoute("p1", "o1")
        assertTrue(AppRouteAccessPolicy.isAllowed(route, "owner"))
        assertFalse(AppRouteAccessPolicy.isAllowed(route, "kasir"))
    }
}
