package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerHeaderBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setHeader(
        isPhone: Boolean,
        showCollapsedTitle: Boolean = false,
        showBell: Boolean = true,
        subtitle: String? = "Ringkasan toko",
        colors: DagaraColorTokens = LightDagaraColors,
        tabletAddAction: (@androidx.compose.runtime.Composable () -> Unit)? = null,
        onMenuClick: () -> Unit = {},
    ) {
        composeRule.setContent {
            OwnerBerandaTopHeader(
                title = "Produk",
                tabletSubtitle = subtitle,
                isPhone = isPhone,
                isScrolled = false,
                showCollapsedTitle = showCollapsedTitle,
                hasUnreadNotifications = false,
                showPrimaryAddAction = true,
                reduceMotion = true,
                colors = colors,
                onMenuClick = onMenuClick,
                onBellClick = {},
                onBellAnchorChanged = {},
                onAddClick = {},
                showNotificationBell = showBell,
                tabletAddAction = tabletAddAction,
            )
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneMenuButtonHas48TouchAreaAndIconAtDesignPosition() {
        var clicks = 0
        setHeader(isPhone = true, onMenuClick = { clicks++ })

        val menu = composeRule.onNodeWithTag("owner-header-menu-btn")
        menu.assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        // Desain: tombol tampak 44 dimulai 6 dari tepi -> area sentuh 48 dimulai 4.
        assertEquals(4f, menu.getBoundsInRoot().left.value, 0.5f)
        composeRule.onNodeWithContentDescription("Buka menu").performClick()
        assertEquals(1, clicks)

        // Desain: judul kecil mulai 6 + 44 + 4 + 4 = 58 dari tepi.
        val title = composeRule.onNodeWithTag("owner-header-title", useUnmergedTree = true)
        assertEquals(58f, title.getBoundsInRoot().left.value, 0.5f)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneSmallTitleRisesFourAndAppearsOnlyAfterScroll() {
        var collapsed by mutableStateOf(false)
        composeRule.setContent {
            OwnerBerandaTopHeader(
                title = "Produk",
                tabletSubtitle = null,
                isPhone = true,
                isScrolled = collapsed,
                showCollapsedTitle = collapsed,
                hasUnreadNotifications = false,
                showPrimaryAddAction = false,
                reduceMotion = true,
                colors = LightDagaraColors,
                onMenuClick = {},
                onBellClick = {},
                onBellAnchorChanged = {},
                onAddClick = {},
                showNotificationBell = false,
            )
        }
        val hiddenTop = composeRule.onNodeWithTag("owner-header-title", useUnmergedTree = true)
            .getBoundsInRoot().top
        collapsed = true
        composeRule.waitForIdle()
        val shownTop = composeRule.onNodeWithTag("owner-header-title", useUnmergedTree = true)
            .getBoundsInRoot().top
        assertEquals(4f, (hiddenTop - shownTop).value, 0.5f)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bellCanBeHiddenPerPage() {
        setHeader(isPhone = true, showBell = false, colors = DarkDagaraColors)
        composeRule.onNodeWithTag("owner-header-bell-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-header-menu-btn").assertExists()
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletSubtitleIsOptionalAndAddActionSlotReplacesDefaultButton() {
        setHeader(
            isPhone = false,
            showBell = false,
            subtitle = null,
            tabletAddAction = { Text("Tambah produk") },
        )
        composeRule.onNodeWithTag("owner-header-subtitle").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-header-add-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Tambah produk").assertExists()
        composeRule.onNodeWithTag("owner-header-menu-btn").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletDefaultKeepsBerandaSubtitleBellAndAddButton() {
        setHeader(isPhone = false)
        composeRule.onNodeWithTag("owner-header-subtitle").assertExists()
        composeRule.onNodeWithTag("owner-header-bell-btn").assertExists()
        composeRule.onNodeWithTag("owner-header-add-btn").assertExists()
    }
}
