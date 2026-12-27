package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.businessToday
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.kasharian.KasHarianRoute
import id.dagara.app.ui.kasharian.KasHarianTab
import id.dagara.app.ui.kasir.detail.KasirDetailStrukRoute
import id.dagara.app.ui.kasir.kalkulator.KalkulatorRoute
import id.dagara.app.ui.kasir.notifikasi.KasirNotifikasiRoute
import id.dagara.app.ui.kasir.notifikasi.KasirNotifikasiViewModel
import id.dagara.app.ui.kasir.penawaran.PenawaranRoute
import id.dagara.app.ui.kasir.penawaran.PenawaranViewModel
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatRoute
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.KasirLaporanRoute
import id.dagara.app.ui.kasir.shift.KasShiftRoute
import id.dagara.app.ui.quotations.QuotationsScreen
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import id.dagara.app.ui.transaksi.detail.detailStrukViewModel
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanRoute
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

                KasShiftRoute(sessionUser, appContainer, onBack = navController::leaveShiftPage, onLogout = logout)
            }
        }

        composable(AppRoute.CashierNotifications.route) {
            // Tanpa sesi, penjaga halaman di AppNavGraph yang mengembalikan ke halaman masuk.
            val sessionUser = sessionManager.readSessionUser() ?: return@composable
            KasirNotifikasiRoute(
                userName = sessionUser.name,
                role = sessionUser.role,
                viewModel = viewModel(factory = KasirNotifikasiViewModel.factory(appContainer.productCatalogRepository)),
                onBack = navController::navigateToCashierPosRoot,
                onOpenProduct = { item ->
                    appContainer.posReorderBridge.requestSearch(item.name)
                    navController.navigateToCashierPosRoot()
                },
                onLogout = { logout(sessionManager, navController) },
            )
        }

        composable(AppRoute.CashierCalculator.route) {
            val sessionUser = sessionManager.readSessionUser() ?: return@composable
            KalkulatorRoute(
                userName = sessionUser.name,
                role = sessionUser.role,
                onBack = navController::navigateToCashierPosRoot,
                onSearch = { query ->
                    appContainer.posReorderBridge.requestSearch(query)
                    navController.navigateToCashierPosRoot()
                },
                onLogout = { logout(sessionManager, navController) },
            )
        }

        composable(AppRoute.CashierReports.route) {
            val sessionUser = sessionManager.readSessionUser()
            val logout: () -> Unit = {
                sessionManager.logout()
                navController.navigate(AppRoute.Login.route) {
                    popUpTo(0)
                    launchSingleTop = true
                }
            }

            if (sessionUser == null) {
                LaunchedEffect(Unit) { logout() }
            } else {
                KasirLaporanRoute(
                    userName = sessionUser.name,
                    role = sessionUser.role,
                    onBack = { navController.navigateToCashierPosRoot() },
                    onLogout = logout,
                )
            }
        }

        composable(
            route = AppRoute.CashierTransactionHistory.routePattern,
            arguments = listOf(
                navArgument(AppRoute.CashierTransactionHistory.SHIFT_ARG) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            ),
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val logout: () -> Unit = {
                sessionManager.logout()
                navController.navigate(AppRoute.Login.route) {
                    popUpTo(0)
                    launchSingleTop = true
                }
            }

            if (sessionUser == null) {
                LaunchedEffect(Unit) { logout() }
            } else {
                KasirRiwayatRoute(
                    user = sessionUser,
                    container = appContainer,
                    startWithThisShift = backStackEntry.arguments
                        ?.getString(AppRoute.CashierTransactionHistory.SHIFT_ARG) == AppRoute.CashierTransactionHistory.THIS_SHIFT,
                    onBack = { if (!navController.popBackStack()) navController.navigateToCashierPosRoot() },
                    onSaleClick = { transactionId ->
                        navController.navigate(AppRoute.CashierReceiptDetail.createRoute(transactionId)) {
                            launchSingleTop = true
                        }
                    },
                    onQuotationsClick = { navController.navigate(AppRoute.Quotations.route) { launchSingleTop = true } },
                    onLogout = logout,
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

                val isTabletLayout = isTabletWidth()
                KasirDetailStrukRoute(
                    user = sessionUser,
                    container = appContainer,
                    transactionId = transactionId,
                    onBack = { navController.popBackStack() },
                    onReorder = { tx ->
                        appContainer.posReorderBridge.enqueue(tx)
                        navigateAfterReorderEnqueue(navController = navController, isTablet = isTabletLayout)
                    },
                    onPayReceivable = { customerId, receivableId ->
                        navController.navigate(AppRoute.ReceivablePaymentForm.createRoute(customerId, receivableId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenReceivable = { customerId: String -> navController.navigate(AppRoute.ReceivableCustomerDetail.createRoute(customerId)) { launchSingleTop = true } }
                        .takeIf { AppAccessPolicy.can(sessionUser, AppCapability.RECEIVABLES) },
                    onLogout = logout,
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
                    KasShiftRoute(sessionUser, appContainer, onBack = navController::leaveShiftPage, onLogout = logout)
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
                DetailStrukRoute(
                    sessionUser = sessionUser,
                    transactionId = transactionId,
                    viewModel = detailStrukViewModel(appContainer, sessionUser),
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    customerRepository = appContainer.customerRepository,
                    onBack = { navController.popBackStack() },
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
                if (isOwnerPersona(sessionUser.role)) {
                    QuotationsScreen(
                        quotationRepository = appContainer.quotationRepository,
                        onBackClick = {
                            if (!navController.popBackStack()) navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
                        },
                    )
                } else {
                    val isTabletLayout = isTabletWidth()
                    PenawaranRoute(
                        userName = sessionUser.name,
                        role = sessionUser.role,
                        viewModel = viewModel(factory = PenawaranViewModel.factory(appContainer.quotationRepository, appContainer::businessToday)),
                        today = appContainer::businessToday,
                        onBack = { if (!navController.popBackStack()) navController.navigateToCashierPosRoot() },
                        onLoadToCart = { quotation ->
                            appContainer.posReorderBridge.enqueueQuotation(quotation)
                            navigateAfterReorderEnqueue(navController = navController, isTablet = isTabletLayout)
                        },
                        onLogout = { logout(sessionManager, navController) },
                    )
                }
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
