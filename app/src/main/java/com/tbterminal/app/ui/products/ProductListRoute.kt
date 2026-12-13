package com.tbterminal.app.ui.products

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.csv.CsvDecodeResult
import com.tbterminal.app.data.csv.CsvEncodingDecoder
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.navigation.LocalPendingProductSearch
import com.tbterminal.app.ui.dashboard.owner.OwnerBatchPriceTagModal
import com.tbterminal.app.ui.dashboard.owner.OwnerCsvImportPreviewDialog
import com.tbterminal.app.ui.dashboard.owner.OwnerDaftarProdukRoute

@Composable
fun AdminProductListScreen(
    name: String,
    role: String,
    inventoryRepository: InventoryRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onEditProductClick: (String) -> Unit,
    onProductDetailClick: (String) -> Unit,
    onCategoriesClick: () -> Unit,
    onUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit,
    thermalPrinterManager: com.tbterminal.app.data.printer.ThermalPrinterManager? = null,
    onBack: (() -> Unit)? = null,
    onStockClick: () -> Unit = onDashboardClick,
    viewModel: ProductListViewModel = viewModel(
        factory = ProductListViewModel.factory(inventoryRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingProductSearch = LocalPendingProductSearch.current
    var productToToggle by remember { mutableStateOf<ProductStock?>(null) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pendingProductSearch.value) {
        val barcodeQuery = pendingProductSearch.value
        if (!barcodeQuery.isNullOrBlank()) {
            pendingProductSearch.value = null
            isSearchExpanded = true
            viewModel.onSearchChanged(barcodeQuery)
        }
    }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }
    var showBatchPrintDialog by remember { mutableStateOf(false) }
    val openBatchPrint: () -> Unit = {
        viewModel.loadBatchPrintProducts()
        showBatchPrintDialog = true
    }
    val isFiltered = uiState.selectedCategory != ALL_PRODUCT_CATEGORIES
    val context = LocalContext.current
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) {
                when (val decoded = CsvEncodingDecoder.decode(bytes)) {
                    is CsvDecodeResult.Success -> {
                        if (decoded.csv.isNotBlank()) viewModel.previewCsv(decoded.csv)
                    }
                    is CsvDecodeResult.TooLarge -> viewModel.reportActionError(decoded.message)
                    is CsvDecodeResult.Invalid -> viewModel.reportActionError(decoded.message)
                }
            }
        }
    }

    OwnerDaftarProdukRoute(
        uiState = uiState,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.onSearchChanged("")
            }
        },
        onSearchChanged = viewModel::onSearchChanged,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onCategorySelected = viewModel::onCategorySelected,
        onStatusFilterChanged = viewModel::onStatusFilterChanged,
        onAddProductClick = onAddProductClick,
        onImportProductClick = {
            csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
        },
        onBatchPrintClick = openBatchPrint,
        onProductDetailClick = onProductDetailClick,
        onRefresh = viewModel::refreshFromFirstPage,
        onLoadNextPage = viewModel::nextPage,
        onRetryLoadMore = viewModel::loadProducts,
        onBack = onBack,
        onStockClick = onStockClick,
        onDashboardClick = onDashboardClick,
        onDismissMessage = viewModel::clearActionMessage
    )

    if (showBatchPrintDialog) {
        val batchSource = uiState.batchPrintProducts.ifEmpty { uiState.products }
        OwnerBatchPriceTagModal(
            products = batchSource,
            thermalPrinterManager = thermalPrinterManager,
            onDismissRequest = { showBatchPrintDialog = false },
        )
    }

    if (uiState.showImportDialog) {
        val preview = uiState.importPreview
        OwnerCsvImportPreviewDialog(
            preview = preview,
            isImporting = uiState.isImporting,
            onConfirm = viewModel::commitCsv,
            onDismiss = viewModel::dismissImport
        )
    }
}
