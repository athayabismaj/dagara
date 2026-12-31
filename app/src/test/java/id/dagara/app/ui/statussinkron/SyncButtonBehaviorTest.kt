package id.dagara.app.ui.statussinkron

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.LightDagaraColors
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
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class SyncButtonBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var retries = 0
    private var openedSyncPage = 0
    private val store = InMemorySyncButtonPositionStore()
    private val controller = SyncButtonController(
        store = store,
        onRetry = { retries++ },
        onOpenSyncPage = { openedSyncPage++ },
    )

    /** HP: header 56, bilah bawah 84 (64 + 20), FAB 56 kanan 16 dan 16 di atas bilah bawah. */
    private fun setPhone(state: SyncIndicatorState) {
        controller.updateState(state)
        composeRule.setContent {
            CompositionLocalProvider(LocalSyncButtonController provides controller) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .syncButtonObstacle(SyncObstacleKind.HEADER),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(84.dp)
                            .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 84.dp + 16.dp)
                            .size(56.dp)
                            .syncButtonObstacle(SyncObstacleKind.FAB),
                    )
                    SyncButtonLayer(controller = controller, colors = LightDagaraColors, reduceMotion = true)
                }
            }
        }
        composeRule.waitForIdle()
    }

    private val failed = SyncIndicatorState(
        mode = SyncButtonMode.FAILED,
        total = 3,
        unsent = 2,
        progress = 1f / 3f,
        autoRetrying = true,
        canRetry = true,
    )

    @Test
    fun hiddenStateDrawsNoButton() {
        setPhone(SyncIndicatorState())
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).assertDoesNotExist()
    }

    @Test
    fun startsLeftWithCentreAlignedToTheFab() {
        setPhone(failed)
        val bounds = composeRule.onNodeWithTag(SYNC_BUTTON_TAG).getBoundsInRoot()
        assertEquals(16f, bounds.left.value, 0.5f)
        // Tengah FAB: 844 - 84 - 16 - 28 = 716.
        assertEquals(716f, (bounds.top.value + bounds.bottom.value) / 2f, 0.5f)
    }

    @Test
    fun failedButtonIsNamedForScreenReadersAndShowsBadge() {
        setPhone(failed)
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("Belum terkirim, 2 perubahan akan dikirim lagi"),
            ),
        )
        composeRule.onNodeWithTag(SYNC_BUTTON_BADGE_TAG, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(SYNC_ANNOUNCER_TAG).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("Belum terkirim. 2 perubahan akan dikirim lagi."),
            ),
        )
    }

    @Test
    fun tapOpensFailedBoxAndRetryCallsTheExistingScheduler() {
        setPhone(failed)
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).performClick()
        composeRule.onNodeWithText("Belum terkirim").assertExists()
        composeRule.onNodeWithText("2 perubahan belum terkirim.").assertExists()
        composeRule.onNodeWithText("Dicoba lagi otomatis secara berkala.").assertExists()
        composeRule.onNodeWithTag(SYNC_BOX_OPEN_PAGE_TAG).assertDoesNotExist()
        composeRule.onNodeWithTag(SYNC_BOX_RETRY_TAG).performClick()
        assertEquals(1, retries)

        // Pengiriman ulang berjalan: kotak berganti isi Menyinkronkan, persen dilanjutkan.
        controller.updateState(failed.copy(mode = SyncButtonMode.SYNCING))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Menyinkronkan").assertExists()
        composeRule.onNodeWithText("1 dari 3 perubahan terkirim.").assertExists()
        composeRule.onNodeWithTag(SYNC_BOX_RETRY_TAG).assertDoesNotExist()
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Menyinkronkan, 33 persen")),
        )
    }

    @Test
    fun failedItemsWithoutAutomaticRetryHideTheAutomaticRetryLine() {
        setPhone(failed.copy(autoRetrying = false))
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).performClick()
        composeRule.onNodeWithText("Dicoba lagi otomatis secara berkala.").assertDoesNotExist()
        composeRule.onNodeWithTag(SYNC_BOX_RETRY_TAG).assertExists()
    }

    @Test
    fun conflictsShowALinkToPengirimanDataInsteadOfAUselessRetry() {
        setPhone(
            SyncIndicatorState(
                mode = SyncButtonMode.FAILED,
                total = 2,
                unsent = 2,
                canRetry = false,
                conflict = 2,
            ),
        )
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).performClick()
        composeRule.onNodeWithText("2 perubahan belum terkirim.").assertExists()
        composeRule.onNodeWithTag(SYNC_BOX_RETRY_TAG).assertDoesNotExist()
        composeRule.onNodeWithText("Lihat di Pengiriman data").performClick()
        assertEquals(1, openedSyncPage)
        assertEquals(0, retries)
        assertTrue(!controller.boxOpen)
    }

    @Test
    fun syncingBoxShowsSentOfTotalWithoutButtons() {
        setPhone(SyncIndicatorState(SyncButtonMode.SYNCING, total = 3, unsent = 1, progress = 2f / 3f))
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Menyinkronkan, 67 persen")),
        )
        composeRule.onNodeWithTag(SYNC_BUTTON_PERCENT_TAG, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).performClick()
        composeRule.onNodeWithText("2 dari 3 perubahan terkirim.").assertExists()
        composeRule.onNodeWithTag(SYNC_BOX_RETRY_TAG).assertDoesNotExist()
    }

    @Test
    fun dragToTheRightSnapsToTheEdgeIsRememberedAndNeverCoversTheFab() {
        setPhone(failed)
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(10f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(250f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, 200f))
            up()
        }
        composeRule.waitForIdle()
        val bounds = composeRule.onNodeWithTag(SYNC_BUTTON_TAG).getBoundsInRoot()
        assertEquals(390f - 16f - 48f, bounds.left.value, 0.5f)
        // FAB mulai di 844 - 84 - 16 - 56 = 688; tombol paling rendah 12 di atasnya.
        assertTrue(bounds.bottom.value <= 688f - 12f + 0.5f)
        assertEquals(SyncButtonSide.RIGHT, store.load(SyncButtonLayoutClass.PHONE)?.side)
        // Menyeret tidak membuka kotak.
        composeRule.onNodeWithTag(SYNC_BOX_TAG).assertDoesNotExist()
    }

    @Test
    fun dragUpStopsTwelveBelowTheHeader() {
        setPhone(failed)
        composeRule.onNodeWithTag(SYNC_BUTTON_TAG).performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, -10f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, -900f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(56f + 12f, composeRule.onNodeWithTag(SYNC_BUTTON_TAG).getBoundsInRoot().top.value, 0.5f)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keyboardArrowsMoveToEdgesAndEnterOpensTheBox() {
        setPhone(failed)
        val button = composeRule.onNodeWithTag(SYNC_BUTTON_TAG)
        button.requestFocus()
        button.performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.waitForIdle()
        assertEquals(390f - 16f - 48f, button.getBoundsInRoot().left.value, 0.5f)
        val before = button.getBoundsInRoot().top.value
        button.performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        assertEquals(before - 24f, button.getBoundsInRoot().top.value, 0.5f)
        button.performKeyInput { pressKey(Key.Enter) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SYNC_BOX_TAG).assertExists()
    }
}
