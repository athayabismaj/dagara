package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.adminRouteOrNull
import id.dagara.app.navigation.navigateBackofficePage
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.theme.TbterminalappTheme
import kotlin.math.abs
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
class OwnerMenuBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h1060dp-mdpi")
    fun phoneLayoutRendersHeaderMenuGroupsTouchTargetsAndCallbacks() {
        var profileClicked = false
        var notificationClicked = false
        val clickedDestinations = mutableListOf<AdminDestination>()
        var clickedNav: DashboardNavDestination? = null

        composeRule.setContent {
            TbterminalappTheme {
                MenuScreenContent(
                    state = sampleReferenceMenuState(),
                    onProfileClick = { profileClicked = true },
                    onDestinationClick = { clickedDestinations += it },
                    onNavSelect = { clickedNav = it },
                    onNotificationClick = { notificationClicked = true }
                )
            }
        }

        // Header & glass profile card
        composeRule.onNode(hasText("Menu") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-notification-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Owner").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-store-name").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-menu-sync-dot", useUnmergedTree = true).assertExists()

        // Touch target sizing checks
        val notificationBounds = composeRule.onNodeWithTag("owner-menu-notification-btn").getBoundsInRoot()
        assertTrue((notificationBounds.right - notificationBounds.left) >= 44.dp)
        assertTrue((notificationBounds.bottom - notificationBounds.top) >= 48.dp)

        val profileCardBounds = composeRule.onNodeWithTag("owner-menu-avatar-btn").getBoundsInRoot()
        assertTrue((profileCardBounds.bottom - profileCardBounds.top) >= 48.dp)

        val rowBounds = composeRule.onNodeWithTag("owner-menu-item-customers").getBoundsInRoot()
        assertTrue((rowBounds.bottom - rowBounds.top) >= 78.dp)

        // Two menu groups & 7 rows
        composeRule.onNodeWithText("Kelola toko").assertIsDisplayed()
        composeRule.onNodeWithText("Pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Penawaran").assertIsDisplayed()
        composeRule.onNodeWithText("Pengguna & akses").assertIsDisplayed()

        composeRule.onNodeWithText("Sistem & keamanan").assertIsDisplayed()
        composeRule.onNodeWithText("Sinkronisasi").assertIsDisplayed()
        composeRule.onNodeWithText("Status sinkronisasi aktif").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-item-export").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ekspor data").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-item-activity").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat aktivitas").assertIsDisplayed()
        composeRule.onNodeWithText("Cadangan data").assertDoesNotExist()
        composeRule.onNodeWithText("Log keamanan").assertDoesNotExist()

        // Click interactions
        composeRule.onNodeWithTag("owner-menu-notification-btn").performClick()
        assertTrue(notificationClicked)

        composeRule.onNodeWithTag("owner-menu-avatar-btn").performClick()
        assertTrue(profileClicked)

        composeRule.onNodeWithTag("owner-menu-item-customers").performScrollTo().performClick()
        composeRule.onNodeWithTag("owner-menu-item-quotations").performScrollTo().performClick()
        composeRule.onNodeWithTag("owner-menu-item-export").performScrollTo().performClick()
        assertEquals(
            listOf(AdminDestination.Customers, AdminDestination.Quotations, AdminDestination.ExportData),
            clickedDestinations
        )

        composeRule.onNodeWithTag("nav-FINANCE").performClick()
        assertEquals(DashboardNavDestination.KEUANGAN, clickedNav)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneScrollCollapsesToPinnedBarWithBellAndAvatarThenExpandsBack() {
        var profileClicks = 0
        val scrollState = ScrollState(initial = 0)

        composeRule.setContent {
            TbterminalappTheme {
                MenuScreenContent(
                    state = sampleReferenceMenuState(),
                    onProfileClick = { profileClicks++ },
                    onDestinationClick = {},
                    onNavSelect = {},
                    phoneScrollState = scrollState
                )
            }
        }

        // Expanded state respects status bar inset, shows glass card, hides collapsed avatar
        composeRule.onNodeWithText("Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-notification-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").assertDoesNotExist()
        val expandedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        assertTrue(expandedTitleBounds.top >= 24.dp)

        // Small slow nudge (< 36dp threshold) snaps back open (never stuck halfway)
        composeRule.onRoot().performTouchInput {
            down(Offset(200f, 620f))
            moveBy(Offset(0f, -20f), delayMillis = 250)
            up()
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").assertDoesNotExist()

        // Swipe up collapses hero into pinned bar with Bell + 36dp Avatar and reveals bottom rows
        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 640f, endY = 380f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Pemilik Toko").assertDoesNotExist()
        composeRule.onNodeWithTag("green-header-title").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-notification-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat aktivitas").assertIsDisplayed()

        val collapsedTitleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        val bellBounds = composeRule.onNodeWithTag("owner-menu-notification-btn").getBoundsInRoot()
        val avatarBounds = composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").getBoundsInRoot()
        assertTrue(collapsedTitleBounds.top >= 24.dp)
        assertTrue(bellBounds.top >= 24.dp)
        assertTrue(avatarBounds.left >= bellBounds.right)

        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").performClick()
        assertEquals(1, profileClicks)

        // Swipe down re-expands hero card
        composeRule.onRoot().performTouchInput {
            swipeDown(startY = 460f, endY = 720f, durationMillis = 150)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun longUserNameAndStoreNameTruncateInsideGlassCardWithoutCollision() {
        val longState = OwnerMenuUiState(
            userName = "Muhammad Abdurrahman Hidayatullah Kusumanegara Putra Wijaya",
            role = "OWNER",
            storeName = "Terminal Bangunan Barokah Jaya Cabang Utama Timur",
            synced = true,
            syncSubtitle = "Status sinkronisasi aktif"
        )

        composeRule.setContent {
            TbterminalappTheme {
                MenuScreenContent(
                    state = longState,
                    onProfileClick = {},
                    onDestinationClick = {},
                    onNavSelect = {}
                )
            }
        }

        val cardBounds = composeRule.onNodeWithTag("owner-menu-avatar-btn").getBoundsInRoot()
        val nameBounds = composeRule.onNodeWithTag("owner-menu-profile-name", useUnmergedTree = true).getBoundsInRoot()
        val badgeBounds = composeRule.onNodeWithTag("owner-menu-role-badge", useUnmergedTree = true).getBoundsInRoot()
        val storeBounds = composeRule.onNodeWithTag("owner-menu-store-name", useUnmergedTree = true).getBoundsInRoot()

        assertTrue(nameBounds.top >= cardBounds.top)
        assertTrue(nameBounds.bottom <= badgeBounds.top)
        assertTrue(nameBounds.right < cardBounds.right)
        assertTrue(storeBounds.top >= badgeBounds.bottom || storeBounds.left >= badgeBounds.right)
        assertTrue(storeBounds.right < cardBounds.right)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierRoleHidesUserManagementBackupAndSecurityLog() {
        composeRule.setContent {
            TbterminalappTheme {
                MenuScreenContent(
                    state = sampleReferenceMenuState(role = "KASIR", userName = "Kasir Pagi"),
                    onProfileClick = {},
                    onDestinationClick = {},
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithText("Kasir").assertIsDisplayed()
        composeRule.onNodeWithText("Pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Pengguna & akses").assertDoesNotExist()
        composeRule.onNodeWithText("Cadangan data").assertDoesNotExist()
        composeRule.onNodeWithText("Log keamanan").assertDoesNotExist()
        composeRule.onNodeWithText("Ekspor data").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletLayoutRendersNavRailGreenPanelWithBottomProfileCardAndWhiteMenuPanel() {
        var clickedDestination: AdminDestination? = null
        var notificationClicked = false

        composeRule.setContent {
            TbterminalappTheme {
                MenuScreenContent(
                    state = sampleReferenceMenuState(),
                    onProfileClick = {},
                    onDestinationClick = { clickedDestination = it },
                    onNavSelect = {},
                    onNotificationClick = { notificationClicked = true }
                )
            }
        }

        composeRule.onNode(hasText("Menu") and isHeading()).assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-notification-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-collapsed-avatar-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Pemilik Toko").assertIsDisplayed()
        composeRule.onNodeWithText("Kelola toko").assertIsDisplayed()
        composeRule.onNodeWithText("Sistem & keamanan").assertIsDisplayed()

        val titleBounds = composeRule.onNodeWithTag("green-header-title").getBoundsInRoot()
        val cardBounds = composeRule.onNodeWithTag("owner-menu-avatar-btn").getBoundsInRoot()
        assertTrue(cardBounds.top > titleBounds.bottom + 200.dp)

        composeRule.onNodeWithTag("owner-menu-notification-btn").performClick()
        assertTrue(notificationClicked)

        composeRule.onNodeWithTag("owner-menu-item-sync").performClick()
        assertEquals(AdminDestination.SyncCenter, clickedDestination)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun ownerMenuScreenDisplaysPenawaranAndNavigatesToQuotationsRoute() {
        val fakeAuthRepository = fakeOwnerAuthRepository()

        lateinit var navController: NavHostController

        composeRule.setContent {
            val controller = rememberNavController()
            navController = controller
            val role = "OWNER"
            TbterminalappTheme {
                CompositionLocalProvider(
                    LocalAdminDestinationNavigator provides { destination ->
                        destination.adminRouteOrNull(role)?.let { route ->
                            val destinationRoute = if (AppRouteAccessPolicy.isAllowed(route, role)) {
                                route
                            } else {
                                AppRoute.Dashboard.route
                            }
                            if (AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) {
                                controller.navigateBackofficePage(destinationRoute, role)
                            }
                        }
                    }
                ) {
                    NavHost(
                        navController = controller,
                        startDestination = AppRoute.BackofficeMore.route,
                    ) {
                        composable(AppRoute.BackofficeMore.route) {
                            OwnerMenuScreen(
                                name = "Pemilik Toko",
                                role = role,
                                authRepository = fakeAuthRepository,
                                onDashboardClick = {},
                                onProfileClick = {},
                                onLogout = {},
                            )
                        }
                        composable(AppRoute.Quotations.route) {
                            Text("quotations-route-sentinel")
                        }
                        composable(AppRoute.Dashboard.route) {
                            Text("dashboard-route-sentinel")
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Penawaran").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-menu-item-quotations").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(AppRoute.Quotations.route, navController.currentBackStackEntry?.destination?.route)
        composeRule.onNodeWithText("quotations-route-sentinel").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun ownerMenuNotificationBellShowsStatusAlert() {
        val fakeAuthRepository = fakeOwnerAuthRepository()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerMenuScreen(
                    name = "Pemilik Toko",
                    role = "OWNER",
                    authRepository = fakeAuthRepository,
                    onDashboardClick = {},
                    onProfileClick = {},
                    onLogout = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-menu-notification-btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Semua sistem normal").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp")
    fun ownerMenuAvatarOpensBottomSheetOnPhoneAndNavigatesDirectlyToSettingsAndProfile() {
        val fakeAuthRepository = fakeOwnerAuthRepository()
        val visitedDestinations = mutableListOf<AdminDestination>()

        composeRule.setContent {
            TbterminalappTheme {
                CompositionLocalProvider(
                    LocalAdminDestinationNavigator provides { destination ->
                        visitedDestinations.add(destination)
                    }
                ) {
                    OwnerMenuScreen(
                        name = "H. Barokah",
                        role = "OWNER",
                        authRepository = fakeAuthRepository,
                        onDashboardClick = {},
                        onProfileClick = {},
                        onLogout = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account-sheet-handle").assertIsDisplayed()
        val scrimBounds = composeRule.onNodeWithTag("account-popover-scrim").getBoundsInRoot()
        val sheetBounds = composeRule.onNodeWithTag("backoffice-account-bottom-sheet").getBoundsInRoot()
        assertTrue(
            "Expected phone menu account sheet bottom (${sheetBounds.bottom}) flush to overlay bottom (${scrimBounds.bottom})",
            abs(sheetBounds.bottom.value - scrimBounds.bottom.value) <= 2f
        )

        composeRule.onNodeWithTag("account-row-store-settings").performClick()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").performClick()
        composeRule.onNodeWithTag("account-row-device-settings").performClick()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").performClick()
        composeRule.onNodeWithTag("account-row-receipt-settings").performClick()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").performClick()
        composeRule.onNodeWithTag("account-row-profile").performClick()

        assertEquals(
            listOf(
                AdminDestination.StoreSettings,
                AdminDestination.DeviceSettings,
                AdminDestination.ReceiptSettings,
                AdminDestination.Profile
            ),
            visitedDestinations
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun ownerMenuAvatarOpensFloatingPopoverAlignedToProfileCardOnTablet() {
        val fakeAuthRepository = fakeOwnerAuthRepository()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerMenuScreen(
                    name = "H. Barokah",
                    role = "OWNER",
                    authRepository = fakeAuthRepository,
                    onDashboardClick = {},
                    onProfileClick = {},
                    onLogout = {},
                )
            }
        }

        composeRule.waitForIdle()
        val avatarBounds = composeRule.onNodeWithTag("owner-menu-avatar-btn").getBoundsInRoot()
        composeRule.onNodeWithTag("owner-menu-avatar-btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account-sheet-handle").assertDoesNotExist()
        val popoverBounds = composeRule.onNodeWithTag("backoffice-account-bottom-sheet").getBoundsInRoot()
        assertTrue(
            "Expected tablet menu popover right (${popoverBounds.right}) aligned to profile card right (${avatarBounds.right})",
            abs(popoverBounds.right.value - avatarBounds.right.value) <= 6f
        )
    }

    private fun fakeOwnerAuthRepository(): AuthRepository = object : AuthRepository {
        override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
            throw UnsupportedOperationException("unused")

        override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
            throw UnsupportedOperationException("unused")

        override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
            throw UnsupportedOperationException("unused")

        override suspend fun getProfile(): RepositoryResult<UserProfile> =
            RepositoryResult.Success(
                UserProfile(
                    id = "owner-1",
                    username = "owner",
                    name = "Pemilik Toko",
                    role = "OWNER",
                    email = "owner@example.com",
                    isActive = true,
                    joinedAt = "2026-01-01T00:00:00Z",
                    lastLoginAt = null,
                )
            )

        override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
            throw UnsupportedOperationException("unused")

        override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> =
            throw UnsupportedOperationException("unused")
    }
}
