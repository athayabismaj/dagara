package com.tbterminal.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tbterminal.app.data.di.AppContainer
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.ui.audit.AdminOperationalAuditRoute
import com.tbterminal.app.ui.audit.AdminOperationalAuditViewModel
import com.tbterminal.app.ui.csvimport.OwnerDataImportRoute
import com.tbterminal.app.ui.dashboard.owner.OwnerDataExportRoute
import com.tbterminal.app.ui.dashboard.isOwnerPersona
import com.tbterminal.app.ui.pricemanagement.AdminPriceManagementScreen
import com.tbterminal.app.ui.reports.AdminReportsRoute
import com.tbterminal.app.ui.security.ActiveSessionsRoute
import com.tbterminal.app.ui.sync.SyncCenterRoute
import com.tbterminal.app.ui.syncreviews.OwnerSyncReviewRoute
internal fun NavGraphBuilder.auditGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(AppRoute.Reports.route) {
            AdminReportsNavRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
            )
        }

        composable(AppRoute.DataExport.route) {
            DataExportNavRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
            )
        }

        composable(AppRoute.DataImport.route) {
            DataImportNavRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
            )
        }

        composable(AppRoute.OwnerSyncReviews.route) {
            OwnerSyncReviewsNavRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
            )
        }

                                composable(AppRoute.PriceManagement.route) {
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
                val logout: () -> Unit = {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }

                AdminPriceManagementScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    inventoryRepository = appContainer.inventoryRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) { launchSingleTop = true }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) { launchSingleTop = true }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.ProductCategories.route) { launchSingleTop = true }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.ProductUnits.route) { launchSingleTop = true }
                    },
                    onCashReconciliationClick = {
                        navController.navigate(AppRoute.CashReconciliation.route) { launchSingleTop = true }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) { launchSingleTop = true }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) { launchSingleTop = true }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) { launchSingleTop = true }
                    },
                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) { launchSingleTop = true }
                    },
                    onIncomingGoodsClick = {
                        navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) { launchSingleTop = true }
                    },
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
                    },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) { launchSingleTop = true }
                    },
                    onOperationalAuditClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true }
                    },
                    onPriceHistoryClick = { targetProductId ->
                        navController.navigate(AppRoute.ProductPriceHistory.createRoute(targetProductId)) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = logout
                )
            }
        }

        composable(
            route = "${AppRoute.OperationalAudit.route}?entityType={entityType}",
            arguments = listOf(
                navArgument("entityType") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            ),
        ) { backStackEntry ->
            val entityTypeArg = backStackEntry.arguments?.getString("entityType")
            AdminOperationalAuditNavRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
                initialEntityType = entityTypeArg,
            )
        }

        composable(AppRoute.ActiveSessions.route) {
            ActiveSessionsRoute(
                authRepository = appContainer.authRepository,
                onBack = { navController.popBackStack() },
                onLoggedOutAll = {
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(AppRoute.SyncCenter.route) {
            SyncCenterNavRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer
            )
        }

}

@Composable
private fun AdminReportsNavRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
) {
    val sessionUser = sessionManager.readSessionUser()

    if (sessionUser == null) {
        LaunchedEffect(Unit) {
            sessionManager.logout()
            navController.navigate(AppRoute.Login.route) {
                popUpTo(0)
                launchSingleTop = true
            }
        }
        return
    }

    AdminReportsRoute(
        name = sessionUser.name,
        role = sessionUser.role,
        reportsRepository = appContainer.reportsRepository,
        cashReconciliationRepository = appContainer.cashReconciliationRepository,
        inventoryRepository = appContainer.inventoryRepository,
        customerRepository = appContainer.customerRepository,
        exportRepository = appContainer.exportRepository,
        onDashboardClick = { navController.navigateAdminSingleTop(AppRoute.Dashboard.route) },
        onProductsClick = { navController.navigateAdminSingleTop(AppRoute.Products.route) },
        onAddProductClick = { navController.navigateAdminSingleTop(AppRoute.AddProduct.route) },
        onProductCategoriesClick = { navController.navigateAdminSingleTop(AppRoute.ProductCategories.route) },
        onProductUnitsClick = { navController.navigateAdminSingleTop(AppRoute.ProductUnits.route) },
        onCashReconciliationClick = { navController.navigateAdminSingleTop(AppRoute.CashReconciliation.route) },
        onSalesTransactionsClick = { navController.navigateAdminSingleTop(AppRoute.SalesTransactions.route) },
        onReportsClick = { navController.navigateAdminSingleTop(AppRoute.Reports.route) },
        onPriceManagementClick = { navController.navigateAdminSingleTop(AppRoute.PriceManagement.route) },
        onStockOpnameClick = { navController.navigateAdminSingleTop(AppRoute.StockOpname.route) },
        onStockOpnameFormClick = { navController.navigateAdminSingleTop(AppRoute.StockOpnameForm.createRoute()) },
        onIncomingGoodsClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeTransactions.route) },
        onIncomingGoodsFormClick = { navController.navigateAdminSingleTop(AppRoute.IncomingGoodsForm.createRoute()) },
        onSupplierDebtsClick = { navController.navigateAdminSingleTop(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navController.navigateAdminSingleTop(AppRoute.Receivables.route) },
        onCustomersClick = { navController.navigateAdminSingleTop(AppRoute.Customers.route) },
        onOperationalAuditClick = { navController.navigateAdminSingleTop(AppRoute.OperationalAudit.route) },
        onUserManagementClick = { navController.navigateAdminSingleTop(AppRoute.UserManagement.route) },
        onSecurityLogClick = {},
        onProfileClick = { navController.navigateAdminSingleTop(AppRoute.AdminProfile.route) },
        onSettingsClick = { navController.navigateAdminSingleTop(AppRoute.AdminSettings.route) },
        onBackToPrevious = {
            if (!navController.popBackStack()) {
                navController.returnToBackofficePage(AppRoute.BackofficeFinance.route, sessionUser.role)
            }
        },
        onTransactionClick = { transactionId ->
            navController.navigate(AppRoute.AdminReceiptDetail.createRoute(transactionId)) {
                launchSingleTop = true
            }
        },
        onCashSessionClick = { sessionId ->
            navController.navigate(AppRoute.CashReconciliationDetail.createRoute(sessionId)) {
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

@Composable
private fun AdminOperationalAuditNavRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
    initialEntityType: String? = null,
) {
    val sessionUser = sessionManager.readSessionUser()

    if (sessionUser == null) {
        LaunchedEffect(Unit) {
            sessionManager.logout()
            navController.navigate(AppRoute.Login.route) {
                popUpTo(0)
                launchSingleTop = true
            }
        }
        return
    }

    val auditViewModel: AdminOperationalAuditViewModel = viewModel(
        factory = AdminOperationalAuditViewModel.factory(
            repository = appContainer.auditLogRepository,
            userRepository = appContainer.userRepository,
            initialEntityType = initialEntityType,
        )
    )

    AdminOperationalAuditRoute(
        name = sessionUser.name,
        role = sessionUser.role,
        viewModel = auditViewModel,
        onDashboardClick = { navController.navigateAdminSingleTop(AppRoute.Dashboard.route) },
        onProductsClick = { navController.navigateAdminSingleTop(AppRoute.Products.route) },
        onAddProductClick = { navController.navigateAdminSingleTop(AppRoute.AddProduct.route) },
        onProductCategoriesClick = { navController.navigateAdminSingleTop(AppRoute.ProductCategories.route) },
        onProductUnitsClick = { navController.navigateAdminSingleTop(AppRoute.ProductUnits.route) },
        onCashReconciliationClick = { navController.navigateAdminSingleTop(AppRoute.CashReconciliation.route) },
        onSalesTransactionsClick = { navController.navigateAdminSingleTop(AppRoute.SalesTransactions.route) },
        onReportsClick = { navController.navigateAdminSingleTop(AppRoute.Reports.route) },
        onPriceManagementClick = { navController.navigateAdminSingleTop(AppRoute.PriceManagement.route) },
        onStockOpnameClick = { navController.navigateAdminSingleTop(AppRoute.StockOpname.route) },
        onStockOpnameFormClick = { navController.navigateAdminSingleTop(AppRoute.StockOpnameForm.createRoute()) },
        onIncomingGoodsClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeTransactions.route) },
        onIncomingGoodsFormClick = { navController.navigateAdminSingleTop(AppRoute.IncomingGoodsForm.createRoute()) },
        onSupplierDebtsClick = { navController.navigateAdminSingleTop(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navController.navigateAdminSingleTop(AppRoute.Receivables.route) },
        onCustomersClick = { navController.navigateAdminSingleTop(AppRoute.Customers.route) },
        onOperationalAuditClick = { navController.navigateAdminSingleTop(AppRoute.OperationalAudit.route) },
        onUserManagementClick = { navController.navigateAdminSingleTop(AppRoute.UserManagement.route) },
        onSecurityLogClick = {},
        onProfileClick = { navController.navigateAdminSingleTop(AppRoute.AdminProfile.route) },
        onSettingsClick = { navController.navigateAdminSingleTop(AppRoute.AdminSettings.route) },
        onBackToPrevious = {
            navController.returnToBackofficePage(AppRoute.BackofficeMore.route, sessionUser.role)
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

private fun NavHostController.navigateAdminSingleTop(route: String) {
    navigate(route) {
        launchSingleTop = true
    }
}

@Composable
private fun SyncCenterNavRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer
) {
    val sessionUser = sessionManager.readSessionUser()

    if (sessionUser == null) {
        LaunchedEffect(Unit) {
            sessionManager.logout()
            navController.navigate(AppRoute.Login.route) {
                popUpTo(0)
                launchSingleTop = true
            }
        }
        return
    }

    if (!isOwnerPersona(sessionUser.role)) {
        LaunchedEffect(Unit) {
            navController.navigate(AppRoute.Dashboard.route) {
                launchSingleTop = true
            }
        }
        return
    }

    SyncCenterRoute(
        name = sessionUser.name,
        role = sessionUser.role,
        syncMonitoringRepository = appContainer.syncMonitoringRepository,
        onDashboardClick = { navController.navigateAdminSingleTop(AppRoute.Dashboard.route) },
        onProductsClick = { navController.navigateAdminSingleTop(AppRoute.Products.route) },
        onAddProductClick = { navController.navigateAdminSingleTop(AppRoute.AddProduct.route) },
        onProductCategoriesClick = { navController.navigateAdminSingleTop(AppRoute.ProductCategories.route) },
        onProductUnitsClick = { navController.navigateAdminSingleTop(AppRoute.ProductUnits.route) },
        onCashReconciliationClick = { navController.navigateAdminSingleTop(AppRoute.CashReconciliation.route) },
        onSalesTransactionsClick = { navController.navigateAdminSingleTop(AppRoute.SalesTransactions.route) },
        onReportsClick = { navController.navigateAdminSingleTop(AppRoute.Reports.route) },
        onSyncCenterClick = { navController.navigateAdminSingleTop(AppRoute.SyncCenter.route) },
        onPriceManagementClick = { navController.navigateAdminSingleTop(AppRoute.PriceManagement.route) },
        onStockOpnameClick = { navController.navigateAdminSingleTop(AppRoute.StockOpname.route) },
        onStockOpnameFormClick = { navController.navigateAdminSingleTop(AppRoute.StockOpnameForm.createRoute()) },
        onIncomingGoodsClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeTransactions.route) },
        onIncomingGoodsFormClick = { navController.navigateAdminSingleTop(AppRoute.IncomingGoodsForm.createRoute()) },
        onSupplierDebtsClick = { navController.navigateAdminSingleTop(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navController.navigateAdminSingleTop(AppRoute.Receivables.route) },
        onCustomersClick = { navController.navigateAdminSingleTop(AppRoute.Customers.route) },
        onOperationalAuditClick = { navController.navigateAdminSingleTop(AppRoute.OperationalAudit.route) },
        onUserManagementClick = { navController.navigateAdminSingleTop(AppRoute.UserManagement.route) },
        onSecurityLogClick = {},
        onProfileClick = { navController.navigateAdminSingleTop(AppRoute.AdminProfile.route) },
        onSettingsClick = { navController.navigateAdminSingleTop(AppRoute.AdminSettings.route) },
        onBackToPrevious = {
            navController.returnToBackofficePage(AppRoute.BackofficeMore.route, sessionUser.role)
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

@Composable
private fun DataExportNavRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
) {
    val sessionUser = sessionManager.readSessionUser()

    if (sessionUser == null) {
        LaunchedEffect(Unit) {
            sessionManager.logout()
            navController.navigate(AppRoute.Login.route) {
                popUpTo(0)
                launchSingleTop = true
            }
        }
        return
    }

    if (!AppAccessPolicy.can(sessionUser.role, AppCapability.FINANCIAL_ANALYTICS)) {
        LaunchedEffect(Unit) {
            navController.navigate(AppRoute.Dashboard.route) {
                launchSingleTop = true
            }
        }
        return
    }

    OwnerDataExportRoute(
        exportRepository = appContainer.exportRepository,
        onDashboardClick = { navController.navigateAdminSingleTop(AppRoute.Dashboard.route) },
        onSalesTransactionsClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeTransactions.route) },
        onFinanceClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeFinance.route) },
        onStockClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeStock.route) },
        onBackToPrevious = {
            navController.returnToBackofficePage(AppRoute.BackofficeMore.route, sessionUser.role)
        },
    )
}

@Composable
private fun DataImportNavRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
) {
    val sessionUser = sessionManager.readSessionUser()

    if (sessionUser == null) {
        LaunchedEffect(Unit) {
            sessionManager.logout()
            navController.navigate(AppRoute.Login.route) {
                popUpTo(0)
                launchSingleTop = true
            }
        }
        return
    }

    if (!AppAccessPolicy.can(sessionUser.role, AppCapability.MANAGE_INVENTORY)) {
        LaunchedEffect(Unit) {
            navController.navigate(AppRoute.Dashboard.route) {
                launchSingleTop = true
            }
        }
        return
    }

    OwnerDataImportRoute(
        importRepository = appContainer.importRepository,
        inventoryRepository = appContainer.inventoryRepository,
        onProductsCommitted = { appContainer.catalogSyncScheduler.syncNow() },
        onBack = {
            navController.returnToBackofficePage(AppRoute.BackofficeMore.route, sessionUser.role)
        },
        onDashboardClick = { navController.navigateAdminSingleTop(AppRoute.Dashboard.route) },
        onTransactionsClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeTransactions.route) },
        onFinanceClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeFinance.route) },
        onStockClick = { navController.navigateAdminSingleTop(AppRoute.BackofficeStock.route) },
    )
}

@Composable
private fun OwnerSyncReviewsNavRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
) {
    val sessionUser = sessionManager.readSessionUser()

    if (sessionUser == null) {
        LaunchedEffect(Unit) {
            sessionManager.logout()
            navController.navigate(AppRoute.Login.route) {
                popUpTo(0)
                launchSingleTop = true
            }
        }
        return
    }

    if (!AppAccessPolicy.can(sessionUser.role, AppCapability.SYNC)) {
        LaunchedEffect(Unit) {
            navController.navigate(AppRoute.Dashboard.route) {
                launchSingleTop = true
            }
        }
        return
    }

    OwnerSyncReviewRoute(
        ownerSyncReviewRepository = appContainer.ownerSyncReviewRepository,
        onBack = {
            if (!navController.popBackStack()) {
                navController.returnToBackofficePage(AppRoute.BackofficeMore.route, sessionUser.role)
            }
        },
        onDashboardClick = { navController.navigateBackofficePage(AppRoute.Dashboard.route, sessionUser.role) },
        onTransactionsClick = { navController.navigateBackofficePage(AppRoute.BackofficeTransactions.route, sessionUser.role) },
        onFinanceClick = { navController.navigateBackofficePage(AppRoute.BackofficeFinance.route, sessionUser.role) },
        onStockClick = { navController.navigateBackofficePage(AppRoute.BackofficeStock.route, sessionUser.role) },
    )
}
