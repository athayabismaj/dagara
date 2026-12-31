package id.dagara.app.ui.dashboard.admin

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.annotation.StringRes
import id.dagara.app.R
import id.dagara.app.ui.dashboard.BackofficeSection

internal val LocalAdminDestinationNavigator = staticCompositionLocalOf<((AdminDestination) -> Unit)?> { null }

internal fun AdminDestination.isBackofficeRootDestination(): Boolean = when (this) {
    AdminDestination.Dashboard,
    AdminDestination.TransactionsHub,
    AdminDestination.FinanceHub,
    AdminDestination.StockHub -> true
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
    DataTransfer,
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
    AppLock,
    ReceiptSettings,
    TaxSettings,
    PaymentSettings,
    DocumentSettings,
    CashierDiscount,
    CashRounding,
    BusinessHours,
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
    AdminDestination.DataTransfer,
    AdminDestination.Settings,
    AdminDestination.StoreSettings,
    AdminDestination.DeviceSettings,
    AdminDestination.AppLock,
    AdminDestination.ReceiptSettings,
    AdminDestination.TaxSettings,
    AdminDestination.PaymentSettings,
    AdminDestination.DocumentSettings,
    AdminDestination.CashierDiscount,
    AdminDestination.CashRounding,
    AdminDestination.BusinessHours,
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
    AdminDestination.CashSessionHistory -> "Riwayat kas"
    AdminDestination.CashExpenses -> "Pengeluaran kas"
    AdminDestination.Reports -> "Laporan"
    AdminDestination.ExportData -> "Ekspor data"
    AdminDestination.ImportData -> "Impor data"
    AdminDestination.DataTransfer -> "Impor & ekspor data"
    AdminDestination.OperationalAudit -> "Riwayat aktivitas"
    AdminDestination.ActiveSessions -> "Sesi login aktif"
    AdminDestination.UserManagement -> "Pengguna & akses"
    AdminDestination.SyncCenter -> "Pengiriman data"
    AdminDestination.SyncReviews -> "Perlu ditinjau"
    AdminDestination.Settings -> "Pengaturan aplikasi"
    AdminDestination.StoreSettings -> "Identitas toko"
    AdminDestination.DeviceSettings -> "Printer & pemindai"
    AdminDestination.AppLock -> "Kunci aplikasi"
    AdminDestination.ReceiptSettings -> "Tampilan struk"
    AdminDestination.TaxSettings -> "Pajak"
    AdminDestination.PaymentSettings -> "Pembayaran"
    AdminDestination.DocumentSettings -> "Faktur & surat jalan"
    AdminDestination.CashierDiscount -> "Diskon kasir"
    AdminDestination.CashRounding -> "Pembulatan tunai"
    AdminDestination.BusinessHours -> "Jam buka toko"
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
