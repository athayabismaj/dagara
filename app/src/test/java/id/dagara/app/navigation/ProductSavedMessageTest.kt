package id.dagara.app.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
class ProductSavedMessageTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Pesan simpan hanya sampai ke layar yang membuka Edit harga, dan hilang setelah ditampilkan. */
    @Test
    fun savedMessageReachesTheCallerOnce() {
        lateinit var nav: NavHostController
        composeRule.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = "daftar") {
                composable("daftar") { entry ->
                    val message by entry.savedProductMessage()
                    Text("daftar:${message ?: "-"}")
                }
                composable("detail") { entry ->
                    val message by entry.savedProductMessage()
                    Text("detail:${message ?: "-"}")
                }
                composable("edit") { Text("edit") }
            }
        }
        composeRule.runOnIdle { nav.navigate("detail") }
        composeRule.waitForIdle()
        composeRule.runOnIdle { nav.navigate("edit") }
        composeRule.waitForIdle()
        composeRule.runOnIdle { nav.returnWithProductMessage("Harga disimpan") }
        composeRule.waitForIdle()

        assertEquals("detail", nav.currentDestination?.route)
        composeRule.onNodeWithText("detail:Harga disimpan").assertIsDisplayed()

        composeRule.runOnIdle { nav.currentBackStackEntry!!.clearProductMessage() }
        composeRule.onNodeWithText("detail:-").assertIsDisplayed()
        composeRule.runOnIdle { nav.popBackStack() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("daftar:-").assertIsDisplayed()
    }
}
