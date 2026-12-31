package id.dagara.app.navigation

import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.kasir.shell.canOpenKasirReports
import java.util.Locale

/**
 * Canonical capability strings matching `dagara-be/internal/entity/role.go`.
 */
internal object ServerCapability {
    const val STORE_SETTINGS_VIEW = "STORE_SETTINGS_VIEW"
    const val STORE_SETTINGS_MANAGE = "STORE_SETTINGS_MANAGE"
    const val OUTLETS_MANAGE = "OUTLETS_MANAGE"
    const val MEMBERS_MANAGE = "MEMBERS_MANAGE"
    const val TERMINALS_MANAGE = "TERMINALS_MANAGE"
    const val TERMINALS_VIEW_SELF = "TERMINALS_VIEW_SELF"
    const val STOCK_VIEW = "STOCK_VIEW"
    const val INVENTORY_MANAGE = "INVENTORY_MANAGE"
    const val PURCHASING_MANAGE = "PURCHASING_MANAGE"
    const val RECEIVABLES_VIEW = "RECEIVABLES_VIEW"
    const val RECEIVABLES_MANAGE = "RECEIVABLES_MANAGE"
    const val RECEIVABLES_USE = "RECEIVABLES_USE"
    const val POS = "POS"
    const val CASH_SESSION = "CASH_SESSION"
    const val CASH_SESSION_MANAGE = "CASH_SESSION_MANAGE"
    const val SALES_VOID = "SALES_VOID"
    const val SALES_REFUND = "SALES_REFUND"
    const val DISCOUNT_OVERRIDE = "DISCOUNT_OVERRIDE"
    const val ANALYTICS_VIEW = "ANALYTICS_VIEW"
    const val AUDIT_LOG_VIEW = "AUDIT_LOG_VIEW"
    const val APPROVE_SENSITIVE_ACTION = "APPROVE_SENSITIVE_ACTION"
    const val REQUEST_MANAGER_APPROVAL = "REQUEST_MANAGER_APPROVAL"
    const val QUOTATIONS_USE = "QUOTATIONS_USE"

    val OWNER_DEFAULT_SET: Set<String> = setOf(
        STORE_SETTINGS_VIEW,
        STORE_SETTINGS_MANAGE,
        OUTLETS_MANAGE,
        MEMBERS_MANAGE,
        TERMINALS_MANAGE,
        TERMINALS_VIEW_SELF,
        STOCK_VIEW,
        INVENTORY_MANAGE,
        PURCHASING_MANAGE,
        RECEIVABLES_VIEW,
        RECEIVABLES_MANAGE,
        RECEIVABLES_USE,
        CASH_SESSION_MANAGE,
        SALES_VOID,
        SALES_REFUND,
        DISCOUNT_OVERRIDE,
        ANALYTICS_VIEW,
        AUDIT_LOG_VIEW,
        APPROVE_SENSITIVE_ACTION,
        QUOTATIONS_USE,
    )

    val KASIR_DEFAULT_SET: Set<String> = setOf(
        STORE_SETTINGS_VIEW,
        TERMINALS_VIEW_SELF,
        STOCK_VIEW,
        POS,
        CASH_SESSION,
        RECEIVABLES_VIEW,
        RECEIVABLES_USE,
        REQUEST_MANAGER_APPROVAL,
        QUOTATIONS_USE,
    )

    val BACKOFFICE_CAPABILITIES: Set<String> = setOf(
        STORE_SETTINGS_MANAGE,
        OUTLETS_MANAGE,
        MEMBERS_MANAGE,
        TERMINALS_MANAGE,
        INVENTORY_MANAGE,
        PURCHASING_MANAGE,
        RECEIVABLES_MANAGE,
        CASH_SESSION_MANAGE,
        ANALYTICS_VIEW,
        AUDIT_LOG_VIEW,
    )
}

internal enum class AppCapability(val serverCapabilities: Set<String>) {
    AUTH(emptySet()),
    DASHBOARD(setOf(ServerCapability.ANALYTICS_VIEW, ServerCapability.POS)),
    BACKOFFICE(ServerCapability.BACKOFFICE_CAPABILITIES),
    POS(setOf(ServerCapability.POS)),
    PRODUCTS(setOf(ServerCapability.INVENTORY_MANAGE)),
    STOCK(setOf(ServerCapability.INVENTORY_MANAGE)),
    SUPPLIERS(setOf(ServerCapability.PURCHASING_MANAGE)),
    PURCHASES(setOf(ServerCapability.PURCHASING_MANAGE)),
    PAYABLES(setOf(ServerCapability.PURCHASING_MANAGE)),
    CUSTOMERS(setOf(ServerCapability.RECEIVABLES_VIEW, ServerCapability.RECEIVABLES_USE, ServerCapability.RECEIVABLES_MANAGE)),
    MANAGE_CUSTOMERS(setOf(ServerCapability.RECEIVABLES_USE, ServerCapability.RECEIVABLES_MANAGE)),
    EDIT_CUSTOMERS(setOf(ServerCapability.RECEIVABLES_MANAGE)),
    MANAGE_INVENTORY(setOf(ServerCapability.INVENTORY_MANAGE)),
    RECEIVABLES(setOf(ServerCapability.RECEIVABLES_VIEW, ServerCapability.RECEIVABLES_USE, ServerCapability.RECEIVABLES_MANAGE)),
    RECEIVABLE_PAYMENTS(setOf(ServerCapability.RECEIVABLES_USE, ServerCapability.RECEIVABLES_MANAGE)),
    ADJUST_RECEIVABLES(setOf(ServerCapability.RECEIVABLES_MANAGE)),
    REVERSE_RECEIVABLE_PAYMENTS(setOf(ServerCapability.RECEIVABLES_MANAGE)),
    ALL_TRANSACTIONS(setOf(ServerCapability.ANALYTICS_VIEW, ServerCapability.CASH_SESSION_MANAGE, ServerCapability.SALES_VOID)),
    OWN_TRANSACTIONS(setOf(ServerCapability.POS, ServerCapability.CASH_SESSION)),
    DIRECT_TRANSACTION_CORRECTION(setOf(ServerCapability.SALES_VOID, ServerCapability.SALES_REFUND)),
    APPROVED_TRANSACTION_CORRECTION(setOf(ServerCapability.REQUEST_MANAGER_APPROVAL)),
    CASH_SESSIONS(setOf(ServerCapability.CASH_SESSION_MANAGE)),
    CASHIER_SHIFT(setOf(ServerCapability.CASH_SESSION)),
    REPORTS(setOf(ServerCapability.ANALYTICS_VIEW)),
    FINANCIAL_ANALYTICS(setOf(ServerCapability.ANALYTICS_VIEW)),
    /** Halaman pilihan Impor dan Ekspor; tiap pilihannya tetap dijaga izinnya sendiri. */
    DATA_TRANSFER(setOf(ServerCapability.INVENTORY_MANAGE, ServerCapability.ANALYTICS_VIEW)),
    AUDIT(setOf(ServerCapability.AUDIT_LOG_VIEW)),
    USER_MANAGEMENT(setOf(ServerCapability.MEMBERS_MANAGE)),
    STORE_SETTINGS(setOf(ServerCapability.STORE_SETTINGS_MANAGE)),
    SECURITY_SETTINGS(setOf(ServerCapability.STORE_SETTINGS_MANAGE, ServerCapability.MEMBERS_MANAGE)),
    DEVICE_SETTINGS(setOf(ServerCapability.TERMINALS_VIEW_SELF, ServerCapability.TERMINALS_MANAGE)),
    MANAGE_CASHIER_DEVICES(setOf(ServerCapability.TERMINALS_MANAGE)),
    SYNC(setOf(ServerCapability.TERMINALS_MANAGE, ServerCapability.STORE_SETTINGS_MANAGE)),
    RETRY_SYNC(setOf(ServerCapability.TERMINALS_VIEW_SELF, ServerCapability.TERMINALS_MANAGE)),
    CASHIER_SYNC(setOf(ServerCapability.POS, ServerCapability.CASH_SESSION, ServerCapability.TERMINALS_VIEW_SELF)),
    ACCOUNT(setOf(ServerCapability.POS, ServerCapability.TERMINALS_VIEW_SELF, ServerCapability.STORE_SETTINGS_VIEW)),
    QUOTATIONS(setOf(ServerCapability.QUOTATIONS_USE)),
}

internal enum class AppMenuFeature(val capability: AppCapability) {
    DASHBOARD(AppCapability.DASHBOARD),
    PRODUCTS(AppCapability.PRODUCTS),
    STOCK(AppCapability.STOCK),
    SUPPLIERS(AppCapability.SUPPLIERS),
    PURCHASES(AppCapability.PURCHASES),
    PAYABLES(AppCapability.PAYABLES),
    CUSTOMERS(AppCapability.CUSTOMERS),
    RECEIVABLES(AppCapability.RECEIVABLES),
    RECEIVABLE_PAYMENTS(AppCapability.RECEIVABLE_PAYMENTS),
    TRANSACTIONS(AppCapability.ALL_TRANSACTIONS),
    OWN_TRANSACTIONS(AppCapability.OWN_TRANSACTIONS),
    POS(AppCapability.POS),
    CASH_SESSIONS(AppCapability.CASH_SESSIONS),
    REPORTS(AppCapability.REPORTS),
    USER_MANAGEMENT(AppCapability.USER_MANAGEMENT),
    AUDIT(AppCapability.AUDIT),
    STORE_SETTINGS(AppCapability.STORE_SETTINGS),
    SECURITY_SETTINGS(AppCapability.SECURITY_SETTINGS),
    DEVICE_SETTINGS(AppCapability.DEVICE_SETTINGS),
    ACCOUNT(AppCapability.ACCOUNT),
}

/**
 * Capability-driven access policy backed by `capabilities[]` returned by Go `/auth/me` & login responses.
 */
internal object AppAccessPolicy {
    private const val ROLE_OWNER = "OWNER"
    private const val ROLE_CASHIER = "KASIR"

    fun isSupportedRole(role: String?): Boolean = when (role?.trim()?.uppercase(Locale.ROOT)) {
        ROLE_OWNER, ROLE_CASHIER -> true
        else -> false
    }

    fun normalizeCapabilities(capabilities: Collection<String>): Set<String> {
        return capabilities.asSequence()
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter(String::isNotBlank)
            .toSet()
    }

    fun defaultCapabilitiesForRole(role: String?): Set<String> = when (role?.trim()?.uppercase(Locale.ROOT)) {
        ROLE_OWNER -> ServerCapability.OWNER_DEFAULT_SET
        ROLE_CASHIER -> ServerCapability.KASIR_DEFAULT_SET
        else -> emptySet()
    }

    fun effectiveCapabilities(user: SessionUser?): Set<String> {
        if (user == null) return emptySet()
        val serverCaps = normalizeCapabilities(user.capabilities)
        return if (serverCaps.isNotEmpty()) serverCaps else defaultCapabilitiesForRole(user.role)
    }

    fun hasAnyCapability(userCapabilities: Set<String>, required: Set<String>): Boolean {
        if (required.isEmpty()) return true
        val normalized = normalizeCapabilities(userCapabilities)
        return required.any { it in normalized }
    }

    fun can(capabilities: Set<String>, capability: AppCapability): Boolean {
        return hasAnyCapability(capabilities, capability.serverCapabilities)
    }

    fun can(user: SessionUser?, capability: AppCapability): Boolean {
        return can(effectiveCapabilities(user), capability)
    }

    fun can(role: String?, capability: AppCapability): Boolean {
        val roleCaps = defaultCapabilitiesForRole(role)
        if (roleCaps.isEmpty()) return false
        return can(roleCaps, capability)
    }

    /**
     * Keputusan tinjauan hanya milik OWNER, sama dengan penjaga di server. Izin tambahan dari server tidak
     * membuka layar ini untuk KASIR.
     */
    fun canDecideSyncReviews(user: SessionUser?): Boolean =
        user?.role?.trim()?.uppercase(Locale.ROOT) == ROLE_OWNER && can(user, AppCapability.SYNC)

    fun canOpenCashSession(role: String?): Boolean = can(role, AppCapability.CASHIER_SHIFT)

    fun canOpenCashSession(user: SessionUser?): Boolean = can(user, AppCapability.CASHIER_SHIFT)

    fun visibleMenuFeatures(role: String?): List<AppMenuFeature> =
        AppMenuFeature.entries.filter { feature -> can(role, feature.capability) }

    fun visibleMenuFeatures(user: SessionUser?): List<AppMenuFeature> =
        AppMenuFeature.entries.filter { feature -> can(user, feature.capability) }
}

internal object AppRouteAccessPolicy {
    fun isAllowed(route: String?, role: String?): Boolean {
        val capability = requiredCapability(route) ?: return false
        return capability == AppCapability.AUTH || AppAccessPolicy.can(role, capability)
    }

    fun isAllowed(route: String?, capabilities: Set<String>, mustChangePassword: Boolean = false): Boolean {
        val value = route?.substringBefore('?')?.lowercase(Locale.ROOT) ?: return false
        if (mustChangePassword) {
            return value in ALWAYS_PUBLIC_OR_GATE_ROUTES
        }
        if (value == AppRoute.CashierReports.route) return canOpenKasirReports(capabilities)
        val capability = requiredCapability(value) ?: return false
        if (capability == AppCapability.AUTH) return true
        return AppAccessPolicy.can(capabilities, capability)
    }

    fun isAllowed(route: String?, user: SessionUser?): Boolean {
        val value = route?.substringBefore('?')?.lowercase(Locale.ROOT) ?: return false
        if (value in ALWAYS_PUBLIC_OR_GATE_ROUTES && user?.mustChangePassword != true) {
            return true
        }
        if (user?.mustChangePassword == true) {
            return value in ALWAYS_PUBLIC_OR_GATE_ROUTES
        }
        if (value == AppRoute.CashierReports.route) {
            return user != null && canOpenKasirReports(AppAccessPolicy.effectiveCapabilities(user))
        }
        val capability = requiredCapability(value) ?: return false
        if (capability == AppCapability.AUTH) return true
        if (value == AppRoute.OwnerSyncReviews.route) return AppAccessPolicy.canDecideSyncReviews(user)
        return AppAccessPolicy.can(user, capability)
    }

    internal fun requiredCapability(route: String?): AppCapability? {
        val value = route?.substringBefore('?')?.lowercase(Locale.ROOT) ?: return null
        return when {
            value in ALWAYS_PUBLIC_OR_GATE_ROUTES ||
                value == AppRoute.Pin.route ||
                value == AppRoute.ResetPin.route -> AppCapability.AUTH
            value == AppRoute.Dashboard.route -> AppCapability.DASHBOARD
            value in setOf(
                AppRoute.BackofficeTransactions.route,
                AppRoute.BackofficeFinance.route,
                AppRoute.BackofficeStock.route,
                AppRoute.BackofficeMore.route,
            ) -> AppCapability.BACKOFFICE

            value == AppRoute.CashierPos.route || value == AppRoute.CashierCart.route || value == AppRoute.CashierPayment.route ||
                value == AppRoute.CashierNotifications.route || value == AppRoute.CashierCalculator.route -> AppCapability.POS
            value == AppRoute.CashierCashSession.route -> AppCapability.CASHIER_SHIFT
            value == AppRoute.CashierSync.route -> AppCapability.CASHIER_SYNC
            value == AppRoute.CashierTransactionHistory.route ||
                value.matchesRoute(AppRoute.CashierReceiptDetail.route) -> AppCapability.OWN_TRANSACTIONS

            value == AppRoute.Products.route || value == AppRoute.ProductLabels.route ||
                value.matchesRoute(AppRoute.ProductDetail.route) -> AppCapability.PRODUCTS
            value == AppRoute.AddProduct.route || value == AppRoute.AddProductForPurchase.route ||
                value.matchesRoute(AppRoute.EditProduct.route) ||
                value == AppRoute.KategoriSatuan.route ||
                value == AppRoute.PriceManagement.route ||
                value.matchesRoute(AppRoute.ProductPriceEdit.route) -> AppCapability.MANAGE_INVENTORY

            value == AppRoute.StockReport.route ||
                value.matchesRoute(AppRoute.ProductStockCard.route) -> AppCapability.STOCK
            value == AppRoute.StockOpname.route || value.matchesRoute(AppRoute.StockOpnameForm.route) ->
                AppCapability.MANAGE_INVENTORY
            value.matchesRoute(AppRoute.IncomingGoodsForm.route) ||
                value == AppRoute.PurchaseHistory.route ||
                value.matchesRoute(AppRoute.PurchaseDetail.route) -> AppCapability.PURCHASES
            value == AppRoute.Suppliers.route || value.matchesRoute(AppRoute.SupplierForm.route) ||
                value.matchesRoute(AppRoute.SupplierDetail.route) -> AppCapability.SUPPLIERS
            value == AppRoute.SupplierDebts.route || value.matchesRoute(AppRoute.SupplierDebtDetail.route) ||
                value.matchesRoute(AppRoute.SupplierDebtPaymentForm.route) ||
                value.matchesRoute(AppRoute.OpeningSupplierDebtForm.route) ||
                value.matchesRoute(AppRoute.AdjustmentSupplierDebtForm.route) ->
                AppCapability.PAYABLES

            value == AppRoute.Customers.route || value.matchesRoute(AppRoute.CustomerDetail.route) ->
                AppCapability.CUSTOMERS
            value == AppRoute.AddCustomer.route -> AppCapability.MANAGE_CUSTOMERS
            value.matchesRoute(AppRoute.EditCustomer.route) -> AppCapability.EDIT_CUSTOMERS
            value == AppRoute.Receivables.route || value.matchesRoute(AppRoute.ReceivableCustomerDetail.route) ->
                AppCapability.RECEIVABLES
            value.matchesRoute(AppRoute.ReceivablePaymentForm.route) ->
                AppCapability.RECEIVABLE_PAYMENTS
            value.matchesRoute(AppRoute.OpeningReceivableForm.route) ||
                value.matchesRoute(AppRoute.AdjustmentReceivableForm.route) ->
                AppCapability.ADJUST_RECEIVABLES
            value == AppRoute.ReceivablePayments.route -> AppCapability.RECEIVABLE_PAYMENTS

            value == AppRoute.SalesTransactions.route || value.matchesRoute(AppRoute.AdminReceiptDetail.route) ->
                AppCapability.ALL_TRANSACTIONS
            value == AppRoute.Quotations.route -> AppCapability.QUOTATIONS
            value == AppRoute.CashSessionHistory.route || value.matchesRoute(AppRoute.CashReconciliation.route) ||
                value == AppRoute.CashExpenses.route -> AppCapability.CASH_SESSIONS

            value == AppRoute.Reports.route ||
                value == AppRoute.DataExport.route -> AppCapability.FINANCIAL_ANALYTICS
            value == AppRoute.DataImport.route -> AppCapability.MANAGE_INVENTORY
            value == AppRoute.AdminDataTransfer.route -> AppCapability.DATA_TRANSFER
            value == AppRoute.OperationalAudit.route ||
                value.startsWith("${AppRoute.OperationalAudit.route}?") -> AppCapability.AUDIT
            value == AppRoute.SyncCenter.route || value == AppRoute.OwnerSyncReviews.route -> AppCapability.SYNC

            value == AppRoute.UserManagement.route || value == AppRoute.AddUser.route ||
                value.matchesRoute(AppRoute.UserDetail.route) ||
                value.matchesRoute(AppRoute.EditUser.route) -> AppCapability.USER_MANAGEMENT
            value == AppRoute.AdminStoreSettings.route ||
                value == AppRoute.AdminReceiptSettings.route ||
                value == AppRoute.AdminTaxSettings.route ||
                value == AppRoute.AdminPaymentSettings.route ||
                value == AppRoute.AdminDocumentSettings.route ||
                value == AppRoute.AdminCashierDiscount.route ||
                value == AppRoute.AdminCashRounding.route ||
                value == AppRoute.AdminBusinessHours.route ||
                value == AppRoute.OwnerOnboarding.route -> AppCapability.STORE_SETTINGS
            value == AppRoute.AdminCashierDevices.route -> AppCapability.MANAGE_CASHIER_DEVICES
            value == AppRoute.AdminSettings.route ||
                value == AppRoute.AdminDeviceSettings.route ||
                value == AppRoute.AdminProfile.route ||
                value == AppRoute.AdminEditProfile.route ||
                value == AppRoute.ActiveSessions.route -> AppCapability.BACKOFFICE
            value == AppRoute.CashierSettings.route || value == AppRoute.AppLock.route -> AppCapability.DEVICE_SETTINGS
            value == AppRoute.CashierProfile.route ||
                value == AppRoute.Help.route ||
                value == AppRoute.About.route ||
                value == AppRoute.CashierMenu.route -> AppCapability.ACCOUNT
            else -> null
        }
    }

    private val ALWAYS_PUBLIC_OR_GATE_ROUTES = setOf(
        AppRoute.Login.route,
        AppRoute.TenantSelection.route,
        AppRoute.ForceChangePassword.route,
        AppRoute.ForgotPassword.route,
        AppRoute.AccountSuspended.route,
    )

    private fun String.matchesRoute(template: String): Boolean {
        val templateParts = template.substringBefore('?').lowercase(Locale.ROOT).split('/')
        val routeParts = split('/')
        return routeParts.size == templateParts.size && routeParts.zip(templateParts).all { (actual, expected) ->
            expected.startsWith('{') || actual == expected
        }
    }
}
