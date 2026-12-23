package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.cash.AdminCashReconciliationScreen
import id.dagara.app.ui.cashier.session.CashierCloseShiftScreen
import id.dagara.app.ui.kasharian.KasHarianRoute
import id.dagara.app.ui.kasharian.KasHarianTab
import id.dagara.app.ui.cashier.transactions.CashierReceiptDetailScreen
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryScreen
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryViewModel
import id.dagara.app.ui.cashier.transactions.resolveBusinessZoneId
import id.dagara.app.ui.quotations.QuotationsScreen
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanRoute
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
                    customerRepository = appContainer.customerRepository,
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
                    },
                    onPayReceivableClick = { customerId, receivableId ->
                        navController.navigate(AppRoute.ReceivablePaymentForm.createRoute(customerId, receivableId)) {
                            launchSingleTop = true
                        }
                    },
                    sessionUser = sessionUser,
                )
            }
        }

        composable(
            route = AppRoute.CashReconciliation.routePattern,
            arguments = listOf(
                navArgument(AppRoute.CashReconciliation.TAB_ARG) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            ),
        ) { backStackEntry ->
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
                    val tabArg = backStackEntry.arguments?.getString(AppRoute.CashReconciliation.TAB_ARG)
                    val initialTab = KasHarianTab.fromKey(tabArg)
                    KasHarianRoute(
                        cashReconciliationRepository = appContainer.cashReconciliationRepository,
                        userRepository = appContainer.userRepository,
                        initialTab = initialTab,
                        onBack = {
                            if (!navController.popBackStack()) {
                                navController.navigate(AppRoute.BackofficeFinance.route) { launchSingleTop = true }
                            }
                        },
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
                RiwayatPenjualanRoute(
                    sessionUser = sessionUser,
                    repository = appContainer.cashReconciliationRepository,
                    transactionDao = appContainer.localDatabase.transactionDao(),
                    offlineSyncActions = appContainer.offlineSyncActions,
                    offlineHistoryLoader = appContainer.offlineTransactionHistoryLoader,
                    offlineStatusRepository = appContainer.offlineStatusRepository,
                    ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true }
                        }
                    },
                    onSaleClick = { transactionId ->
                        navController.navigate(AppRoute.AdminReceiptDetail.createRoute(transactionId)) { launchSingleTop = true }
                    },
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
                val uiState by adminReceiptViewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(transactionId) {
                    adminReceiptViewModel.loadReceipt(transactionId)
                }
                DetailStrukRoute(
                    sessionUser = sessionUser,
                    uiState = uiState,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    customerRepository = appContainer.customerRepository,
                    onBack = { navController.popBackStack() },
                    onRetry = { adminReceiptViewModel.loadReceipt(transactionId) },
                    onPayReceivableClick = { customerId, receivableId ->
                        navController.navigate(AppRoute.ReceivablePaymentForm.createRoute(customerId, receivableId)) {
                            launchSingleTop = true
                        }
                    },
                    onCustomerClick = { customerId ->
                        navController.navigate(AppRoute.CustomerDetail.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onShowVoid = adminReceiptViewModel::showVoidDialog,
                    onHideVoid = adminReceiptViewModel::hideVoidDialog,
                    onVoidReasonChanged = adminReceiptViewModel::onVoidReasonChanged,
                    onSubmitVoid = adminReceiptViewModel::submitVoid,
                    onShowRefund = adminReceiptViewModel::showRefundDialog,
                    onHideRefund = adminReceiptViewModel::hideRefundDialog,
                    onRefundReasonChanged = adminReceiptViewModel::onRefundReasonChanged,
                    onRefundDispositionChanged = adminReceiptViewModel::onRefundDispositionChanged,
                    onSubmitRefund = adminReceiptViewModel::submitRefund,
                    onApprovalGranted = adminReceiptViewModel::onManagerApprovalGranted,
                    onApprovalDismissed = adminReceiptViewModel::cancelManagerApproval,
                    onClearFeedback = adminReceiptViewModel::clearFeedback,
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
                QuotationsScreen(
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
