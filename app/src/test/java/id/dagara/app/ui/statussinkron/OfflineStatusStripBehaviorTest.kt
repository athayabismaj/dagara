package id.dagara.app.ui.statussinkron

import android.app.Activity
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.LocalStatusStripVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class OfflineStatusStripBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var phase by mutableStateOf(OfflineStripPhase.HIDDEN)
    private var stripVisibleInContent = false
    private var toastTop = -1f

    private fun setFrame(isTablet: Boolean = false, enabled: Boolean = true, screenLightStatusBars: Boolean = true) {
        composeRule.setContent {
            OfflineStatusStripFrame(
                phase = phase,
                enabled = enabled,
                isTablet = isTablet,
                reduceMotion = true,
                statusBarHeight = 24.dp,
                overlay = { offset ->
                    Box(Modifier.testTag("toast").height(10.dp).fillMaxWidth())
                    toastTop = offset.value
                },
            ) {
                stripVisibleInContent = LocalStatusStripVisible.current
                DagaraSystemBarAppearance(lightStatusBars = screenLightStatusBars, lightNavigationBars = true)
                Box(Modifier.fillMaxSize().testTag("page")) { Text("Isi halaman") }
            }
        }
    }

    @Test
    fun hiddenPhaseDrawsNothingAndKeepsContentAtTop() {
        setFrame()
        composeRule.onNodeWithTag(OFFLINE_STRIP_TAG).assertDoesNotExist()
        assertEquals(0f, composeRule.onNodeWithTag("page").getBoundsInRoot().top.value, 0.5f)
        assertFalse(stripVisibleInContent)
    }

    @Test
    fun offlineOnPhonePushesContentDown28AndCoversStatusBar() {
        phase = OfflineStripPhase.OFFLINE
        setFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OFFLINE_STRIP_TAG).assertHeightIsEqualTo(52.dp)
        composeRule.onNodeWithTag(OFFLINE_STRIP_CONTENT_TAG).assertHeightIsEqualTo(28.dp)
        assertEquals(28f, composeRule.onNodeWithTag("page").getBoundsInRoot().top.value, 0.5f)
        assertEquals(28f, toastTop, 0.5f)
        assertTrue(stripVisibleInContent)
        composeRule.onNodeWithTag(OFFLINE_STRIP_CONTENT_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Offline")))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun offlineOnTabletIs24High() {
        phase = OfflineStripPhase.OFFLINE
        setFrame(isTablet = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OFFLINE_STRIP_CONTENT_TAG).assertHeightIsEqualTo(24.dp)
        assertEquals(24f, composeRule.onNodeWithTag("page").getBoundsInRoot().top.value, 0.5f)
    }

    @Test
    fun onlineAgainShowsOnlineLabel() {
        phase = OfflineStripPhase.ONLINE
        setFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OFFLINE_STRIP_CONTENT_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Online")))
    }

    @Test
    fun disabledFrameOnAuthPagesNeverShowsTheStrip() {
        phase = OfflineStripPhase.OFFLINE
        setFrame(enabled = false)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OFFLINE_STRIP_TAG).assertDoesNotExist()
        assertEquals(0f, composeRule.onNodeWithTag("page").getBoundsInRoot().top.value, 0.5f)
        assertFalse(stripVisibleInContent)
    }

    @Test
    fun statusBarIconsTurnLightWhileStripShowsAndReturnAfterwards() {
        lateinit var activity: Activity
        composeRule.setContent {
            activity = LocalView.current.context as Activity
            OfflineStatusStripFrame(
                phase = phase,
                enabled = true,
                isTablet = false,
                reduceMotion = true,
                statusBarHeight = 24.dp,
            ) {
                DagaraSystemBarAppearance(lightStatusBars = true, lightNavigationBars = true)
                Text("Isi halaman")
            }
        }
        composeRule.waitForIdle()
        val controller = { WindowCompat.getInsetsController(activity.window, activity.window.decorView) }
        assertTrue(controller().isAppearanceLightStatusBars)

        phase = OfflineStripPhase.OFFLINE
        composeRule.waitForIdle()
        assertFalse(controller().isAppearanceLightStatusBars)

        phase = OfflineStripPhase.HIDDEN
        composeRule.waitForIdle()
        assertTrue(controller().isAppearanceLightStatusBars)
    }

    @Test
    fun strip_text_is_offline_word_only() {
        phase = OfflineStripPhase.OFFLINE
        setFrame()
        composeRule.onNodeWithTag(OFFLINE_STRIP_CONTENT_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Offline")))
    }
}
