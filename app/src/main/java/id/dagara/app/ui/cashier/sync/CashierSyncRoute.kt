package id.dagara.app.ui.cashier.sync

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.repository.CashierSyncRepository
import id.dagara.app.data.sync.BackendHealthMonitor
import id.dagara.app.data.sync.OfflineSyncScheduler
import id.dagara.app.data.sync.SyncManager
import id.dagara.app.data.sync.v1.V1SyncEngine
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.dashboard.admin.AdminDashboardShell
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun CashierSyncRoute(
    name: String,
    role: String,
    cashierSyncRepository: CashierSyncRepository,
    offlineSyncScheduler: OfflineSyncScheduler,
    syncManager: SyncManager,
    backendHealthMonitor: BackendHealthMonitor,
    syncEngine: V1SyncEngine?,
    ownerUserIdProvider: () -> String?,
    onBack: () -> Unit,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val syncRunner = remember(context, offlineSyncScheduler, syncManager, backendHealthMonitor) {
        WorkManagerCashierSyncRunner(
            appContext = context,
            offlineSyncScheduler = offlineSyncScheduler,
            syncManager = syncManager,
            backendHealthMonitor = backendHealthMonitor,
            syncEngine = syncEngine,
            ownerUserIdProvider = ownerUserIdProvider,
        )
    }
    val activityContext = LocalContext.current
    val shareData: (CashierSyncItemUi) -> Unit = { item -> shareSyncPayload(activityContext, item) }
    val viewModel: CashierSyncViewModel = viewModel(
        factory = CashierSyncViewModel.factory(
            repository = cashierSyncRepository,
            runner = syncRunner,
        )
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withContext(Dispatchers.Default) {
                while (true) {
                    delay(30_000L)
                    viewModel.onClockTick()
                }
            }
        }
    }

    if (AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) {
        AdminDashboardShell(
            userName = name,
            role = role,
            activeDestination = AdminDestination.SyncCenter,
            pageTitle = "Sinkron Data",
            onBack = onBack,
            showPageHeader = true,
            showBottomBar = false,
            onDashboardClick = onDashboardClick,
            onProductsClick = onDashboardClick,
            onProfileClick = onProfileClick,
            onSettingsClick = onSettingsClick,
            onLogout = onLogout,
        ) { contentModifier ->
            CashierSyncScreen(
                uiState = uiState,
                onSyncNowClick = viewModel::onSyncNowClick,
                onRefreshServerStatus = viewModel::refreshServerStatus,
                onDismissFeedback = viewModel::clearFeedback,
                onShareData = shareData,
                onDeleteItem = viewModel::deleteItem,
                modifier = contentModifier,
            )
        }
    } else {
        CashierDashboardShell(
            userName = name,
            role = role,
            activeDestination = CashierDestination.SyncData,
            pageTitle = "Sinkron Data",
            showBottomBar = false,
            onBackClick = onBack,
            onDashboardClick = onDashboardClick,
            onPosClick = onPosClick,
            onCashSessionClick = onCashSessionClick,
            onTransactionHistoryClick = onTransactionHistoryClick,
            onProfileClick = onProfileClick,
            onSettingsClick = onSettingsClick,
            onSyncDataClick = {},
            onLogout = onLogout,
        ) { contentModifier ->
            CashierSyncScreen(
                uiState = uiState,
                onSyncNowClick = viewModel::onSyncNowClick,
                onRefreshServerStatus = viewModel::refreshServerStatus,
                onDismissFeedback = viewModel::clearFeedback,
                onShareData = shareData,
                onDeleteItem = viewModel::deleteItem,
                modifier = contentModifier,
            )
        }
    }
}

/** "Salin/Bagikan data": kirim payload JSON beku apa adanya lewat share sheet Android. */
private fun shareSyncPayload(context: Context, item: CashierSyncItemUi) {
    val payload = item.payloadJson?.takeIf(String::isNotBlank) ?: return
    val subject = listOfNotNull(item.title, item.documentNumber, item.errorCode).joinToString(" · ")
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, payload)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Salin/Bagikan data")) }
}
