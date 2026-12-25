package id.dagara.app.ui.dashboard.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import id.dagara.app.R
import id.dagara.app.ui.dashboard.BackofficeAdaptiveShell
import id.dagara.app.ui.dashboard.BackofficeSection
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName

internal val LocalAdminDestinationNavigator = staticCompositionLocalOf<((AdminDestination) -> Unit)?> { null }

@Composable
fun AdminDashboardShell(
    userName: String,
    role: String,
    activeDestination: AdminDestination,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit = onProductsClick,
    onProductCategoriesClick: () -> Unit = onProductsClick,
    onProductUnitsClick: () -> Unit = onProductsClick,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onSyncCenterClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit = {},
    onStockOpnameFormClick: () -> Unit = onStockOpnameClick,
    onIncomingGoodsClick: () -> Unit = {},
    onIncomingGoodsFormClick: () -> Unit = onIncomingGoodsClick,
    onSuppliersClick: () -> Unit = onIncomingGoodsClick,
    onPurchaseHistoryClick: () -> Unit = onIncomingGoodsClick,
    onStockReportClick: () -> Unit = onReportsClick,
    onSupplierDebtsClick: () -> Unit = {},
    onCashSessionHistoryClick: () -> Unit = onCashReconciliationClick,
    onCashReconciliationDetailClick: () -> Unit = onCashReconciliationClick,
    onCashExpensesClick: () -> Unit = onCashReconciliationClick,
    onReceivablesClick: () -> Unit = {},
    onReceivablePaymentsClick: () -> Unit = onReceivablesClick,
    onCustomersClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onUserManagementClick: () -> Unit = {},
    onSecurityLogClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onStoreSettingsClick: () -> Unit = onSettingsClick,
    onDeviceSettingsClick: () -> Unit = onSettingsClick,
    pageTitle: String? = null,
    onBack: (() -> Unit)? = null,
    showPageHeader: Boolean = true,
    showBottomBar: Boolean = true,
    topBarActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    onLogout: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    fun navigateOrFallback(destination: AdminDestination, fallback: () -> Unit): () -> Unit = {
        destinationNavigator?.invoke(destination) ?: fallback()
    }

    fun selectSection(section: BackofficeSection) {
        when (section) {
            BackofficeSection.HOME -> navigateOrFallback(AdminDestination.Dashboard, onDashboardClick)()
            BackofficeSection.TRANSACTIONS -> navigateOrFallback(AdminDestination.TransactionsHub, onSalesTransactionsClick)()
            BackofficeSection.FINANCE -> navigateOrFallback(AdminDestination.FinanceHub, onReceivablesClick)()
            BackofficeSection.STOCK -> navigateOrFallback(AdminDestination.StockHub, onProductsClick)()
            BackofficeSection.MENU -> navigateOrFallback(AdminDestination.MoreHub, onSettingsClick)()
        }
    }

    if (!AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) {
        val cashierDestination = activeDestination.toCashierDestination()
        CashierDashboardShell(
            userName = userName,
            role = role,
            activeDestination = cashierDestination,
            pageTitle = pageTitle,
            onDashboardClick = navigateOrFallback(AdminDestination.Dashboard, onDashboardClick),
            onPosClick = navigateOrFallback(AdminDestination.NewTransaction, onSalesTransactionsClick),
            onCashSessionClick = navigateOrFallback(AdminDestination.CashierCashSession, onCashReconciliationClick),
            onTransactionHistoryClick = navigateOrFallback(AdminDestination.CashierTransactionHistory, onSalesTransactionsClick),
            onStockCheckClick = navigateOrFallback(AdminDestination.Products, onProductsClick),
            onReceivablesClick = navigateOrFallback(AdminDestination.Receivables, onReceivablesClick),
            onCustomersClick = navigateOrFallback(AdminDestination.Customers, onCustomersClick),
            onReceivablePaymentsClick = navigateOrFallback(AdminDestination.ReceivablePayments, onReceivablePaymentsClick),
            onProfileClick = navigateOrFallback(AdminDestination.Profile, onProfileClick),
            onSettingsClick = navigateOrFallback(AdminDestination.Settings, onSettingsClick),
            onLogout = onLogout,
            showProfileMenu = activeDestination.isCashierPrimaryDestination(),
            topBarActions = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    topBarActions()
                }
            },
            showBottomBar = showBottomBar,
            content = content,
        )
        return
    }

    val storeName = LocalStoreIdentity.current.displayStoreName()
    BackofficeAdaptiveShell(
        userName = userName,
        role = role,
        activeSection = activeDestination.backofficeSection(role),
        onSectionSelected = ::selectSection,
        onProfileClick = navigateOrFallback(AdminDestination.Profile, onProfileClick),
        onSettingsClick = navigateOrFallback(AdminDestination.Settings, onSettingsClick),
        onSyncCenterClick = navigateOrFallback(AdminDestination.SyncCenter, onSyncCenterClick),
        onReportsClick = navigateOrFallback(AdminDestination.Reports, onReportsClick),
        onLogout = onLogout,
        pageTitle = pageTitle ?: activeDestination.backofficePageTitleRes()?.let { stringResource(it) }
            ?: activeDestination.backofficeHeaderTitle(role),
        pageSubtitle = activeDestination.backofficeHeaderSubtitle(role, storeName),
        onBack = onBack,
        topBarActions = topBarActions,
        showPageHeader = showPageHeader,
        showProfileMenu = activeDestination.isBackofficeRootDestination(),
        showBottomBar = showBottomBar && activeDestination.isBackofficeRootDestination(),
        isRootDestination = activeDestination.isBackofficeRootDestination(),
    ) { contentModifier ->
        content(contentModifier)
    }
}

internal fun AdminDestination.toCashierDestination(): CashierDestination = when (this) {
    AdminDestination.NewTransaction,
    AdminDestination.Products,
    AdminDestination.ProductsRestock -> CashierDestination.Pos
    AdminDestination.CashierCashSession,
    AdminDestination.CashReconciliation,
    AdminDestination.CashSessionHistory,
    AdminDestination.CashReconciliationDetail,
    AdminDestination.CashExpenses -> CashierDestination.CashSession
    AdminDestination.CashierTransactionHistory,
    AdminDestination.SalesTransactions -> CashierDestination.TransactionHistory
    AdminDestination.Receivables,
    AdminDestination.OpeningReceivableForm,
    AdminDestination.AdjustmentReceivableForm -> CashierDestination.Receivables
    AdminDestination.ReceivablePayments -> CashierDestination.ReceivablePayments
    AdminDestination.Customers,
    AdminDestination.CustomerForm -> CashierDestination.Customers
    AdminDestination.Profile -> CashierDestination.Profile
    AdminDestination.Settings,
    AdminDestination.DeviceSettings -> CashierDestination.Settings
    AdminDestination.MoreHub -> CashierDestination.Menu
    else -> CashierDestination.Dashboard
}

internal fun AdminDestination.isBackofficeRootDestination(): Boolean = when (this) {
    AdminDestination.Dashboard,
    AdminDestination.TransactionsHub,
    AdminDestination.FinanceHub,
    AdminDestination.StockHub -> true
    else -> false
}

internal fun AdminDestination.isCashierPrimaryDestination(): Boolean = when (this) {
    AdminDestination.Dashboard,
    AdminDestination.NewTransaction,
    AdminDestination.CashierCashSession,
    AdminDestination.CashierTransactionHistory,
    AdminDestination.Receivables,
    AdminDestination.MoreHub -> true
    else -> false
}

enum class AdminDestination {
    Dashboard,
    TransactionsHub,
    FinanceHub,
    StockHub,
    MoreHub,
    NewTransaction,
    CashierCashSession,
    CashierTransactionHistory,
    CashReconciliation,
    SalesTransactions,
    Reports,
    ExportData,
    ImportData,
    Products,

    /** Daftar produk yang sudah tersaring Perlu restok. */
    ProductsRestock,
    AddProduct,
    ProductCategories,
    ProductUnits,
    PriceManagement,
    StockOpname,
    StockOpnameForm,
    IncomingGoodsForm,
    Suppliers,
    SupplierForm,
    PurchaseHistory,
    StockReport,
    SupplierDebts,
    OpeningSupplierDebtForm,
    AdjustmentSupplierDebtForm,
    CashSessionHistory,
    CashReconciliationDetail,
    CashExpenses,
    Receivables,
    ReceivablePayments,
    OpeningReceivableForm,
    AdjustmentReceivableForm,
    Customers,
    CustomerForm,
    Quotations,
    OperationalAudit,
    ActiveSessions,
    SyncCenter,
    SyncReviews,
    UserManagement,
    Profile,
    Settings,
    StoreSettings,
    DeviceSettings,
    ReceiptSettings,
    TaxSettings,
    PaymentSettings,
    DocumentSettings,
    CashierRules,
    CashierDevices,
    SetupGuide,
    Help,
    About,
}

private val ownerMenuDestinations = setOf(
    AdminDestination.MoreHub,
    AdminDestination.Customers,
    AdminDestination.CustomerForm,
    AdminDestination.Quotations,
    AdminDestination.Suppliers,
    AdminDestination.SupplierForm,
    AdminDestination.ExportData,
    AdminDestination.ImportData,
    AdminDestination.Settings,
    AdminDestination.StoreSettings,
    AdminDestination.DeviceSettings,
    AdminDestination.ReceiptSettings,
    AdminDestination.TaxSettings,
    AdminDestination.PaymentSettings,
    AdminDestination.DocumentSettings,
    AdminDestination.CashierRules,
    AdminDestination.CashierDevices,
    AdminDestination.SetupGuide,
    AdminDestination.Help,
    AdminDestination.About,
    AdminDestination.SyncCenter,
    AdminDestination.SyncReviews,
    AdminDestination.OperationalAudit,
    AdminDestination.ActiveSessions,
    AdminDestination.UserManagement,
    AdminDestination.Profile,
)

/** Single source of truth for destination-to-primary-section mapping. */
internal fun AdminDestination.backofficeSection(@Suppress("UNUSED_PARAMETER") role: String? = null): BackofficeSection {
    if (this in ownerMenuDestinations) return BackofficeSection.MENU
    return when (this) {
    AdminDestination.Dashboard -> BackofficeSection.HOME
    AdminDestination.TransactionsHub,
    AdminDestination.NewTransaction,
    AdminDestination.SalesTransactions,
    AdminDestination.PurchaseHistory,
    AdminDestination.IncomingGoodsForm -> BackofficeSection.TRANSACTIONS
    AdminDestination.FinanceHub,
    AdminDestination.Receivables,
    AdminDestination.ReceivablePayments,
    AdminDestination.OpeningReceivableForm,
    AdminDestination.AdjustmentReceivableForm,
    AdminDestination.SupplierDebts,
    AdminDestination.OpeningSupplierDebtForm,
    AdminDestination.AdjustmentSupplierDebtForm,
    AdminDestination.CashReconciliation,
    AdminDestination.CashSessionHistory,
    AdminDestination.CashReconciliationDetail,
    AdminDestination.CashExpenses,
    AdminDestination.Reports -> BackofficeSection.FINANCE
    AdminDestination.StockHub,
    AdminDestination.Products,
    AdminDestination.ProductsRestock,
    AdminDestination.AddProduct,
    AdminDestination.ProductCategories,
    AdminDestination.ProductUnits,
    AdminDestination.PriceManagement,
    AdminDestination.StockOpname,
    AdminDestination.StockOpnameForm,
    AdminDestination.StockReport -> BackofficeSection.STOCK
    else -> BackofficeSection.MENU
    }
}

/** Child pages name the actual task, not the navigation group. Hub/account titles come from the shell. */
internal fun AdminDestination.backofficePageTitle(): String? = when (this) {
    AdminDestination.Dashboard, AdminDestination.TransactionsHub, AdminDestination.FinanceHub,
    AdminDestination.StockHub, AdminDestination.MoreHub -> null
    AdminDestination.Profile -> "Profil"
    AdminDestination.SalesTransactions, AdminDestination.CashierTransactionHistory -> "Penjualan"
    AdminDestination.PurchaseHistory -> "Pembelian"
    AdminDestination.Products, AdminDestination.ProductsRestock -> "Produk"
    AdminDestination.AddProduct -> "Tambah produk"
    AdminDestination.ProductCategories -> "Kategori"
    AdminDestination.ProductUnits -> "Satuan"
    AdminDestination.PriceManagement -> "Harga & margin"
    AdminDestination.StockReport, AdminDestination.StockOpname -> "Stok"
    AdminDestination.StockOpnameForm -> "Sesuaikan stok"
    AdminDestination.IncomingGoodsForm -> "Barang masuk"
    AdminDestination.Suppliers -> "Supplier"
    AdminDestination.SupplierForm -> "Form supplier"
    AdminDestination.Customers, AdminDestination.CustomerForm -> "Pelanggan"
    AdminDestination.Quotations -> "Penawaran"
    AdminDestination.Receivables -> "Piutang pelanggan"
    AdminDestination.OpeningReceivableForm -> "Saldo awal piutang"
    AdminDestination.AdjustmentReceivableForm -> "Penyesuaian piutang"
    AdminDestination.ReceivablePayments -> "Pembayaran piutang"
    AdminDestination.SupplierDebts -> "Hutang supplier"
    AdminDestination.OpeningSupplierDebtForm -> "Saldo awal hutang"
    AdminDestination.AdjustmentSupplierDebtForm -> "Penyesuaian hutang"
    AdminDestination.CashReconciliation, AdminDestination.CashierCashSession -> "Kas harian"
    AdminDestination.CashReconciliationDetail -> "Cocokkan kas"
    AdminDestination.CashSessionHistory -> "Riwayat kas"
    AdminDestination.CashExpenses -> "Pengeluaran kas"
    AdminDestination.Reports -> "Laporan"
    AdminDestination.ExportData -> "Ekspor data"
    AdminDestination.ImportData -> "Impor data"
    AdminDestination.OperationalAudit -> "Riwayat aktivitas"
    AdminDestination.ActiveSessions -> "Sesi login aktif"
    AdminDestination.UserManagement -> "Pengguna & akses"
    AdminDestination.SyncCenter -> "Sinkronisasi"
    AdminDestination.SyncReviews -> "Perlu ditinjau"
    AdminDestination.Settings -> "Pengaturan aplikasi"
    AdminDestination.StoreSettings -> "Identitas toko"
    AdminDestination.DeviceSettings -> "Perangkat & printer"
    AdminDestination.ReceiptSettings -> "Tampilan struk"
    AdminDestination.TaxSettings -> "Pajak"
    AdminDestination.PaymentSettings -> "Pembayaran"
    AdminDestination.DocumentSettings -> "Faktur & surat jalan"
    AdminDestination.CashierRules -> "Aturan kasir"
    AdminDestination.CashierDevices -> "Perangkat kasir"
    AdminDestination.SetupGuide -> "Panduan memulai"
    AdminDestination.Help -> "Bantuan & dukungan"
    AdminDestination.About -> "Tentang Dagara"
    AdminDestination.NewTransaction -> "Transaksi baru"
}

@StringRes
internal fun AdminDestination.backofficePageTitleRes(): Int? = when (this) {
    AdminDestination.Profile -> R.string.profile_title
    AdminDestination.UserManagement -> R.string.owner_menu_users
    AdminDestination.Reports -> R.string.owner_menu_reports
    AdminDestination.ExportData -> R.string.owner_menu_export_data
    AdminDestination.Settings -> R.string.owner_menu_settings
    AdminDestination.StoreSettings -> R.string.owner_menu_store_settings
    AdminDestination.DeviceSettings -> R.string.owner_menu_device_settings
    AdminDestination.ReceiptSettings -> R.string.owner_menu_receipt_settings
    AdminDestination.SyncCenter -> R.string.owner_menu_sync
    AdminDestination.OperationalAudit -> R.string.owner_menu_activity
    AdminDestination.Quotations -> R.string.owner_menu_quotations
    else -> null
}

@Suppress("UNUSED_PARAMETER")
internal fun AdminDestination.backofficeHeaderTitle(role: String? = null): String? {
    return when (this) {
        AdminDestination.Dashboard -> "Dashboard"
        AdminDestination.TransactionsHub -> "Transaksi"
        AdminDestination.FinanceHub -> "Keuangan"
        AdminDestination.StockHub -> "Produk"
        AdminDestination.MoreHub -> "Menu"
        else -> null
    } ?: backofficePageTitle()
}

@Suppress("UNUSED_PARAMETER")
internal fun AdminDestination.backofficeHeaderSubtitle(
    role: String? = null,
    storeName: String = "",
): String = storeName.trim()
