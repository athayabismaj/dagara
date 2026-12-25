package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.checkout.CashierCartRoute
import id.dagara.app.ui.checkout.CashierPaymentRoute
import id.dagara.app.ui.checkout.CashierPosRoute
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.storeQrisStatus
import id.dagara.app.ui.common.LocalReceiptIdentity
internal fun NavGraphBuilder.checkoutGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(AppRoute.CashierPos.route) { backStackEntry ->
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
                val checkoutViewModel = cashierCheckoutViewModel(
                    navController = navController,
                    backStackEntry = backStackEntry,
                    appContainer = appContainer
                )
                ConsumePosReorderEffects(
                    appContainer = appContainer,
                    checkoutViewModel = checkoutViewModel
                )

                CashierPosRoute(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    checkoutRepository = appContainer.checkoutRepository,
                    inventoryRepository = appContainer.inventoryRepository,
                    customerRepository = appContainer.customerRepository,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    onDashboardClick = {},
                    onPosClick = {},
                    onNavigateToCart = {
                        navController.navigate(AppRoute.CashierCart.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToPayment = {
                        navController.navigate(AppRoute.CashierPayment.route) {
                            launchSingleTop = true
                        }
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
                    onNavigateToReceipt = { receiptId ->
                        navController.navigate(AppRoute.CashierReceiptDetail.createRoute(receiptId)) {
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
                    viewModel = checkoutViewModel
                )
            }
        }

        composable(AppRoute.CashierCart.route) { backStackEntry ->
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

                val checkoutViewModel = cashierCheckoutViewModel(
                    navController = navController,
                    backStackEntry = backStackEntry,
                    appContainer = appContainer
                )
                ConsumePosReorderEffects(
                    appContainer = appContainer,
                    checkoutViewModel = checkoutViewModel
                )

                CashierCartRoute(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    checkoutRepository = appContainer.checkoutRepository,
                    inventoryRepository = appContainer.inventoryRepository,
                    customerRepository = appContainer.customerRepository,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    viewModel = checkoutViewModel,
                    onBackToPos = {
                        navController.popBackStack()
                    },
                    onNavigateToPayment = {
                        navController.navigate(AppRoute.CashierPayment.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenQuotations = {
                        navController.navigate(AppRoute.Quotations.route) {
                            launchSingleTop = true
                        }
                    },
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.popBackStack()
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
                    onNavigateToReceipt = { receiptId ->
                        navController.navigate(AppRoute.CashierReceiptDetail.createRoute(receiptId)) {
                            popUpTo(AppRoute.CashierPos.route) {
                                inclusive = false
                            }
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(AppRoute.CashierPayment.route) { backStackEntry ->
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

                CashierPaymentRoute(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    checkoutRepository = appContainer.checkoutRepository,
                    inventoryRepository = appContainer.inventoryRepository,
                    customerRepository = appContainer.customerRepository,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    viewModel = cashierCheckoutViewModel(
                        navController = navController,
                        backStackEntry = backStackEntry,
                        appContainer = appContainer
                    ),
                    onBackToCart = {
                        navController.popBackStack()
                    },
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.popBackStack(AppRoute.CashierPos.route, inclusive = false)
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
                    onNavigateToReceipt = { receiptId ->
                        navController.navigate(AppRoute.CashierReceiptDetail.createRoute(receiptId)) {
                            popUpTo(AppRoute.CashierPos.route) {
                                inclusive = false
                            }
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

}

@Composable
private fun ConsumePosReorderEffects(
    appContainer: AppContainer,
    checkoutViewModel: CheckoutViewModel
) {
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.pendingReorder.collect { tx ->
            if (tx != null) {
                appContainer.posReorderBridge.consume()?.let { consumed ->
                    checkoutViewModel.reorderFromTransaction(consumed)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.pendingQuotation.collect { quote ->
            if (quote != null) {
                appContainer.posReorderBridge.consumeQuotation()?.let { consumed ->
                    checkoutViewModel.reorderFromQuotation(consumed)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.uncertainOrdersRequested.collect { requested ->
            if (requested && appContainer.posReorderBridge.consumeUncertainOrdersRequest()) {
                checkoutViewModel.openUncertainOrders()
            }
        }
    }
}

@Composable
private fun cashierCheckoutViewModel(
    navController: NavHostController,
    backStackEntry: NavBackStackEntry,
    appContainer: AppContainer
): CheckoutViewModel {
    val cashierOwner = remember(backStackEntry) {
        if (backStackEntry.destination.route == AppRoute.CashierPos.route) {
            backStackEntry
        } else {
            runCatching { navController.getBackStackEntry(AppRoute.CashierPos.route) }
                .getOrElse { backStackEntry }
        }
    }

    val checkoutViewModel: CheckoutViewModel = viewModel(
        viewModelStoreOwner = cashierOwner,
        factory = CheckoutViewModel.factory(
            checkoutRepository = appContainer.checkoutRepository,
            inventoryRepository = appContainer.inventoryRepository,
            customerRepository = appContainer.customerRepository,
            cashReconciliationRepository = appContainer.cashReconciliationRepository,
            cashSessionLocalDataSource = appContainer.cashSessionLocalDataSource,
            localCheckoutLookupService = appContainer.localCheckoutLookupService,
            localCheckoutService = appContainer.localCheckoutService,
            offlineStatusRepository = appContainer.offlineStatusRepository,
            offlineSyncScheduler = appContainer.offlineSyncScheduler,
            localAppSettingsDataSource = appContainer.localAppSettingsDataSource,
            storeSettingsRepository = appContainer.storeSettingsRepository,
            quotationRepository = appContainer.quotationRepository,
            actorRole = appContainer.sessionManager.readSessionUser()?.role.orEmpty(),
            pinUnlockService = appContainer.pinUnlockService,
            pendingSubmissionStore = appContainer.pendingSubmissionStore,
            checkoutDraftStore = appContainer.checkoutDraftStore,
            productLocalDataSource = appContainer.productLocalDataSource,
            customerLocalDataSource = appContainer.customerLocalDataSource,
            localCashSessionService = appContainer.localCashSessionService,
            cashierUserId = appContainer.sessionManager.readSessionUser()?.userId
                ?: appContainer.sessionManager.readSessionUser()?.name,
            cashierNameFallback = appContainer.sessionManager.readSessionUser()?.name,
            sessionManager = appContainer.sessionManager,
            terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
            catalogRefresher = { appContainer.catalogSyncRepository.syncAll() },
        )
    )
    val storeQris = LocalReceiptIdentity.current.storeQrisStatus()
    LaunchedEffect(checkoutViewModel, storeQris) { checkoutViewModel.onStoreQrisChanged(storeQris) }
    return checkoutViewModel
}
