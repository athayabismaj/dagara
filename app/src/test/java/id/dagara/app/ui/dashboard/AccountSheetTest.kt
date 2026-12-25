package id.dagara.app.ui.dashboard

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.auth.LocalSignOut
import id.dagara.app.ui.auth.logoutAllDevicesMessage
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class AccountSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var isOpen by mutableStateOf(true)

    private fun show(role: String = "KASIR", dark: Boolean = false, status: OfflineStatus = OfflineStatus(), signOut: (() -> Unit)? = null) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDagaraColors provides if (dark) DarkDagaraColors else LightDagaraColors,
                LocalOfflineStatus provides status,
                LocalSignOut provides signOut,
            ) { if (isOpen) Sheet(role, status) }
        }
        composeRule.waitForIdle()
    }

    @Composable
    private fun Sheet(role: String, status: OfflineStatus) = AccountSheet(
        userName = "Rina Lestari",
        role = role,
        unsentCount = status.totalSyncBadgeCount,
        onDismiss = { isOpen = false },
        onProfileClick = { events += "profil" },
        onLockScreen = { events += "kunci" },
        onSyncClick = { events += "sinkron" },
        onLogout = { events += "keluar-cadangan" },
    )

    @Test
    fun sheetOnlyHasFourActionsForBothRoles() {
        show(role = "OWNER")

        composeRule.onNodeWithText("Pemilik").assertIsDisplayed()
        listOf("profile", "lock", "sync", "logout").forEach { composeRule.onNodeWithTag("account-row-$it").assertIsDisplayed() }
        listOf("Pengaturan", "Perangkat & printer", "Keluar semua perangkat", "Identitas toko").forEach {
            composeRule.onNodeWithText(it).assertDoesNotExist()
        }
    }

    @Test
    fun choosingARowClosesTheSheetFirst() {
        show()

        composeRule.onNodeWithTag("account-row-sync").performClick()

        assertEquals(listOf("sinkron"), events)
        composeRule.onNodeWithTag("account-sheet").assertDoesNotExist()
    }

    @Test
    fun signingOutWarnsAboutUnsentDataIncludingOtherCashiersAndUsesTheSharedPath() {
        show(status = OfflineStatus(pendingSyncCount = 2, otherUsersPendingSyncCount = 3), signOut = { events += "keluar" })

        composeRule.onNodeWithTag("account-row-logout").performClick()
        composeRule.onNodeWithText("• Ada 5 data belum terkirim. Data tetap tersimpan aman di perangkat ini.").assertIsDisplayed()
        assertTrue(events.isEmpty())

        composeRule.onNodeWithTag("account-confirm-logout").performClick()
        assertEquals(listOf("keluar"), events)
    }

    @Test
    fun cancellingSignOutKeepsTheSession() {
        show(signOut = { events += "keluar" })

        composeRule.onNodeWithTag("account-row-logout").performClick()
        composeRule.onNodeWithTag("profile-logout-cancel").performClick()

        assertTrue(events.isEmpty())
    }

    @Test
    fun signingOutEverywhereExplainsWhatHappensToUnsentTransactions() {
        val message = logoutAllDevicesMessage(unsentCount = 0)
        assertTrue(message.contains("HP lain mungkin masih menyimpan transaksi yang belum terkirim."))
        assertTrue(message.contains("tidak terhapus dan bisa dikirim setelah kasirnya masuk lagi"))
        assertFalse(message.contains("HP ini punya"))
        assertTrue(logoutAllDevicesMessage(unsentCount = 4).contains("HP ini punya 4 data belum terkirim."))
    }

    private fun capture(name: String) = composeRule.onNode(isDialog()).captureRoboImage(
        file = File("build/roborazzi/akun_$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    @Test
    fun captureHpTerang() {
        show(status = OfflineStatus(pendingSyncCount = 2))
        capture("hp_terang")
    }

    @Test
    fun captureHpGelap() {
        show(dark = true)
        capture("hp_gelap")
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun captureTabletTerang() {
        show()
        capture("tablet_terang")
    }
}
