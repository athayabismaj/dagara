package id.dagara.app.ui.statussinkron

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SyncCompletionSignalTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emitsOnlyWhenEnteringDoneFromAnotherMode() = runTest {
        val events = syncSucceededEvents(
            flowOf(
                SyncButtonMode.HIDDEN,
                SyncButtonMode.SYNCING,
                SyncButtonMode.SYNCING,
                SyncButtonMode.DONE,
                SyncButtonMode.DONE,
                SyncButtonMode.HIDDEN,
                SyncButtonMode.SYNCING,
                SyncButtonMode.FAILED,
                SyncButtonMode.SYNCING,
                SyncButtonMode.DONE,
            ),
        ).toList()

        assertEquals(2, events.size)
    }

    @Test
    fun initialDoneDoesNotEmit() = runTest {
        val events = syncSucceededEvents(flowOf(SyncButtonMode.DONE, SyncButtonMode.HIDDEN)).toList()

        assertEquals(0, events.size)
    }

    @Test
    fun failedDoesNotEmit() = runTest {
        val events = syncSucceededEvents(flowOf(SyncButtonMode.SYNCING, SyncButtonMode.FAILED)).toList()

        assertEquals(0, events.size)
    }

    @Test
    fun onSyncSucceededCallsBackWhenControllerStateTurnsDone() {
        val controller = SyncButtonController(InMemorySyncButtonPositionStore(), onRetry = {}, onOpenSyncPage = null)
        var refreshes = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalSyncButtonController provides controller) {
                OnSyncSucceeded { refreshes++ }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, refreshes)

        composeRule.runOnIdle { controller.state = SyncIndicatorState(mode = SyncButtonMode.SYNCING, total = 2, unsent = 1) }
        composeRule.waitForIdle()
        assertEquals(0, refreshes)

        composeRule.runOnIdle { controller.state = SyncIndicatorState(mode = SyncButtonMode.DONE, total = 2, unsent = 0) }
        composeRule.waitForIdle()
        assertEquals(1, refreshes)

        composeRule.runOnIdle { controller.state = SyncIndicatorState(mode = SyncButtonMode.HIDDEN) }
        composeRule.waitForIdle()
        assertEquals(1, refreshes)
    }

    @Test
    fun onSyncSucceededIsNoOpWithoutController() {
        var refreshes = 0
        composeRule.setContent { OnSyncSucceeded { refreshes++ } }
        composeRule.waitForIdle()
        assertEquals(0, refreshes)
    }
}
