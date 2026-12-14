package id.dagara.app.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.DataSourceStatus
import id.dagara.app.data.sync.OfflineConnectionStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.cash.CashReconciliationUiState
import id.dagara.app.ui.cashier.session.CashierCashSessionScreen
import id.dagara.app.ui.components.notifications.AppNotifier
import id.dagara.app.ui.components.notifications.ConnectionToastEvent
import id.dagara.app.ui.components.notifications.ConnectionTransitionTracker
import id.dagara.app.ui.components.notifications.InlineAlert
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.components.notifications.NotificationTone
import id.dagara.app.ui.components.notifications.OfflineMicroIndicator
import id.dagara.app.ui.components.notifications.ReconnectSyncTracker
import id.dagara.app.ui.components.notifications.StatusBanner
import id.dagara.app.ui.components.notifications.StatusBannerHost
import id.dagara.app.ui.components.notifications.ToastCard
import id.dagara.app.ui.components.notifications.ToastItem
import id.dagara.app.ui.components.notifications.resolveStatusBanners
import id.dagara.app.ui.components.notifications.sanitizeNotificationCopy
import id.dagara.app.ui.dashboard.BackofficeGlobalStatusBanner
import id.dagara.app.ui.dashboard.resolveRoleStatusBadge
import id.dagara.app.ui.theme.NotificationTheme
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
@Config(sdk = [34], application = Application::class)
class AppFeedbackAndStatusBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun topFloatingCapsule_keepsErrorsPersistentWithRetryAction_untilDismissed() {
        var errorText by mutableStateOf<String?>("Server tidak merespons. Pastikan server aktif atau coba lagi nanti.")
        var retryCalls = 0

        composeRule.setContent {
            TbterminalappTheme {
                TopFloatingCapsule(
                    message = null,
                    error = errorText,
                    actionLabel = "Coba lagi",
                    onAction = { retryCalls++ },
                    onDismiss = { errorText = null },
                )
            }
        }

        composeRule.onNodeWithTag("top-floating-capsule").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(6_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top-floating-capsule").assertIsDisplayed()

        composeRule.onNodeWithTag("top-floating-capsule-action").performClick()
        assertEquals(1, retryCalls)
        composeRule.onNodeWithTag("top-floating-capsule").assertDoesNotExist()
    }

    @Test
    fun topFloatingCapsule_autoDismissesSuccess_withoutCloseButton() {
        var messageText by mutableStateOf<String?>("Pelanggan disimpan")

        composeRule.setContent {
            TbterminalappTheme {
                TopFloatingCapsule(
                    message = messageText,
                    onDismiss = { messageText = null },
                )
            }
        }

        composeRule.onNodeWithText("Pelanggan disimpan").assertIsDisplayed()
        composeRule.onNodeWithTag("top-floating-capsule-dismiss").assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(4_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top-floating-capsule").assertDoesNotExist()
    }

    @Test
    fun globalStatusBanner_hidesOnUnknownAndConnected_showsOnServerDeadOrOffline() {
        var status by mutableStateOf(OfflineStatus())

        composeRule.setContent {
            TbterminalappTheme {
                BackofficeGlobalStatusBanner(
                    offlineStatus = status,
                    onClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("backoffice-global-status-banner").assertDoesNotExist()

        status = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("backoffice-global-status-banner").assertDoesNotExist()

        status = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.UNREACHABLE)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Server terputus. Data tersimpan di perangkat.").assertIsDisplayed()

        status = OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tidak ada koneksi internet. Data tersimpan di perangkat.").assertIsDisplayed()
    }

    @Test
    fun statusBanner_stacksMaxTwo_mostSevereOnTop_andLoginHidesSyncFailed() {
        val status = OfflineStatus(
            isInternetOnline = true,
            backendStatus = BackendStatus.UNREACHABLE,
            dataSourceStatus = DataSourceStatus.LOCAL_ONLY,
            failedSyncCount = 2,
            pendingSyncCount = 3,
        )

        val nonAuthBanners = resolveStatusBanners(status, isLoginScreen = false)
        assertEquals(2, nonAuthBanners.size)
        assertEquals("2 transaksi gagal sinkron.", nonAuthBanners[0].message)
        assertEquals("Server terputus. Data tersimpan di perangkat.", nonAuthBanners[1].message)

        val loginBanners = resolveStatusBanners(status, isLoginScreen = true)
        assertEquals(1, loginBanners.size)
        assertEquals("Server terputus. Data tersimpan di perangkat.", loginBanners[0].message)
    }

    @Test
    fun appNotifier_deduplicatesByKey_capsAtThree_andSuppressesNetworkErrorWhenServerDown() {
        val notifier = AppNotifier()

        notifier.success(title = "Pelanggan disimpan", key = "customer_save")
        notifier.success(title = "Pelanggan diperbarui", key = "customer_save")
        assertEquals(1, notifier.toasts.value.size)
        assertEquals("Pelanggan diperbarui", notifier.toasts.value.first().title)

        notifier.success(title = "A")
        notifier.success(title = "B")
        notifier.success(title = "C")
        assertEquals(3, notifier.toasts.value.size)

        notifier.isServerUnavailable = true
        val suppressedId = notifier.error(title = "Server tidak merespons")
        assertNull(suppressedId)
        assertEquals(3, notifier.toasts.value.size)

        val validationId = notifier.error(title = "Pembayaran gagal", key = "payment_fail")
        assertTrue(validationId != null)
        assertEquals(3, notifier.toasts.value.size)
    }

    @Test
    fun reconnectSyncTracker_emitsToastOnlyWhenSyncedCountPositive() {
        val trackerWithoutPending = ReconnectSyncTracker()
        assertNull(
            trackerWithoutPending.onStatus(
                OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE, pendingSyncCount = 0)
            )
        )
        assertNull(
            trackerWithoutPending.onStatus(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, pendingSyncCount = 0)
            )
        )

        val trackerWithPending = ReconnectSyncTracker()
        assertNull(
            trackerWithPending.onStatus(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.UNREACHABLE, pendingSyncCount = 3)
            )
        )
        assertEquals(
            "Tersambung kembali. 3 transaksi disinkronkan.",
            trackerWithPending.onStatus(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, pendingSyncCount = 0)
            ),
        )
        assertNull(
            trackerWithPending.onStatus(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, pendingSyncCount = 0)
            )
        )
    }

    @Test
    fun inlineAlert_hasNoCloseButton_andShowsLoadingStateDuringRetry_revertsOnFailure() {
        var retrying by mutableStateOf(false)

        composeRule.setContent {
            TbterminalappTheme {
                InlineAlert(
                    title = "Gagal memuat data",
                    description = "Server sedang gangguan.",
                    isRetrying = retrying,
                    onRetry = { retrying = true },
                )
            }
        }

        composeRule.onNodeWithTag("inline-alert").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()
        composeRule.onNodeWithTag("toast-dismiss").assertDoesNotExist()

        composeRule.onNodeWithTag("inline-alert-action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mencoba…").assertIsDisplayed()

        retrying = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Coba lagi").assertIsDisplayed()
    }

    @Test
    fun sanitizeNotificationCopy_stripsExclamationAndApology() {
        assertEquals("Pelanggan disimpan", sanitizeNotificationCopy("pelanggan disimpan!"))
        assertEquals("Server tidak merespons", sanitizeNotificationCopy("Maaf, server tidak merespons!"))
        assertEquals("Gagal memuat data", sanitizeNotificationCopy("Mohon maaf - gagal memuat data!"))
    }

    @Test
    fun roleStatusBadge_reflectsRealConnectionAndSyncState() {
        assertEquals(
            "Online",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED),
                onlineLabel = "Online",
            ).text,
        )
        assertEquals(
            "Server Terputus",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.UNREACHABLE),
                onlineLabel = "Online",
            ).text,
        )
        assertEquals(
            "Offline · Mode lokal",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE),
                onlineLabel = "Online",
            ).text,
        )
        assertEquals(
            "Sync Gagal (3)",
            resolveRoleStatusBadge(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, failedSyncCount = 3),
                onlineLabel = "Online",
            ).text,
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h640dp-mdpi")
    fun captureNotificationStyleShowcase() {
        composeRule.setContent {
            TbterminalappTheme {
                val colors = NotificationTheme.colors
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.canvas)
                        .padding(top = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Column {
                        Text(
                            text = "Banner status",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.iconMuted,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                        )
                        StatusBannerHost(
                            offlineStatus = OfflineStatus(
                                isInternetOnline = true,
                                backendStatus = BackendStatus.UNREACHABLE,
                                failedSyncCount = 2,
                            ),
                            onBannerClick = {},
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Toast",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.iconMuted,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToastCard(
                                item = ToastItem(
                                    id = "s1",
                                    key = "s1",
                                    tone = NotificationTone.SUCCESS,
                                    title = "Pelanggan disimpan",
                                ),
                                onDismiss = {},
                            )
                            ToastCard(
                                item = ToastItem(
                                    id = "w1",
                                    key = "w1",
                                    tone = NotificationTone.WARNING,
                                    title = "Mode kas lokal aktif",
                                ),
                                onDismiss = {},
                            )
                            ToastCard(
                                item = ToastItem(
                                    id = "e1",
                                    key = "e1",
                                    tone = NotificationTone.ERROR,
                                    title = "Server tidak merespons",
                                    actionLabel = "Coba lagi",
                                    onAction = { true },
                                    showCloseButton = true,
                                    persistent = true,
                                ),
                                onDismiss = {},
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Alert bawah (Owner)",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.iconMuted,
                        )
                        InlineAlert(
                            title = "Gagal memuat data",
                            description = "Server sedang gangguan.",
                            elevated = true,
                            onRetry = {},
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Saat mencoba ulang",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.iconMuted,
                        )
                        InlineAlert(
                            title = "Gagal memuat data",
                            description = "Server sedang gangguan.",
                            isRetrying = true,
                            elevated = true,
                            onRetry = {},
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/notif_style_showcase_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test
    fun connectionTransitionTracker_emitsTransientToastOnDisconnectAndReconnect_withoutSpam() {
        val tracker = ConnectionTransitionTracker()

        // Initial UNKNOWN or CONNECTED should stay quiet
        assertTrue(tracker.onStatus(OfflineStatus()).isEmpty())
        assertTrue(
            tracker.onStatus(
                OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED)
            ).isEmpty()
        )

        // Transition to offline emits 1 warning toast; repeating unchanged state emits nothing
        val disconnectEvents = tracker.onStatus(
            OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE, pendingSyncCount = 2)
        )
        assertEquals(
            listOf(
                ConnectionToastEvent.Warning(
                    title = "Tidak ada koneksi internet. Data tersimpan di perangkat.",
                    key = "connection_status",
                )
            ),
            disconnectEvents,
        )
        assertTrue(
            tracker.onStatus(
                OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE, pendingSyncCount = 2)
            ).isEmpty()
        )

        // Transition back to connected after queue drains emits 1 synced success toast
        val reconnectEvents = tracker.onStatus(
            OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, pendingSyncCount = 0)
        )
        assertEquals(
            listOf(
                ConnectionToastEvent.Success(
                    title = "Tersambung kembali. 2 transaksi disinkronkan.",
                    key = "connection_status",
                )
            ),
            reconnectEvents,
        )
    }

    @Test
    fun offlineMicroIndicator_hidesWhenConnected_showsMinimalPillWhenOfflineOrFailed() {
        var status by mutableStateOf(
            OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED)
        )

        composeRule.setContent {
            TbterminalappTheme {
                OfflineMicroIndicator(offlineStatus = status, onClick = {})
            }
        }

        composeRule.onNodeWithTag("offline-micro-indicator").assertDoesNotExist()

        status = OfflineStatus(isInternetOnline = false, backendStatus = BackendStatus.UNREACHABLE)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("offline-micro-indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Offline").assertIsDisplayed()

        status = OfflineStatus(isInternetOnline = true, backendStatus = BackendStatus.CONNECTED, failedSyncCount = 2)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sync gagal").assertIsDisplayed()
    }

    @Test
    fun offlineMicroIndicator_iconOnlyMode_hidesTextLabel() {
        composeRule.setContent {
            TbterminalappTheme {
                OfflineMicroIndicator(
                    offlineStatus = OfflineStatus(
                        isInternetOnline = false,
                        backendStatus = BackendStatus.UNREACHABLE,
                    ),
                    iconOnly = true,
                    onClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("offline-micro-indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Offline").assertDoesNotExist()
    }

    @Test
    fun appNotifier_suppressesAndDeduplicatesLocalCashFallback_againstConnectionToast() {
        val notifier = AppNotifier()
        notifier.isConnectionOfflineOrUnreachable = true

        // Passive fallback notices are suppressed when connection is already offline/unreachable
        assertNull(
            notifier.warning(
                title = "Sesi kas aktif dari data lokal. Server tidak tersambung. Transaksi akan disimpan lokal."
            )
        )
        assertNull(
            notifier.error(
                title = "Mode kas lokal aktif. Buka sesi lokal untuk mulai transaksi offline."
            )
        )
        assertTrue(notifier.toasts.value.isEmpty())

        // Explicit user action confirmation must still show
        val openToastId = notifier.success(
            title = "Sesi kas lokal berhasil dibuka. Belum tersinkron ke server."
        )
        assertTrue(openToastId.isNotBlank())
        assertEquals(1, notifier.toasts.value.size)

        // Race case: local fallback fires before OfflineStatus flips, then connection_status arrives
        val raceNotifier = AppNotifier()
        raceNotifier.isConnectionOfflineOrUnreachable = false
        val firstId = raceNotifier.warning(
            title = "Sesi kas aktif dari data lokal. Server tidak tersambung."
        )
        assertTrue(firstId != null)
        assertEquals(1, raceNotifier.toasts.value.size)

        raceNotifier.warning(
            title = "Server terputus. Data tersimpan di perangkat.",
            key = "connection_status",
        )
        assertEquals(1, raceNotifier.toasts.value.size)
        assertEquals(
            "Server terputus. Data tersimpan di perangkat.",
            raceNotifier.toasts.value.first().title,
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureInContextServerDeadNotificationOnKasPhone() {
        val state = CashReconciliationUiState(
            activeSession = CashSession(
                id = "ses-1",
                userId = "kasir-1",
                userName = "Andi",
                openedAt = "2026-12-07T08:00:00+07:00",
                closedAt = null,
                openingCash = BigDecimal("200000"),
                closingCash = null,
                systemCash = BigDecimal("350000"),
                difference = null,
                totalExpenses = BigDecimal.ZERO,
                totalCashIn = BigDecimal.ZERO,
                notes = null,
                status = "OPEN",
            ),
        )

        composeRule.setContent {
            TbterminalappTheme {
                CompositionLocalProvider(
                    LocalOfflineStatus provides OfflineStatus(
                        isInternetOnline = false,
                        backendStatus = BackendStatus.UNREACHABLE,
                    ),
                ) {
                    CashierCashSessionScreen(
                        modifier = Modifier.fillMaxSize(),
                        cashierName = "Andi",
                        uiState = state,
                        onOpeningCashChanged = {},
                        onOpenSession = {},
                        onClosingCashChanged = {},
                        onClosingNotesChanged = {},
                        onCloseSession = {},
                        onShowExpenseDialog = {},
                        onTransactionHistoryClick = {},
                        onRetry = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/notif_kas_server_dead_phone.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }
}
