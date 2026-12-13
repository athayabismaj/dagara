package com.tbterminal.app.ui.csvimport

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.v1.ImportRepository
import com.tbterminal.app.ui.dashboard.owner.DashboardNavDestination
import com.tbterminal.app.ui.dashboard.owner.OwnerDataImportScreen

@Composable
fun OwnerDataImportRoute(
    importRepository: ImportRepository,
    inventoryRepository: InventoryRepository,
    onProductsCommitted: () -> Unit,
    onBack: () -> Unit,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onStockClick: () -> Unit,
    viewModel: CsvImportViewModel = viewModel(
        factory = CsvImportViewModel.factory(
            importRepository = importRepository,
            inventoryRepository = inventoryRepository,
            onProductsCommitted = onProductsCommitted,
        )
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingTemplateBytes by remember { mutableStateOf<ByteArray?>(null) }

    val saveTemplateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val bytes = pendingTemplateBytes
        pendingTemplateBytes = null
        if (uri != null && bytes != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.isSuccess
            if (!saved) {
                viewModel.reportFileReadError("Gagal menyimpan file template CSV.")
            }
        }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) {
                viewModel.onCsvFilePicked(resolveDisplayName(context, uri), bytes)
            } else {
                viewModel.reportFileReadError("Gagal membaca file CSV yang dipilih.")
            }
        }
    }

    OwnerDataImportScreen(
        uiState = uiState,
        onSelectType = viewModel::selectType,
        onSelectOutlet = viewModel::selectOutlet,
        onDownloadTemplateClick = {
            viewModel.downloadTemplateBytes { bytes, filename ->
                pendingTemplateBytes = bytes
                saveTemplateLauncher.launch(filename)
            }
        },
        onPickCsvClick = {
            openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
        },
        onCommitImportClick = viewModel::commitImport,
        onDismissMessage = viewModel::clearMessages,
        onBack = onBack,
        onNavSelect = { dest ->
            when (dest) {
                DashboardNavDestination.BERANDA -> onDashboardClick()
                DashboardNavDestination.TRANSAKSI -> onTransactionsClick()
                DashboardNavDestination.KEUANGAN -> onFinanceClick()
                DashboardNavDestination.STOK -> onStockClick()
                DashboardNavDestination.MENU -> onBack()
            }
        },
    )
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
