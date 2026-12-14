package id.dagara.app.ui.sync

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerSyncCenterScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureSyncCenterPhoneQueue() {
        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = sampleOwnerSyncState(),
                    onRetryItem = {},
                    onMarkConflictReviewed = {},
                    onRetryAllPending = {},
                    onRetryAllFailed = {},
                    onDismissMessage = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_sync_phone_queue.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h1400dp-mdpi")
    fun captureSyncCenterPhoneQueueFull() {
        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = sampleOwnerSyncState(),
                    onRetryItem = {},
                    onMarkConflictReviewed = {},
                    onRetryAllPending = {},
                    onRetryAllFailed = {},
                    onDismissMessage = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_sync_phone_queue_full.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureSyncCenterPhoneEmpty() {
        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = SyncCenterUiState(
                        totalSyncedToday = 14,
                        isInitialLoading = false,
                        canRetry = true
                    ),
                    onRetryItem = {},
                    onMarkConflictReviewed = {},
                    onRetryAllPending = {},
                    onRetryAllFailed = {},
                    onDismissMessage = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_sync_phone_empty.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureSyncCenterTablet() {
        composeRule.setContent {
            TbterminalappTheme {
                SyncCenterScreen(
                    uiState = sampleOwnerSyncState(),
                    onRetryItem = {},
                    onMarkConflictReviewed = {},
                    onRetryAllPending = {},
                    onRetryAllFailed = {},
                    onDismissMessage = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_sync_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
