package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.users.StaffStatus
import id.dagara.app.ui.users.UserDetailUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerDetailUserBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val center = NotifCenter(CoroutineScope(Dispatchers.Unconfined))

    private fun setContentWithNotif(content: @Composable () -> Unit) =
        composeRule.setContent { CompositionLocalProvider(LocalNotifCenter provides center, content = content) }

    @Test
    @Config(qualifiers = "w390dp-h880dp-mdpi")
    fun phoneDetailShowsUserInfoCopyUsernameActionsAndDeactivateFlow() {
        var state by mutableStateOf(
            UserDetailUiState(
                staff = sampleDetailUser(isActive = true),
                isLoading = false
            )
        )
        var backCount = 0
        var editedId: String? = null
        var submittedPassword: Pair<String, String>? = null
        var submittedPin: Pair<String, String>? = null
        var deactivateCount = 0

        setContentWithNotif {
            DagaraTheme {
                OwnerDetailUserRoute(
                    uiState = state,
                    onBack = { backCount++ },
                    onRetry = {},
                    onEditUserClick = { editedId = it },
                    onChangePassword = { newPass, confirmPass ->
                        submittedPassword = newPass to confirmPass
                        state = state.copy(credentialSuccessMessage = "Kata sandi diganti")
                    },
                    onChangePin = { newPin, confirmPin ->
                        submittedPin = newPin to confirmPin
                        state = state.copy(credentialSuccessMessage = "PIN diganti")
                    },
                    onClearCredentialMessages = {
                        state = state.copy(credentialErrorMessage = null, credentialSuccessMessage = null)
                    },
                    onDeactivateConfirm = {
                        deactivateCount++
                        state = state.copy(
                            staff = state.staff?.copy(status = StaffStatus.Inactive),
                            isDeactivated = true
                        )
                    },
                    onClearActionError = { state = state.copy(actionErrorMessage = null) },
                    onDeactivatedReset = { state = state.copy(isDeactivated = false) },
                    onDashboardClick = {}
                )
            }
        }

        // Secondary page hides bottom nav
        composeRule.onNodeWithTag("nav-HOME").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-MENU").assertDoesNotExist()

        // Hero: avatar dot + role badge, no redundant hero status badge
        composeRule.onNode(hasText("Detail pengguna") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithText("AP").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-name").assertIsDisplayed().assertTextEquals("Andi Pratama")
        composeRule.onNodeWithTag("detail-user-status-dot").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-role-badge").assertIsDisplayed()

        // Touch targets
        val backBounds = composeRule.onNodeWithTag("detail-user-back-btn").getBoundsInRoot()
        assertTrue((backBounds.right - backBounds.left) >= 48.dp)
        assertTrue((backBounds.bottom - backBounds.top) >= 48.dp)

        val copyBounds = composeRule.onNodeWithTag("detail-user-copy-username-btn").getBoundsInRoot()
        assertTrue((copyBounds.right - copyBounds.left) >= 44.dp)
        assertTrue((copyBounds.bottom - copyBounds.top) >= 44.dp)

        // Info sections + bottom status row
        composeRule.onNodeWithText("Informasi akun").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-username").assertTextEquals("@andi.kasir")
        composeRule.onNodeWithTag("detail-user-email").assertTextEquals("andi@dagara.id")
        composeRule.onNodeWithTag("detail-user-role").assertTextEquals("Kasir")
        composeRule.onNodeWithText("Aktivitas & status").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-last-login").assertTextEquals("15 menit lalu")
        composeRule.onNodeWithTag("detail-user-status").assertTextEquals("Aktif")

        // Menyalin: tombolnya yang berubah
        composeRule.onNodeWithTag("detail-user-copy-username-btn").performClick()
        composeRule.onNodeWithContentDescription("Disalin").assertExists()

        // Edit button
        composeRule.onNodeWithTag("detail-user-edit-btn").performClick()
        assertEquals("u1", editedId)

        // Keamanan menu (matching Detail Profile): Ubah kata sandi modal (no current password)
        composeRule.onNodeWithText("Keamanan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-password-btn").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Ubah kata sandi").assertCountEquals(2)
        composeRule.onNodeWithTag("credential-close-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("credential-current").assertDoesNotExist()
        composeRule.onNodeWithTag("credential-new").performTextReplacement("barokah25")
        composeRule.onNodeWithTag("credential-confirmation").performTextReplacement("barokah25")
        composeRule.onNodeWithTag("credential-save").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("barokah25" to "barokah25", submittedPassword)
        assertEquals("Kata sandi diganti", center.current.value?.notif?.title)

        // Ubah PIN transaksi modal (2 steps: Buat PIN baru -> Ulangi PIN baru)
        composeRule.onNodeWithTag("detail-user-pin-btn").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Ubah PIN transaksi").assertCountEquals(2)
        composeRule.onNodeWithText("Langkah 1 dari 2").assertIsDisplayed()
        composeRule.onNodeWithText("Buat PIN baru").assertIsDisplayed()
        composeRule.onNodeWithTag("pin-forgot-link").assertDoesNotExist()
        listOf("3", "5", "7", "9", "2", "4").forEach { digit ->
            composeRule.onNodeWithTag("pin-key-$digit").performClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Langkah 2 dari 2").assertIsDisplayed()
        composeRule.onNodeWithText("Ulangi PIN baru").assertIsDisplayed()
        listOf("3", "5", "7", "9", "2", "4").forEach { digit ->
            composeRule.onNodeWithTag("pin-key-$digit").performClick()
        }
        composeRule.waitForIdle()
        assertEquals("357924" to "357924", submittedPin)
        composeRule.runOnIdle { center.current.value?.takeIf { it.notif.title == "Kata sandi diganti" }?.let { center.dismiss(it.id) } }
        assertEquals("PIN diganti", center.current.value?.notif?.title)

        // Deactivate flow
        composeRule.onNodeWithTag("detail-user-deactivate-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail-user-deactivate-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-deactivate-cancel").performClick()
        composeRule.onNodeWithTag("detail-user-deactivate-dialog").assertDoesNotExist()
        assertEquals(0, deactivateCount)

        composeRule.onNodeWithTag("detail-user-deactivate-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail-user-deactivate-confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(1, deactivateCount)
        assertEquals(1, backCount)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletLayoutReactivatesInactiveUserAndSupportsUndo() {
        var state by mutableStateOf(
            UserDetailUiState(
                staff = sampleDetailUser(isActive = false).copy(
                    rawEmail = null,
                    email = "Email belum diisi"
                ),
                isLoading = false
            )
        )
        var activateCount = 0
        var undoCount = 0

        setContentWithNotif {
            DagaraTheme {
                OwnerDetailUserRoute(
                    uiState = state,
                    onBack = {},
                    onRetry = {},
                    onEditUserClick = {},
                    onDeactivateConfirm = {},
                    onClearActionError = {},
                    onDeactivatedReset = {},
                    onDashboardClick = {},
                    onActivateClick = {
                        activateCount++
                        state = state.copy(
                            staff = state.staff?.copy(status = StaffStatus.Active),
                            isReactivated = true
                        )
                    },
                    onUndoActivateClick = {
                        undoCount++
                        state = state.copy(
                            staff = state.staff?.copy(status = StaffStatus.Inactive),
                            isReactivated = false
                        )
                    },
                    onReactivatedReset = { state = state.copy(isReactivated = false) },
                    isOnlineOverride = true
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-MENU").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-user-email").assertTextEquals("Belum diisi")
        composeRule.onNodeWithTag("detail-user-status").assertTextEquals("Nonaktif")
        composeRule.onNodeWithTag("detail-user-deactivate-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-user-inactive-banner").assertIsDisplayed()

        composeRule.onNodeWithTag("detail-user-activate-btn")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(1, activateCount)
        composeRule.onNodeWithTag("detail-user-status").assertTextEquals("Aktif")
        assertEquals("Pengguna diaktifkan", center.current.value?.notif?.title)

        composeRule.runOnIdle { center.current.value!!.notif.action!!.run() }
        composeRule.waitForIdle()
        assertEquals(1, undoCount)
        composeRule.onNodeWithTag("detail-user-status").assertTextEquals("Nonaktif")
    }

    @Test
    @Config(qualifiers = "w390dp-h880dp-mdpi")
    fun offlineLoadingAndErrorStatesBehaveCorrectly() {
        var state by mutableStateOf(
            UserDetailUiState(
                staff = sampleDetailUser(isActive = false),
                isLoading = false
            )
        )
        var retryCount = 0

        setContentWithNotif {
            DagaraTheme {
                OwnerDetailUserRoute(
                    uiState = state,
                    onBack = {},
                    onRetry = { retryCount++ },
                    onEditUserClick = {},
                    onDeactivateConfirm = {},
                    onClearActionError = {},
                    onDeactivatedReset = {},
                    onDashboardClick = {},
                    isOnlineOverride = false
                )
            }
        }

        composeRule.onNodeWithTag("detail-user-activate-btn").assertIsNotEnabled()
        composeRule.onNodeWithText("Butuh koneksi internet untuk mengaktifkan pengguna.").assertIsDisplayed()

        state = UserDetailUiState(staff = null, isLoading = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail-user-loading-skeleton").assertIsDisplayed()

        state = UserDetailUiState(staff = null, isLoading = false, errorMessage = "Server error")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail-user-error-block").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-user-retry-btn").performClick()
        assertEquals(1, retryCount)
    }
}
