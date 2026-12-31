package id.dagara.app.navigation

import androidx.navigation.NavHostController
import id.dagara.app.data.session.SessionManager
import java.net.URLDecoder
import java.net.URLEncoder

internal fun encodeRoutePathSegment(value: String): String =
    URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

internal fun decodeRoutePathSegment(value: String): String =
    runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

sealed interface AppRoute {
    data object AdminReceiptDetail : AppRoute {
        override val route = "admin/sales/receipt/{transactionId}"
        fun createRoute(transactionId: String) = "admin/sales/receipt/${encodeRoutePathSegment(transactionId)}"
    }
    val route: String

    data object Login : AppRoute {
        override val route = "login"
    }

    data object TenantSelection : AppRoute {
        override val route = "auth/tenant-selection"
    }

    data object ForceChangePassword : AppRoute {
        override val route = "auth/force-change-password"
    }

    data object ForgotPassword : AppRoute {
        override val route = "auth/forgot-password"
    }

    data object AccountSuspended : AppRoute {
        override val route = "auth/account-suspended"
    }

    data object Pin : AppRoute {
        override val route = "pin"
    }

    data object ResetPin : AppRoute {
        override val route = "reset_pin"
    }

    data object Dashboard : AppRoute {
        override val route = "dashboard"
    }

    data object BackofficeTransactions : AppRoute {
        override val route = "backoffice/transactions"
    }

    data object BackofficeFinance : AppRoute {
        override val route = "backoffice/finance"
    }

    data object BackofficeStock : AppRoute {
        override val route = "backoffice/stock"
    }

    data object BackofficeMore : AppRoute {
        override val route = "backoffice/more"
    }

    data object CashReconciliation : AppRoute {
        const val TAB_ARG = "tab"
        override val route = "admin/cash-reconciliation"
        val routePattern = "$route?$TAB_ARG={$TAB_ARG}"
        val shiftRoute = "$route?$TAB_ARG=shift"
        val pengeluaranRoute = "$route?$TAB_ARG=pengeluaran"
    }

    data object SalesTransactions : AppRoute {
        override val route = "admin/sales-transactions"
    }

    data object Quotations : AppRoute {
        override val route = "sales/quotations"
    }

    data object Reports : AppRoute {
        override val route = "admin/reports"
    }

    data object DataExport : AppRoute {
        override val route = "admin/data-export"
    }

    data object DataImport : AppRoute {
        override val route = "admin/data-import"
    }

    data object StockReport : AppRoute {
        const val LOW_STOCK_ARG = "lowStock"
        override val route = "admin/reports/stock"
        /** Pola route dengan saringan opsional "di bawah stok minimum" (bawaan: tidak aktif). */
        val routePattern = "$route?$LOW_STOCK_ARG={$LOW_STOCK_ARG}"

        fun createRoute(lowStockOnly: Boolean = false): String =
            if (lowStockOnly) "$route?$LOW_STOCK_ARG=true" else route
    }

    /** Daftar produk yang langsung terbuka di tab Harga & margin. */
    data object PriceManagement : AppRoute {
        override val route = "admin/price-management"
    }

    data object OperationalAudit : AppRoute {
        override val route = "admin/operational-audit"
        fun createRoute(entityType: String): String = "$route?entityType=$entityType"
    }

    data object ActiveSessions : AppRoute {
        override val route = "admin/active-sessions"
    }

    data object SyncCenter : AppRoute {
        override val route = "admin/sync-center"
    }

    data object OwnerSyncReviews : AppRoute {
        override val route = "admin/sync-reviews"
    }

    data object CashierProfile : AppRoute { override val route = "cashier_profile" }
    data object CashierSettings : AppRoute { override val route = "cashier_settings" }
    
    data object AdminProfile : AppRoute { override val route = "admin/profile" }
    data object AdminEditProfile : AppRoute { override val route = "admin/profile/edit" }
    data object AdminSettings : AppRoute {
        override val route = "admin/settings"
    }

    data object AdminStoreSettings : AppRoute {
        override val route = "admin/settings/store"
    }

    data object AdminDeviceSettings : AppRoute {
        override val route = "admin/settings/device"
    }

    data object AdminReceiptSettings : AppRoute {
        override val route = "admin/settings/receipt"
    }

    data object AdminTaxSettings : AppRoute { override val route = "admin/settings/tax" }
    data object AdminPaymentSettings : AppRoute { override val route = "admin/settings/payment" }
    data object AdminDocumentSettings : AppRoute { override val route = "admin/settings/documents" }
    data object AdminCashierDiscount : AppRoute { override val route = "admin/settings/cashier-discount" }
    data object AdminCashRounding : AppRoute { override val route = "admin/settings/cash-rounding" }
    data object AdminBusinessHours : AppRoute { override val route = "admin/settings/business-hours" }
    data object AdminDataTransfer : AppRoute { override val route = "admin/settings/data-transfer" }
    data object AdminCashierDevices : AppRoute { override val route = "admin/settings/cashier-devices" }

    /** Kunci aplikasi di HP ini, untuk kedua peran. */
    data object AppLock : AppRoute { override val route = "app-lock" }

    /** Bantuan dan Tentang dipakai pemilik dan kasir. */
    data object Help : AppRoute { override val route = "help" }
    data object About : AppRoute { override val route = "about" }

    data object OwnerOnboarding : AppRoute {
        override val route = "owner/onboarding"
    }

    data object CashierPos : AppRoute {
        override val route = "cashier/pos"
    }

    data object CashierCashSession : AppRoute {
        override val route = "cashier/cash-session"
    }

    data object CashierCart : AppRoute {
        override val route = "cashier/cart"
    }

    data object CashierPayment : AppRoute {
        override val route = "cashier/payment"
    }

    data object CashierSync : AppRoute {
        override val route = "cashier/sync"
    }

    data object CashierMenu : AppRoute {
        override val route = "cashier/menu"
    }

    data object CashierNotifications : AppRoute {
        override val route = "cashier/notifications"
    }

    data object CashierCalculator : AppRoute {
        override val route = "cashier/calculator"
    }

    data object CashierReports : AppRoute {
        override val route = "cashier/reports"
    }

    data object CashierTransactionHistory : AppRoute {
        const val SHIFT_ARG = "shift"
        const val THIS_SHIFT = "ini"
        override val route = "cashier/transactions"
        val routePattern = "$route?$SHIFT_ARG={$SHIFT_ARG}"
        val thisShiftRoute = "$route?$SHIFT_ARG=$THIS_SHIFT"
    }

    data object CashierReceiptDetail : AppRoute {
        const val TRANSACTION_ID_ARG = "transactionId"
        override val route = "cashier/transactions/{$TRANSACTION_ID_ARG}"

        fun createRoute(transactionId: String): String {
            return "cashier/transactions/${encodeRoutePathSegment(transactionId)}"
        }
    }

    data object UserManagement : AppRoute {
        override val route = "user-management"
    }

    data object Products : AppRoute {
        const val STOCK_ARG = "stok"
        const val STOCK_RESTOCK = "restok"
        override val route = "admin/products"
        /** Pola route dengan saringan opsional "perlu restok" (bawaan: semua produk). */
        val routePattern = "$route?$STOCK_ARG={$STOCK_ARG}"

        fun createRoute(restockOnly: Boolean = false): String =
            if (restockOnly) "$route?$STOCK_ARG=$STOCK_RESTOCK" else route
    }

    /** Label massal: pilih produk, lalu atur dan cetak labelnya. */
    data object ProductLabels : AppRoute {
        override val route = "admin/products/labels"
    }

    data object AddProduct : AppRoute {
        override val route = "admin/products/add"
    }

    /** Tambah produk dari form Barang masuk; setelah disimpan kembali ke form itu. */
    data object AddProductForPurchase : AppRoute {
        override val route = "admin/products/add-for-purchase"
    }

    data object EditProduct : AppRoute {
        const val PRODUCT_ID_ARG = "productId"
        override val route = "admin/products/edit/{$PRODUCT_ID_ARG}"

        fun createRoute(productId: String): String {
            return "admin/products/edit/$productId"
        }
    }

    data object ProductDetail : AppRoute {
        const val PRODUCT_ID_ARG = "productId"
        override val route = "admin/products/detail/{$PRODUCT_ID_ARG}"

        fun createRoute(productId: String): String {
            return "admin/products/detail/$productId"
        }
    }

    /** Mutasi stok satu produk. */
    data object ProductStockCard : AppRoute {
        const val PRODUCT_ID_ARG = "productId"
        const val OUTLET_ID_ARG = "outletId"
        override val route = "admin/products/stock-card/{$PRODUCT_ID_ARG}?$OUTLET_ID_ARG={$OUTLET_ID_ARG}"

        /** [outletId] kosong = outlet bawaan server. */
        fun createRoute(productId: String, outletId: String? = null): String =
            "admin/products/stock-card/${encodeRoutePathSegment(productId)}" + outletQuery("?", outletId)
    }

    /** Edit harga satu produk. */
    data object ProductPriceEdit : AppRoute {
        const val PRODUCT_ID_ARG = "productId"
        override val route = "admin/products/price/{$PRODUCT_ID_ARG}"

        fun createRoute(productId: String): String =
            "admin/products/price/${encodeRoutePathSegment(productId)}"
    }

    data object KategoriSatuan : AppRoute {
        const val TAB_ARG = "tab"
        override val route = "admin/products/kategori-satuan"
        val routePattern = "$route?$TAB_ARG={$TAB_ARG}"
        val kategoriRoute = "$route?$TAB_ARG=kategori"
        val satuanRoute = "$route?$TAB_ARG=satuan"
    }

    data object StockOpname : AppRoute {
        override val route = "admin/stock-opname"
    }

    data object StockOpnameForm : AppRoute {
        const val PRODUCT_ID_ARG = "productId"
        const val OUTLET_ID_ARG = "outletId"
        override val route =
            "admin/stock-opname/form?$PRODUCT_ID_ARG={$PRODUCT_ID_ARG}&$OUTLET_ID_ARG={$OUTLET_ID_ARG}"

        /** Tanpa [productId], produknya dipilih di form. [outletId] kosong = outlet bawaan server. */
        fun createRoute(productId: String? = null, outletId: String? = null): String =
            if (productId.isNullOrBlank()) {
                "admin/stock-opname/form" + outletQuery("?", outletId)
            } else {
                "admin/stock-opname/form?$PRODUCT_ID_ARG=${encodeRoutePathSegment(productId)}" + outletQuery("&", outletId)
            }
    }

    data object Suppliers : AppRoute {
        override val route = "admin/suppliers"
    }

    data object SupplierDetail : AppRoute {
        const val SUPPLIER_ID_ARG = "supplierId"
        override val route = "admin/suppliers/detail/{$SUPPLIER_ID_ARG}"

        fun createRoute(supplierId: String): String = "admin/suppliers/detail/$supplierId"
    }

    data object SupplierForm : AppRoute {
        override val route = "admin/suppliers/form"
    }

    data object PurchaseHistory : AppRoute {
        override val route = "admin/purchases"
    }

    data object PurchaseDetail : AppRoute {
        const val PURCHASE_ID_ARG = "purchaseId"
        override val route = "admin/purchases/detail/{$PURCHASE_ID_ARG}"

        fun createRoute(purchaseId: String): String = "admin/purchases/detail/$purchaseId"
    }

    data object IncomingGoodsForm : AppRoute {
        const val PRODUCT_ID_ARG = "productId"
        const val SOURCE_PURCHASE_ARG = "notaLama"
        const val MODE_ARG = "mode"
        private const val PATH = "admin/incoming-goods/form"
        override val route =
            "$PATH?$PRODUCT_ID_ARG={$PRODUCT_ID_ARG}&$SOURCE_PURCHASE_ARG={$SOURCE_PURCHASE_ARG}&$MODE_ARG={$MODE_ARG}"

        fun createRoute(productId: String? = null): String =
            if (productId.isNullOrBlank()) PATH else "$PATH?$PRODUCT_ID_ARG=$productId"

        /** Terisi dari nota lama; [mode] = nama `RecordMode`. */
        fun createReplacementRoute(purchaseId: String, mode: String): String =
            "$PATH?$SOURCE_PURCHASE_ARG=$purchaseId&$MODE_ARG=$mode"
    }

    data object SupplierDebts : AppRoute {
        const val TAB_ARG = "tab"
        override val route = "admin/supplier-debts"
        val routePattern = "$route?$TAB_ARG={$TAB_ARG}"
        val tagihanRoute = "$route?$TAB_ARG=tagihan"
        val pembayaranRoute = "$route?$TAB_ARG=pembayaran"
    }

    data object SupplierDebtDetail : AppRoute {
        const val SUPPLIER_ID_ARG = "supplierId"
        const val TAB_ARG = "tab"
        const val PAYMENTS_TAB = "pembayaran"
        override val route = "admin/supplier-debts/supplier/{$SUPPLIER_ID_ARG}"
        val routePattern = "$route?$TAB_ARG={$TAB_ARG}"

        fun createRoute(supplierId: String): String {
            return "admin/supplier-debts/supplier/$supplierId"
        }

        /** Langsung ke riwayat pembayarannya. */
        fun paymentsRoute(supplierId: String): String = "${createRoute(supplierId)}?$TAB_ARG=$PAYMENTS_TAB"
    }

    data object SupplierDebtPaymentForm : AppRoute {
        const val SUPPLIER_ID_ARG = "supplierId"
        const val PAYABLE_ID_ARG = "payableId"
        override val route = "admin/supplier-debts/supplier/{$SUPPLIER_ID_ARG}/pay?$PAYABLE_ID_ARG={$PAYABLE_ID_ARG}"

        fun createRoute(supplierId: String, payableId: String? = null): String {
            return if (payableId.isNullOrBlank()) {
                "admin/supplier-debts/supplier/$supplierId/pay"
            } else {
                "admin/supplier-debts/supplier/$supplierId/pay?$PAYABLE_ID_ARG=$payableId"
            }
        }
    }
    data object OpeningSupplierDebtForm : AppRoute {
        const val SUPPLIER_ID_ARG = "supplierId"
        override val route = "admin/supplier-debts/opening-balance?$SUPPLIER_ID_ARG={$SUPPLIER_ID_ARG}"

        fun createRoute(supplierId: String? = null): String {
            return if (supplierId.isNullOrBlank()) {
                "admin/supplier-debts/opening-balance"
            } else {
                "admin/supplier-debts/opening-balance?$SUPPLIER_ID_ARG=$supplierId"
            }
        }
    }

    data object AdjustmentSupplierDebtForm : AppRoute {
        const val SUPPLIER_ID_ARG = "supplierId"
        override val route = "admin/supplier-debts/adjustment?$SUPPLIER_ID_ARG={$SUPPLIER_ID_ARG}"

        fun createRoute(supplierId: String? = null): String {
            return if (supplierId.isNullOrBlank()) {
                "admin/supplier-debts/adjustment"
            } else {
                "admin/supplier-debts/adjustment?$SUPPLIER_ID_ARG=$supplierId"
            }
        }
    }


    data object CashSessionHistory : AppRoute {
        override val route = "admin/cash-sessions"
    }

    data object CashExpenses : AppRoute {
        override val route = "admin/cash-expenses"
    }

    data object Receivables : AppRoute {
        const val TAB_ARG = "tab"
        override val route = "admin/receivables"
        val routePattern = "$route?$TAB_ARG={$TAB_ARG}"
        val tagihanRoute = "$route?$TAB_ARG=tagihan"
        val pembayaranRoute = "$route?$TAB_ARG=pembayaran"
    }

    data object ReceivablePaymentForm : AppRoute {
        const val CUSTOMER_ID_ARG = "customerId"
        const val RECEIVABLE_ID_ARG = "receivableId"
        override val route = "admin/receivables/customer/{$CUSTOMER_ID_ARG}/pay?$RECEIVABLE_ID_ARG={$RECEIVABLE_ID_ARG}"

        fun createRoute(customerId: String, receivableId: String? = null): String {
            return if (receivableId.isNullOrBlank()) {
                "admin/receivables/customer/$customerId/pay"
            } else {
                "admin/receivables/customer/$customerId/pay?$RECEIVABLE_ID_ARG=$receivableId"
            }
        }
    }

    data object OpeningReceivableForm : AppRoute {
        const val CUSTOMER_ID_ARG = "customerId"
        override val route = "admin/receivables/opening-balance?$CUSTOMER_ID_ARG={$CUSTOMER_ID_ARG}"

        fun createRoute(customerId: String? = null): String {
            return if (customerId.isNullOrBlank()) {
                "admin/receivables/opening-balance"
            } else {
                "admin/receivables/opening-balance?$CUSTOMER_ID_ARG=$customerId"
            }
        }
    }

    data object AdjustmentReceivableForm : AppRoute {
        const val CUSTOMER_ID_ARG = "customerId"
        override val route = "admin/receivables/adjustment?$CUSTOMER_ID_ARG={$CUSTOMER_ID_ARG}"

        fun createRoute(customerId: String? = null): String {
            return if (customerId.isNullOrBlank()) {
                "admin/receivables/adjustment"
            } else {
                "admin/receivables/adjustment?$CUSTOMER_ID_ARG=$customerId"
            }
        }
    }

    data object ReceivableCustomerDetail : AppRoute {
        const val CUSTOMER_ID_ARG = "customerId"
        const val TAB_ARG = "tab"
        const val PAYMENTS_TAB = "pembayaran"
        override val route = "admin/receivables/customer/{$CUSTOMER_ID_ARG}"
        val routePattern = "$route?$TAB_ARG={$TAB_ARG}"

        fun createRoute(customerId: String): String {
            return "admin/receivables/customer/$customerId"
        }

        /** Langsung ke riwayat pembayarannya. */
        fun paymentsRoute(customerId: String): String = "${createRoute(customerId)}?$TAB_ARG=$PAYMENTS_TAB"
    }

    data object ReceivablePayments : AppRoute {
        override val route = "admin/receivables/payments"
    }

    data object Customers : AppRoute {
        override val route = "admin/customers"
    }

    data object AddCustomer : AppRoute {
        override val route = "admin/customers/add"
    }

    data object EditCustomer : AppRoute {
        const val CUSTOMER_ID_ARG = "customerId"
        override val route = "admin/customers/edit/{$CUSTOMER_ID_ARG}"

        fun createRoute(customerId: String): String {
            return "admin/customers/edit/$customerId"
        }
    }

    data object CustomerDetail : AppRoute {
        const val CUSTOMER_ID_ARG = "customerId"
        override val route = "admin/customers/detail/{$CUSTOMER_ID_ARG}"

        fun createRoute(customerId: String): String {
            return "admin/customers/detail/$customerId"
        }
    }

    data object AddUser : AppRoute {
        override val route = "user-management/add"
    }

    data object UserDetail : AppRoute {
        const val USER_ID_ARG = "userId"
        override val route = "user-management/detail/{$USER_ID_ARG}"

        fun createRoute(userId: String): String {
            return "user-management/detail/$userId"
        }
    }

    data object EditUser : AppRoute {
        const val USER_ID_ARG = "userId"
        override val route = "user-management/edit/{$USER_ID_ARG}"

        fun createRoute(userId: String): String {
            return "user-management/edit/$userId"
        }
    }
}


internal fun resolveLandingRouteForRole(role: String?): String =
    if (AppAccessPolicy.can(role, AppCapability.BACKOFFICE)) {
        AppRoute.Dashboard.route
    } else {
        AppRoute.CashierPos.route
    }

internal fun resolveLandingRoute(user: id.dagara.app.data.session.SessionUser?): String {
    if (user == null) return AppRoute.Login.route
    if (user.mustChangePassword) return AppRoute.ForceChangePassword.route
    val caps = AppAccessPolicy.effectiveCapabilities(user)
    return if (AppAccessPolicy.can(caps, AppCapability.BACKOFFICE)) {
        AppRoute.Dashboard.route
    } else {
        AppRoute.CashierPos.route
    }
}

internal fun resolveLandingRoute(capabilities: Set<String>): String {
    return if (AppAccessPolicy.can(capabilities, AppCapability.BACKOFFICE)) {
        AppRoute.Dashboard.route
    } else {
        AppRoute.CashierPos.route
    }
}

internal fun NavHostController.navigateToCashierPosRoot() {
    if (!popBackStack(AppRoute.CashierPos.route, inclusive = false)) {
        val graphId = runCatching { graph.id }.getOrNull()
        navigate(AppRoute.CashierPos.route) {
            if (graphId != null) {
                popUpTo(graphId) { inclusive = true }
            }
            launchSingleTop = true
        }
    }
}

internal fun SessionManager.resolveStartDestination(): String {
    if (!hasAccessToken()) {
        return AppRoute.Login.route
    }

    val sessionUser = readSessionUser()
    if (sessionUser == null || !AppAccessPolicy.isSupportedRole(sessionUser.role)) {
        clearSession()
        return AppRoute.Login.route
    }

    if (sessionUser.mustChangePassword) {
        return AppRoute.ForceChangePassword.route
    }

    return if (requiresPinUnlock() && !isLockedOverPage(sessionUser.role)) {
        AppRoute.Pin.route
    } else {
        resolveLandingRoute(sessionUser)
    }
}

private fun outletQuery(separator: String, outletId: String?): String =
    if (outletId.isNullOrBlank()) "" else "${separator}outletId=${encodeRoutePathSegment(outletId)}"
