package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.customers.AdminCustomerDetailScreen
import id.dagara.app.ui.customers.AdminCustomerFormScreen
import id.dagara.app.ui.customers.AdminCustomerListScreen
import id.dagara.app.ui.receivables.AdminReceivableCustomerDetailScreen
import id.dagara.app.ui.receivables.AdminReceivableScreen
import id.dagara.app.ui.receivables.AdminOpeningReceivableScreen
import id.dagara.app.ui.receivables.AdminAdjustmentReceivableScreen
import id.dagara.app.ui.receivables.ReceivableCustomerDetailViewModel
import id.dagara.app.ui.receivables.ReceivableViewModel
internal fun NavGraphBuilder.receivableGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(AppRoute.Receivables.route) {
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                AdminReceivableScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    receivableRepository = appContainer.receivableRepository,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.KategoriSatuan.kategoriRoute) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.KategoriSatuan.satuanRoute) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
                            launchSingleTop = true
                        }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) {
                            launchSingleTop = true
                        }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) {
                            launchSingleTop = true
                        }
                    },                                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) {
                            launchSingleTop = true
                        }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsClick = {
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablesClick = {},
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablePaymentsClick = {
                        navController.navigate(AppRoute.ReceivablePayments.route) {
                            launchSingleTop = true
                        }
                    },
                    onOperationalAuditClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.AdminSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomerDetailClick = { customerId ->
                        navController.navigate(AppRoute.ReceivableCustomerDetail.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onAddOpeningBalanceClick = {
                        navController.navigate(AppRoute.OpeningReceivableForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onAddAdjustmentClick = {
                        navController.navigate(AppRoute.AdjustmentReceivableForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.ReceivableCustomerDetail.route,
            arguments = listOf(
                navArgument(AppRoute.ReceivableCustomerDetail.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.ReceivableCustomerDetail.CUSTOMER_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val detailViewModel: ReceivableCustomerDetailViewModel = viewModel(
                    factory = ReceivableCustomerDetailViewModel.factory(
                        receivableRepository = appContainer.receivableRepository,
                        customerId = customerId,
                        customerRepository = appContainer.customerRepository,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )
                AdminReceivableCustomerDetailScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    receivableRepository = appContainer.receivableRepository,
                    customerRepository = appContainer.customerRepository,
                    viewModel = detailViewModel,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.OpeningReceivableForm.route,
            arguments = listOf(
                navArgument(AppRoute.OpeningReceivableForm.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.OpeningReceivableForm.CUSTOMER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.OpeningReceivableForm.route, sessionUser.role)) {
                LaunchedEffect(sessionUser.role) {
                    navController.navigate(AppRoute.Receivables.route) {
                        popUpTo(AppRoute.OpeningReceivableForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: ReceivableViewModel = viewModel(
                    factory = ReceivableViewModel.factory(
                        appContainer.receivableRepository,
                        appContainer.customerRepository,
                        sessionUser.role
                    )
                )

                AdminOpeningReceivableScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    viewModel = viewModel,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddCustomerClick = { navController.navigate(AppRoute.AddCustomer.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToReceivables = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.AdjustmentReceivableForm.route,
            arguments = listOf(
                navArgument(AppRoute.AdjustmentReceivableForm.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.AdjustmentReceivableForm.CUSTOMER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.AdjustmentReceivableForm.route, sessionUser.role)) {
                LaunchedEffect(sessionUser.role) {
                    navController.navigate(AppRoute.Receivables.route) {
                        popUpTo(AppRoute.AdjustmentReceivableForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: ReceivableViewModel = viewModel(
                    factory = ReceivableViewModel.factory(
                        appContainer.receivableRepository,
                        appContainer.customerRepository,
                        sessionUser.role
                    )
                )

                AdminAdjustmentReceivableScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    viewModel = viewModel,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddCustomerClick = { navController.navigate(AppRoute.AddCustomer.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToReceivables = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(AppRoute.Customers.route) {
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerListScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.KategoriSatuan.kategoriRoute) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.KategoriSatuan.satuanRoute) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
                            launchSingleTop = true
                        }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) {
                            launchSingleTop = true
                        }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) {
                            launchSingleTop = true
                        }
                    },                                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) {
                            launchSingleTop = true
                        }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsClick = {
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomersClick = {},
                    onAddCustomerClick = {
                        navController.navigate(AppRoute.AddCustomer.route) {
                            launchSingleTop = true
                        }
                    },
                    onEditCustomerClick = { customerId ->
                        navController.navigate(AppRoute.EditCustomer.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onCustomerDetailClick = { customerId ->
                        navController.navigate(AppRoute.CustomerDetail.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onBackToPrevious = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(AppRoute.AddCustomer.route) {
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerFormScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = null,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.KategoriSatuan.kategoriRoute) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.KategoriSatuan.satuanRoute) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
                            launchSingleTop = true
                        }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) {
                            launchSingleTop = true
                        }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) {
                            launchSingleTop = true
                        }
                    },                                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) {
                            launchSingleTop = true
                        }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsClick = {
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onOperationalAuditClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.AdminSettings.route) {
                            launchSingleTop = true
                        }
                    },                                    onBackToCustomers = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.EditCustomer.route,
            arguments = listOf(
                navArgument(AppRoute.EditCustomer.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.EditCustomer.CUSTOMER_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerFormScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.KategoriSatuan.kategoriRoute) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.KategoriSatuan.satuanRoute) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
                            launchSingleTop = true
                        }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) {
                            launchSingleTop = true
                        }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) {
                            launchSingleTop = true
                        }
                    },                                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) {
                            launchSingleTop = true
                        }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsClick = {
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onOperationalAuditClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.AdminSettings.route) {
                            launchSingleTop = true
                        }
                    },                                    onBackToCustomers = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.CustomerDetail.route,
            arguments = listOf(
                navArgument(AppRoute.CustomerDetail.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.CustomerDetail.CUSTOMER_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerDetailScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.KategoriSatuan.kategoriRoute) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.KategoriSatuan.satuanRoute) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
                            launchSingleTop = true
                        }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) {
                            launchSingleTop = true
                        }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) {
                            launchSingleTop = true
                        }
                    },                                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) {
                            launchSingleTop = true
                        }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsClick = {
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onOperationalAuditClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.AdminSettings.route) {
                            launchSingleTop = true
                        }
                    },                                    onEditCustomerClick = { targetCustomerId ->
                        navController.navigate(AppRoute.EditCustomer.createRoute(targetCustomerId)) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

}
