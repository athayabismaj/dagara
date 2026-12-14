package com.tbterminal.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tbterminal.app.data.di.AppContainer
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.ui.cash.AdminCashReconciliationScreen
import com.tbterminal.app.ui.cashier.session.CashierCloseShiftScreen
import com.tbterminal.app.ui.cashier.transactions.CashierReceiptDetailScreen
import com.tbterminal.app.ui.cashier.transactions.CashierTransactionHistoryScreen
import com.tbterminal.app.ui.cashier.transactions.CashierTransactionHistoryViewModel
import com.tbterminal.app.ui.cashier.transactions.resolveBusinessZoneId
import com.tbterminal.app.ui.salestransactions.AdminReceiptDetailScreen
import com.tbterminal.app.ui.salestransactions.AdminTransactionHistoryScreen
import com.tbterminal.app.ui.salestransactions.AdminTransactionHistoryViewModel
internal fun NavGraphBuilder.salesGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(AppRoute.CashierCashSession.route) {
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

                CashierCloseShiftScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    cashSessionLocalDataSource = appContainer.cashSessionLocalDataSource,
                    localCashSessionService = appContainer.localCashSessionService,
                    localCashExpenseService = appContainer.localCashExpenseService,
                    offlineStatusRepository = appContainer.offlineStatusRepository,
                    offlineSyncScheduler = appContainer.offlineSyncScheduler,
                    terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
                    thermalPrinterManager = appContainer.thermalPrinterManager,
                    cashierUserId = sessionUser.userId ?: sessionUser.name,
                    cashierNameFallback = sessionUser.name,
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onTransactionHistoryClick = {
                        navController.navigate(AppRoute.CashierTransactionHistory.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.CashierProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.CashierSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = logout
                )
            }
        }

        composable(AppRoute.CashierTransactionHistory.route) {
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

                val businessZoneProvider = {
                    resolveBusinessZoneId(sessionManager.readSessionUser()?.tenantTimezone)
                }
                val historyViewModel: CashierTransactionHistoryViewModel = viewModel(
                    factory = CashierTransactionHistoryViewModel.factory(
                        repository = appContainer.cashReconciliationRepository,
                        transactionDao = appContainer.localDatabase.transactionDao(),
                        offlineSyncActions = appContainer.offlineSyncActions,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore,
                        offlineHistoryLoader = appContainer.offlineTransactionHistoryLoader,
                        transactionHistoryCacheStore = appContainer.transactionHistoryCacheStore,
                        offlineStatusRepository = appContainer.offlineStatusRepository,
                        ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
                        businessZoneProvider = businessZoneProvider,
                    )
                )
                CashierTransactionHistoryScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    transactionDao = appContainer.localDatabase.transactionDao(),
                    offlineSyncActions = appContainer.offlineSyncActions,
                    businessZone = businessZoneProvider(),
                    viewModel = historyViewModel,
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onCashSessionClick = {
                        navController.navigate(AppRoute.CashierCashSession.route) {
                            launchSingleTop = true
                        }
                    },
                    onTransactionHistoryClick = {},
                    onReceiptClick = { transactionId ->
                        navController.navigate(AppRoute.CashierReceiptDetail.createRoute(transactionId)) {
                            launchSingleTop = true
                        }
                    },
                    onQuotationsClick = {
                        navController.navigate(AppRoute.Quotations.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.CashierProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.CashierSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = logout
                )
            }
        }

        composable(
            route = AppRoute.CashierReceiptDetail.route,
            arguments = listOf(
                navArgument(AppRoute.CashierReceiptDetail.TRANSACTION_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val transactionId = decodeRoutePathSegment(
                backStackEntry.arguments
                    ?.getString(AppRoute.CashierReceiptDetail.TRANSACTION_ID_ARG)
                    .orEmpty()
            )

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

                val cashierReceiptViewModel: CashierTransactionHistoryViewModel = viewModel(
                    factory = CashierTransactionHistoryViewModel.factory(
                        repository = appContainer.cashReconciliationRepository,
                        transactionDao = appContainer.localDatabase.transactionDao(),
                        actorRole = sessionUser.role,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore,
                        offlineHistoryLoader = appContainer.offlineTransactionHistoryLoader,
                        transactionHistoryCacheStore = appContainer.transactionHistoryCacheStore,
                        offlineStatusRepository = appContainer.offlineStatusRepository,
                        ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
                        businessZoneProvider = {
                            resolveBusinessZoneId(sessionManager.readSessionUser()?.tenantTimezone)
                        },
                    )
                )
                val isTabletLayout = LocalConfiguration.current.screenWidthDp >= 720
                CashierReceiptDetailScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    transactionId = transactionId,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    viewModel = cashierReceiptViewModel,
                    onBackClick = { navController.popBackStack() },
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onCashSessionClick = {
                        navController.navigate(AppRoute.CashierCashSession.route) {
                            launchSingleTop = true
                        }
                    },
                    onTransactionHistoryClick = {
                        navController.navigate(AppRoute.CashierTransactionHistory.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.CashierProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.CashierSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = logout,
                    onReorderClick = { tx ->
                        appContainer.posReorderBridge.enqueue(tx)
                        navigateAfterReorderEnqueue(
                            navController = navController,
                            isTablet = isTabletLayout,
                        )
                    }
                )
            }
        }

        composable(AppRoute.CashReconciliation.route) {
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

                if (sessionUser.role.trim().equals("kasir", ignoreCase = true)) {
                    CashierCloseShiftScreen(
                        name = sessionUser.name,
                        role = sessionUser.role,
                        cashReconciliationRepository = appContainer.cashReconciliationRepository,
                        cashSessionLocalDataSource = appContainer.cashSessionLocalDataSource,
                        localCashSessionService = appContainer.localCashSessionService,
                        localCashExpenseService = appContainer.localCashExpenseService,
                        offlineStatusRepository = appContainer.offlineStatusRepository,
                        offlineSyncScheduler = appContainer.offlineSyncScheduler,
                        terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
                        thermalPrinterManager = appContainer.thermalPrinterManager,
                        cashierUserId = sessionUser.userId ?: sessionUser.name,
                        cashierNameFallback = sessionUser.name,
                        onDashboardClick = {
                            navController.navigateToCashierPosRoot()
                        },
                        onPosClick = {
                            navController.navigateToCashierPosRoot()
                        },
                        onTransactionHistoryClick = {
                            navController.navigate(AppRoute.CashierTransactionHistory.route) {
                                launchSingleTop = true
                            }
                        },
                        onProfileClick = {
                            navController.navigate(AppRoute.CashierProfile.route) {
                                launchSingleTop = true
                            }
                        },
                        onSettingsClick = {
                            navController.navigate(AppRoute.CashierSettings.route) {
                                launchSingleTop = true
                            }
                        },
                        onLogout = logout
                    )
                } else {
                AdminCashReconciliationScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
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
                        navController.navigate(AppRoute.ProductCategories.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.ProductUnits.route) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {},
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
                    },
                    onStockOpnameClick = {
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
                    onCashSessionDetailClick = { sessionId ->
                        navController.navigate(AppRoute.CashReconciliationDetail.createRoute(sessionId)) {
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
                    onLogout = logout
                )
                }
            }
        }

        composable(AppRoute.SalesTransactions.route) {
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
                val adminHistoryViewModel: AdminTransactionHistoryViewModel = viewModel(
                    factory = AdminTransactionHistoryViewModel.factory(
                        repository = appContainer.cashReconciliationRepository,
                        transactionDao = appContainer.localDatabase.transactionDao(),
                        offlineSyncActions = appContainer.offlineSyncActions,
                        offlineHistoryLoader = appContainer.offlineTransactionHistoryLoader,
                        offlineStatusRepository = appContainer.offlineStatusRepository,
                        ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
                        includeActiveSessionMerge = !sessionUser.role.trim().equals("OWNER", ignoreCase = true),
                    )
                )
                AdminTransactionHistoryScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    transactionDao = appContainer.localDatabase.transactionDao(),
                    offlineSyncActions = appContainer.offlineSyncActions,
                    viewModel = adminHistoryViewModel,
                    onReceiptClick = { transactionId ->
                        navController.navigate(AppRoute.AdminReceiptDetail.createRoute(transactionId)) { launchSingleTop = true }
                    },
                    onNewTransactionClick = {
                        navController.navigate(AppRoute.CashierPos.route) { launchSingleTop = true }
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
                        }
                    },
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
                        navController.navigate(AppRoute.ProductCategories.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.ProductUnits.route) {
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
                    },                                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                    onQuotationsClick = {
                        navController.navigate(AppRoute.Quotations.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.AdminReceiptDetail.route,
            arguments = listOf(navArgument("transactionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val transactionId = decodeRoutePathSegment(backStackEntry.arguments?.getString("transactionId") ?: "")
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
                val adminReceiptViewModel: CashierTransactionHistoryViewModel = viewModel(
                    factory = CashierTransactionHistoryViewModel.factory(
                        repository = appContainer.cashReconciliationRepository,
                        transactionDao = appContainer.localDatabase.transactionDao(),
                        actorRole = sessionUser.role,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore,
                        offlineHistoryLoader = appContainer.offlineTransactionHistoryLoader,
                        transactionHistoryCacheStore = appContainer.transactionHistoryCacheStore,
                        offlineStatusRepository = appContainer.offlineStatusRepository,
                        ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
                        businessZoneProvider = {
                            resolveBusinessZoneId(sessionManager.readSessionUser()?.tenantTimezone)
                        },
                    )
                )
                AdminReceiptDetailScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    transactionId = transactionId,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    viewModel = adminReceiptViewModel,
                    onBackClick = { navController.popBackStack() },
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
                        navController.navigate(AppRoute.ProductCategories.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.ProductUnits.route) {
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
                    },                                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                    onCustomerClick = { customerId ->
                        navController.navigate(AppRoute.CustomerDetail.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(AppRoute.Quotations.route) {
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
                val isTabletLayout = LocalConfiguration.current.screenWidthDp >= 720
                com.tbterminal.app.ui.quotations.QuotationsScreen(
                    role = sessionUser.role,
                    quotationRepository = appContainer.quotationRepository,
                    userName = sessionUser.name,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                    onBackClick = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onConvertToTransaction = { detail ->
                        appContainer.posReorderBridge.enqueueQuotation(detail)
                        navigateAfterReorderEnqueue(
                            navController = navController,
                            isTablet = isTabletLayout,
                        )
                    }
                )
            }
        }

}

private fun navigateAfterReorderEnqueue(
    navController: NavHostController,
    isTablet: Boolean,
) {
    val hasPosInBackStack = runCatching {
        navController.getBackStackEntry(AppRoute.CashierPos.route)
        true
    }.getOrDefault(false)
    if (hasPosInBackStack) {
        navController.popBackStack(AppRoute.CashierPos.route, inclusive = false)
    } else {
        navController.navigate(AppRoute.CashierPos.route) {
            launchSingleTop = true
        }
    }
    if (!isTablet) {
        navController.navigate(AppRoute.CashierCart.route) {
            launchSingleTop = true
        }
    }
}
