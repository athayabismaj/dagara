package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.TbterminalappTheme
import id.dagara.app.ui.users.UserManagementUiState
import id.dagara.app.ui.users.UserRoleFilter
import id.dagara.app.ui.users.UserSortOrder
import id.dagara.app.ui.users.UserStatusFilter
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
class OwnerUserDataBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1064dp-mdpi")
    fun dataListRendersRowsStatusesAndRowClickNavigatesToDetail() {
        var detailUserId: String? = null
        val sample = sampleReferenceUsers()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerUserRoute(
                    uiState = UserManagementUiState(
                        staffMembers = sample,
                        totalStaff = sample.size.toLong(),
                        isLoading = false
                    ),
                    isSearchExpanded = false,
                    searchQuery = "",
                    statusFilter = UserStatusFilter.All,
                    roleFilter = UserRoleFilter.All,
                    sortOrder = UserSortOrder.NAME_ASC,
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddUserClick = {},
                    onUserDetailClick = { detailUserId = it },
                    onRefresh = {},
                    onBack = {},
                    onDashboardClick = {},
                    onDismissActionMessage = {}
                )
            }
        }

        // Stats & section header
        composeRule.onNodeWithTag("user-total-count").assertTextEquals("3")
        composeRule.onNodeWithText("2 aktif").assertIsDisplayed()
        composeRule.onNodeWithText("Aktif").assertIsDisplayed()
        composeRule.onNodeWithTag("user-stat-active").assertIsDisplayed()
        composeRule.onNode(hasText("2") and hasParent(hasTestTag("user-stat-active"))).assertIsDisplayed()
        composeRule.onNodeWithTag("user-stat-inactive").assertIsDisplayed()
        composeRule.onNode(hasText("Nonaktif") and hasParent(hasTestTag("user-stat-inactive"))).assertIsDisplayed()
        composeRule.onNode(hasText("1") and hasParent(hasTestTag("user-stat-inactive"))).assertIsDisplayed()
        composeRule.onNodeWithTag("add-user").assertDoesNotExist()
        composeRule.onNodeWithTag("user-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithText("Semua pengguna").assertIsDisplayed()
        composeRule.onNodeWithText("Urut: Nama A\u2013Z").assertIsDisplayed()

        // Row formatting matching Pelanggan & Supplier rows
        composeRule.onNodeWithText("Andi Pratama").assertIsDisplayed()
        composeRule.onNodeWithText("@andi.kasir \u00B7 andi@tbterminal.id").assertIsDisplayed()
        composeRule.onNodeWithText("15 menit lalu").assertIsDisplayed()
        composeRule.onNodeWithText("Rudi Kasir").assertIsDisplayed()
        composeRule.onNodeWithText("@rudi.kasir").assertIsDisplayed()
        composeRule.onNodeWithText("Semua pengguna sudah ditampilkan").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Andi Pratama, aktif").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sari Wijaya, nonaktif").assertIsDisplayed()

        // Row touch target >= 72dp and tap routes to user detail
        val rowBounds = composeRule.onNodeWithTag("user-row-u1").getBoundsInRoot()
        assertTrue((rowBounds.bottom - rowBounds.top) >= 72.dp)

        composeRule.onNodeWithTag("user-row-u1").performClick()
        assertEquals("u1", detailUserId)

        composeRule.onNodeWithTag("user-row-u3").performClick()
        assertEquals("u3", detailUserId)

        // Filter & sort helper
        val sortedRecent = filterAndSortOwnerUsers(
            staffMembers = sample,
            searchQuery = "",
            statusFilter = UserStatusFilter.Active,
            roleFilter = UserRoleFilter.All,
            sortOrder = UserSortOrder.RECENT_LOGIN
        )
        assertEquals(listOf("Rudi Kasir", "Andi Pratama"), sortedRecent.map { it.name })
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDataLayoutShowsNavRailAndLazyList() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerUserDataScreen(
                    summary = UserEmptySummaryUiState(totalUsers = 3L, activeCount = 2, inactiveCount = 1),
                    staffMembers = sampleReferenceUsers(),
                    sortLabel = UserSortOrder.NAME_ASC.label,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddUserClick = {},
                    onStaffClick = {},
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-MENU").assertIsDisplayed()
        composeRule.onNodeWithTag("owner-user-lazy-list").assertIsDisplayed()
        composeRule.onNodeWithText("Andi Pratama").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneScrollCollapsesHeroAndMovesAddButtonIntoPinnedBar() {
        var addClicks = 0
        val base = sampleReferenceUsers()
        val staff = base + (4..9).map { idx ->
            base.first().copy(
                id = "u$idx",
                name = "Staf Toko $idx",
                username = "staf.$idx"
            )
        }

        composeRule.setContent {
            val listState = rememberLazyListState()
            TbterminalappTheme {
                OwnerUserDataScreen(
                    summary = UserEmptySummaryUiState(
                        totalUsers = staff.size.toLong(),
                        activeCount = 8,
                        inactiveCount = 1
                    ),
                    staffMembers = staff,
                    sortLabel = UserSortOrder.NAME_ASC.label,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddUserClick = { addClicks++ },
                    onStaffClick = {},
                    onNavSelect = {},
                    listState = listState
                )
            }
        }

        composeRule.onNodeWithText("Total pengguna").assertIsDisplayed()
        composeRule.onNodeWithTag("user-stat-active").assertIsDisplayed()
        composeRule.onNodeWithTag("add-user").assertDoesNotExist()
        composeRule.onNodeWithTag("user-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("user-floating-cta").assertIsDisplayed()

        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val expandedSearchBounds = composeRule.onNodeWithTag("user-toggle-search").getBoundsInRoot()
        val expandedFilterBounds = composeRule.onNodeWithTag("user-open-filter").getBoundsInRoot()

        composeRule.onRoot().performTouchInput {
            swipeUp(startY = 640f, endY = 360f, durationMillis = 120)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total pengguna").assertDoesNotExist()
        composeRule.onNodeWithTag("user-stat-active").assertDoesNotExist()
        composeRule.onNodeWithTag("add-user").assertDoesNotExist()
        composeRule.onNodeWithTag("user-collapsed-cta").assertDoesNotExist()
        composeRule.onNodeWithTag("user-floating-cta").assertIsDisplayed()
        composeRule.onNodeWithTag("user-toggle-search").assertIsDisplayed()
        composeRule.onNodeWithTag("user-open-filter").assertIsDisplayed()

        val ctaBounds = composeRule.onNodeWithTag("user-floating-cta").getBoundsInRoot()
        val collapsedSearchBounds = composeRule.onNodeWithTag("user-toggle-search").getBoundsInRoot()
        val collapsedFilterBounds = composeRule.onNodeWithTag("user-open-filter").getBoundsInRoot()
        assertEquals(expandedSearchBounds.left.value, collapsedSearchBounds.left.value, 0.5f)
        assertEquals(expandedFilterBounds.left.value, collapsedFilterBounds.left.value, 0.5f)
        assertTrue(ctaBounds.left >= (rootBounds.right - rootBounds.left) / 2f)
        assertTrue(ctaBounds.top >= (rootBounds.bottom - rootBounds.top) / 2f)
        assertTrue((ctaBounds.bottom - ctaBounds.top) >= 48.dp)

        composeRule.onNodeWithTag("user-floating-cta").performClick()
        assertEquals(1, addClicks)

        composeRule.onRoot().performTouchInput {
            swipeDown(startY = 420f, endY = 720f, durationMillis = 150)
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Total pengguna").assertIsDisplayed()
        composeRule.onNodeWithTag("add-user").assertDoesNotExist()
        composeRule.onNodeWithTag("user-floating-cta").assertIsDisplayed()
    }
}
