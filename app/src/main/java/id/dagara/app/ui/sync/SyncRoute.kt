package id.dagara.app.ui.sync

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.cashier.sync.CashierSyncViewModel
import id.dagara.app.ui.cashier.sync.WorkManagerCashierSyncRunner
import id.dagara.app.ui.cashier.sync.syncItemShareText
import id.dagara.app.ui.settings.pages.Frame
import id.dagara.app.ui.settings.pages.SettingsPageHost
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.delay

/** Halaman Sinkronisasi untuk kedua peran: data di HP ini milik akun yang sedang masuk. */
@Composable
internal fun SyncRoute(
    host: SettingsPageHost,
    /** `null` = akun ini tidak memutuskan data yang perlu ditinjau. */
    onOpenReviews: (() -> Unit)?,
    onOpenReviewHistory: (() -> Unit)?,
) {
    val context = LocalContext.current
    val container = host.container
    val viewModel: CashierSyncViewModel = viewModel(
        factory = remember(container) {
            CashierSyncViewModel.factory(
                repository = container.cashierSyncRepository,
                runner = WorkManagerCashierSyncRunner(
                    appContext = context.applicationContext,
                    offlineSyncScheduler = container.offlineSyncScheduler,
                    syncManager = container.syncManager,
                    backendHealthMonitor = container.backendHealthMonitor,
                    syncEngine = container.v1SyncEngine,
                    ownerUserIdProvider = { container.sessionManager.resolveOwnerUserId() },
                ),
            )
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = rememberDagaraColors()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.onScreenResumed()
            while (true) {
                delay(CLOCK_TICK_MILLIS)
                viewModel.onClockTick()
            }
        }
    }

    val reviews = container.ownerSyncReviewRepository
    val reviewCount by reviews.pendingCountFlow.collectAsStateWithLifecycle()
    if (onOpenReviews != null) LaunchedEffect(reviews) { runSuspendCatching { reviews.getPendingCount() } }

    host.Frame("Sinkronisasi", colors) {
        SyncPageContent(
            state = state,
            colors = colors,
            onSendNow = viewModel::onSyncNowClick,
            onCheckConnection = viewModel::refreshServerStatus,
            onShare = { item -> context.shareText(item.title, syncItemShareText(item)) },
            onShareRawPayload = { item, payload -> context.shareText(item.title, payload) },
            onOpenReviews = onOpenReviews,
            reviewCount = reviewCount,
            onOpenReviewHistory = onOpenReviewHistory,
        )
    }
}

private fun Context.shareText(subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { startActivity(Intent.createChooser(send, "Bagikan ringkasan")) }
}

private const val CLOCK_TICK_MILLIS = 30_000L
