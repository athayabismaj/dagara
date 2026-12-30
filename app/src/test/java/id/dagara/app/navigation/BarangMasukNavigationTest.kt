package id.dagara.app.navigation

import android.app.Application
import androidx.compose.material3.Text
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
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukEntry
import id.dagara.app.ui.transaksi.barangmasuk.BarangMasukForm
import id.dagara.app.ui.transaksi.barangmasuk.FormSource
import id.dagara.app.ui.transaksi.barangmasuk.RecordMode
import id.dagara.app.ui.transaksi.barangmasuk.SavedPurchase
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
class BarangMasukNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var nav: NavHostController

    private fun setHost() {
        composeRule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = AppRoute.Dashboard.route) {
                val shown = listOf(AppRoute.Dashboard.route, AppRoute.BackofficeTransactions.route, AppRoute.ProductDetail.route, AppRoute.PurchaseDetail.route)
                shown.forEach { route ->
                    composable(route) { entry ->
                        val message by entry.savedProductMessage()
                        val id = entry.arguments?.let { it.getString("purchaseId") ?: it.getString("productId") }
                        Text("${route.substringBefore("/{")}:$id:${message ?: "-"}")
                    }
                }
                composable(
                    AppRoute.IncomingGoodsForm.route,
                    arguments = listOf("productId", "notaLama", "mode").map { name ->
                        navArgument(name) {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    },
                ) { Text("form") }
                composable(AppRoute.AddProductForPurchase.route) { Text("tambah") }
            }
        }
    }

    private fun go(vararg routes: String) = routes.forEach { route ->
        composeRule.runOnIdle { nav.navigate(route) }
        composeRule.waitForIdle()
    }

    private fun finish(mode: RecordMode? = null) {
        val source = mode?.let { FormSource("lama", "PO-1", "PT", it, BarangMasukForm("2026-12-24"), "") }
        composeRule.runOnIdle { nav.finishBarangMasuk(SavedPurchase("baru", "PO-2", source)) }
        composeRule.waitForIdle()
    }

    // Pop up "Barang masuk tersimpan" dikirim form; navigasi tidak menitipkan pesan lagi.
    private val message = "-"

    @Test
    fun `dari Transaksi kembali`() {
        setHost()
        go(AppRoute.BackofficeTransactions.route, AppRoute.IncomingGoodsForm.createRoute())
        finish()
        composeRule.onNodeWithText("${AppRoute.BackofficeTransactions.route}:null:$message").assertIsDisplayed()
    }

    @Test
    fun `dari Detail produk kembali ke produk yang sama`() {
        setHost()
        go(AppRoute.ProductDetail.createRoute("p-77"), AppRoute.IncomingGoodsForm.createRoute("p-77"))
        assertEquals(BarangMasukEntry(productId = "p-77"), nav.currentBackStackEntry!!.barangMasukEntry())
        finish()
        composeRule.onNodeWithText("admin/products/detail:p-77:$message").assertIsDisplayed()
    }

    @Test
    fun `dari Beranda membuka nota baru dan kembali tidak menuju form`() {
        setHost()
        go(AppRoute.IncomingGoodsForm.createRoute())
        finish()
        composeRule.onNodeWithText("admin/purchases/detail:baru:$message").assertIsDisplayed()
        composeRule.runOnIdle { nav.popBackStack() }
        composeRule.runOnIdle { assertEquals(AppRoute.Dashboard.route, nav.currentDestination?.route) }
    }

    @Test
    fun `catat yang benar dulu kembali ke nota yang salah`() {
        setHost()
        go(AppRoute.PurchaseDetail.createRoute("lama"))
        composeRule.runOnIdle { nav.detailNotaCorrection("lama").onRecordCorrect() }
        composeRule.runOnIdle {
            assertEquals(
                BarangMasukEntry(sourcePurchaseId = "lama", mode = RecordMode.CORRECT),
                nav.currentBackStackEntry!!.barangMasukEntry(),
            )
        }
        finish(RecordMode.CORRECT)
        composeRule.onNodeWithText("admin/purchases/detail:lama:$message").assertIsDisplayed()
    }

    @Test
    fun `kiriman yang dipastikan dari form kosong tetap membuka nota yang salah`() {
        setHost()
        go(AppRoute.BackofficeTransactions.route, AppRoute.IncomingGoodsForm.createRoute())
        finish(RecordMode.CORRECT)
        composeRule.onNodeWithText("admin/purchases/detail:lama:$message").assertIsDisplayed()
    }

    @Test
    fun `catat ulang membuka nota baru`() {
        setHost()
        go(AppRoute.PurchaseDetail.createRoute("lama"))
        composeRule.runOnIdle { nav.detailNotaCorrection("lama").onRecordAgain() }
        finish(RecordMode.AGAIN)
        composeRule.onNodeWithText("admin/purchases/detail:baru:$message").assertIsDisplayed()
    }

    @Test
    fun `produk baru kembali ke form yang sama`() {
        setHost()
        go(AppRoute.IncomingGoodsForm.createRoute())
        val form = composeRule.runOnIdle { nav.currentBackStackEntry!!.id }
        go(AppRoute.AddProductForPurchase.route)
        composeRule.runOnIdle { nav.returnCreatedProduct("p-baru") }
        composeRule.runOnIdle {
            assertEquals("Form tidak dibuat ulang", form, nav.currentBackStackEntry!!.id)
            assertEquals("p-baru", nav.currentBackStackEntry!!.savedStateHandle.get<String>("produk_baru"))
        }
    }

    @Test
    fun `kasir tidak bisa membuka form, nota, atau tambah produknya`() {
        listOf(
            AppRoute.IncomingGoodsForm.createRoute(),
            AppRoute.IncomingGoodsForm.createRoute("p-1"),
            AppRoute.IncomingGoodsForm.createReplacementRoute("lama", "AGAIN"),
            AppRoute.IncomingGoodsForm.route,
            AppRoute.PurchaseDetail.createRoute("lama"),
            AppRoute.PurchaseHistory.route,
        ).forEach { route ->
            assertEquals(route, AppCapability.PURCHASES, AppRouteAccessPolicy.requiredCapability(route))
            assertTrue(route, AppRouteAccessPolicy.isAllowed(route, "OWNER"))
            assertFalse(route, AppRouteAccessPolicy.isAllowed(route, "KASIR"))
        }
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.AddProductForPurchase.route, "KASIR"))
        assertEquals(
            AppRouteAccessPolicy.requiredCapability(AppRoute.AddProduct.route),
            AppRouteAccessPolicy.requiredCapability(AppRoute.AddProductForPurchase.route),
        )
    }
}
