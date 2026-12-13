package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.repository.v1.ExportRepository
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.export.DataExportViewModel
import java.time.LocalDate

@Composable
internal fun OwnerDataExportRoute(
    exportRepository: ExportRepository,
    onDashboardClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onStockClick: () -> Unit,
    onBackToPrevious: (() -> Unit)? = null,
) {
    val viewModel: DataExportViewModel = viewModel(
        factory = DataExportViewModel.factory(exportRepository = exportRepository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageNavigation = LocalBackofficePageNavigation.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setScreenVisible(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setScreenVisible(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.setScreenVisible(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setScreenVisible(false)
        }
    }

    var pendingExport by remember { mutableStateOf<ExportCsvType?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val type = pendingExport
        pendingExport = null
        if (uri != null && type != null) {
            val output = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (output != null) {
                viewModel.exportCsv(type, output)
            } else {
                viewModel.notifyExportOpenFailed()
            }
        }
    }

    var pendingZipJobId by remember { mutableStateOf<String?>(null) }
    val zipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val jobId = pendingZipJobId
        pendingZipJobId = null
        if (uri != null && jobId != null) {
            val output = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (output != null) {
                viewModel.downloadFullExport(jobId, output)
            } else {
                viewModel.notifyExportOpenFailed()
            }
        }
    }

    val navigateBack: () -> Unit = onBackToPrevious ?: pageNavigation.onBack ?: {
        destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onDashboardClick()
    }

    val handleNavSelect: (DashboardNavDestination) -> Unit = { nav ->
        when (nav) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub) ?: onSalesTransactionsClick()
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onFinanceClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
            DashboardNavDestination.MENU -> navigateBack()
        }
    }

    OwnerDataExportScreen(
        uiState = uiState,
        onDateRangeChanged = viewModel::setDateRange,
        onDelimiterSelected = viewModel::setDelimiter,
        onExportCsv = { type ->
            if (!uiState.isExporting) {
                pendingExport = type
                exportLauncher.launch("${type.slug}-${uiState.startDate}-${uiState.endDate}.csv")
            }
        },
        onRequestFullExport = viewModel::requestFullExport,
        onRefreshFullExportStatus = viewModel::refreshJobStatus,
        onDownloadFullExport = { job ->
            if (uiState.downloadingExportId == null) {
                pendingZipJobId = job.id
                zipLauncher.launch("dagara-data-ekspor-${LocalDate.now()}.zip")
            }
        },
        onDismissFeedback = viewModel::clearFeedback,
        onBack = navigateBack,
        onNavSelect = handleNavSelect,
    )
}
