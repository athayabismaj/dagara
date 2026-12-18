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
import id.dagara.app.ui.incominggoods.AdminIncomingGoodsFormScreen
import id.dagara.app.ui.incominggoods.IncomingGoodsViewModel
import id.dagara.app.ui.payables.AdminSupplierDebtDetailScreen
import id.dagara.app.ui.payables.AdminSupplierDebtScreen
import id.dagara.app.ui.payables.AdminOpeningSupplierDebtScreen
import id.dagara.app.ui.payables.AdminAdjustmentSupplierDebtScreen
import id.dagara.app.ui.payables.SupplierDebtDetailViewModel
import id.dagara.app.ui.payables.SupplierDebtViewModel
internal fun NavGraphBuilder.purchasingGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {

        composable(
            route = AppRoute.IncomingGoodsForm.route,
            arguments = listOf(
                navArgument(AppRoute.IncomingGoodsForm.PRODUCT_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val productId = backStackEntry.arguments
                ?.getString(AppRoute.IncomingGoodsForm.PRODUCT_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val incomingFormViewModel: IncomingGoodsViewModel = viewModel(
                    factory = IncomingGoodsViewModel.factory(
                        inventoryRepository = appContainer.inventoryRepository,
                        purchasingRepository = appContainer.purchasingRepository,
                        documentNumberGenerator = appContainer.documentNumberGenerator,
                        initialProductId = productId,
                        autoSelectFirst = true,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )
                AdminIncomingGoodsFormScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    inventoryRepository = appContainer.inventoryRepository,
                    purchasingRepository = appContainer.purchasingRepository,
                    documentNumberGenerator = appContainer.documentNumberGenerator,
                    productId = productId,
                    viewModel = incomingFormViewModel,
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
                        navController.navigate(AppRoute.CashReconciliation.route) {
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
                        if (!navController.popBackStack(AppRoute.BackofficeTransactions.route, false)) {
                            navController.navigate(AppRoute.BackofficeTransactions.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onIncomingGoodsFormClick = {},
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
                    },
                    onAddSupplierClick = {
                        navController.navigate(AppRoute.SupplierForm.route) {
                            launchSingleTop = true
                        }
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.BackofficeTransactions.route) {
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

        composable(AppRoute.SupplierDebts.route) {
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
                val supplierDebtViewModel: SupplierDebtViewModel = viewModel(
                    factory = SupplierDebtViewModel.factory(
                        purchasingRepository = appContainer.purchasingRepository,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )
                AdminSupplierDebtScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    purchasingRepository = appContainer.purchasingRepository,
                    viewModel = supplierDebtViewModel,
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
                        navController.navigate(AppRoute.CashReconciliation.route) {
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
                    onSupplierDebtsClick = {},
                    onAddOpeningBalanceClick = {
                        navController.navigate(AppRoute.OpeningSupplierDebtForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onAddAdjustmentClick = {
                        navController.navigate(AppRoute.AdjustmentSupplierDebtForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onSupplierDetailClick = { supplierId ->
                        navController.navigate(AppRoute.SupplierDebtDetail.createRoute(supplierId)) {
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
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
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
            route = AppRoute.SupplierDebtDetail.route,
            arguments = listOf(
                navArgument(AppRoute.SupplierDebtDetail.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.SupplierDebtDetail.SUPPLIER_ID_ARG)

            if (sessionUser == null || supplierId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val supplierDebtDetailViewModel: SupplierDebtDetailViewModel = viewModel(
                    factory = SupplierDebtDetailViewModel.factory(
                        purchasingRepository = appContainer.purchasingRepository,
                        supplierId = supplierId,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )
                AdminSupplierDebtDetailScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    supplierId = supplierId,
                    purchasingRepository = appContainer.purchasingRepository,
                    viewModel = supplierDebtDetailViewModel,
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
                            navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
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
            route = AppRoute.OpeningSupplierDebtForm.route,
            arguments = listOf(
                navArgument(AppRoute.OpeningSupplierDebtForm.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.OpeningSupplierDebtForm.SUPPLIER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: SupplierDebtViewModel = viewModel(
                    factory = SupplierDebtViewModel.factory(
                        purchasingRepository = appContainer.purchasingRepository,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )

                AdminOpeningSupplierDebtScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    supplierId = supplierId,
                    viewModel = viewModel,
                    purchasingRepository = appContainer.purchasingRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddSupplierClick = { navController.navigate(AppRoute.SupplierForm.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToSupplierDebts = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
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
            route = AppRoute.AdjustmentSupplierDebtForm.route,
            arguments = listOf(
                navArgument(AppRoute.AdjustmentSupplierDebtForm.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.AdjustmentSupplierDebtForm.SUPPLIER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: SupplierDebtViewModel = viewModel(
                    factory = SupplierDebtViewModel.factory(
                        purchasingRepository = appContainer.purchasingRepository,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )

                AdminAdjustmentSupplierDebtScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    supplierId = supplierId,
                    viewModel = viewModel,
                    purchasingRepository = appContainer.purchasingRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddSupplierClick = { navController.navigate(AppRoute.SupplierForm.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToSupplierDebts = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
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
