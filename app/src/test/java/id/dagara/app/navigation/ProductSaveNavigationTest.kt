package id.dagara.app.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProductSaveNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Setelah produk dibuat: Detail menggantikan layar Tambah, jadi kembali menuju Daftar dan bukan formulir kosong. */
    @Test
    fun newProductOpensItsDetailInPlaceOfTheForm() {
        lateinit var nav: NavHostController
        composeRule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = "daftar") {
                composable("daftar") { Text("daftar") }
                composable(AppRoute.AddProduct.route) { Text("tambah") }
                composable(AppRoute.ProductDetail.route) { entry -> Text("detail ${entry.arguments?.getString("productId")}") }
            }
        }
        composeRule.runOnIdle { nav.navigate(AppRoute.AddProduct.route) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { nav.showNewProduct("p-9") }
        composeRule.onNodeWithText("detail p-9").assertIsDisplayed()
        composeRule.runOnIdle { nav.popBackStack() }
        composeRule.onNodeWithText("daftar").assertIsDisplayed()
    }
}
